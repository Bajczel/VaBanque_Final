import type { QuestionView } from '../realtime/protocol';
import { useReachedAt } from '../realtime/timing';
import { useGameSocket } from '../realtime/useGameSocket';

/**
 * After a pick the question is hidden during the countdown and appears exactly when the buzzers
 * unlock (`opensAt`, converted to the local clock). Re-openings after a wrong answer (armId > 1)
 * keep it visible. Returns the local unlock instant for the countdown display.
 *
 * Players get the prompt from the server only shortly before `opensAt`, so it cannot be read early.
 */
export function useQuestionReveal(q: QuestionView | null) {
  const { toClientTime } = useGameSocket();
  const opensLocal = q?.opensAt != null ? toClientTime(q.opensAt) : null;
  const opened = useReachedAt(opensLocal);
  const counting = q !== null && q.armId === 1 && opensLocal !== null && !opened;
  return { visible: q !== null && !counting, counting, opensLocal };
}
