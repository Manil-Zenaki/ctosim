package ctosim;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static ctosim.AnswerGeneratorRealisticSupport.numericHints;
import static ctosim.AnswerGeneratorSearchSupport.assertLevel;
import static ctosim.AnswerGeneratorSearchSupport.question;
import static ctosim.AnswerGeneratorTestSupport.DRAWS;
import static ctosim.AnswerGeneratorTestSupport.TODAY;
import static ctosim.AnswerGeneratorTestSupport.assertRate;
import static ctosim.AnswerGeneratorTestSupport.assertUniform;
import static ctosim.AnswerGeneratorTestSupport.counts;
import static ctosim.AnswerGeneratorTestSupport.draws;
import static ctosim.AnswerGeneratorTestSupport.generator;
import static ctosim.AnswerGeneratorTestSupport.override;
import static ctosim.ConstraintHintsAmendment2Support.hints;
import static ctosim.QuestionKind.INTEGER;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Spec 05 Amendment 7 and spec 09's choice among satisfiable alternatives. */
class AnswerGeneratorNineDigitAlternativesTest {
    private static final long MIN = -999_999_999L;
    private static final long MAX = 999_999_999L;

    private static ConstraintHints interval(long first, long last) {
        return hints().range(first, last).build();
    }

    private static Question alternatives(ConstraintHints... alternatives) {
        return question(INTEGER, hints().alternatives(alternatives).build());
    }

    @Test
    void specialRateAppliesToSingletonsCreatedByClippingAndIgnoresImpossibleBranches()
            throws ConfigException {
        Question q = alternatives(
                interval(MAX + 1, MAX + 1),
                interval(MAX, MAX + 5),
                interval(12, 13),
                interval(MIN - 5, MIN),
                interval(MIN - 3, MIN - 1));
        var generator = generator("\"specialRate\":0.4");
        Map<String, Integer> frequencies = counts(draws(generator, q, DRAWS));
        assertEquals(4, frequencies.size(), () -> "Observed answers: " + frequencies);
        for (String value : List.of("-999999999", "999999999")) {
            assertRate(frequencies.getOrDefault(value, 0), DRAWS, 0.2, value);
        }
        for (String value : List.of("12", "13")) {
            assertRate(frequencies.getOrDefault(value, 0), DRAWS, 0.3, value);
        }
    }

    @Test
    void impossibleSingletonsLeaveOnlyTheClippedOrdinaryAlternativeEvenAtSpecialRateOne()
            throws ConfigException {
        Question q = alternatives(interval(MAX + 1, MAX + 1), interval(MIN - 6, MIN + 2));
        assertUniform(draws(generator("\"specialRate\":1"), q, 4096),
                List.of("-999999999", "-999999998", "-999999997"));
    }

    @Test
    void impossibleOrdinaryBranchesLeaveOnlyTheSpecialAlternativeEvenAtSpecialRateZero()
            throws ConfigException {
        Question q = alternatives(interval(MAX + 1, MAX + 5),
                numericHints(null, true, (double) MIN, false), interval(42, 42));
        assertUniform(draws(generator("\"specialRate\":0"), q, 256), List.of("42"));
    }

    @Test
    void searchKeepsSurvivorsInBranchOrderWithNoDuplicatesOrFallbackForRejectedBranches()
            throws ConfigException {
        Question q = alternatives(
                interval(MAX + 1, MAX + 2),
                interval(MAX - 1, MAX + 1),
                interval(7, 7),
                numericHints(null, true, (double) MIN, false),
                interval(MIN - 1, MIN + 1),
                interval(MAX, MAX + 9),
                numericHints(MAX - 2.0, true, null, true));
        var levels = generator("\"specialRate\":0").searchValues(q, TODAY);
        assertLevel(List.of("999999998", "999999999", "7", "-999999999", "-999999998", "999999997"),
                levels, 0, 2);
    }

    private static Question allOutside() {
        return alternatives(interval(MIN - 2, MIN - 1),
                interval(MAX + 1, MAX + 1), numericHints(MAX + 1.0, true, null, true));
    }

    @Test
    void noSatisfiableAlternativeFallsBackToTheClippedConfiguredRange() throws ConfigException {
        var generator = override("\"min\":999999998,\"max\":1000000003");
        assertUniform(draws(generator, allOutside(), 4096), List.of("999999998", "999999999"));
    }

    @Test
    void searchWithNoSatisfiableAlternativeUsesTheEntirePreservedOutsideRange() throws ConfigException {
        var generator = override("\"min\":1000000000,\"max\":1000000002");
        assertLevel(List.of("1000000000", "1000000001", "1000000002"),
                generator.searchValues(allOutside(), TODAY), 0, 2);
    }
}
