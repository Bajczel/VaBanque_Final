package com.vabanque.board;

import com.vabanque.engine.BoardDocument;
import com.vabanque.engine.BoardDocument.RoundType;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Converts between the stored board (entities) and the JSON {@link BoardDocument} used by the API and the game. */
final class BoardMapper {

    private BoardMapper() {
    }

    static BoardDocument toDocument(Board board) {
        Map<RoundType, List<BoardDocument.Category>> byRound = new EnumMap<>(RoundType.class);
        for (BoardCategory category : board.getCategories()) {
            List<BoardDocument.Question> questions = category.getQuestions().stream()
                    .map(q -> new BoardDocument.Question(q.getValue(), q.getPrompt(), q.getAnswer(), q.getMediaUrl(),
                            q.getAlternatives()))
                    .toList();
            byRound.computeIfAbsent(category.getRoundType(), t -> new ArrayList<>())
                    .add(new BoardDocument.Category(category.getTitle(), questions));
        }
        List<BoardDocument.Round> rounds = byRound.entrySet().stream()
                .map(e -> new BoardDocument.Round(e.getKey(), e.getValue()))
                .toList();
        return new BoardDocument(1, board.getTitle(), board.getDescription(), rounds);
    }

    /** Writes a validated document into an empty board. */
    static void fill(Board board, BoardDocument doc) {
        board.setTitle(doc.title());
        board.setDescription(doc.description());
        for (BoardDocument.Round round : doc.rounds()) {
            for (int c = 0; c < round.categories().size(); c++) {
                BoardDocument.Category source = round.categories().get(c);
                BoardCategory category = new BoardCategory(board, round.type(), c, source.title());
                for (int q = 0; q < source.questions().size(); q++) {
                    BoardDocument.Question question = source.questions().get(q);
                    category.getQuestions().add(new BoardQuestion(category, q, question.value(), question.prompt(),
                            question.answer(), question.alternatives(), question.mediaUrl()));
                }
                board.getCategories().add(category);
            }
        }
    }
}
