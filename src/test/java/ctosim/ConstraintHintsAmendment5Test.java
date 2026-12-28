package ctosim;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.junit.jupiter.api.Test;

import static ctosim.ConstraintHintsAmendment2Support.hints;
import static ctosim.ConstraintHintsTestSupport.*;
import static ctosim.QuestionKind.TEXT;
import static org.junit.jupiter.api.Assertions.*;

class ConstraintHintsAmendment5Test {
    private static final String FORM_PATTERN = "^[-\\W]+(?:\\W+[-\\W]+){0,199}\\W*$";
    private static final String NEEDS_Z = "^(?=(?:a+){1,32}Z$)";
    private static final String IMPOSSIBLE = NEEDS_Z + "a{64}Y$";

    // Bound a whole public call, including all retries and readability checks.
    // An unguarded Java regex can keep running even after an interrupt.
    private static String draw(AnswerGenerator generator, Question question, Random random)
            throws Exception {
        FutureTask<String> task = new FutureTask<>(() -> generator.generate(question, TODAY, random));
        Thread worker = new Thread(task, "constraint-hints-pattern-draw");
        worker.setDaemon(true);
        worker.start();
        try {
            return task.get(2, TimeUnit.SECONDS);
        } catch (TimeoutException timeout) {
            task.cancel(true);
            throw new AssertionError("Draw exceeded two seconds for " + question.hints().pattern(), timeout);
        }
    }

    private static Question withEmptyFallback(String pattern) {
        return question(TEXT, text(0, 0, pattern));
    }

    @Test
    void theReportedFormPatternProducesANonemptyFullMatchWithinTwoSeconds() throws Exception {
        ConstraintHints extracted = extract("regex(., '" + FORM_PATTERN + "')");
        assertEquals(FORM_PATTERN, extracted.pattern());
        Question field = question(TEXT, extracted);
        AnswerGenerator generator = generator("");
        for (long seed : new long[] {SEED, 0, 1, Long.MAX_VALUE}) {
            String answer = draw(generator, field, new Random(seed));
            // '-' itself is a non-word character. The first run can take the entire
            // answer, so this linear check recognizes exactly the original language.
            assertNotNull(answer);
            assertTrue(answer.matches("\\W+"), "Expected only non-word characters for seed " + seed);
        }
    }

    @Test
    void expensiveFailuresAtRequiredSymbolsDoNotPreventAnEasyReadableReplacement() throws Exception {
        // A late edit in the run of bangs can be rejected only after exploring
        // many partitions. The final position, in contrast, admits A immediately.
        Question field = withEmptyFallback("^(?:!|!!){40,}#[!A]$");
        String answer = draw(generator(""), field, new Random(SEED));
        assertNotNull(answer);
        assertTrue(answer.matches("!{40,}#A"), answer);
    }

    @Test
    void checkingTheInitialDrawIsBoundedEvenWithoutSymbolsOrAssertions() throws Exception {
        // Longer draws may need an exponential search for enough double a's.
        Question field = withEmptyFallback("^(?:a|aa){48}Z$");
        String answer = draw(generator(""), field, new Random(SEED));
        assertNotNull(answer);
        assertTrue(answer.isEmpty() || answer.matches("a{48,96}Z"), answer);
    }

    @Test
    void onlyASlowCheckCouldJustifyChangingTheFirstSymbol() throws Exception {
        // A is mathematically legal, but proving the negative lookahead for A
        // can be prohibitively slow. A quick proof is also a valid outcome.
        Question field = withEmptyFallback("^(?!A(?:a+){1,32}Z$)[!A]a{64}[#7]$");
        AnswerGenerator generator = generator("");
        Random random = new Random(SEED);
        boolean sawAnswer = false;
        for (int i = 0; i < 8; i++) {
            String answer = draw(generator, field, random);
            assertNotNull(answer);
            if (answer.isEmpty()) {
                continue; // All proposals could have started with A and timed out.
            }
            assertTrue(answer.matches("[!A]a{64}7"), answer);
            sawAnswer = true;
        }
        assertTrue(sawAnswer, "A leading ! makes the assertion cheap");
    }

    @Test
    void aSlowInvalidReplacementCannotEscapeThroughTheStrippedPattern() throws Exception {
        // With the assertion removed, A looks like the only readable replacement.
        // The assertion accepts ! immediately and rejects A after a costly search.
        Question field = withEmptyFallback("^(?=(!a+|A(?:a+){1,32}Z)$)[!A]a{64}$");
        AnswerGenerator generator = generator("");
        Random random = new Random(SEED);
        boolean sawAnswer = false;
        for (int i = 0; i < 8; i++) {
            String answer = draw(generator, field, random);
            if (!"".equals(answer)) {
                assertEquals("!" + "a".repeat(64), answer);
                sawAnswer = true;
            }
        }
        assertTrue(sawAnswer, "The fast valid proposal must remain usable");
    }

    @Test
    void repeatedSlowPositiveLookaheadFailuresShareOneDeadlineAndUseLengthHints() throws Exception {
        Question field = question(TEXT, "numbers", true, text(3, 3, IMPOSSIBLE));
        String answer = draw(generator(""), field, new Random(SEED));
        assertNotNull(answer);
        assertTrue(answer.matches("[0-9]{3}"), answer);
    }

    @Test
    void anIndeterminateNegativeLookaheadDoesNotCountAsASuccessfulNegation() throws Exception {
        // If the first branch takes too long, treating just that branch as the
        // entire assertion would miss the second branch, which rules out every Y.
        String pattern = "^(?!(?:(?:a|aa){1,64}Z|a+Y)$)a{64}Y$";
        ConstraintHints constraint = hints().pattern(pattern).prefix("safe").length(4, 4).build();
        assertEquals("safe", draw(generator(""), question(TEXT, constraint), new Random(SEED)));
    }

    @Test
    void aSlowRejectedProposalLeavesRoomForAQuickFullMatchOnRetry() throws Exception {
        // Both endings can be drawn. Z succeeds on the first partition of the
        // a's. For Y every partition fails, and the stripped proposal is invalid.
        Question field = withEmptyFallback(NEEDS_Z + "a{64}[YZ]$");
        AnswerGenerator generator = generator("");
        Random random = new Random(SEED);
        int accepted = 0;
        for (int i = 0; i < 16; i++) {
            String answer = draw(generator, field, random);
            if (!"".equals(answer)) {
                assertEquals("a".repeat(64) + "Z", answer);
                accepted++;
            }
        }
        assertTrue(accepted > 0, "Slow Y checks must not disable the whole pattern");
    }

    @Test
    void evenASatisfiableAssertionCanExhaustTheRetryBudget() throws Exception {
        // Only the all-double partition succeeds when trying the shorter branch
        // first. Accept a proven full match or the distinct ordinary text fallback.
        Question field = question(TEXT, text(null, null, "^(?=(?:a|aa){48}Z$)a{96}Z$"));
        String answer = draw(generator(""), field, new Random(SEED));
        assertNotNull(answer);
        assertTrue(answer.equals("a".repeat(96) + "Z") || answer.matches("answer [1-9][0-9]{0,3}"), answer);
    }

    @Test
    void shortAmbiguousPatternsStillRequireEveryEasyReplacement() throws Exception {
        AnswerGenerator generator = generator("");
        Random random = new Random(SEED);
        Question field = withEmptyFallback("^(?!A(?:a+){1,3}Z$)[!A]a{5}[#7]$");
        for (int i = 0; i < 16; i++) {
            assertEquals("Aaaaaa7", draw(generator, field, random));
        }
    }

    @Test
    void exhaustingASlowPatternDoesNotChangeLaterFastSeededDraws() throws Exception {
        AnswerGenerator used = generator("");
        assertEquals("", draw(used, withEmptyFallback(IMPOSSIBLE), new Random(SEED)));
        assertFastReplay(used, "^[A-Z]{3}-[0-9]{4}$");
        assertFastReplay(used, "^(?![0-9]+$)[A-Z0-9 ]{5,100}$");
    }

    private static void assertFastReplay(AnswerGenerator used, String pattern) throws Exception {
        Question field = question(TEXT, text(2, 2, pattern));
        AnswerGenerator fresh = generator("");
        Set<String> firstDraws = new HashSet<>();
        for (long seed : new long[] {0, SEED, -1, Long.MIN_VALUE, 987654321L}) {
            Random left = new Random(seed);
            Random right = new Random(seed);
            Set<String> sequence = new HashSet<>();
            for (int i = 0; i < 8; i++) {
                String expected = draw(fresh, field, left);
                String actual = draw(used, field, right);
                assertEquals(expected, actual, pattern);
                assertNotNull(actual);
                assertTrue(actual.matches(pattern), pattern);
                sequence.add(actual);
                if (i == 0) {
                    firstDraws.add(actual);
                }
            }
            assertTrue(sequence.size() > 1, "Repeated draws for " + pattern);
            assertEquals(left.nextLong(), right.nextLong(), "Remaining random state for " + pattern);
        }
        assertTrue(firstDraws.size() > 1, "Different seeds for " + pattern);
    }

    @Test
    void quickPatternsWithOneReadableAnswerKeepThatExactAnswer() throws Exception {
        AnswerGenerator generator = generator("");
        Question unicode = withEmptyFallback("^\u03a9\u0667[!A][#7][? ]-$");
        Question singleton = withEmptyFallback("^(?<=^)x(?=$)$");
        Question empty = question(TEXT, text(2, 2, "^$"));
        for (long seed : new long[] {SEED, 1, -1}) {
            Random random = new Random(seed);
            assertEquals("\u03a9\u0667A7 -", draw(generator, unicode, random));
            assertEquals("x", draw(generator, singleton, random));
            assertEquals("", draw(generator, empty, random));
        }
    }
}
