import { type FormEvent, useState } from 'react';
import Button from '../../components/Button';
import Countdown from '../../components/Countdown';
import ErrorBanner from '../../components/ErrorBanner';
import { Destinations, MAX_ANSWER_LENGTH, MessageType } from '../../realtime/protocol';
import { useCommand } from '../../room/useCommand';

interface Props {
  roomId: string;
  questionId: string;
  /** Server time of the answer deadline. */
  deadline: number | null;
  title?: string;
}

/** Typed answer, checked by the server: for the buzzer winner, and for every finalist in the final. */
export default function AnswerForm({ roomId, questionId, deadline, title = 'Odpowiadasz!' }: Props) {
  const [text, setText] = useState('');
  const { run, busy, error } = useCommand(MessageType.STATE_UPDATE);
  const canSubmit = text.trim().length > 0 && !busy;

  const submit = (event: FormEvent) => {
    event.preventDefault();
    if (canSubmit) {
      run(Destinations.answer(roomId), { questionId, text: text.trim() });
    }
  };

  return (
    <form onSubmit={submit} className="space-y-3 rounded-2xl bg-indigo-600 p-5 text-white shadow-lg">
      <div className="flex items-baseline justify-between">
        <p className="text-lg font-bold">{title}</p>
        <Countdown until={deadline} className="text-indigo-100" />
      </div>
      <input
        value={text}
        onChange={(e) => setText(e.target.value.slice(0, MAX_ANSWER_LENGTH))}
        autoFocus
        autoComplete="off"
        autoCapitalize="sentences"
        enterKeyHint="send"
        placeholder="Wpisz odpowiedź…"
        aria-label="Twoja odpowiedź"
        className="block w-full rounded-lg border-0 px-3 py-3 text-lg text-slate-900 placeholder:text-slate-400 focus:ring-2 focus:ring-amber-300 focus:outline-none"
      />
      {error && <ErrorBanner>{error}</ErrorBanner>}
      <Button type="submit" variant="secondary" disabled={!canSubmit} busy={busy}>
        Wyślij odpowiedź
      </Button>
      <p className="text-center text-xs text-indigo-100">Brak odpowiedzi przed końcem czasu liczy się jako błędna.</p>
    </form>
  );
}
