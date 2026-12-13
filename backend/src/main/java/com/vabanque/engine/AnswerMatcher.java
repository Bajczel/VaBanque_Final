package com.vabanque.engine;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Automatic answer checking. Both sides are normalised (case, Polish diacritics, punctuation,
 * leading prepositions such as "w"/"ze") and must then be equal, so "Zamosc" passes for "Zamość"
 * but typos and other word forms do not. For answers with digits only the digit sequence is
 * compared, exactly — otherwise "1411" would pass for "1410".
 *
 * <p>The edit-distance tolerance for typos is switched off (commented out below): it also accepted
 * different answers such as "Austria" for "Australia" or "Litwa" for "Łotwa".
 */
public final class AnswerMatcher {

    public static final int MAX_ANSWER_LENGTH = 100;

    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern NOT_ALNUM = Pattern.compile("[^\\p{L}\\p{N} ]+");
    private static final Pattern SPACES = Pattern.compile("\\s+");
    private static final Pattern DIGIT = Pattern.compile("\\d");
    private static final Pattern NON_DIGIT = Pattern.compile("\\D+");
    private static final Set<String> LEADING_WORDS = Set.of("w", "we", "z", "ze", "na", "do", "to");

    private AnswerMatcher() {
    }

    public static boolean matches(String given, String expected, List<String> alternatives) {
        String answer = normalize(given);
        if (answer.isEmpty()) {
            return false;
        }
        if (matchesOne(answer, normalize(expected))) {
            return true;
        }
        return alternatives.stream().anyMatch(alt -> matchesOne(answer, normalize(alt)));
    }

    static String normalize(String text) {
        if (text == null) {
            return "";
        }
        String s = text.toLowerCase(Locale.ROOT).replace('ł', 'l');
        s = MARKS.matcher(Normalizer.normalize(s, Normalizer.Form.NFD)).replaceAll("");
        s = NOT_ALNUM.matcher(s).replaceAll("");
        s = SPACES.matcher(s).replaceAll(" ").strip();
        int space = s.indexOf(' ');
        if (space > 0 && LEADING_WORDS.contains(s.substring(0, space))) {
            s = s.substring(space + 1);
        }
        return s;
    }

    private static boolean matchesOne(String answer, String expected) {
        if (expected.isEmpty()) {
            return false;
        }
        if (answer.equals(expected)) {
            return true;
        }
        if (DIGIT.matcher(expected).find() || DIGIT.matcher(answer).find()) {
            // Numeric answers: only the digits count ("966 r." = "966", "42,195" = "42,195 km").
            return digits(answer).equals(digits(expected));
        }
        // Typo tolerance switched off: only the normalised texts must be equal (checked above).
        // return levenshtein(answer, expected) <= tolerance(expected.length());
        return false;
    }

    private static String digits(String s) {
        return NON_DIGIT.matcher(s).replaceAll("");
    }

    // Typo tolerance (switched off, see matchesOne): short words exact, longer ones one or two edits.
    // private static int tolerance(int length) {
    //     if (length <= 4) {
    //         return 0;
    //     }
    //     return length <= 8 ? 1 : 2;
    // }

    // private static int levenshtein(String a, String b) {
    //     int[] previous = new int[b.length() + 1];
    //     int[] current = new int[b.length() + 1];
    //     for (int j = 0; j <= b.length(); j++) {
    //         previous[j] = j;
    //     }
    //     for (int i = 1; i <= a.length(); i++) {
    //         current[0] = i;
    //         for (int j = 1; j <= b.length(); j++) {
    //             int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
    //             current[j] = Math.min(Math.min(current[j - 1] + 1, previous[j] + 1), previous[j - 1] + cost);
    //         }
    //         int[] swap = previous;
    //         previous = current;
    //         current = swap;
    //     }
    //     return previous[b.length()];
    // }
}
