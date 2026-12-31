package ctosim;

import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

abstract class CliStaticReportSupport extends CliCorrectionSupport {
    static final String CORRECTIONS = "ANSWERS THAT DO NOT FOLLOW A CORRECTION: ";
    static final String BLANK = "WHAT ALWAYS STAYS BLANK: ";
    static final String FILTERS = "CHOICE FILTERS ON AN UNKNOWN COLUMN: ";
    static final String UNTRIED = "(not yet tried on SurveyCTO)";
    static final String STAYS = ": its extra instances stay when the count goes down";
    static final String MOVES = ": its answers move to another choice when a choice is unticked";
    static final String GUARD = "    protection, relevance of the repeat: index() <= ";

    static String guidance(Lines lines) {
        String advice = lines.starting("    to correct: ");
        assertFalse(advice.isBlank(), "Expected one line of guidance");
        return advice;
    }

    static void mentions(String text, String pattern) {
        assertTrue(Pattern.compile(pattern, Pattern.CASE_INSENSITIVE).matcher(text).find(),
                () -> "Expected " + pattern + " in advice: " + text);
    }

    static void existingRelevance(Lines lines) {
        String advice = guidance(lines);
        containsWord(advice, "and");
        mentions(advice, "relevan|condition|expression|append|combin|add|join|conjunct");
    }

    static void moveProtection(Lines lines, String field) {
        lines.expect("    protection, one instance for each choice of the list: relevance selected(${" +
                field + "}, <code of the instance>) " + UNTRIED);
        String advice = guidance(lines);
        assertTrue(advice.contains("index()"), advice);
        mentions(advice, "choices?|options?|list|items?|codes?|values?");
        mentions(advice, "\\ball\\b|every|each|whole|entire|full|complete|one per|one for");
        mentions(advice, "only|alone|sole|just|exclusiv|nothing else|independent|fixed|stable|constant");
    }

    static void unknown(Lines lines, String field, String columns, String expression) {
        lines.expect("  " + field + ": " + columns + " cannot be used in a filter and is always blank",
                "    choice filter: " + expression);
        String advice = guidance(lines);
        if (columns.startsWith("value")) {
            mentions(advice, "cop(?:y|ie)|duplicat|replicat|put|transfer|repeat|reproduc|mirror|clone");
            mentions(advice, "column");
            mentions(advice, "filter");
        }
    }

    static void noStaticNotice(Run result, boolean backCheck) {
        assertEquals(backCheck ? 3 : 2, result.out().size(), result.out().toString());
        if (backCheck) assertTrue(result.out().get(2).startsWith("Back-check: "), result.out().toString());
        for (String line : result.out()) {
            for (String title : new String[]{CORRECTIONS, FILTERS, BLANK, CHECK}) {
                assertFalse(line.contains(title.strip()), line);
            }
        }
    }
}
