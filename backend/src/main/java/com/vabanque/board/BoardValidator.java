package com.vabanque.board;

import com.vabanque.engine.BoardDocument;
import com.vabanque.engine.BoardDocument.RoundType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Checks a board before it is saved and returns a normalised copy (trimmed texts, blank
 * alternatives removed, rounds ordered SINGLE → DOUBLE → FINAL). Collects all problems at once, each
 * with its location ("Runda 1 › kategoria 2 „Historia” › pytanie 3: …"), so the editor can list them.
 */
public final class BoardValidator {

    public static final int MAX_CATEGORIES = 6;
    public static final int MAX_QUESTIONS = 5;
    static final int MAX_TITLE = 120;
    public static final int MAX_DESCRIPTION = 1000;
    public static final int MAX_CATEGORY_TITLE = 80;
    static final int MAX_PROMPT = 500;
    static final int MAX_ANSWER = 200;
    static final int MAX_ALTERNATIVES = 10;
    static final int MAX_MEDIA_URL = 500;
    static final int MAX_VALUE = 100_000;

    private BoardValidator() {
    }

    public static BoardDocument normalize(BoardDocument doc) {
        List<String> errors = new ArrayList<>();
        if (doc == null) {
            throw new BoardValidationException(List.of("Brak danych tablicy."));
        }
        String title = text(doc.title());
        if (title.isEmpty() || title.length() > MAX_TITLE) {
            errors.add("Nazwa tablicy musi mieć od 1 do " + MAX_TITLE + " znaków.");
        }
        String description = blankToNull(doc.description());
        if (description != null && description.length() > MAX_DESCRIPTION) {
            errors.add("Opis może mieć najwyżej " + MAX_DESCRIPTION + " znaków.");
        }

        List<BoardDocument.Round> rounds = new ArrayList<>();
        Set<RoundType> seen = EnumSet.noneOf(RoundType.class);
        for (BoardDocument.Round round : doc.rounds() == null ? List.<BoardDocument.Round>of() : doc.rounds()) {
            if (round == null || round.type() == null) {
                errors.add("Runda bez typu.");
                continue;
            }
            if (!seen.add(round.type())) {
                errors.add(roundLabel(round.type()) + ": występuje więcej niż raz.");
                continue;
            }
            rounds.add(round.type() == RoundType.FINAL ? finalRound(round, errors) : regularRound(round, errors));
        }
        if (!seen.contains(RoundType.SINGLE)) {
            errors.add("Tablica musi mieć co najmniej rundę 1.");
        }
        if (!errors.isEmpty()) {
            throw new BoardValidationException(errors);
        }
        rounds.sort(Comparator.comparing(BoardDocument.Round::type));
        return new BoardDocument(1, title, description, rounds);
    }

    private static BoardDocument.Round regularRound(BoardDocument.Round round, List<String> errors) {
        String where = roundLabel(round.type());
        List<BoardDocument.Category> source = Objects.requireNonNullElse(round.categories(), List.of());
        if (source.isEmpty() || source.size() > MAX_CATEGORIES) {
            errors.add(where + ": musi mieć od 1 do " + MAX_CATEGORIES + " kategorii.");
        }
        List<BoardDocument.Category> categories = new ArrayList<>();
        for (int c = 0; c < source.size(); c++) {
            BoardDocument.Category category = source.get(c);
            String categoryTitle = category == null ? "" : text(category.title());
            String at = where + " › kategoria " + (c + 1) + (categoryTitle.isEmpty() ? "" : " „" + categoryTitle + "”");
            if (categoryTitle.isEmpty() || categoryTitle.length() > MAX_CATEGORY_TITLE) {
                errors.add(at + ": nazwa kategorii musi mieć od 1 do " + MAX_CATEGORY_TITLE + " znaków.");
            }
            List<BoardDocument.Question> questions = category == null || category.questions() == null
                    ? List.of() : category.questions();
            if (questions.isEmpty() || questions.size() > MAX_QUESTIONS) {
                errors.add(at + ": musi mieć od 1 do " + MAX_QUESTIONS + " pytań.");
            }
            List<BoardDocument.Question> normalized = new ArrayList<>();
            for (int q = 0; q < questions.size(); q++) {
                normalized.add(question(questions.get(q), at + " › pytanie " + (q + 1), true, errors));
            }
            categories.add(new BoardDocument.Category(categoryTitle, normalized));
        }
        return new BoardDocument.Round(round.type(), categories);
    }

    private static BoardDocument.Round finalRound(BoardDocument.Round round, List<String> errors) {
        String where = roundLabel(RoundType.FINAL);
        List<BoardDocument.Category> source = Objects.requireNonNullElse(round.categories(), List.of());
        if (source.size() != 1 || source.getFirst() == null || source.getFirst().questions() == null
                || source.getFirst().questions().size() != 1) {
            errors.add(where + ": musi mieć dokładnie jedną kategorię z jednym pytaniem.");
            return round;
        }
        BoardDocument.Category category = source.getFirst();
        String categoryTitle = text(category.title());
        if (categoryTitle.isEmpty() || categoryTitle.length() > MAX_CATEGORY_TITLE) {
            errors.add(where + ": nazwa kategorii musi mieć od 1 do " + MAX_CATEGORY_TITLE + " znaków.");
        }
        BoardDocument.Question question = question(category.questions().getFirst(), where + " › pytanie", false, errors);
        return new BoardDocument.Round(RoundType.FINAL, List.of(new BoardDocument.Category(categoryTitle, List.of(question))));
    }

    /** Normalises one question; problems go to {@code errors}, prefixed with {@code at}. Shared with the category library. */
    public static BoardDocument.Question question(BoardDocument.Question q, String at, boolean needsValue,
                                                   List<String> errors) {
        if (q == null) {
            errors.add(at + ": puste pytanie.");
            return new BoardDocument.Question(0, "", "", null, List.of());
        }
        String prompt = text(q.prompt());
        String answer = text(q.answer());
        String mediaUrl = blankToNull(q.mediaUrl());
        List<String> alternatives = q.alternatives().stream().map(BoardValidator::text).filter(s -> !s.isEmpty())
                .distinct().toList();
        if (needsValue && (q.value() <= 0 || q.value() > MAX_VALUE)) {
            errors.add(at + ": stawka musi być od 1 do " + MAX_VALUE + ".");
        }
        if (prompt.isEmpty() || prompt.length() > MAX_PROMPT) {
            errors.add(at + ": treść pytania musi mieć od 1 do " + MAX_PROMPT + " znaków.");
        }
        if (answer.isEmpty() || answer.length() > MAX_ANSWER) {
            errors.add(at + ": odpowiedź musi mieć od 1 do " + MAX_ANSWER + " znaków.");
        }
        if (alternatives.size() > MAX_ALTERNATIVES || alternatives.stream().anyMatch(a -> a.length() > MAX_ANSWER)) {
            errors.add(at + ": najwyżej " + MAX_ALTERNATIVES + " odpowiedzi alternatywnych, każda do "
                    + MAX_ANSWER + " znaków.");
        }
        if (mediaUrl != null && mediaUrl.length() > MAX_MEDIA_URL) {
            errors.add(at + ": adres multimediów jest za długi.");
        }
        return new BoardDocument.Question(needsValue ? q.value() : 0, prompt, answer, mediaUrl, alternatives);
    }

    public static String roundLabel(RoundType type) {
        return switch (type) {
            case SINGLE -> "Runda 1";
            case DOUBLE -> "Runda 2";
            case FINAL -> "Finał";
        };
    }

    public static String text(String s) {
        return s == null ? "" : s.strip();
    }

    public static String blankToNull(String s) {
        String t = text(s);
        return t.isEmpty() ? null : t;
    }
}
