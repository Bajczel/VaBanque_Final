package com.vabanque.engine;

/**
 * Timing rules of a game. All values in milliseconds.
 *
 * @param questionCountdownMs   countdown after a question is picked; the question appears and
 *                              the buzzers unlock together when it ends
 * @param falseStartLockoutMs   buzzer lockout after a false start
 * @param buzzerTimeoutMs       how long buzzers stay open when nobody buzzes
 * @param answerTimeoutMs       time for the answering player to type the answer; no answer counts as wrong
 * @param maxCompensationMs     hard cap of latency compensation
 * @param falseStartToleranceMs clock-sync error tolerated before a press counts as a false start
 * @param minReactionMs         "human floor": faster reactions are treated as equal and ordered by arrival
 * @param leadMinMs             minimum delay between re-opening the buzzers (after a wrong answer) and the unlock
 * @param leadMaxMs             maximum delay between re-opening the buzzers and the unlock
 * @param windowMinMs           minimum arbitration window after the first valid buzz
 * @param windowMaxMs           maximum arbitration window after the first valid buzz
 * @param finalWagerTimeoutMs   time for final wagers; a missing wager counts as 0
 * @param finalAnswerTimeoutMs  time for final answers; a missing answer counts as wrong
 */
public record GameSettings(double questionCountdownMs,
                           double falseStartLockoutMs,
                           double buzzerTimeoutMs,
                           double answerTimeoutMs,
                           double maxCompensationMs,
                           double falseStartToleranceMs,
                           double minReactionMs,
                           double leadMinMs,
                           double leadMaxMs,
                           double windowMinMs,
                           double windowMaxMs,
                           double finalWagerTimeoutMs,
                           double finalAnswerTimeoutMs) {

    public static GameSettings defaults() {
        return new GameSettings(3000, 1500, 7000, 15_000, 150, 10, 80, 300, 1000, 30, 200, 30_000, 30_000);
    }
}
