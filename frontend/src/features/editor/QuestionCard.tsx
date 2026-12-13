import { ALTERNATIVES_SEPARATOR, type DraftQuestion } from './draft';

// No width here: each field sets its own (w-full vs the narrow points field would conflict).
export const field =
  'block rounded-md bg-white border-0 px-2.5 py-1.5 text-sm ring-1 ring-slate-300 placeholder:text-slate-400 focus:ring-2 focus:ring-indigo-600 focus:outline-none';
export const input = `${field} w-full`;

/** Points are typed only: keep digits, no spinner arrows (text input instead of type="number"). */
const parsePoints = (text: string) => Number(text.replace(/\D/g, '').slice(0, 6));

interface Props {
  question: DraftQuestion;
  onChange: (patch: Partial<DraftQuestion>) => void;
  onRemove: () => void;
  canRemove: boolean;
  /** Board questions have points; library questions only a number (order = difficulty). */
  showValue: boolean;
  /** Shown instead of the points field. */
  label?: string;
  onMoveUp?: () => void;
  onMoveDown?: () => void;
}

const iconButton =
  'rounded-md px-2 py-1 text-sm text-slate-400 hover:bg-slate-200 hover:text-slate-700 disabled:opacity-30 disabled:hover:bg-transparent';

/** One question: points (or number), prompt, answer and other accepted answers, in one card. */
export default function QuestionCard({ question: q, onChange, onRemove, canRemove, showValue, label, onMoveUp, onMoveDown }: Props) {
  return (
    <div className="space-y-2 rounded-lg bg-slate-50 p-2.5 ring-1 ring-slate-200">
      <div className="flex items-center gap-2">
        {showValue ? (
          <>
            <input
              type="text"
              inputMode="numeric"
              value={q.value ? String(q.value) : ''}
              onChange={(e) => onChange({ value: parsePoints(e.target.value) })}
              aria-label="Stawka"
              className={`${field} w-16 shrink-0 text-center font-bold text-amber-600 tabular-nums`}
            />
            <span className="text-xs text-slate-400">pkt</span>
          </>
        ) : (
          <span className="text-xs font-semibold text-slate-500">{label}</span>
        )}
        <div className="ml-auto flex items-center">
          {onMoveUp && (
            <button type="button" onClick={onMoveUp} title="Przesuń wyżej (łatwiejsze)" aria-label="Przesuń wyżej" className={iconButton}>
              ↑
            </button>
          )}
          {onMoveDown && (
            <button type="button" onClick={onMoveDown} title="Przesuń niżej (trudniejsze)" aria-label="Przesuń niżej" className={iconButton}>
              ↓
            </button>
          )}
          <button
            type="button"
            onClick={onRemove}
            disabled={!canRemove}
            title="Usuń pytanie"
            aria-label="Usuń pytanie"
            className="rounded-md px-2 py-1 text-sm text-slate-400 hover:bg-rose-50 hover:text-rose-600 disabled:opacity-30 disabled:hover:bg-transparent"
          >
            ✕
          </button>
        </div>
      </div>
      <textarea
        value={q.prompt}
        onChange={(e) => onChange({ prompt: e.target.value })}
        maxLength={500}
        rows={2}
        placeholder="Treść pytania"
        aria-label="Treść pytania"
        className={`${input} resize-none`}
      />
      <div className="grid gap-2 sm:grid-cols-2">
        <input
          value={q.answer}
          onChange={(e) => onChange({ answer: e.target.value })}
          maxLength={200}
          placeholder="Odpowiedź"
          aria-label="Odpowiedź"
          className={`${input} font-medium`}
        />
        <input
          value={q.alternatives}
          onChange={(e) => onChange({ alternatives: e.target.value })}
          placeholder={`Inne poprawne (oddziel ${ALTERNATIVES_SEPARATOR})`}
          aria-label="Inne poprawne odpowiedzi"
          className={input}
        />
      </div>
    </div>
  );
}
