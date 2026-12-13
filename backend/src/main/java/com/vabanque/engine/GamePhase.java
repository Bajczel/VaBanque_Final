package com.vabanque.engine;

/** Room state machine phases. */
public enum GamePhase {
    LOBBY,
    /** The chooser picks a question. */
    BOARD,
    /** Buzzers scheduled to unlock at {@code opensAt}; after a pick this is the 3 s countdown. */
    BUZZER_OPEN,
    BUZZER_ARBITRATION,
    ANSWERING,
    QUESTION_REVEAL,
    ROUND_END,
    /** Final: only the category is known; finalists place secret wagers. */
    FINAL_WAGER,
    /** Final: the question is shown; finalists type secret answers. */
    FINAL_ANSWERING,
    /** Final: the host reveals finalists one by one, lowest score first. */
    FINAL_REVEAL,
    GAME_OVER
}
