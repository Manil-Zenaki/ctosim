package ctosim;

import java.util.List;
import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerAmendment26IntegerTest {
    private static final String DRAW = "\"seed\":8765,\"missingRate\":0,\"specialRate\":0";

    @Test
    void oneSidedHintsCanForceExactlyTheLastNineDigitIntegerOnEitherSide() throws Exception {
        var form = form("<positive/><negative/>",
                bind("positive", "int", "constraint=\". &gt; 999999998\"")
                + bind("negative", "long", "constraint=\". &lt; -999999998\""),
                input("positive") + input("negative"));
        var s = walk(form, DRAW);
        assertEquals("999999999", value(s, "positive"));
        assertEquals("-999999999", value(s, "negative"));
        assertEquals(2, s.answered());
        assertEquals(List.of(), s.warnings());
    }

    @Test
    void overlappingRangesDrawFromTheirLegalPortionWithoutClampingToTheEndpoint() throws Exception {
        var form = form("<upper/><lower/>", bind("upper", "int", "") + bind("lower", "int", ""),
                input("upper") + input("lower"));
        var cfg = config(DRAW + """
                ,"integerRange":{"min":999999998,"max":1000000099},
                 "fields":{"lower":{"min":-1000000099,"max":-999999998}}
                """);
        var walker = new FormWalker(form, cfg);
        int high = 0, low = 0;
        int draws = 128;
        for (int i = 1; i <= draws; i++) {
            var s = walker.walk(i);
            int upper = Integer.parseInt(value(s, "upper"));
            int lower = Integer.parseInt(value(s, "lower"));
            assertTrue(upper == 999999998 || upper == 999999999, s.instanceXml());
            assertTrue(lower == -999999998 || lower == -999999999, s.instanceXml());
            if (upper == 999999999) high++;
            if (lower == -999999999) low++;
        }
        assertUniformBin(high, draws, 0.5, "upper endpoint");
        assertUniformBin(low, draws, 0.5, "lower endpoint");
        assertSameSubmission(new FormWalker(form, cfg).walk(1), walker.walk(1));
    }

    private static void unsatisfied(Submission s, boolean atEnd) throws Exception {
        assertEquals("", value(s, "answer"));
        assertWarning(s, "answer", "constraint");
        assertEquals(1, s.unsatisfiedConstraints().size());
        var record = s.unsatisfiedConstraints().get(0);
        assertEquals("answer", record.field());
        assertEquals(atEnd, record.atEndOfForm());
    }

    @Test
    void theFirstTenDigitCandidateCannotSatisfyARequiredInteger() throws Exception {
        var s = walk(single("int", "required=\"true()\" constraint=\". = 1000000000\""), DRAW);
        unsatisfied(s, false);
        assertEquals(". = 1000000000", s.unsatisfiedConstraints().get(0).constraint());
        assertWarning(s, "answer", "required");
        assertEquals(2, s.warnings().size());
        assertEquals(0, s.answered());
        assertElapsed(s, 1);
    }

    @Test
    void negativeTenDigitIntervalsAreImpossibleEvenForAnOptionalLong() throws Exception {
        var s = walk(single("long", "constraint=\". &gt;= -1000000004 and . &lt;= -1000000000\""), DRAW);
        unsatisfied(s, false);
        assertEquals(1, s.warnings().size());
        assertEquals(0, s.answered());
    }

    @Test
    void aLongCannotTakeAnElevenDigitConstraintCandidateEither() throws Exception {
        var s = walk(single("long", "constraint=\". = 10000000000\""), DRAW);
        unsatisfied(s, false);
        assertEquals(0, s.answered());
    }

    @Test
    void rejectedFixedAnswerFallsThroughPastOversizedCandidatesToTheFirstLegalOne() throws Exception {
        // Spec 09 tries equality candidates in source order after the fixed proposals fail.
        var form = single("int", "constraint=\". = 1000000000 or . = -1000000000 or . = 999999999\"");
        var s = fixed(form, "1234567890");
        assertEquals("999999999", value(s, "answer"));
        assertEquals(1, s.answered());
        assertEquals(List.of(), s.warnings());
        assertEquals(List.of(), s.unsatisfiedConstraints());
    }

    @Test
    void finalRevalidationClearsAnAnswerWhenOnlyATenDigitReplacementWouldWork() throws Exception {
        var form = form("<answer>7</answer><later/>",
                bind("answer", "int", "constraint=\". = if(/data/later = 'yes', 1000000000, 7)\"")
                + bind("later", "string", ""), input("answer") + input("later"));
        var s = walk(form, DRAW + ",\"fields\":{\"later\":{\"value\":\"yes\"}}");
        unsatisfied(s, true);
        assertEquals("yes", s.unsatisfiedConstraints().get(0).references().get("later"));
        assertEquals(1, s.answered());
    }

    @Test
    void configuredValuesExpressionsAndEffectiveRulesMaySatisfyTenDigitConstraints() throws Exception {
        var form = form("<literal/><computed/><conditional/>",
                bind("literal", "int", "constraint=\". = 1000000000\"")
                + bind("computed", "int", "constraint=\". = -1000000001\"")
                + bind("conditional", "long", "constraint=\". = 1000000002\""),
                input("literal") + input("computed") + input("conditional"));
        var s = walk(form, DRAW + """
                ,"fields":{
                  "literal":{"value":"1000000000"},
                  "computed":{"expr":"'-1000000001'"},
                  "conditional":{"when":[{"if":"/data/literal = 1000000000","value":"1000000002"}]}
                }
                """);
        assertEquals("1000000000", value(s, "literal"));
        assertEquals("-1000000001", value(s, "computed"));
        assertEquals("1000000002", value(s, "conditional"));
        assertEquals(3, s.answered());
        assertEquals(List.of(), s.warnings());
    }

    @Test
    void configuredRangesWhollyAboveAndBelowThePhoneLimitsArePreserved() throws Exception {
        var form = form("<upper/><lower/>", bind("upper", "int", "") + bind("lower", "int", ""),
                input("upper") + input("lower"));
        var s = walk(form, DRAW + """
                ,"integerRange":{"min":1000000000,"max":1000000003},
                 "fields":{"lower":{"min":-1000000003,"max":-1000000000}}
                """);
        long upper = Long.parseLong(value(s, "upper"));
        long lower = Long.parseLong(value(s, "lower"));
        assertTrue(1000000000L <= upper && upper <= 1000000003L, s.instanceXml());
        assertTrue(-1000000003L <= lower && lower <= -1000000000L, s.instanceXml());
        assertEquals(2, s.answered());
        assertEquals(List.of(), s.warnings());
    }

    @Test
    void theLimitDoesNotDiscardAnIntegerSuppliedByTheForm() throws Exception {
        var s = walk(form("<answer>1234567890</answer>", bind("answer", "int", ""), input("answer")), DRAW);
        assertEquals("1234567890", value(s, "answer"));
        assertEquals(0, s.answered());
        assertEquals(0, seconds(s));
    }

    @Test
    void aDecimalAndAnIntegerValuedChoiceAreNotIntegerInputs() throws Exception {
        var form = form("<amount/><choice/>",
                bind("amount", "decimal", "constraint=\". = 1000000000\"") + bind("choice", "int", ""),
                input("amount") + """
                <select1 ref="/data/choice"><label>Choice</label>
                  <item><label>Only</label><value>1000000000</value></item>
                </select1>
                """);
        var s = walk(form, DRAW);
        assertEquals(1_000_000_000d, Double.parseDouble(value(s, "amount")));
        assertEquals("1000000000", value(s, "choice"));
        assertEquals(2, s.answered());
        assertEquals(List.of(), s.warnings());
    }
}
