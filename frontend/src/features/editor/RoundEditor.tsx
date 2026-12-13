import { useCallback, useState } from 'react';
import { type CategoryDocument, createCategory } from '../../api/categories';
import { ApiError } from '../../api/http';
import CategoryPickerModal from '../library/CategoryPickerModal';
import {
  type DraftCategory,
  type DraftQuestion,
  defaultValue,
  emptyCategory,
  emptyQuestion,
  fromLibrary,
  isEmptyCategory,
  MAX_CATEGORIES,
  MAX_QUESTIONS,
  type RegularRound,
  toLibrary,
} from './draft';
import QuestionCard, { input } from './QuestionCard';

interface Props {
  round: RegularRound;
  categories: DraftCategory[];
  onChange: (categories: DraftCategory[]) => void;
}

/** Where a category picked from the library goes: a given card, or the first empty one / a new one. */
type PickerTarget = { index: number | null };

/** saved remembers what was saved: editing the category afterwards allows saving it again. */
type LibraryStatus = { state: 'saving' } | { state: 'saved'; snapshot: string } | { state: 'error'; message: string };

const librarySnapshot = (c: DraftCategory) => JSON.stringify(toLibrary(c.title, '', c.questions));

const linkButton = 'text-sm font-medium text-indigo-700 hover:underline disabled:text-slate-400 disabled:no-underline';

/** Categories of one regular round: a card per category with its questions (easiest first). */
export default function RoundEditor({ round, categories, onChange }: Props) {
  const [picker, setPicker] = useState<PickerTarget | null>(null);
  const [libraryStatus, setLibraryStatus] = useState<Record<string, LibraryStatus>>({});

  const updateCategory = (index: number, patch: Partial<DraftCategory>) =>
    onChange(categories.map((c, i) => (i === index ? { ...c, ...patch } : c)));

  const updateQuestion = (ci: number, qi: number, patch: Partial<DraftQuestion>) =>
    updateCategory(ci, { questions: categories[ci].questions.map((q, i) => (i === qi ? { ...q, ...patch } : q)) });

  const setDefaultValues = () =>
    onChange(
      categories.map((c) => ({ ...c, questions: c.questions.map((q, row) => ({ ...q, value: defaultValue(round, row) })) })),
    );

  const firstEmpty = categories.findIndex(isEmptyCategory);
  const canAddFromLibrary = firstEmpty >= 0 || categories.length < MAX_CATEGORIES;

  const pick = (doc: CategoryDocument) => {
    const category = fromLibrary(doc, round);
    const index = picker?.index ?? (firstEmpty >= 0 ? firstEmpty : null);
    onChange(index === null ? [...categories, category] : categories.map((c, i) => (i === index ? category : c)));
    setPicker(null);
  };

  const openPickerFor = (index: number) => {
    if (!isEmptyCategory(categories[index]) && !window.confirm('Zastąpić tę kategorię kategorią z bazy?')) return;
    setPicker({ index });
  };

  const closePicker = useCallback(() => setPicker(null), []);

  const saveToLibrary = async (category: DraftCategory) => {
    setLibraryStatus((s) => ({ ...s, [category.key]: { state: 'saving' } }));
    try {
      await createCategory(toLibrary(category.title, '', category.questions));
      setLibraryStatus((s) => ({ ...s, [category.key]: { state: 'saved', snapshot: librarySnapshot(category) } }));
    } catch (e) {
      const message =
        e instanceof ApiError ? [e.message, ...e.errors].join(' ') : 'Nie udało się zapisać kategorii w bazie.';
      setLibraryStatus((s) => ({ ...s, [category.key]: { state: 'error', message } }));
    }
  };

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <p className="text-sm text-slate-500">
          {categories.length} / {MAX_CATEGORIES} kategorii · w każdej do {MAX_QUESTIONS} pytań, od najłatwiejszego.
        </p>
        <button type="button" onClick={setDefaultValues} className={linkButton}>
          Ustaw stawki {defaultValue(round, 0)}–{defaultValue(round, MAX_QUESTIONS - 1)}
        </button>
      </div>

      <div className="grid gap-4 lg:grid-cols-2">
        {categories.map((category, ci) => {
          const stored = libraryStatus[category.key];
          const status = stored?.state === 'saved' && stored.snapshot !== librarySnapshot(category) ? undefined : stored;
          return (
            <section key={category.key} className="space-y-3 rounded-xl bg-white p-4 shadow-sm ring-1 ring-slate-200">
              <div className="flex items-center gap-2">
                <span className="text-xs font-semibold text-slate-400">{ci + 1}.</span>
                <input
                  value={category.title}
                  onChange={(e) => updateCategory(ci, { title: e.target.value })}
                  maxLength={80}
                  placeholder="Nazwa kategorii"
                  aria-label={`Nazwa kategorii ${ci + 1}`}
                  className={`${input} font-semibold`}
                />
                <button
                  type="button"
                  onClick={() => onChange(categories.filter((_, i) => i !== ci))}
                  disabled={categories.length <= 1}
                  title="Usuń kategorię"
                  aria-label="Usuń kategorię"
                  className="rounded-md px-2 py-1 text-slate-400 hover:bg-rose-50 hover:text-rose-600 disabled:opacity-30"
                >
                  ✕
                </button>
              </div>

              <div className="flex flex-wrap gap-x-4 gap-y-1 pl-5">
                <button type="button" onClick={() => openPickerFor(ci)} className={linkButton}>
                  {isEmptyCategory(category) ? 'Wybierz z bazy…' : 'Zastąp kategorią z bazy…'}
                </button>
                {!isEmptyCategory(category) && (
                  <button
                    type="button"
                    onClick={() => saveToLibrary(category)}
                    disabled={status?.state === 'saving' || status?.state === 'saved'}
                    className={linkButton}
                  >
                    {status?.state === 'saving'
                      ? 'Zapisywanie…'
                      : status?.state === 'saved'
                        ? 'Zapisano w bazie ✓'
                        : 'Zapisz w bazie kategorii'}
                  </button>
                )}
              </div>
              {status?.state === 'error' && <p className="pl-5 text-xs text-rose-600">{status.message}</p>}

              <ol className="space-y-3">
                {category.questions.map((q, qi) => (
                  <li key={q.key}>
                    <QuestionCard
                      question={q}
                      showValue
                      onChange={(patch) => updateQuestion(ci, qi, patch)}
                      onRemove={() => updateCategory(ci, { questions: category.questions.filter((_, i) => i !== qi) })}
                      canRemove={category.questions.length > 1}
                    />
                  </li>
                ))}
              </ol>

              {category.questions.length < MAX_QUESTIONS && (
                <button
                  type="button"
                  onClick={() =>
                    updateCategory(ci, { questions: [...category.questions, emptyQuestion(round, category.questions.length)] })
                  }
                  className={linkButton}
                >
                  + Dodaj pytanie
                </button>
              )}
            </section>
          );
        })}
      </div>

      <div className="grid gap-3 sm:grid-cols-2">
        {categories.length < MAX_CATEGORIES && (
          <button
            type="button"
            onClick={() => onChange([...categories, emptyCategory(round)])}
            className="rounded-xl border-2 border-dashed border-slate-300 py-3 text-sm font-medium text-slate-500 hover:border-indigo-400 hover:text-indigo-700"
          >
            + Dodaj pustą kategorię
          </button>
        )}
        {canAddFromLibrary && (
          <button
            type="button"
            onClick={() => setPicker({ index: null })}
            title={firstEmpty >= 0 ? `Wypełni pierwszą pustą kategorię (nr ${firstEmpty + 1})` : undefined}
            className="rounded-xl border-2 border-dashed border-indigo-300 py-3 text-sm font-medium text-indigo-700 hover:border-indigo-500 hover:bg-indigo-50"
          >
            + Kategoria z bazy…
          </button>
        )}
      </div>

      {picker && (
        <CategoryPickerModal
          subtitle={`${round === 'SINGLE' ? 'Runda 1' : 'Runda 2'} · stawki ${defaultValue(round, 0)}–${defaultValue(round, MAX_QUESTIONS - 1)} zostaną ustawione automatycznie${
            picker.index !== null ? ` · zastąpi kategorię nr ${picker.index + 1}` : firstEmpty >= 0 ? ` · wypełni pustą kategorię nr ${firstEmpty + 1}` : ''
          }`}
          onPick={pick}
          onClose={closePicker}
        />
      )}
    </div>
  );
}
