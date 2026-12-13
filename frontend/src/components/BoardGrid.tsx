import type { RoundView } from '../realtime/protocol';

interface Props {
  round: RoundView;
  /** Omit for a read-only board (players who are not choosing). */
  onSelect?: (questionId: string) => void;
  disabled?: boolean;
}

/** Va Banque board: one column per category, values from easiest to hardest. */
export default function BoardGrid({ round, onSelect, disabled = false }: Props) {
  const interactive = onSelect !== undefined && !disabled;

  return (
    <div
      className="grid gap-1 sm:gap-2"
      style={{ gridTemplateColumns: `repeat(${round.categories.length}, minmax(0, 1fr))` }}
    >
      {round.categories.map((category) => (
        <div key={category.title} className="flex min-w-0 flex-col gap-1 sm:gap-2">
          <div className="flex min-h-12 items-center justify-center break-words rounded-md bg-indigo-900 px-0.5 py-1.5 text-center text-[10px] font-bold uppercase leading-tight text-white sm:min-h-14 sm:rounded-lg sm:px-1 sm:text-sm">
            {category.title}
          </div>
          {category.cells.map((cell) =>
            cell.used ? (
              <div key={cell.questionId} className="h-12 rounded-md bg-slate-200 sm:h-20 sm:rounded-lg" aria-label="Pytanie wykorzystane" />
            ) : interactive ? (
              <button
                key={cell.questionId}
                type="button"
                onClick={() => onSelect(cell.questionId)}
                className="h-12 rounded-md bg-indigo-600 text-sm font-bold text-amber-300 shadow-sm transition hover:bg-indigo-500 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-indigo-600 sm:h-20 sm:rounded-lg sm:text-3xl"
              >
                {cell.value}
              </button>
            ) : (
              <div
                key={cell.questionId}
                className="flex h-12 items-center justify-center rounded-md bg-indigo-600/80 text-sm font-bold text-amber-300/90 sm:h-20 sm:rounded-lg sm:text-3xl"
              >
                {cell.value}
              </div>
            ),
          )}
        </div>
      ))}
    </div>
  );
}
