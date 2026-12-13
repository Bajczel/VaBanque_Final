import { type ChangeEvent, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { type CategoryDetails, copyCategory, createCategory, deleteCategory, downloadCategory } from '../api/categories';
import { ApiError } from '../api/http';
import ApiErrorBanner from '../components/ApiErrorBanner';
import Button from '../components/Button';
import Layout from '../components/Layout';
import CategoryPreview from '../features/library/CategoryPreview';
import { questionsLabel } from '../features/library/plural';
import { useCategorySearch } from '../features/library/useCategorySearch';

const secondaryAction =
  'rounded-lg px-3 py-2 font-semibold text-slate-700 ring-1 ring-slate-300 hover:bg-slate-50';

/**
 * Category library, shared by all hosts: search, preview, export, import; own categories can be edited and
 * deleted, other hosts' ones copied.
 */
export default function CategoriesPage() {
  const navigate = useNavigate();
  const [query, setQuery] = useState('');
  const [expanded, setExpanded] = useState<string | null>(null);
  const [actionError, setActionError] = useState<ApiError | null>(null);
  const [busyId, setBusyId] = useState<string | null>(null);
  const fileInput = useRef<HTMLInputElement>(null);
  const { results, loading, error, reload } = useCategorySearch(query);

  const run = async (id: string, action: () => Promise<void>) => {
    setBusyId(id);
    setActionError(null);
    try {
      await action();
    } catch (e) {
      setActionError(e instanceof ApiError ? e : new ApiError('HTTP_ERROR', 'Coś poszło nie tak.', 0));
    } finally {
      setBusyId(null);
    }
  };

  const remove = ({ id, category }: CategoryDetails) => {
    if (!window.confirm(`Usunąć kategorię „${category.title}” z bazy? Tablice, które jej używają, się nie zmienią.`)) return;
    run(id, async () => {
      await deleteCategory(id);
      reload();
    });
  };

  const importFile = async (event: ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0];
    event.target.value = '';
    if (!file) return;
    await run('import', async () => {
      let parsed;
      try {
        parsed = JSON.parse(await file.text());
      } catch {
        throw new ApiError('BAD_REQUEST', `Plik „${file.name}” nie jest poprawnym plikiem JSON.`, 400);
      }
      const created = await createCategory(parsed);
      navigate(`/categories/${created.id}`);
    });
  };

  const copy = ({ id, category }: CategoryDetails) =>
    run(id, async () => {
      const created = await copyCategory(category);
      navigate(`/categories/${created.id}`);
    });

  const shownError = actionError ?? error;

  return (
    <Layout>
      <div className="space-y-6">
        <div className="flex flex-wrap items-end justify-between gap-3">
          <div>
            <h1 className="text-2xl font-bold">Kategorie</h1>
            <p className="text-sm text-slate-500">
              Wspólna baza kategorii wszystkich hostów. Dodasz je do swojej tablicy w edytorze („Kategoria z bazy”).
            </p>
          </div>
          <div className="flex gap-2">
            <Button variant="secondary" fullWidth={false} onClick={() => fileInput.current?.click()} busy={busyId === 'import'}>
              Importuj JSON
            </Button>
            <Button fullWidth={false} onClick={() => navigate('/categories/new')}>
              + Nowa kategoria
            </Button>
            <input ref={fileInput} type="file" accept=".json,application/json" hidden onChange={importFile} />
          </div>
        </div>

        <input
          type="search"
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          placeholder="Szukaj po nazwie lub opisie…"
          aria-label="Szukaj kategorii"
          className="block w-full rounded-lg border-0 px-3 py-2.5 text-sm shadow-sm ring-1 ring-slate-300 placeholder:text-slate-400 focus:ring-2 focus:ring-indigo-600 focus:outline-none"
        />

        {shownError && <ApiErrorBanner error={shownError} />}

        {!results ? (
          !error && <p className="text-sm text-slate-500">Wczytywanie…</p>
        ) : results.length === 0 ? (
          <p className="rounded-xl bg-white p-8 text-center text-slate-500 ring-1 ring-slate-200">
            {query.trim()
              ? `Brak kategorii pasujących do „${query.trim()}”.`
              : 'Baza kategorii jest pusta. Utwórz kategorię albo zapisz ją z edytora tablicy.'}
          </p>
        ) : (
          <ul className={`space-y-3 ${loading ? 'opacity-60' : ''}`}>
            {results.map((item) => {
              const { id, category, updatedAt, mine, ownerName } = item;
              return (
                <li key={id} className="rounded-xl bg-white shadow-sm ring-1 ring-slate-200">
                  <div className="flex flex-col gap-3 p-4 sm:flex-row sm:items-center">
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
                      {category.description && <p className="truncate pl-4 text-sm text-slate-500">{category.description}</p>}
                      <p className="pl-4 text-xs text-slate-400">
                        {mine ? 'Twoja' : `autor: ${ownerName ?? 'nieznany'}`} ·{' '}
                        {questionsLabel(category.questions.length)} · zmieniona{' '}
                        {new Date(updatedAt).toLocaleString('pl-PL')}
                      </p>
                    </button>
                    <div className="flex flex-wrap gap-2 text-sm">
                      {mine ? (
                        <Link to={`/categories/${id}`} className={secondaryAction}>
                          Edytuj
                        </Link>
                      ) : (
                        <button
                          type="button"
                          onClick={() => copy(item)}
                          disabled={busyId === id}
                          className={`${secondaryAction} disabled:opacity-50`}
                        >
                          Kopiuj do moich
                        </button>
                      )}
                      <button type="button" onClick={() => downloadCategory(category)} className={secondaryAction}>
                        Eksportuj
                      </button>
                      {mine && (
                        <button
                          type="button"
                          onClick={() => remove(item)}
                          disabled={busyId === id}
                          className="rounded-lg px-3 py-2 font-semibold text-rose-600 ring-1 ring-slate-300 hover:bg-rose-50 disabled:opacity-50"
                        >
                          Usuń
                        </button>
                      )}
                    </div>
                  </div>
                  {expanded === id && (
                    <div className="border-t border-slate-100 px-4 py-3">
                      <CategoryPreview category={category} />
                    </div>
                  )}
                </li>
              );
            })}
          </ul>
        )}
        {results && results.length >= 100 && (
          <p className="text-center text-xs text-slate-400">Pokazano 100 najnowszych. Zawęź wyszukiwanie, żeby znaleźć starsze.</p>
        )}
      </div>
    </Layout>
  );
}
