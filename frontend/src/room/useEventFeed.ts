import { useEffect, useRef, useState } from 'react';
import {
  type AnswerResultEvent,
  type BuzzWinnerEvent,
  type FalseStartEvent,
  type FinalRevealedEvent,
  MessageType,
  type Participant,
} from '../realtime/protocol';
import { useRoomEvents } from './useRoomEvents';

export interface FeedItem {
  id: number;
  text: string;
  tone: 'good' | 'bad' | 'info';
}

const VISIBLE_MS = 2500;

/** Latest room event as a short, auto-hiding message ("Ania — falstart!", "Bartek +300"). */
export function useEventFeed(roomId: string, players: Participant[]): FeedItem | null {
  const [item, setItem] = useState<FeedItem | null>(null);
  const counter = useRef(0);
  const nicknames = useRef(new Map<string, string>());
  nicknames.current = new Map(players.map((p) => [p.id, p.nickname]));

  useRoomEvents(roomId, (event) => {
    const name = (id: string) => nicknames.current.get(id) ?? '?';
    let next: Omit<FeedItem, 'id'> | null = null;
    switch (event.type) {
      case MessageType.FALSE_START: {
        const e = event.payload as FalseStartEvent;
        next = { text: `${name(e.playerId)} — falstart!`, tone: 'bad' };
        break;
      }
      case MessageType.BUZZ_WINNER: {
        const e = event.payload as BuzzWinnerEvent;
        next = { text: `${name(e.playerId)} zgłasza się pierwszy (${Math.round(e.reactionMs)} ms)`, tone: 'info' };
        break;
      }
      case MessageType.ANSWER_RESULT: {
        const e = event.payload as AnswerResultEvent;
        const delta = e.scoreDelta > 0 ? `+${e.scoreDelta}` : `${e.scoreDelta}`;
        const said = e.text !== null ? ` „${e.text}”` : '';
        next = {
          text: `${name(e.playerId)}:${said} — ${e.correct ? 'dobrze' : 'źle'} ${delta}`,
          tone: e.correct ? 'good' : 'bad',
        };
        break;
      }
      case MessageType.FINAL_REVEALED: {
        const e = event.payload as FinalRevealedEvent;
        const said = e.answer !== null ? ` „${e.answer}”` : ' brak odpowiedzi';
        next = {
          text: `${name(e.playerId)}:${said} — ${e.correct ? `+${e.wager}` : `−${e.wager}`}`,
          tone: e.correct ? 'good' : 'bad',
        };
        break;
      }
    }
    if (next) {
      setItem({ ...next, id: ++counter.current });
    }
  });

  useEffect(() => {
    if (!item) return;
    const timer = setTimeout(() => setItem((current) => (current?.id === item.id ? null : current)), VISIBLE_MS);
    return () => clearTimeout(timer);
  }, [item]);

  return item;
}
