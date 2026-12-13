package com.vabanque.engine;

import java.util.List;

/**
 * Transient room events ({@code /topic/room/{roomId}/events}). They only drive sounds and animations;
 * the UI state always comes from {@code STATE_UPDATE}.
 */
public final class GameEvents {

    public static final String GAME_STARTED = "GAME_STARTED";
    public static final String QUESTION_SELECTED = "QUESTION_SELECTED";
    public static final String BUZZERS_ARMED = "BUZZERS_ARMED";
    public static final String FALSE_START = "FALSE_START";
    public static final String BUZZ_WINNER = "BUZZ_WINNER";
    public static final String ANSWER_RESULT = "ANSWER_RESULT";
    public static final String QUESTION_CLOSED = "QUESTION_CLOSED";
    public static final String ROUND_STARTED = "ROUND_STARTED";
    public static final String FINAL_STARTED = "FINAL_STARTED";
    public static final String FINAL_REVEALED = "FINAL_REVEALED";
    public static final String GAME_OVER = "GAME_OVER";

    public record GameStarted(String chooserPlayerId) {
    }

    public record QuestionSelected(String questionId, String categoryTitle, int value) {
    }

    public record BuzzersArmed(String questionId, int armId, double opensAt, double closesAt,
                               List<String> eligiblePlayerIds) {
    }

    public record FalseStart(String playerId, double lockedUntil) {
    }

    public record BuzzWinner(String questionId, int armId, String playerId, double reactionMs,
                             List<RoomSnapshot.BuzzResult> ranking) {
    }

    /** @param text typed answer; {@code null} for a timeout or a manual judgement by the host */
    public record AnswerResult(String questionId, String playerId, String text, boolean correct, int scoreDelta,
                               int newScore) {
    }

    /** @param answer revealed correct answer */
    public record QuestionClosed(String questionId, String answer) {
    }

    public record RoundStarted(int index, BoardDocument.RoundType type, String chooserPlayerId) {
    }

    public record FinalStarted(String categoryTitle, List<String> finalistIds) {
    }

    /** One finalist revealed: {@code answer} is null if nothing was typed in time. */
    public record FinalRevealed(String playerId, String answer, boolean correct, int wager, int newScore) {
    }

    public record GameOver(List<RoomSnapshot.Participant> standings) {
    }

    private GameEvents() {
    }
}
