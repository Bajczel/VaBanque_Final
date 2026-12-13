package com.vabanque.engine;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AnswerMatcherTest {

    @ParameterizedTest(name = "\"{0}\" vs \"{1}\" → {2}")
    @CsvSource(delimiter = '|', value = {
            "wisła           | Wisła              | true",
            "WISLA           | Wisła              | true",
            "  Wisła.        | Wisła              | true",
            "wisla           | Odra               | false",
            "w Paryżu        | W Paryżu           | true",   // leading preposition
            "Paryż           | w Paryż            | true",
            "Paryż           | W Paryżu           | false",  // other word form, no typo tolerance
            "Śniardwy        | Śniardwy           | true",
            "sniardwy        | Śniardwy           | true",   // without Polish diacritics
            "Zamosc          | Zamość             | true",
            "LODZ            | Łódź               | true",
            "sniardwi        | Śniardwy           | false",  // typo
            "Skłodowska      | Skłodowska-Curie   | false",
            "Henryk Sienkiwicz | Henryk Sienkiewicz | false", // typo in a long answer
            "Austria         | Australia          | false",  // similar names are different answers
            "Litwa           | Łotwa              | false",
            "Irlandia        | Islandia           | false",
            "1410            | 1410               | true",
            "1411            | 1410               | false",  // numbers must be exact
            "966 r.          | 966                | true",   // only digits count
            "42,195          | 42,195 km          | true",
            "42              | 42,195 km          | false",
            "osiem           | 8                  | false",
            "Au              | Au                 | true",
            "Ag              | Au                 | false",
            "„Ida”           | „Ida”              | true",
            "Ida             | „Ida”              | true",
            "''              | Wisła              | false",
    })
    void matchesNormalisedAnswers(String given, String expected, boolean result) {
        assertThat(AnswerMatcher.matches(given, expected, List.of())).isEqualTo(result);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Sobieski     | true",
            "jan sobieski | true",
            "Batory       | false",
    })
    void acceptsAlternatives(String given, boolean result) {
        assertThat(AnswerMatcher.matches(given, "Jan III Sobieski", List.of("Sobieski", "Jan Sobieski")))
                .isEqualTo(result);
    }
}
