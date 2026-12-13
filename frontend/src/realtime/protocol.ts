// Wire types mirroring the backend (com.vabanque.engine / com.vabanque.ws).

export type GamePhase =
  | 'LOBBY'
  | 'BOARD'
  | 'BUZZER_OPEN'
  | 'BUZZER_ARBITRATION'
  | 'ANSWERING'
  | 'QUESTION_REVEAL'
  | 'ROUND_END'
  | 'FINAL_WAGER'
  | 'FINAL_ANSWERING'
  | 'FINAL_REVEAL'
  | 'GAME_OVER';

export type RoundType = 'SINGLE' | 'DOUBLE' | 'FINAL';

export interface Participant {
  id: string;
  nickname: string;
  score: number;
  connected: boolean;
  /** Server time until which the buzzer is locked after a false start (may be in the past). */
  lockedUntil: number | null;
}

export interface CellView {
  questionId: string;
  value: number;
  used: boolean;
}

export interface CategoryView {
  title: string;
  cells: CellView[];
}

export interface RoundView {
  index: number;
  count: number;
  type: RoundType;
  categories: CategoryView[];
}

export interface BuzzResult {
  playerId: string;
  reactionMs: number;
}

export interface QuestionView {
  questionId: string;
  categoryTitle: string;
  value: number;
  /** Players get it only shortly before the buzzers unlock (null during the countdown); the host always has it. */
  prompt: string | null;
  mediaUrl: string | null;
  /** Number of the current buzzer opening (increments after a wrong answer). */
  armId: number;
  /** Server time at which buzzers unlock. */
  opensAt: number | null;
  closesAt: number | null;
  eligiblePlayerIds: string[];
  attemptedPlayerIds: string[];
  answeringPlayerId: string | null;
  answerDeadline: number | null;
  ranking: BuzzResult[];
  /** Answers given to this question so far, in order. */
  attempts: AnswerAttempt[];
  /** Host projection, or everybody once revealed. */
  answer: string | null;
}

export interface AnswerAttempt {
  playerId: string;
  /** Typed answer; null if the time ran out or the host judged manually. */
  text: string | null;
  correct: boolean;
}

export const MAX_ANSWER_LENGTH = 100;

export interface ClockProfile {
  offsetMs: number;
  rttMs: number;
  jitterMs: number;
  samples: number;
}

export interface FinalView {
  categoryTitle: string;
  /** Null while wagers are placed (only the category is known). */
  prompt: string | null;
  /** Server time when the current wager / answer time ends; null during the reveal. */
  deadline: number | null;
  /** Correct answer: host projection, or everybody from the reveal on. */
  answer: string | null;
  /** Finalists in reveal order (lowest score before the final first). */
  entries: FinalEntryView[];
}

/** Wager and answer stay null (secret) until the entry is revealed. */
export interface FinalEntryView {
  playerId: string;
  wagered: boolean;
  answered: boolean;
  revealed: boolean;
  wager: number | null;
  answer: string | null;
  correct: boolean | null;
  scoreDelta: number | null;
}

export const FINAL_QUESTION_ID = 'final';

export interface RoomSnapshot {
  roomId: string;
  phase: GamePhase;
  stateVersion: number;
  maxPlayers: number;
  players: Participant[];
  chooserPlayerId: string | null;
  round: RoundView | null;
  activeQuestion: QuestionView | null;
  /** Whether the board has a final question. */
  hasFinal: boolean;
  /** The final, null until it starts. */
  finalRound: FinalView | null;
  /** Host projection only. */
  playerClocks: Record<string, ClockProfile> | null;
}

export interface ServerMessage<T = unknown> {
  type: string;
  roomId: string | null;
  stateVersion: number | null;
  /** Server clock (epoch ms) at the time the message was built. */
  serverTime: number;
  /** cmdId of the command that caused this message. */
  inReplyTo: string | null;
  payload: T;
}

export type ServerErrorCode =
  | 'ROOM_NOT_FOUND'
  | 'ROOM_FULL'
  | 'NICK_TAKEN'
  | 'INVALID_NICKNAME'
  | 'GAME_ALREADY_STARTED'
  | 'ALREADY_IN_ROOM'
  | 'NOT_HOST'
  | 'NOT_A_PLAYER'
  | 'NOT_YOUR_TURN'
  | 'NOT_ENOUGH_PLAYERS'
  | 'INVALID_PHASE'
  | 'QUESTION_NOT_FOUND'
  | 'QUESTION_USED'
  | 'STALE_COMMAND'
  | 'LOCKED_OUT'
  | 'ALREADY_ATTEMPTED'
  | 'NOT_ELIGIBLE'
  | 'DUPLICATE_BUZZ'
  | 'INVALID_WAGER'
  | 'ALREADY_SUBMITTED'
  | 'BOARD_NOT_FOUND'
  | 'CATEGORY_NOT_FOUND'
  | 'NOT_OWNER'
  | 'NOT_AUTHENTICATED'
  | 'FORBIDDEN'
  | 'INVALID_CREDENTIALS'
  | 'USERNAME_TAKEN'
  | 'INVALID_REGISTRATION_CODE'
  | 'TOO_MANY_ATTEMPTS'
  | 'VALIDATION_FAILED'
  | 'CONFLICT'
  | 'NO_FREE_ROOM_ID'
  | 'BAD_REQUEST'
  | 'INTERNAL_ERROR';

/** Errors raised on the client side, without a server round trip. */
export type ClientErrorCode = 'NOT_CONNECTED' | 'CONNECTION_LOST' | 'TIMEOUT' | 'HTTP_ERROR';

export interface ErrorPayload {
  code: ServerErrorCode;
  message: string;
}

export interface JoinAccepted {
  playerId: string;
  /** Secret that lets this player take the seat back after a refresh, also during a game. */
  rejoinToken: string;
}

export interface Ping {
  seq: number;
  t0: number;
  /** Client receive time of the previous PONG, so the server can compute the same clock sample. */
  ack?: { seq: number; t3: number };
}

export interface Pong {
  type: 'PONG';
  seq: number;
  t0: number;
  t1: number;
  t2: number;
}

// Room events (/topic/room/{id}/events): only for transient feedback, never for UI state.
export interface FalseStartEvent {
  playerId: string;
  lockedUntil: number;
}

export interface BuzzWinnerEvent {
  questionId: string;
  armId: number;
  playerId: string;
  reactionMs: number;
  ranking: BuzzResult[];
}

export interface FinalRevealedEvent {
  playerId: string;
  /** Null if nothing was typed in time. */
  answer: string | null;
  correct: boolean;
  wager: number;
  newScore: number;
}

export interface AnswerResultEvent {
  questionId: string;
  playerId: string;
  /** Typed answer; null for a timeout or a manual judgement. */
  text: string | null;
  correct: boolean;
  scoreDelta: number;
  newScore: number;
}

export const MessageType = {
  STATE_UPDATE: 'STATE_UPDATE',
  HOST_STATE: 'HOST_STATE',
  JOIN_ACCEPTED: 'JOIN_ACCEPTED',
  ERROR: 'ERROR',
  FALSE_START: 'FALSE_START',
  BUZZ_WINNER: 'BUZZ_WINNER',
  ANSWER_RESULT: 'ANSWER_RESULT',
  FINAL_REVEALED: 'FINAL_REVEALED',
} as const;

const room = (roomId: string, action: string) => `/app/room/${roomId}/${action}`;

export const Destinations = {
  ping: '/app/time/ping',
  join: (roomId: string) => room(roomId, 'join'),
  hostAttach: (roomId: string) => room(roomId, 'host'),
  snapshot: (roomId: string) => room(roomId, 'snapshot'),
  start: (roomId: string) => room(roomId, 'start'),
  select: (roomId: string) => room(roomId, 'select'),
  buzz: (roomId: string) => room(roomId, 'buzz'),
  answer: (roomId: string) => room(roomId, 'answer'),
  wager: (roomId: string) => room(roomId, 'wager'),
  answerResult: (roomId: string) => room(roomId, 'answer-result'),
  reveal: (roomId: string) => room(roomId, 'reveal'),
  continue: (roomId: string) => room(roomId, 'continue'),
  roomTopic: (roomId: string) => `/topic/room/${roomId}`,
  eventsTopic: (roomId: string) => `/topic/room/${roomId}/events`,
  timeQueue: '/user/queue/time',
  privateQueue: '/user/queue/private',
  hostQueue: '/user/queue/host',
  errorQueue: '/user/queue/errors',
} as const;

export const MIN_PLAYERS = 2;

export class CommandError extends Error {
  constructor(
    readonly code: ServerErrorCode | ClientErrorCode,
    message: string,
  ) {
    super(message);
    this.name = 'CommandError';
  }
}

export function isServerMessage(value: unknown): value is ServerMessage {
  return typeof value === 'object' && value !== null && 'type' in value && 'payload' in value;
}
