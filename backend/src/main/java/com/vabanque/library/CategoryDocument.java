package com.vabanque.library;

import java.util.List;

/**
 * A library category as JSON (API, import/export). Questions are ordered easiest first and have no
 * points: when the category is added to a board, the board's round sets them.
 */
public record CategoryDocument(String title, String description, List<Question> questions) {

    public CategoryDocument {
        questions = questions == null ? List.of() : questions;
    }

    public record Question(String prompt, String answer, String mediaUrl, List<String> alternatives) {

        public Question {
            alternatives = alternatives == null ? List.of() : alternatives;
        }
    }
}
