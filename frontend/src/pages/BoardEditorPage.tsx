import { useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { copyBoard, createBoard, downloadBoard, getBoard, updateBoard } from '../api/boards';
import { ApiError } from '../api/http';
import Button from '../components/Button';
import ErrorBanner from '../components/ErrorBanner';
import Layout from '../components/Layout';
import { type Draft, emptyCategory, emptyDraft, emptyFinal, fromDocument, toDocument } from '../features/editor/draft';
import FinalEditor from '../features/editor/FinalEditor';
import RoundEditor from '../features/editor/RoundEditor';

type Tab = 'SINGLE' | 'DOUBLE' | 'FINAL';

const TABS: { id: Tab; label: string }[] = [
  { id: 'SINGLE', label: 'Runda 1' },
  { id: 'DOUBLE', label: 'Runda 2' },
  { id: 'FINAL', label: 'Finał' },
];

/** Board editor: /boards/new (new board) and /boards/:id (existing; read-only for another host's board). */
export default function BoardEditorPage() {
  const { id } = useParams();
  const navigate = useNavigate();
  const [draft, setDraft] = useState<Draft | null>(id ? null : emptyDraft);
  const [version, setVersion] = useState<number | null>(null);
  const [dirty, setDirty] = useState(false);
  const [tab, setTab] = useState<Tab>('SINGLE');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<ApiError | null>(null);
  const [saved, setSaved] = useState(false);
  const [loadError, setLoadError] = useState<string | null>(null);
  // Owner of the loaded board; a new board is the host's own.
  const [owner, setOwner] = useState<{ name: string | null; mine: boolean }>({ name: null, mine: true });
  const [copying, setCopying] = useState(false);

  const load = (boardId: string) => {
    setLoadError(null);
    getBoard(boardId)
      .then((details) => {
        setDraft(fromDocument(details.board));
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

  // Warn before leaving the page with unsaved changes.
  useEffect(() => {
    if (!dirty) return;
    const warn = (e: BeforeUnloadEvent) => e.preventDefault();
    window.addEventListener('beforeunload', warn);
    return () => window.removeEventListener('beforeunload', warn);
  }, [dirty]);

  const update = (change: (d: Draft) => Draft) => {
    setDraft((d) => (d ? change(d) : d));
    setDirty(true);
    setSaved(false);
  };

  const save = async () => {
    if (!draft) return;
    setSaving(true);
    setError(null);
    try {
      const doc = toDocument(draft);
      const result = id && version !== null ? await updateBoard(id, version, doc) : await createBoard(doc);
      setVersion(result.version);
      setDraft(fromDocument(result.board));
      setDirty(false);
      setSaved(true);
      if (!id) navigate(`/boards/${result.id}`, { replace: true });
    } catch (e) {
      setError(e instanceof ApiError ? e : new ApiError('HTTP_ERROR', 'Nie udało się zapisać.', 0));
    } finally {
      setSaving(false);
    }
  };

  /** Another host's board: save it as the logged-in host's own copy and open that for editing. */
  const copy = async () => {
    if (!draft) return;
    setCopying(true);
    setError(null);
    try {
      const created = await copyBoard(toDocument(draft));
      navigate(`/boards/${created.id}`);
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
          <Link to="/boards" className="block text-center text-sm font-medium text-indigo-700 hover:underline">
            Wróć do listy tablic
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

  const roundTwo = draft.rounds.DOUBLE;
  const readOnly = !owner.mine;

  return (
    <Layout wide>
      <div className="space-y-6 pb-24">
        {readOnly && (
          <p className="rounded-lg bg-amber-50 px-4 py-3 text-sm text-amber-900 ring-1 ring-amber-200">
            To tablica hosta <strong>{owner.name ?? 'nieznanego'}</strong>, więc możesz ją tylko przeglądać i nią grać. Żeby
            ją zmienić, zrób kopię: zapisze się jako Twoja tablica.
          </p>
        )}
        <fieldset disabled={readOnly} className="min-w-0 space-y-3">
          <Link to="/boards" className="text-sm font-medium text-indigo-700 hover:underline">
            ← Tablice
          </Link>
          <input
            value={draft.title}
            onChange={(e) => update((d) => ({ ...d, title: e.target.value }))}
            maxLength={120}
            placeholder="Nazwa tablicy"
            aria-label="Nazwa tablicy"
            className="block w-full rounded-lg border-0 bg-transparent px-0 text-3xl font-bold placeholder:text-slate-300 focus:ring-0 focus:outline-none"
          />
          <textarea
            value={draft.description}
            onChange={(e) => update((d) => ({ ...d, description: e.target.value }))}
            maxLength={1000}
            rows={1}
            placeholder="Opis (opcjonalnie)"
            aria-label="Opis tablicy"
            className="block w-full resize-y rounded-lg border-0 px-3 py-2 text-sm ring-1 ring-slate-200 placeholder:text-slate-400 focus:ring-2 focus:ring-indigo-600 focus:outline-none"
          />
        </fieldset>

        <nav className="flex gap-1 border-b border-slate-200" aria-label="Rundy">
          {TABS.map((t) => (
            <button
              key={t.id}
              type="button"
              onClick={() => setTab(t.id)}
              className={`-mb-px border-b-2 px-4 py-2 text-sm font-semibold ${
                tab === t.id ? 'border-indigo-600 text-indigo-700' : 'border-transparent text-slate-500 hover:text-slate-800'
              }`}
            >
              {t.label}
              {((t.id === 'DOUBLE' && !roundTwo) || (t.id === 'FINAL' && !draft.final)) && (
                <span className="ml-1 text-xs font-normal text-slate-400">(brak)</span>
              )}
            </button>
          ))}
        </nav>

        {/* Another host's board: every field and editor button is disabled (tabs above still work). */}
        <fieldset disabled={readOnly} className="min-w-0 space-y-6">
        {tab === 'SINGLE' && draft.rounds.SINGLE && (
          <RoundEditor
            round="SINGLE"
            categories={draft.rounds.SINGLE}
            onChange={(categories) => update((d) => ({ ...d, rounds: { ...d.rounds, SINGLE: categories } }))}
          />
        )}

        {tab === 'DOUBLE' &&
          (roundTwo ? (
            <>
              <RoundEditor
                round="DOUBLE"
                categories={roundTwo}
                onChange={(categories) => update((d) => ({ ...d, rounds: { ...d.rounds, DOUBLE: categories } }))}
              />
              <RemoveButton
                label="Usuń rundę 2"
                confirm="Usunąć całą rundę 2 z tablicy?"
                onRemove={() => update((d) => ({ ...d, rounds: { ...d.rounds, DOUBLE: null } }))}
              />
            </>
          ) : (
            <AddButton
              label="Dodaj rundę 2 (podwójne stawki)"
              onAdd={() =>
                update((d) => ({
                  ...d,
                  rounds: { ...d.rounds, DOUBLE: Array.from({ length: 5 }, () => emptyCategory('DOUBLE')) },
                }))
              }
            />
          ))}

        {tab === 'FINAL' &&
          (draft.final ? (
            <>
              <FinalEditor final={draft.final} onChange={(f) => update((d) => ({ ...d, final: f }))} />
              <RemoveButton
                label="Usuń finał"
                confirm="Usunąć finał z tablicy?"
                onRemove={() => update((d) => ({ ...d, final: null }))}
              />
            </>
          ) : (
            <AddButton label="Dodaj finał" onAdd={() => update((d) => ({ ...d, final: emptyFinal() }))} />
          ))}
        </fieldset>

        {error && (
          <ErrorBanner>
            <p className="font-semibold">{error.message}</p>
            {error.errors.length > 0 && (
              <ul className="mt-2 list-disc space-y-0.5 pl-5">
                {error.errors.map((e, i) => (
                  <li key={i}>{e}</li>
                ))}
              </ul>
            )}
            {error.code === 'CONFLICT' && id && (
              <button type="button" onClick={() => load(id)} className="mt-2 font-semibold underline">
                Wczytaj aktualną wersję (Twoje niezapisane zmiany przepadną)
              </button>
            )}
          </ErrorBanner>
        )}
      </div>

      <div className="fixed inset-x-0 bottom-0 z-10 border-t border-slate-200 bg-white/95 backdrop-blur">
        <div className="mx-auto flex max-w-6xl items-center justify-between gap-3 px-4 py-3">
          <p className="text-sm text-slate-500">
            {readOnly
              ? `Tylko podgląd · autor: ${owner.name ?? 'nieznany'}`
              : dirty
                ? 'Niezapisane zmiany'
                : saved
                  ? 'Zapisano ✓'
                  : id
                    ? 'Brak zmian'
                    : 'Nowa tablica'}
          </p>
          <div className="flex gap-2">
            <Button variant="secondary" fullWidth={false} onClick={() => downloadBoard(toDocument(draft))}>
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

function AddButton({ label, onAdd }: { label: string; onAdd: () => void }) {
  return (
    <button
      type="button"
      onClick={onAdd}
      className="w-full rounded-xl border-2 border-dashed border-slate-300 py-8 text-sm font-medium text-slate-500 hover:border-indigo-400 hover:text-indigo-700"
    >
      + {label}
    </button>
  );
}

function RemoveButton({ label, confirm, onRemove }: { label: string; confirm: string; onRemove: () => void }) {
  return (
    <button
      type="button"
      onClick={() => window.confirm(confirm) && onRemove()}
      className="text-sm font-medium text-rose-600 hover:underline"
    >
      {label}
    </button>
  );
}
