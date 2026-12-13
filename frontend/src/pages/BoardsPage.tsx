import { type ChangeEvent, useEffect, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { type BoardSummary, copyBoard, createBoard, deleteBoard, downloadBoard, getBoard, listBoards } from '../api/boards';
import { ApiError } from '../api/http';
import { createRoom } from '../api/rooms';
import Button from '../components/Button';
import ErrorBanner from '../components/ErrorBanner';
import Layout from '../components/Layout';
import { saveSession } from '../room/session';

const secondary = 'rounded-lg px-3 py-2.5 font-semibold text-slate-700 ring-1 ring-slate-300 hover:bg-slate-50';

/**
 * Board list: the host's own boards (play, edit, export, delete) and other hosts' boards (play, view,
 * copy, export). Every host sees all boards; only the owner can change one.
 */
export default function BoardsPage() {
  const navigate = useNavigate();
  const [boards, setBoards] = useState<BoardSummary[] | null>(null);
  const [error, setError] = useState<ApiError | null>(null);
  const [busyId, setBusyId] = useState<string | null>(null);
  const fileInput = useRef<HTMLInputElement>(null);

  const reload = () =>
    listBoards()
      .then(setBoards)
      .catch((e: ApiError) => setError(e));

  useEffect(() => {
    reload();
  }, []);

  const run = async (id: string, action: () => Promise<void>) => {
    setBusyId(id);
    setError(null);
    try {
      await action();
    } catch (e) {
      setError(e instanceof ApiError ? e : new ApiError('HTTP_ERROR', 'Coś poszło nie tak.', 0));
    } finally {
      setBusyId(null);
    }
  };

  const play = (id: string) =>
    run(id, async () => {
      const room = await createRoom(id);
      saveSession({ role: 'host', roomId: room.roomId, hostKey: room.hostKey });
      navigate(`/host/${room.roomId}`);
    });

  const exportBoard = (id: string) => run(id, async () => downloadBoard((await getBoard(id)).board));

  const copy = (id: string) =>
    run(id, async () => {
      const created = await copyBoard((await getBoard(id)).board);
      navigate(`/boards/${created.id}`);
    });

  const remove = (board: BoardSummary) => {
    if (!window.confirm(`Usunąć tablicę „${board.title}”? Tego nie da się cofnąć.`)) return;
    run(board.id, async () => {
      await deleteBoard(board.id);
      await reload();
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
      const created = await createBoard(parsed);
      await reload();
      navigate(`/boards/${created.id}`);
    });
  };

  const mine = boards?.filter((b) => b.mine) ?? [];
  const others = boards?.filter((b) => !b.mine) ?? [];

  const row = (board: BoardSummary) => (
    <li
      key={board.id}
      className="flex flex-col gap-3 rounded-xl bg-white p-4 shadow-sm ring-1 ring-slate-200 sm:flex-row sm:items-center"
    >
      <div className="min-w-0 flex-1">
        <Link to={`/boards/${board.id}`} className="font-semibold hover:text-indigo-700">
          {board.title}
        </Link>
        {board.description && <p className="truncate text-sm text-slate-500">{board.description}</p>}
        <p className="text-xs text-slate-400">
          {!board.mine && <>autor: {board.ownerName ?? 'nieznany'} · </>}
          {board.rounds === 1 ? '1 runda' : `${board.rounds} rundy`} · {board.questions} pytań
          {board.hasFinal ? ' · finał' : ''} · zmieniona {new Date(board.updatedAt).toLocaleString('pl-PL')}
        </p>
      </div>
      <div className="flex flex-wrap gap-2 text-sm">
        <Button fullWidth={false} onClick={() => play(board.id)} busy={busyId === board.id}>
          Graj
        </Button>
        {board.mine ? (
          <>
            <Link to={`/boards/${board.id}`} className={secondary}>
              Edytuj
            </Link>
            <button type="button" onClick={() => exportBoard(board.id)} className={secondary}>
              Eksportuj
            </button>
            <button
              type="button"
              onClick={() => remove(board)}
              className="rounded-lg px-3 py-2.5 font-semibold text-rose-600 ring-1 ring-slate-300 hover:bg-rose-50"
            >
              Usuń
            </button>
          </>
        ) : (
          <>
            <Link to={`/boards/${board.id}`} className={secondary}>
              Podgląd
            </Link>
            <button type="button" onClick={() => copy(board.id)} className={secondary}>
              Kopiuj do moich
            </button>
            <button type="button" onClick={() => exportBoard(board.id)} className={secondary}>
              Eksportuj
            </button>
          </>
        )}
      </div>
    </li>
  );

  return (
    <Layout>
      <div className="space-y-6">
        <div className="flex flex-wrap items-end justify-between gap-3">
          <div>
            <h1 className="text-2xl font-bold">Tablice</h1>
            <p className="text-sm text-slate-500">Wybierz tablicę, żeby rozpocząć grę, albo przygotuj własną.</p>
          </div>
          <div className="flex gap-2">
            <Button variant="secondary" fullWidth={false} onClick={() => fileInput.current?.click()} busy={busyId === 'import'}>
              Importuj JSON
            </Button>
            <Button fullWidth={false} onClick={() => navigate('/boards/new')}>
              + Nowa tablica
            </Button>
            <input ref={fileInput} type="file" accept=".json,application/json" hidden onChange={importFile} />
          </div>
        </div>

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
          </ErrorBanner>
        )}

        {!boards ? (
          <p className="text-sm text-slate-500">Wczytywanie…</p>
        ) : (
          <>
            <section className="space-y-3">
              <h2 className="text-lg font-semibold">Moje tablice</h2>
              {mine.length === 0 ? (
                <p className="rounded-xl bg-white p-6 text-center text-sm text-slate-500 ring-1 ring-slate-200">
                  Nie masz jeszcze własnej tablicy. Utwórz nową, zaimportuj plik JSON albo skopiuj tablicę innego hosta.
                </p>
              ) : (
                <ul className="space-y-3">{mine.map(row)}</ul>
              )}
            </section>

            {others.length > 0 && (
              <section className="space-y-3">
                <div>
                  <h2 className="text-lg font-semibold">Tablice innych hostów</h2>
                  <p className="text-sm text-slate-500">Możesz nimi grać i je kopiować. Edytować może tylko autor.</p>
                </div>
                <ul className="space-y-3">{others.map(row)}</ul>
              </section>
            )}
          </>
        )}
      </div>
    </Layout>
  );
}
