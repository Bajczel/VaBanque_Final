import { useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { copyCategory, createCategory, downloadCategory, getCategory, updateCategory } from '../api/categories';
import { ApiError } from '../api/http';
import ApiErrorBanner from '../components/ApiErrorBanner';
import Button from '../components/Button';
import ErrorBanner from '../components/ErrorBanner';
import Layout from '../components/Layout';
import {
  type DraftQuestion,
  emptyLibraryDraft,
  emptyLibraryQuestion,
  type LibraryDraft,
  libraryDraftFrom,
  MAX_QUESTIONS,
  toLibrary,
} from '../features/editor/draft';
import QuestionCard, { input } from '../features/editor/QuestionCard';

/** Library category editor: /categories/new and /categories/:id (read-only for another host's category). */
export default function CategoryEditorPage() {
  const { id } = useParams();
  const navigate = useNavigate();
  const [draft, setDraft] = useState<LibraryDraft | null>(id ? null : emptyLibraryDraft);
  const [version, setVersion] = useState<number | null>(null);
  const [dirty, setDirty] = useState(false);
  const [saving, setSaving] = useState(false);
  const [saved, setSaved] = useState(false);
  const [error, setError] = useState<ApiError | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);
  // Owner of the loaded category; a new category is the host's own.
  const [owner, setOwner] = useState<{ name: string | null; mine: boolean }>({ name: null, mine: true });
  const [copying, setCopying] = useState(false);

  const load = (categoryId: string) => {
    setLoadError(null);
    getCategory(categoryId)
      .then((details) => {
        setDraft(libraryDraftFrom(details.category));
        setVersion(details.version);
        setOwner({ name: details.ownerName, mine: details.mine });
        setDirty(false);
        setError(null);
      })
      .catch((e: ApiError) => setLoadError(e.message));
  };

  useEffect(() => {
    if (id) load(id);
  }, [id]);

  useEffect(() => {
    if (!dirty) return;
    const warn = (e: BeforeUnloadEvent) => e.preventDefault();
    window.addEventListener('beforeunload', warn);
    return () => window.removeEventListener('beforeunload', warn);
  }, [dirty]);

  const update = (change: (d: LibraryDraft) => LibraryDraft) => {
    setDraft((d) => (d ? change(d) : d));
    setDirty(true);
    setSaved(false);
  };

  const setQuestions = (change: (questions: DraftQuestion[]) => DraftQuestion[]) =>
    update((d) => ({ ...d, questions: change(d.questions) }));

  const move = (from: number, to: number) =>
    setQuestions((qs) => {
      const next = [...qs];
      const [item] = next.splice(from, 1);
      next.splice(to, 0, item);
      return next;
    });

  const save = async () => {
    if (!draft) return;
    setSaving(true);
    setError(null);
    try {
      const doc = toLibrary(draft.title, draft.description, draft.questions);
      const result = id && version !== null ? await updateCategory(id, version, doc) : await createCategory(doc);
      setVersion(result.version);
      setDraft(libraryDraftFrom(result.category));
      setDirty(false);
      setSaved(true);
      if (!id) navigate(`/categories/${result.id}`, { replace: true });
    } catch (e) {
      setError(e instanceof ApiError ? e : new ApiError('HTTP_ERROR', 'Nie udało się zapisać.', 0));
    } finally {
      setSaving(false);
    }
  };

  /** Another host's category: save it as the logged-in host's own copy and open that for editing. */
  const copy = async () => {
    if (!draft) return;
    setCopying(true);
    setError(null);
    try {
      const created = await copyCategory(toLibrary(draft.title, draft.description, draft.questions));
      navigate(`/categories/${created.id}`);
    } catch (e) {
      setError(e instanceof ApiError ? e : new ApiError('HTTP_ERROR', 'Nie udało się zrobić kopii.', 0));
    } finally {
      setCopying(false);
    }
  };

  if (loadError) {
    return (
      <Layout>
        <div className="mx-auto max-w-md space-y-4">
          <ErrorBanner>{loadError}</ErrorBanner>
          <Link to="/categories" className="block text-center text-sm font-medium text-indigo-700 hover:underline">
            Wróć do listy kategorii
          </Link>
        </div>
      </Layout>
    );
  }
  if (!draft) {
    return (
      <Layout>
        <p className="text-center text-sm text-slate-500">Wczytywanie…</p>
      </Layout>
    );
  }

  const readOnly = !owner.mine;

  return (
    <Layout>
      <div className="mx-auto max-w-2xl space-y-6 pb-24">
        {readOnly && (
          <p className="rounded-lg bg-amber-50 px-4 py-3 text-sm text-amber-900 ring-1 ring-amber-200">
            To kategoria hosta <strong>{owner.name ?? 'nieznanego'}</strong>: możesz ją przeglądać i dodawać do swoich
            tablic. Żeby ją zmienić, zrób kopię.
          </p>
        )}
        {/* Another host's category: every field and button below is disabled. */}
        <fieldset disabled={readOnly} className="min-w-0 space-y-6">
        <div className="space-y-3">
          <Link to="/categories" className="text-sm font-medium text-indigo-700 hover:underline">
            ← Kategorie
          </Link>
          <input
            value={draft.title}
            onChange={(e) => update((d) => ({ ...d, title: e.target.value }))}
            maxLength={80}
            placeholder="Nazwa kategorii"
            aria-label="Nazwa kategorii"
            className="block w-full rounded-lg border-0 bg-transparent px-0 text-3xl font-bold placeholder:text-slate-300 focus:ring-0 focus:outline-none"
          />
          <input
            value={draft.description}
            onChange={(e) => update((d) => ({ ...d, description: e.target.value }))}
            maxLength={1000}
            placeholder="Opis, np. temat i poziom trudności (pomaga w wyszukiwaniu)"
            aria-label="Opis kategorii"
            className={input}
          />
        </div>

        <p className="text-sm text-slate-500">
          Do {MAX_QUESTIONS} pytań, od najłatwiejszego. Stawki ustawi tablica, do której dodasz kategorię
          (runda 1: 100–500, runda 2: 200–1000).
        </p>

        <ol className="space-y-3">
          {draft.questions.map((q, i) => (
            <li key={q.key}>
              <QuestionCard
                question={q}
                showValue={false}
                label={`Pytanie ${i + 1}${i === 0 ? ' (najłatwiejsze)' : i === draft.questions.length - 1 && i > 0 ? ' (najtrudniejsze)' : ''}`}
                onChange={(patch) => setQuestions((qs) => qs.map((x, j) => (j === i ? { ...x, ...patch } : x)))}
                onRemove={() => setQuestions((qs) => qs.filter((_, j) => j !== i))}
                canRemove={draft.questions.length > 1}
                onMoveUp={i > 0 ? () => move(i, i - 1) : undefined}
                onMoveDown={i < draft.questions.length - 1 ? () => move(i, i + 1) : undefined}
              />
            </li>
          ))}
        </ol>

        {draft.questions.length < MAX_QUESTIONS && (
          <button
            type="button"
            onClick={() => setQuestions((qs) => [...qs, emptyLibraryQuestion()])}
            className="w-full rounded-xl border-2 border-dashed border-slate-300 py-3 text-sm font-medium text-slate-500 hover:border-indigo-400 hover:text-indigo-700"
          >
            + Dodaj pytanie
          </button>
        )}
        </fieldset>

        {error && (
          <ApiErrorBanner error={error}>
            {error.code === 'CONFLICT' && id && (
              <button type="button" onClick={() => load(id)} className="mt-2 font-semibold underline">
                Wczytaj aktualną wersję (Twoje niezapisane zmiany przepadną)
              </button>
            )}
          </ApiErrorBanner>
        )}
      </div>

      <div className="fixed inset-x-0 bottom-0 z-10 border-t border-slate-200 bg-white/95 backdrop-blur">
        <div className="mx-auto flex max-w-4xl items-center justify-between gap-3 px-4 py-3">
          <p className="text-sm text-slate-500">
            {readOnly
              ? `Tylko podgląd · autor: ${owner.name ?? 'nieznany'}`
              : dirty
                ? 'Niezapisane zmiany'
                : saved
                  ? 'Zapisano ✓'
                  : id
                    ? 'Brak zmian'
                    : 'Nowa kategoria'}
          </p>
          <div className="flex gap-2">
            <Button
              variant="secondary"
              fullWidth={false}
              onClick={() => downloadCategory(toLibrary(draft.title, draft.description, draft.questions))}
            >
              Eksportuj JSON
            </Button>
            {readOnly ? (
              <Button fullWidth={false} onClick={copy} busy={copying}>
                Zrób kopię i edytuj
              </Button>
            ) : (
              <Button fullWidth={false} onClick={save} busy={saving} disabled={!dirty && Boolean(id)}>
                Zapisz
              </Button>
            )}
          </div>
        </div>
      </div>
    </Layout>
  );
}
