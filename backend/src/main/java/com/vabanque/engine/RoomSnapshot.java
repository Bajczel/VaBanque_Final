package com.vabanque.engine;

import java.util.List;
import java.util.Map;

/**
 * Immutable projection of a room, broadcast as the {@code STATE_UPDATE} (public) and
 * {@code HOST_STATE} (host) payload. Times are server-clock epoch ms; {@code null} means "not set".
 *
 * @param round          current round, {@code null} in the lobby
 * @param activeQuestion question being played, {@code null} on the board
 * @param hasFinal       whether the board has a final question
 * @param finalRound     the final, {@code null} until it starts
 * @param playerClocks   host projection only: clock estimate per player id
 */
public record RoomSnapshot(String roomId,
                           GamePhase phase,
                           long stateVersion,
                           int maxPlayers,
                           List<Participant> players,
                           String chooserPlayerId,
                           RoundView round,
                           QuestionView activeQuestion,
                           boolean hasFinal,
                           FinalView finalRound,
                           Map<String, ClockProfile> playerClocks) {

    public record Participant(String id, String nickname, int score, boolean connected, Double lockedUntil) {
    }

    /**
     * @param prompt   {@code null} while wagers are placed (only the category is known)
     * @param deadline end of the current wager / answer time, {@code null} during the reveal
     * @param answer   correct answer: host projection, or everybody from the reveal on
     * @param entries  finalists in reveal order (lowest score before the final first)
     */
    public record FinalView(String categoryTitle, String prompt, Double deadline, String answer,
                            List<FinalEntryView> entries) {
    }

    /**
     * Wager and answer stay secret (null) until the entry is revealed.
     *
     * @param scoreDelta ±wager, once revealed
     */
    public record FinalEntryView(String playerId, boolean wagered, boolean answered, boolean revealed,
                                 Integer wager, String answer, Boolean correct, Integer scoreDelta) {
    }

    public record RoundView(int index, int count, BoardDocument.RoundType type, List<CategoryView> categories) {
    }

    public record CategoryView(String title, List<CellView> cells) {
    }

    public record CellView(String questionId, int value, boolean used) {
    }

    /**
     * @param answer only in the host projection, or for everybody once the question is revealed
     */
    public record QuestionView(String questionId,
                               String categoryTitle,
                               int value,
                               String prompt,
                               String mediaUrl,
                               int armId,
                               Double opensAt,
                               Double closesAt,
                               List<String> eligiblePlayerIds,
                               List<String> attemptedPlayerIds,
                               String answeringPlayerId,
                               Double answerDeadline,
                               List<BuzzResult> ranking,
                               List<AnswerAttempt> attempts,
                               String answer) {
    }

    /**
     * An answer given to the active question, in order.
     *
     * @param text what the player typed; {@code null} if the time ran out or the host judged manually
     */
    public record AnswerAttempt(String playerId, String text, boolean correct) {
    }

    /** @param reactionMs press time minus {@code opensAt}, in server time */
    public record BuzzResult(String playerId, double reactionMs) {
    }
}
