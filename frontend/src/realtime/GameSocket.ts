import { Client, type IMessage, type StompSubscription } from '@stomp/stompjs';
import SockJS from 'sockjs-client';
import { type ClockEstimate, ClockSync, clientNow } from './clock';
import { newId } from './ids';
import {
  CommandError,
  Destinations,
  type ErrorPayload,
  isServerMessage,
  MessageType,
  type Pong,
  type ServerMessage,
} from './protocol';

export type ConnectionStatus = 'connecting' | 'syncing' | 'ready' | 'reconnecting' | 'disconnected';

export interface SocketState {
  status: ConnectionStatus;
  /** Incremented every time a new server session becomes ready; use it to re-run join/snapshot after reconnects. */
  connectionId: number;
  clock: ClockEstimate | null;
}

export interface RequestOptions {
  /** Resolve only on a reply of this type (other replies with the same cmdId are ignored). */
  expectType?: string;
  timeoutMs?: number;
}

type Handler = (message: unknown) => void;

interface Registration {
  destination: string;
  handler: Handler;
  stomp?: StompSubscription;
}

interface PendingRequest {
  expectType?: string;
  resolve: (message: ServerMessage) => void;
  reject: (error: Error) => void;
  timer: ReturnType<typeof setTimeout>;
}

const RECONNECT_DELAY_MS = 2000;
const HEARTBEAT_MS = 10_000;
const BURST_PINGS = 8;
const BURST_INTERVAL_MS = 100;
const SYNC_INTERVAL_MS = 5000;
const REQUEST_TIMEOUT_MS = 5000;

/**
 * Framework-agnostic STOMP connection: reconnects automatically, restores subscriptions,
 * keeps the clock in sync (PING/PONG) and correlates commands with replies via cmdId.
 *
 * Status becomes `ready` after the first PONG of a connection. Because the server handles frames
 * of a session in order, that PONG also proves that all earlier SUBSCRIBE frames are registered.
 */
export class GameSocket {
  private readonly client: Client;
  private readonly clock = new ClockSync();
  private readonly registrations = new Map<number, Registration>();
  private readonly pending = new Map<string, PendingRequest>();
  private readonly listeners = new Set<() => void>();
  private nextRegistrationId = 0;
  private syncTimer: ReturnType<typeof setTimeout> | undefined;
  private awaitingFirstPong = false;
  private state: SocketState = { status: 'connecting', connectionId: 0, clock: null };

  constructor(url: string) {
    this.client = new Client({
      webSocketFactory: () => new SockJS(url),
      reconnectDelay: RECONNECT_DELAY_MS,
      heartbeatIncoming: HEARTBEAT_MS,
      heartbeatOutgoing: HEARTBEAT_MS,
      onConnect: () => this.handleConnect(),
      onWebSocketClose: () => this.handleClose(),
      onStompError: (frame) => console.error('[stomp] error frame', frame.headers.message, frame.body),
    });

    this.subscribe(Destinations.timeQueue, (message) => this.handlePong(message as Pong));
    // Replies on these queues are settled in deliver(); the handlers only report orphans.
    this.subscribe(Destinations.privateQueue, () => {});
    this.subscribe(Destinations.errorQueue, (message) => {
      if (isServerMessage(message) && !message.inReplyTo) {
        console.warn('[stomp] server error', message.payload);
      }
    });
  }

  start(): void {
    if (this.state.status === 'disconnected') {
      this.update({ status: 'connecting' });
    }
    this.client.activate();
  }

  stop(): void {
    this.stopSyncLoop();
    this.rejectAllPending(new CommandError('CONNECTION_LOST', 'Połączenie zostało zamknięte.'));
    this.update({ status: 'disconnected' });
    void this.client.deactivate();
  }

  // --- state for useSyncExternalStore ---------------------------------------------------------

  readonly onStateChange = (listener: () => void): (() => void) => {
    this.listeners.add(listener);
    return () => this.listeners.delete(listener);
  };

  readonly getState = (): SocketState => this.state;

  // --- messaging API ----------------------------------------------------------------------------

  /** Subscribes (also across reconnects). Returns the unsubscribe function. */
  readonly subscribe = <T = unknown>(destination: string, handler: (message: T) => void): (() => void) => {
    const id = ++this.nextRegistrationId;
    const registration: Registration = { destination, handler: handler as Handler };
    this.registrations.set(id, registration);
    if (this.client.connected) {
      this.attach(registration);
    }
    return () => {
      this.registrations.delete(id);
      if (registration.stomp && this.client.connected) {
        registration.stomp.unsubscribe();
      }
    };
  };

  readonly publish = (destination: string, body: unknown): void => {
    if (!this.client.connected) {
      throw new CommandError('NOT_CONNECTED', 'Brak połączenia z serwerem.');
    }
    this.client.publish({ destination, body: JSON.stringify(body) });
  };

  /** Fire-and-forget command in the {cmdId, payload} envelope. Returns the cmdId. */
  readonly sendCommand = (destination: string, payload: unknown = {}): string => {
    const cmdId = newId();
    this.publish(destination, { cmdId, payload });
    return cmdId;
  };

  /**
   * Sends a command and resolves with the first reply carrying its cmdId (from any subscribed
   * destination). Rejects with {@link CommandError} on an ERROR reply, timeout or disconnect.
   */
  readonly request = <R = unknown>(
    destination: string,
    payload: unknown = {},
    { expectType, timeoutMs = REQUEST_TIMEOUT_MS }: RequestOptions = {},
  ): Promise<ServerMessage<R>> =>
    new Promise((resolve, reject) => {
      const cmdId = newId();
      const timer = setTimeout(() => {
        this.pending.delete(cmdId);
        reject(new CommandError('TIMEOUT', 'Serwer nie odpowiedział na czas.'));
      }, timeoutMs);
      this.pending.set(cmdId, {
        expectType,
        resolve: resolve as (message: ServerMessage) => void,
        reject,
        timer,
      });
      try {
        this.publish(destination, { cmdId, payload });
      } catch (error) {
        clearTimeout(timer);
        this.pending.delete(cmdId);
        reject(error);
      }
    });

  // --- clock ------------------------------------------------------------------------------------

  readonly serverNow = (): number => this.clock.toServerTime(clientNow());

  readonly toClientTime = (serverTs: number): number => this.clock.toClientTime(serverTs);

  // --- internals --------------------------------------------------------------------------------

  private handleConnect(): void {
    this.clock.reset();
    for (const registration of this.registrations.values()) {
      this.attach(registration);
    }
    this.awaitingFirstPong = true;
    this.update({ status: 'syncing' });
    this.startSyncLoop();
  }

  private handleClose(): void {
    this.stopSyncLoop();
    for (const registration of this.registrations.values()) {
      registration.stomp = undefined;
    }
    this.rejectAllPending(new CommandError('CONNECTION_LOST', 'Utracono połączenie z serwerem.'));
    if (this.client.active) {
      this.update({ status: 'reconnecting' });
    }
  }

  private attach(registration: Registration): void {
    registration.stomp = this.client.subscribe(registration.destination, (frame) =>
      this.deliver(registration, frame),
    );
  }

  private deliver(registration: Registration, frame: IMessage): void {
    let message: unknown;
    try {
      message = JSON.parse(frame.body);
    } catch {
      console.warn('[stomp] non-JSON frame on', registration.destination);
      return;
    }
    this.settle(message);
    registration.handler(message);
  }

  private settle(message: unknown): void {
    if (!isServerMessage(message) || !message.inReplyTo) {
      return;
    }
    const request = this.pending.get(message.inReplyTo);
    if (!request) {
      return;
    }
    if (message.type === MessageType.ERROR) {
      const error = message.payload as ErrorPayload;
      request.reject(new CommandError(error.code, error.message));
    } else if (!request.expectType || request.expectType === message.type) {
      request.resolve(message);
    } else {
      return;
    }
    clearTimeout(request.timer);
    this.pending.delete(message.inReplyTo);
  }

  private startSyncLoop(): void {
    this.stopSyncLoop();
    let sent = 0;
    const tick = () => {
      if (this.client.connected) {
        this.client.publish({ destination: Destinations.ping, body: JSON.stringify(this.clock.nextPing()) });
      }
      sent++;
      this.syncTimer = setTimeout(tick, sent < BURST_PINGS ? BURST_INTERVAL_MS : SYNC_INTERVAL_MS);
    };
    tick();
  }

  private stopSyncLoop(): void {
    clearTimeout(this.syncTimer);
    this.syncTimer = undefined;
  }

  private handlePong(pong: Pong): void {
    const estimate = this.clock.handlePong(pong);
    const patch: Partial<SocketState> = {};
    if (estimate) {
      patch.clock = estimate;
    }
    if (this.awaitingFirstPong) {
      this.awaitingFirstPong = false;
      patch.status = 'ready';
      patch.connectionId = this.state.connectionId + 1;
    }
    if (Object.keys(patch).length > 0) {
      this.update(patch);
    }
  }

  private rejectAllPending(error: CommandError): void {
    for (const request of this.pending.values()) {
      clearTimeout(request.timer);
      request.reject(error);
    }
    this.pending.clear();
  }

  private update(patch: Partial<SocketState>): void {
    this.state = { ...this.state, ...patch };
    this.listeners.forEach((listener) => listener());
  }
}
