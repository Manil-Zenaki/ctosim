package ctosim;

import java.util.List;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** CLI Amendment 20. An empty set of reported columns says nothing about membership. */
class CliChoiceMembershipTest extends CliProtectionSupport {
    private static final String ONE = " (1 of 1): 1";
    private static final String CONSENT = "    choice filter: ${consent} = 'yes'";
    private static final String DEFAULT = "    in submission 1, answer café: consent = no";
    private static final String BLOCKED =
            "    choice filter: blocked = ${consent} and string-length(string(now())) >= 0";
    private static final String RANDOM = "    choice filter: random() < 0.5";

    private Run membership() throws Exception {
        return simulateForm("list-membership", 1, null);
    }

    @Test
    void aFieldOnlyFilterCanHideAnExistingDefaultWithoutAnyChoiceDetail() throws Exception {
        Entry e = existingAnswer(membership(), "local", 3, "café");
        assertEquals(List.of(PREFILLED + ONE, CONSENT, DEFAULT), e.details());
        e.protections(MAKE_REQUIRED);
        prefilledAdvice(e);
        stableFilter(e);
    }

    @Test
    void aMatchingLabelAndAnExactValueOnAnotherListDoNotSupplyTheMissingChoice() throws Exception {
        Entry e = missingAnswer(membership(), "imported", 4, "café");
        assertEquals(List.of(PREFILLED + ONE, CONSENT, DEFAULT), e.details());
        e.protections(MAKE_REQUIRED);
        stableFilter(e);
    }

    @Test
    void aLaterAnswerThatHidesTheWholeListCallsForFinalisationAdvice() throws Exception {
        Entry e = existingAnswer(membership(), "early", 5, "café");
        assertEquals(List.of(ERASED + ONE,
                "    choice filter: ${finish} != 'yes'",
                "    in submission 1, answer café: finish = yes"), e.details());
        e.protections(MAKE_REQUIRED);
        finalisationAdvice(e);
        stableFilter(e);
    }

    @Test
    void aChoiceReaderWithAStaleCalculationNeedsOrderAdviceAndKeepsItsReaderLine() throws Exception {
        Entry e = existingAnswer(membership(), "pick", 8, "plum");
        assertEquals(List.of(ORDER + ONE,
                "    choice filter: ${pick} != 'plum' or ${mirror} = 'plum'",
                "    in submission 1, answer plum: pick = plum; mirror = old",
                "    choices read again by: caption, row 10"), e.details());
        e.protections();
        mentions(e, "order|calculat|recomput|choice-name|caption|before|timing");
        stableFilter(e);
    }

    @Test
    void anExistingFirstLossKeepsItsBlankColumnAndProtectionDespiteALaterMissingValue() throws Exception {
        Entry e = existingAnswer(membership(), "basket", 6, "café");
        assertEquals(List.of(PREFILLED + ONE, BLOCKED,
                "    in submission 1, answer keep café ghost: consent = no",
                "    choice café: blocked = (blank)"), e.details());
        e.protections(FILL + "blocked of choice café", MAKE_REQUIRED);
        prefilledAdvice(e);
        changingFilter(e);
    }

    @Test
    void aMissingFirstLossGetsBothCorrectionsAndNoColumnFromTheNextLoss() throws Exception {
        Entry e = missingAnswer(membership(), "reverse", 7, "ghost");
        assertEquals(List.of(PREFILLED + ONE, BLOCKED,
                "    in submission 1, answer keep ghost café: consent = no"), e.details());
        e.protections(MAKE_REQUIRED);
        changingFilter(e);
    }

    @Test
    void aRandomFilterCanLoseTheSameChoiceOnEntryAndAtFinalisation() throws Exception {
        // A draw on entry rejects half the defaults. A second draw loses half the survivors.
        // Exercise both lists without depending on any particular sequence of draws.
        Entry e = existingAnswer(simulateForm("random-membership", 96, null), "existing", 2, "pear");
        assertTrue(e.details().get(0).startsWith(ERASED + " ("), e.details().toString());
        assertTrue(e.details().get(1).startsWith(PREFILLED + " ("), e.details().toString());
        assertEquals(RANDOM, e.details().get(2));
        noChoiceLine(e);
        e.protections(MAKE_REQUIRED);
        finalisationAdvice(e);
        changingFilter(e);
    }

    @Test
    void anAbsentDefaultOnARandomListNeedsBothAddAndOnceAdvice() throws Exception {
        Entry e = missingAnswer(simulateForm("random-membership", 1, null), "obsolete", 3, "peach");
        assertEquals(PREFILLED + ONE, e.details().get(0));
        assertEquals(RANDOM, e.details().get(1));
        noChoiceLine(e);
        e.protections(MAKE_REQUIRED);
        changingFilter(e);
    }

    private static Entry answer(Run run, String field, int row, String value) {
        Entry e = entry(run, LOST, field);
        assertEquals("  " + field + ", row " + row + ": " + value + " is not always offered", e.heading());
        containsWord(e.advice(), field);
        return e;
    }

    private static void noChoiceLine(Entry e) {
        assertFalse(e.details().stream().anyMatch(line ->
                line.startsWith("    choice ") && !line.startsWith("    choice filter: ")),
                e.details().toString());
    }

    // Advice is free prose. Look for its subjects independently of sentence order.
    private static final String ABSENCE = "\\b(?:no (?:such |matching )?(?:choice|option|row|entry|value)"
            + "|lack\\w*|absent|missing (?:from|choice|value)|unknown (?:choice|value)|does not exist|not found"
            + "|not (?:a |an )?(?:choice|option|member|listed)"
            + "|not (?:in|on|among|part of) (?:the |its |this )?(?:choice list|list|choices)"
            + "|(?:does not|doesn['’]t) (?:have|contain|include|list))\\b";
    private static final String ADD = "\\b(?:add|insert|append|create|restore|put back)\\b";
    private static final String ONCE = "\\bonce\\s*\\(";

    private static Entry missingAnswer(Run run, String field, int row, String value) {
        Entry e = answer(run, field, row, value);
        containsWord(e.advice(), value);
        mentions(e, "list|choices?|options?|row");
        mentions(e, ABSENCE);
        mentions(e, ADD);
        return e;
    }

    private static Entry existingAnswer(Run run, String field, int row, String value) {
        Entry e = answer(run, field, row, value);
        assertFalse(matches(e, ABSENCE), "Already on the list: " + e.advice());
        assertFalse(matches(e, ADD + "\\s+(?:(?:a|an|the|this|that|new|missing)\\s+)*"
                + "(?:choice(?! filter)|option|row|it|value|['\"‘“]?" + Pattern.quote(value) + ")\\b"),
                e.advice());
        return e;
    }

    private static void prefilledAdvice(Entry e) {
        mentions(e, "pre[- ]?(?:fill|set|populat|load)|default|initial|starting|already filled");
    }

    private static void finalisationAdvice(Entry e) {
        mentions(e, "finali[sz]|submit|end of|later|eras|clear|remov|lost|lose|still offered|stay offered");
    }

    private static void stableFilter(Entry e) {
        assertFalse(matches(e, ONCE), e.advice());
    }

    private static void changingFilter(Entry e) {
        mentions(e, ONCE);
        mentions(e, "calculat|comput");
        mentions(e, "filter");
        mentions(e, "\\b(?:us(?:e|ing)|refer\\w*|read|apply|replace|substitute|point|base|put)\\b");
    }

    private static boolean matches(Entry e, String pattern) {
        return Pattern.compile(pattern, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CHARACTER_CLASS)
                .matcher(e.advice()).find();
    }

    private static void mentions(Entry e, String pattern) {
        assertTrue(matches(e, pattern), () -> "Expected " + pattern + " in " + e.advice());
    }
}
