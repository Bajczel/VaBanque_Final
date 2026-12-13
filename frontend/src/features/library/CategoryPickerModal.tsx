import { useEffect, useRef, useState } from 'react';
import type { CategoryDocument } from '../../api/categories';
import ErrorBanner from '../../components/ErrorBanner';
import CategoryPreview from './CategoryPreview';
import { questionsLabel } from './plural';
import { useCategorySearch } from './useCategorySearch';

interface Props {
  /** Shown under the title, e.g. "Runda 2 · stawki 200–1000". */
  subtitle: string;
  onPick: (category: CategoryDocument) => void;
  onClose: () => void;
}

/** Popup: search the category library and pick a category for the board. */
export default function CategoryPickerModal({ subtitle, onPick, onClose }: Props) {
  const [query, setQuery] = useState('');
  const [expanded, setExpanded] = useState<string | null>(null);
  const { results, loading, error } = useCategorySearch(query);
  const searchInput = useRef<HTMLInputElement>(null);

  useEffect(() => {
    searchInput.current?.focus();
    const onKey = (e: KeyboardEvent) => e.key === 'Escape' && onClose();
    window.addEventListener('keydown', onKey);
    const overflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';
    return () => {
      window.removeEventListener('keydown', onKey);
      document.body.style.overflow = overflow;
    };
  }, [onClose]);

  return (
    <div
      className="fixed inset-0 z-50 flex items-start justify-center bg-slate-900/40 p-4 sm:pt-16"
      onMouseDown={(e) => e.target === e.currentTarget && onClose()}
    >
      <div
        role="dialog"
        aria-modal="true"
        aria-labelledby="category-picker-title"
        className="flex max-h-[85vh] w-full max-w-2xl flex-col rounded-2xl bg-white shadow-xl"
      >
        <div className="space-y-3 border-b border-slate-200 p-4">
          <div className="flex items-start justify-between gap-3">
            <div>
              <h2 id="category-picker-title" className="text-lg font-bold">
                Kategoria z bazy
              </h2>
              <p className="text-xs text-slate-500">{subtitle}</p>
            </div>
            <button
              type="button"
              onClick={onClose}
              aria-label="Zamknij"
              className="rounded-md px-2 py-1 text-slate-400 hover:bg-slate-100 hover:text-slate-700"
            >
              ✕
            </button>
          </div>
          <input
            ref={searchInput}
            type="search"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Szukaj po nazwie lub opisie…"
            aria-label="Szukaj kategorii"
            className="block w-full rounded-lg border-0 px-3 py-2 text-sm ring-1 ring-slate-300 placeholder:text-slate-400 focus:ring-2 focus:ring-indigo-600 focus:outline-none"
          />
        </div>

        <div className="flex-1 overflow-y-auto p-4">
          {error ? (
            <ErrorBanner>{error.message}</ErrorBanner>
          ) : !results ? (
            <p className="text-sm text-slate-500">Wczytywanie…</p>
          ) : results.length === 0 ? (
            <p className="py-8 text-center text-sm text-slate-500">
              {query.trim() ? `Brak kategorii pasujących do „${query.trim()}”.` : 'Baza kategorii jest pusta.'}
            </p>
          ) : (
            <ul className={`space-y-2 ${loading ? 'opacity-60' : ''}`}>
              {results.map(({ id, category, mine, ownerName }) => (
                <li key={id} className="rounded-xl ring-1 ring-slate-200">
                  <div className="flex items-center gap-3 p-3">
                    <button
                      type="button"
                      onClick={() => setExpanded(expanded === id ? null : id)}
                      aria-expanded={expanded === id}
                      className="min-w-0 flex-1 text-left"
                    >
                      <p className="font-semibold">
                        <span className="mr-1 inline-block w-3 text-xs text-slate-400">{expanded === id ? '▾' : '▸'}</span>
                        {category.title}
                      </p>
                      <p className="truncate pl-4 text-xs text-slate-500">
                        {questionsLabel(category.questions.length)}
                        {mine ? '' : ` · autor: ${ownerName ?? 'nieznany'}`}
                        {category.description ? ` · ${category.description}` : ''}
                      </p>
                    </button>
                    <button
                      type="button"
                      onClick={() => onPick(category)}
                      className="shrink-0 rounded-lg bg-indigo-600 px-3 py-1.5 text-sm font-semibold text-white hover:bg-indigo-700"
                    >
                      Dodaj
                    </button>
                  </div>
                  {expanded === id && (
                    <div className="border-t border-slate-100 px-3 py-3">
                      <CategoryPreview category={category} />
                    </div>
                  )}
                </li>
              ))}
            </ul>
          )}
        </div>
      </div>
    </div>
  );
}
