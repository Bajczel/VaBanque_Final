package com.vabanque.board;

import com.vabanque.engine.BoardDocument;
import com.vabanque.engine.BoardDocument.RoundType;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BoardValidatorTest {

    @Test
    void normalisesTextsAndOrdersRounds() {
        BoardDocument doc = new BoardDocument(1, "  Moja tablica ", "  ", List.of(
                new BoardDocument.Round(RoundType.FINAL, List.of(category("Kosmos", question(999, "Kto?", "Gagarin")))),
                new BoardDocument.Round(RoundType.SINGLE, List.of(category(" Historia ",
                        new BoardDocument.Question(100, " Rok? ", " 966 ", " ", List.of(" ", "966 r.", "966 r.")))))));

        BoardDocument normalized = BoardValidator.normalize(doc);

        assertThat(normalized.title()).isEqualTo("Moja tablica");
        assertThat(normalized.description()).isNull();
        assertThat(normalized.rounds()).extracting(BoardDocument.Round::type)
                .containsExactly(RoundType.SINGLE, RoundType.FINAL);
        BoardDocument.Question q = normalized.rounds().getFirst().categories().getFirst().questions().getFirst();
        assertThat(q).isEqualTo(new BoardDocument.Question(100, "Rok?", "966", null, List.of("966 r.")));
        assertThat(normalized.rounds().get(1).categories().getFirst().questions().getFirst().value()).isZero();
    }

    @Test
    void listsEveryProblemWithItsLocation() {
        List<BoardDocument.Question> six = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            six.add(question(100, "P", "A"));
        }
        BoardDocument doc = new BoardDocument(1, "", null, List.of(
                new BoardDocument.Round(RoundType.SINGLE, List.of(
                        category("Historia", question(0, "", "966")),
                        category("", six))),
                new BoardDocument.Round(RoundType.FINAL, List.of())));

        assertThatThrownBy(() -> BoardValidator.normalize(doc))
                .isInstanceOfSatisfying(BoardValidationException.class, e -> assertThat(e.errors()).containsExactly(
                        "Nazwa tablicy musi mieć od 1 do 120 znaków.",
                        "Runda 1 › kategoria 1 „Historia” › pytanie 1: stawka musi być od 1 do 100000.",
                        "Runda 1 › kategoria 1 „Historia” › pytanie 1: treść pytania musi mieć od 1 do 500 znaków.",
                        "Runda 1 › kategoria 2: nazwa kategorii musi mieć od 1 do 80 znaków.",
                        "Runda 1 › kategoria 2: musi mieć od 1 do 5 pytań.",
                        "Finał: musi mieć dokładnie jedną kategorię z jednym pytaniem."));
    }

    @Test
    void requiresRoundOneAndNoDuplicateRounds() {
        BoardDocument noSingle = new BoardDocument(1, "T", null, List.of(
                new BoardDocument.Round(RoundType.DOUBLE, List.of(category("K", question(200, "P", "A"))))));
        BoardDocument twice = new BoardDocument(1, "T", null, List.of(
                new BoardDocument.Round(RoundType.SINGLE, List.of(category("K", question(100, "P", "A")))),
                new BoardDocument.Round(RoundType.SINGLE, List.of(category("K", question(100, "P", "A"))))));

        assertThatThrownBy(() -> BoardValidator.normalize(noSingle))
                .isInstanceOfSatisfying(BoardValidationException.class,
                        e -> assertThat(e.errors()).containsExactly("Tablica musi mieć co najmniej rundę 1."));
        assertThatThrownBy(() -> BoardValidator.normalize(twice))
                .isInstanceOfSatisfying(BoardValidationException.class,
                        e -> assertThat(e.errors()).containsExactly("Runda 1: występuje więcej niż raz."));
    }

    private static BoardDocument.Category category(String title, BoardDocument.Question... questions) {
        return new BoardDocument.Category(title, List.of(questions));
    }

    private static BoardDocument.Category category(String title, List<BoardDocument.Question> questions) {
        return new BoardDocument.Category(title, questions);
    }

    private static BoardDocument.Question question(int value, String prompt, String answer) {
        return new BoardDocument.Question(value, prompt, answer, null, List.of());
    }
}
