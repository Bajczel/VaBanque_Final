import type { BoardDocument, BoardRound } from '../../api/boards';
import type { CategoryDocument } from '../../api/categories';
import { newId } from '../../realtime/ids';

// Editor state. Alternatives are kept as the raw text of the input ("a; b; c"),
// and every category/question has a stable key for React lists.

export const MAX_CATEGORIES = 6;
export const MAX_QUESTIONS = 5;
/** Separator of alternative answers in the input (not a comma: answers like "42,195 km" contain commas). */
export const ALTERNATIVES_SEPARATOR = ';';

export type RegularRound = 'SINGLE' | 'DOUBLE';

export interface DraftQuestion {
  key: string;
  value: number;
  prompt: string;
  answer: string;
  alternatives: string;
  mediaUrl: string | null;
}

export interface DraftCategory {
  key: string;
  title: string;
  questions: DraftQuestion[];
}

export interface DraftFinal {
  category: string;
  prompt: string;
  answer: string;
  alternatives: string;
  mediaUrl: string | null;
}

export interface Draft {
  title: string;
  description: string;
  rounds: Record<RegularRound, DraftCategory[] | null>;
  final: DraftFinal | null;
}

/** Points of the n-th question (0-based) in a round: 100…500 in round 1, 200…1000 in round 2. */
export const defaultValue = (round: RegularRound, row: number) => (round === 'SINGLE' ? 100 : 200) * (row + 1);

export function emptyQuestion(round: RegularRound, row: number): DraftQuestion {
  return { key: newId(), value: defaultValue(round, row), prompt: '', answer: '', alternatives: '', mediaUrl: null };
}

export function emptyCategory(round: RegularRound, questions = MAX_QUESTIONS): DraftCategory {
  return {
    key: newId(),
    title: '',
    questions: Array.from({ length: questions }, (_, row) => emptyQuestion(round, row)),
  };
}

export const emptyFinal = (): DraftFinal => ({ category: '', prompt: '', answer: '', alternatives: '', mediaUrl: null });

/** New board: two rounds of 5 × 5 and a final. */
export function emptyDraft(): Draft {
  return {
    title: '',
    description: '',
    rounds: {
      SINGLE: Array.from({ length: 5 }, () => emptyCategory('SINGLE')),
      DOUBLE: Array.from({ length: 5 }, () => emptyCategory('DOUBLE')),
    },
    final: emptyFinal(),
  };
}

export function fromDocument(doc: BoardDocument): Draft {
  const round = (type: RegularRound) => {
    const r = doc.rounds.find((x) => x.type === type);
    return r
      ? r.categories.map((c) => ({
          key: newId(),
          title: c.title,
          questions: c.questions.map((q) => ({
            key: newId(),
            value: q.value,
            prompt: q.prompt,
            answer: q.answer,
            alternatives: q.alternatives.join(`${ALTERNATIVES_SEPARATOR} `),
            mediaUrl: q.mediaUrl,
          })),
        }))
      : null;
  };
  const fin = doc.rounds.find((r) => r.type === 'FINAL')?.categories[0];
  const finQ = fin?.questions[0];
  return {
    title: doc.title,
    description: doc.description ?? '',
    rounds: { SINGLE: round('SINGLE'), DOUBLE: round('DOUBLE') },
    final:
      fin && finQ
        ? {
            category: fin.title,
            prompt: finQ.prompt,
            answer: finQ.answer,
            alternatives: finQ.alternatives.join(`${ALTERNATIVES_SEPARATOR} `),
            mediaUrl: finQ.mediaUrl,
          }
        : null,
  };
}

const splitAlternatives = (text: string) =>
  text
    .split(ALTERNATIVES_SEPARATOR)
    .map((s) => s.trim())
    .filter(Boolean);

const joinAlternatives = (list: string[]) => list.join(`${ALTERNATIVES_SEPARATOR} `);

/** A category is empty when nothing was typed in it (e.g. from the new-board template). */
export const isEmptyCategory = (c: DraftCategory) =>
  !c.title.trim() && c.questions.every((q) => !q.prompt.trim() && !q.answer.trim() && !q.alternatives.trim());

// --- Category library ---

/** Library category → board category: points come from the round (100…500 or 200…1000). */
export function fromLibrary(doc: CategoryDocument, round: RegularRound): DraftCategory {
  return {
    key: newId(),
    title: doc.title,
    questions: doc.questions.slice(0, MAX_QUESTIONS).map((q, row) => ({
      key: newId(),
      value: defaultValue(round, row),
      prompt: q.prompt,
      answer: q.answer,
      alternatives: joinAlternatives(q.alternatives),
      mediaUrl: q.mediaUrl,
    })),
  };
}

/** Board category or library editor state → library category (points are dropped). */
export function toLibrary(title: string, description: string, questions: DraftQuestion[]): CategoryDocument {
  return {
    title,
    description: description.trim() || null,
    questions: questions.map((q) => ({
      prompt: q.prompt,
      answer: q.answer,
      mediaUrl: q.mediaUrl,
      alternatives: splitAlternatives(q.alternatives),
    })),
  };
}

/** Library editor state: the questions' alue is unused. */
export interface LibraryDraft {
  title: string;
  description: string;
  questions: DraftQuestion[];
}

export const emptyLibraryQuestion = (): DraftQuestion => ({ ...emptyQuestion('SINGLE', 0), value: 0 });

export const emptyLibraryDraft = (): LibraryDraft => ({
  title: '',
  description: '',
  questions: Array.from({ length: MAX_QUESTIONS }, emptyLibraryQuestion),
});

export function libraryDraftFrom(doc: CategoryDocument): LibraryDraft {
  return {
    title: doc.title,
    description: doc.description ?? '',
    questions: fromLibrary(doc, 'SINGLE').questions.map((q) => ({ ...q, value: 0 })),
  };
}

export function toDocument(draft: Draft): BoardDocument {
  const alternatives = splitAlternatives;
  const rounds: BoardRound[] = [];
  for (const type of ['SINGLE', 'DOUBLE'] as const) {
    const categories = draft.rounds[type];
    if (categories) {
      rounds.push({
        type,
        categories: categories.map((c) => ({
          title: c.title,
          questions: c.questions.map((q) => ({
            value: q.value,
            prompt: q.prompt,
            answer: q.answer,
            mediaUrl: q.mediaUrl,
            alternatives: alternatives(q.alternatives),
          })),
        })),
      });
    }
  }
  if (draft.final) {
    const f = draft.final;
    rounds.push({
      type: 'FINAL',
      categories: [
        {
          title: f.category,
          questions: [
            { value: 0, prompt: f.prompt, answer: f.answer, mediaUrl: f.mediaUrl, alternatives: alternatives(f.alternatives) },
          ],
        },
      ],
    });
  }
  return { schemaVersion: 1, title: draft.title, description: draft.description || null, rounds };
}
