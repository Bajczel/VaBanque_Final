package com.vabanque.engine;

import java.util.List;

/** Board in the import/export JSON format. */
public record BoardDocument(int schemaVersion, String title, String description, List<Round> rounds) {

    public enum RoundType {
        SINGLE,
        DOUBLE,
        FINAL
    }

    public record Round(RoundType type, List<Category> categories) {
    }

    public record Category(String title, List<Question> questions) {
    }

    /** @param alternatives other accepted answers for automatic checking (optional) */
    public record Question(int value, String prompt, String answer, String mediaUrl,
                           List<String> alternatives) {

        public Question {
            alternatives = alternatives == null ? List.of() : List.copyOf(alternatives);
        }
    }
}
