package ctosim;

import java.util.List;
import java.util.Random;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import static ctosim.AnswerGeneratorRealisticSupport.field;
import static ctosim.AnswerGeneratorRealisticSupport.numericHints;
import static ctosim.AnswerGeneratorSearchSupport.assertLevel;
import static ctosim.AnswerGeneratorSearchSupport.integers;
import static ctosim.AnswerGeneratorSearchSupport.question;
import static ctosim.AnswerGeneratorTestSupport.DRAWS;
import static ctosim.AnswerGeneratorTestSupport.SEED;
import static ctosim.AnswerGeneratorTestSupport.TODAY;
import static ctosim.AnswerGeneratorTestSupport.assertRate;
import static ctosim.AnswerGeneratorTestSupport.assertUniform;
import static ctosim.AnswerGeneratorTestSupport.draws;
import static ctosim.AnswerGeneratorTestSupport.generator;
import static ctosim.AnswerGeneratorTestSupport.override;
import static ctosim.ConstraintHintsAmendment2Support.hints;
import static ctosim.QuestionKind.INTEGER;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.params.provider.Arguments.arguments;

/** Spec 05 Amendment 7, with the drawing range precedence of spec 09. */
class AnswerGeneratorNineDigitRangeTest {
    private static final long MIN = -999_999_999L;
    private static final long MAX = 999_999_999L;

    private static String bounds(long low, long high) {
        return "\"min\":" + low + ",\"max\":" + high;
    }

    private static String range(long low, long high) {
        return "\"integerRange\":{" + bounds(low, high) + "}";
    }

    private static String fieldRange(long low, long high) {
        return "\"fields\":{\"answer\":{" + bounds(low, high) + "}}";
    }

    private static ConstraintHints lower(double value) {
        return numericHints(value, true, null, true);
    }

    private static ConstraintHints upper(double value) {
        return numericHints(null, true, value, true);
    }

    private static ConstraintHints between(double low, double high) {
        return hints().range(low, high).build();
    }

    // Expected endpoints are specified independently of the generator and search.
    static Stream<Arguments> smallRanges() {
        ConstraintHints none = ConstraintHints.none();
        String small = range(7, 11);
        return Stream.of(
                arguments("global range crosses the positive limit",
                        range(MAX - 2, MAX + 3), none, MAX - 2, MAX),
                arguments("global range crosses the negative limit",
                        range(MIN - 3, MIN + 2), none, MIN, MIN + 2),
                arguments("field range touches the positive limit",
                        fieldRange(MAX, MAX + 9), none, MAX, MAX),
                arguments("field range touches the negative limit",
                        fieldRange(MIN - 9, MIN), none, MIN, MIN),
                arguments("fractional field endpoints leave two legal integers",
                        "\"fields\":{\"answer\":{\"min\":999999997.5,\"max\":1000000000.5}}",
                        none, MAX - 1, MAX),
                arguments("entire global range is one digit too long",
                        range(MAX + 1, MAX + 3), none, MAX + 1, MAX + 3),
                arguments("entire negative field range is one digit too long",
                        fieldRange(MIN - 3, MIN - 1), none, MIN - 3, MIN - 1),
                arguments("preserved range can exceed signed int capacity",
                        range(3_000_000_000L, 3_000_000_002L), none, 3_000_000_000L, 3_000_000_002L),

                arguments("both R and H cross the upper edge and intersect",
                        range(MAX - 5, MAX + 3), between(MAX - 1, MAX + 1), MAX - 1, MAX),
                arguments("intersection retains the tighter field endpoint",
                        fieldRange(MIN - 3, MIN + 1), between(MIN - 5, MIN + 4), MIN, MIN + 1),
                arguments("two-sided H disjoint from R retains its legal positive tail",
                        small, between(MAX - 2, MAX + 7), MAX - 2, MAX),
                arguments("two-sided H disjoint from R retains its legal negative tail",
                        small, between(MIN - 7, MIN + 2), MIN, MIN + 2),
                arguments("inclusive H touches only the positive endpoint",
                        small, between(MAX, MAX + 1), MAX, MAX),
                arguments("exclusive H allows the negative endpoint only",
                        small, numericHints(MIN - 2.0, false, MIN + 1.0, false), MIN, MIN),
                arguments("empty positive equality falls back to R",
                        small, between(MAX + 1, MAX + 1), 7L, 11L),
                arguments("empty negative interval falls back to clipped R",
                        range(MAX - 1, MAX + 1), between(MIN - 5, MIN - 1), MAX - 1, MAX),
                arguments("fractional lower bound rounds past the last integer",
                        small, between(MAX + 0.25, MAX + 3), 7L, 11L),
                arguments("empty H cannot narrow even a preserved outside range",
                        range(MIN - 4, MIN - 1), between(MIN - 2, MIN - 1), MIN - 4, MIN - 1),
                arguments("clip H before intersecting with preserved outside R",
                        range(MAX + 1, MAX + 3), between(MAX - 1, MAX + 2), MAX - 1, MAX),

                arguments("lower-only translated interval stops at the upper limit",
                        small, lower(MAX - 2), MAX - 2, MAX),
                arguments("upper-only translated interval stops at the lower limit",
                        small, upper(MIN + 2), MIN, MIN + 2),
                arguments("inclusive lower bound at the upper limit permits one integer",
                        small, lower(MAX), MAX, MAX),
                arguments("inclusive upper bound at the lower limit permits one integer",
                        small, upper(MIN), MIN, MIN),
                arguments("strictly above the upper limit leaves no hint",
                        small, numericHints((double) MAX, false, null, true), 7L, 11L),
                arguments("strictly below the lower limit leaves no hint",
                        small, numericHints(null, true, (double) MIN, false), 7L, 11L),
                arguments("lower bound below the limit still admits legal negative values",
                        range(MIN - 4, MIN + 2), lower(MIN - 2), MIN, MIN + 2),
                arguments("upper bound above the limit still admits legal positive values",
                        range(MAX - 2, MAX + 4), upper(MAX + 2), MAX - 2, MAX),
                arguments("lower-only translation uses the width after clipping R",
                        range(MIN - 9, MIN + 2), lower(20), 20L, 22L),
                arguments("upper-only translation uses the width after clipping R",
                        fieldRange(MAX - 3, MAX + 8), upper(-20), -23L, -20L),
                arguments("a single bound still intersects R before translation",
                        range(MAX - 4, MAX + 2), lower(MAX - 1), MAX - 1, MAX),
                arguments("preserved R cannot intersect the illegal part of a lower-only hint",
                        range(MAX + 1, MAX + 3), lower(20), 20L, 22L)
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("smallRanges")
    void drawsUniformlyFromTheEffectiveIntegers(String scenario, String json, ConstraintHints h,
                                               long first, long last) throws ConfigException {
        List<String> answers = draws(generator(json), question(INTEGER, h), 4096);
        assertUniform(answers, integers(first, last));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("smallRanges")
    void firstSearchLevelEnumeratesTheEffectiveIntegers(String scenario, String json, ConstraintHints h,
                                                       long first, long last) throws ConfigException {
        var levels = generator(json).searchValues(question(INTEGER, h), TODAY);
        assertLevel(integers(first, last), levels, 0, 2);
    }

    @Test
    void entirelyOutsideRangeWithNoIntegerStillRoundsItsMinimum() throws ConfigException {
        var generator = override("\"min\":999999999.6,\"max\":999999999.8");
        assertEquals("1000000000", generator.generate(question(INTEGER), TODAY, new Random(SEED)));
    }

    @Test
    void explicitOverrideClipsItsOwnRangeAndNullRevertsToTheClippedGlobalRange() throws ConfigException {
        AnswerGenerator generator = generator(range(MAX - 1, MAX + 2) + "," + fieldRange(7, 11));
        Question q = question(INTEGER);
        FieldOverride replacement = field(bounds(MIN - 2, MIN + 1));
        assertUniform(AnswerGeneratorRealisticSupport.draws(generator, q, replacement, new Random(SEED), 4096),
                integers(MIN, MIN + 1));
        assertUniform(AnswerGeneratorRealisticSupport.draws(generator, q, null, new Random(SEED), 4096),
                integers(MAX - 1, MAX));
    }

    @Test
    void clippingBothEndsDrawsAcrossTheWholeLegalIntervalWithoutPilingUpAtTheLimits()
            throws ConfigException {
        AnswerGenerator generator = generator(range(-4_000_000_000L, 4_000_000_000L));
        List<String> samples = draws(generator, question(INTEGER), DRAWS);
        int[] buckets = new int[4];
        for (String sample : samples) {
            long value = Long.parseLong(sample);
            assertTrue(value >= MIN && value <= MAX, sample);
            buckets[(int) ((value - MIN) / 500_000_000L)]++;
        }
        for (int i = 0; i < buckets.length; i++) {
            assertRate(buckets[i], DRAWS, 0.25, "quarter " + i);
        }
    }

    @Test
    void wideHintsAreClippedBeforeSearchSamplesTheIntervalAndTheFallbackIsUnchanged()
            throws ConfigException {
        Question q = question(INTEGER, between(-4_000_000_000L, 4_000_000_000L));
        var levels = generator(range(-2_000_000_000L, 2_000_000_000L)).searchValues(q, TODAY);
        assertLevel(integers(-10_000, 10_000), levels, 1, 2);
        List<String> first = levels.get(0);
        assertEquals(10_001, first.size());
        for (int i = 0; i <= 10_000; i++) {
            // Compare in ten-thousandths so either rounding direction at a tie is valid.
            long ideal = MIN * 10_000 + i * (MAX - MIN);
            long actual = Long.parseLong(first.get(i)) * 10_000;
            assertTrue(Math.abs(actual - ideal) <= 5_000, "search position " + i);
        }
    }

    @Test
    void ignoredOutOfBoundsHintsUseTheSameRandomStreamAsNoHints() throws ConfigException {
        String json = range(MAX - 12, MAX + 8);
        Question ignored = question(INTEGER, lower(MAX + 1));
        List<String> baseline = draws(generator(json), question(INTEGER), 128);
        assertEquals(baseline, draws(generator(json), ignored, 128));
        assertNotEquals(baseline, draws(generator(json), ignored, TODAY, new Random(SEED + 1), 128));
    }
}
