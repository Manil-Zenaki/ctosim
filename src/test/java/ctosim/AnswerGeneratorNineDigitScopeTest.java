package ctosim;

import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import static ctosim.AnswerGeneratorRealisticSupport.distribution;
import static ctosim.AnswerGeneratorRealisticSupport.field;
import static ctosim.AnswerGeneratorSearchSupport.assertLevel;
import static ctosim.AnswerGeneratorSearchSupport.question;
import static ctosim.AnswerGeneratorTestSupport.SEED;
import static ctosim.AnswerGeneratorTestSupport.TODAY;
import static ctosim.AnswerGeneratorTestSupport.assertUniform;
import static ctosim.AnswerGeneratorTestSupport.draws;
import static ctosim.AnswerGeneratorTestSupport.generator;
import static ctosim.AnswerGeneratorTestSupport.override;
import static ctosim.ConstraintHintsAmendment2Support.hints;
import static ctosim.QuestionKind.*;
import static org.junit.jupiter.api.Assertions.*;

/** Which numeric-looking answers are subject to spec 05 Amendment 7? */
class AnswerGeneratorNineDigitScopeTest {
    @Test
    void configuredFixedIntegerWinsEvenOverConflictingLegalHints() throws ConfigException {
        var generator = override("\"value\":1000000000");
        Question q = question(INTEGER, hints().range(2, 3).build());
        assertEquals("1000000000", generator.generate(q, TODAY, new Random(SEED)));
    }

    @Test
    void explicitFixedOverridePreservesTheEntireNegativeValue() throws ConfigException {
        var generator = override("\"min\":-1000000001,\"max\":-999999999");
        FieldOverride fixed = field("\"value\":\"-1000000000\"");
        assertEquals("-1000000000", generator.generate(question(INTEGER), TODAY, new Random(SEED), fixed));
    }

    @Test
    void searchIgnoresTheFixedValueAndClipsTheGlobalRange() throws ConfigException {
        var generator = generator("\"integerRange\":{\"min\":999999998,\"max\":1000000002},"
                + "\"fields\":{\"answer\":{\"value\":1000000001}}");
        assertLevel(List.of("999999998", "999999999"), generator.searchValues(question(INTEGER), TODAY), 0, 2);
    }

    @Test
    void integerNormalMeanIsMovedToTheClippedLowerEndpoint() throws ConfigException {
        var generator = override("\"min\":-1000000010,\"max\":-999999996,"
                + distribution("normal", -1_000_000_005, 0));
        assertEquals("-999999999", generator.generate(question(INTEGER), TODAY, new Random(SEED)));
    }

    @Test
    void explicitLognormalMeanIsMovedToTheClippedHintEndpoint() throws ConfigException {
        var generator = generator("");
        Question q = question(INTEGER, hints().range(999_999_996, 1_000_000_010).build());
        FieldOverride replacement = field(distribution("lognormal", 1_000_000_005, 0));
        assertEquals("999999999", generator.generate(q, TODAY, new Random(SEED), replacement));
    }

    @Test
    void integerDistributionKeepsItsMeanInsideAWhollyOutsideRange() throws ConfigException {
        var generator = override("\"min\":1000000000,\"max\":1000000010,"
                + distribution("normal", 1_000_000_005, 0));
        assertEquals("1000000005", generator.generate(question(INTEGER), TODAY, new Random(SEED)));
    }

    @Test
    void decimalCanFollowAnEntirelyTenDigitHintOutsideTheDefaultRange() throws ConfigException {
        Question q = question(DECIMAL, hints().range(-1_000_000_000.25, -1_000_000_000.25).build());
        assertEquals("-1000000000.25", generator("").generate(q, TODAY, new Random(SEED)));
    }

    @Test
    void decimalSearchIncludesIntegersAndAFractionalEndBeyondNineDigits() throws ConfigException {
        var generator = generator("\"decimalRange\":{\"min\":999999998,\"max\":1000000000.25}");
        Question q = question(DECIMAL, hints().range(999_999_999, 1_000_000_001).build());
        assertLevel(List.of("999999999", "1000000000", "1000000000.25"),
                generator.searchValues(q, TODAY), 0, 2);
    }

    @Test
    void numbersDecimalTextKeepsThePortionOfItsRangeAboveNineDigits() throws ConfigException {
        var generator = override("\"min\":999999998,\"max\":1000000002,"
                + distribution("normal", 1_000_000_001.5, 0));
        Question q = new Question("answer", TEXT, List.of(), "numbers_decimal", true);
        assertEquals("1000000001.5", generator.generate(q, TODAY, new Random(SEED)));
    }

    @Test
    void numericTextWithTenDigitLengthHintsStillHasTenDigits() throws ConfigException {
        Question q = new Question("answer", TEXT, List.of(), "numbers", true, hints().length(10, 10).build());
        for (String answer : draws(generator(""), q, 64)) {
            assertTrue(answer.matches("[0-9]{10}"), answer);
        }
    }

    @Test
    void textOverrideKeepsTenDigitCodesAndLeadingZeros() throws ConfigException {
        var generator = override("\"texts\":[\"1000000000\",\"0123456789\"]");
        Question q = new Question("answer", TEXT, List.of(), "numbers_decimal", true);
        assertUniform(draws(generator, q, 4096), List.of("1000000000", "0123456789"));
    }

    @Test
    void textSearchRetainsTenDigitHintCandidatesVerbatim() throws ConfigException {
        Question q = question(TEXT, hints().candidates("1000000000", "-1000000000").build());
        assertLevel(List.of("1000000000", "-1000000000"), generator("").searchValues(q, TODAY), 0, 2);
    }

    @Test
    void numericChoiceCodesRemainAvailableForSelectionAndSearch() throws ConfigException {
        var generator = generator("");
        Question q = new Question("answer", SELECT_ONE, List.of("1000000000"), "", true);
        assertEquals("1000000000", generator.generate(q, TODAY, new Random(SEED)));
        assertLevel(List.of("1000000000"), generator.searchValues(q, TODAY), 0, 1);
    }
}
