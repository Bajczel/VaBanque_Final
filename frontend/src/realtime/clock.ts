import type { Ping, Pong } from './protocol';

/** Monotonic client clock in epoch ms (unlike Date.now(), it never jumps on OS clock adjustments). */
export const clientNow = (): number => performance.timeOrigin + performance.now();

export interface ClockEstimate {
  /** serverTime ≈ clientTime + offsetMs */
  offsetMs: number;
  /** Median round-trip time over the sample window. */
  rttMs: number;
  /** Robust RTT spread (1.4826 × MAD). */
  jitterMs: number;
  samples: number;
}

interface Sample {
  rtt: number;
  offset: number;
}

const WINDOW_SIZE = 16;
const MAX_PENDING = 32;
const MAX_RTT_MS = 2000;

/**
 * NTP-style clock synchronisation.
 * Keeps the last {@link WINDOW_SIZE} samples and uses the offset of the lowest-RTT one,
 * because the offset error is bounded by RTT / 2.
 */
export class ClockSync {
  private samples: Sample[] = [];
  private pending = new Map<number, number>();
  private seq = 0;
  private best: Sample | null = null;
  private lastAck: Ping['ack'];

  /** Next PING; carries the receive time of the previous PONG so the server can build its own sample. */
  nextPing(): Ping {
    const seq = ++this.seq;
    const t0 = clientNow();
    this.pending.set(seq, t0);
    if (this.pending.size > MAX_PENDING) {
      this.pending.delete(this.pending.keys().next().value!);
    }
    const ping: Ping = { seq, t0, ack: this.lastAck };
    this.lastAck = undefined;
    return ping;
  }

  /** Returns the updated estimate, or null if the pong was unexpected or implausible. */
  handlePong(pong: Pong, t3: number = clientNow()): ClockEstimate | null {
    const t0 = this.pending.get(pong.seq);
    if (t0 === undefined) {
      return null;
    }
    this.pending.delete(pong.seq);
    this.lastAck = { seq: pong.seq, t3 };

    const rtt = t3 - t0 - (pong.t2 - pong.t1);
    const offset = (pong.t1 - t0 + (pong.t2 - t3)) / 2;
    if (rtt < 0 || rtt > MAX_RTT_MS) {
      return null;
    }

    this.samples.push({ rtt, offset });
    if (this.samples.length > WINDOW_SIZE) {
      this.samples.shift();
    }
    return this.estimate();
  }

  estimate(): ClockEstimate | null {
    if (this.samples.length === 0) {
      return null;
    }
    this.best = this.samples.reduce((a, b) => (b.rtt < a.rtt ? b : a));
    const rtts = this.samples.map((s) => s.rtt);
    const rttMedian = median(rtts);
    const mad = median(rtts.map((r) => Math.abs(r - rttMedian)));
    return {
      offsetMs: this.best.offset,
      rttMs: rttMedian,
      jitterMs: 1.4826 * mad,
      samples: this.samples.length,
    };
  }

  /** Network path may change on reconnect, so old samples are discarded. */
  reset(): void {
    this.samples = [];
    this.pending.clear();
    this.best = null;
    this.lastAck = undefined;
  }

  get offsetMs(): number {
    return this.best?.offset ?? 0;
  }

  toServerTime(clientTs: number): number {
    return clientTs + this.offsetMs;
  }

  toClientTime(serverTs: number): number {
    return serverTs - this.offsetMs;
  }
}

function median(values: number[]): number {
  const sorted = [...values].sort((a, b) => a - b);
  const mid = sorted.length >> 1;
  return sorted.length % 2 ? sorted[mid] : (sorted[mid - 1] + sorted[mid]) / 2;
}
