package com.vabanque.engine;

/**
 * Identifies a scheduled engine timer. When it fires, the engine ignores it unless the same
 * question and buzzer opening ({@code armId}) are still active (epoch guard against stale timers).
 */
public record TimerKey(Kind kind, String questionId, int armId) {

    public enum Kind {
        /** Players get the question's prompt (shortly before the buzzers unlock). */
        PROMPT_RELEASE,
        /** Nobody buzzed before {@code closesAt}. */
        BUZZER_TIMEOUT,
        /** Arbitration window after the first valid buzz is over. */
        ARBITRATION_CLOSE,
        /** The answering player did not submit an answer in time (counts as wrong). */
        ANSWER_TIMEOUT,
        /** Final wager time is over (missing wagers = 0). */
        FINAL_WAGER_TIMEOUT,
        /** Final answer time is over (missing answers = wrong). */
        FINAL_ANSWER_TIMEOUT
    }
}
