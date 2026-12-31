package ctosim;

import java.util.List;
import org.junit.jupiter.api.Test;

import static ctosim.FieldworkAmendment8Support.*;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerAmendment26IntegerChangesTest {
    // A repair can copy referenced values that are far outside the ordinary drawing range.
    private static Submission repair(String relevance) throws Exception {
        var form = form("<amount>7</amount><large/><edge/><check/>",
                bind("amount", "int", "")
                + bind("large", "int", "calculate=\"1000000000\"")
                + bind("edge", "int", "calculate=\"999999999\"")
                + bind("check", "string", "readonly=\"true()\" required=\"true()\" relevant=\"" + relevance + "\""),
                input("amount") + input("check"));
        return walk(form, """
                "seed":619,"missingRate":0,"repairs":[{"blocker":"check","fix":["amount"]}]
                """);
    }

    @Test
    void repairCannotCopyATenDigitValueEvenWhenThatWouldRemoveTheBlock() throws Exception {
        var s = repair("/data/amount != /data/large");
        assertEquals("7", value(s, "amount"));
        assertEquals(List.of(), s.repairs());
        assertEquals(1, s.blockingNotes().size());
        assertEquals("check", s.blockingNotes().get(0).field());
    }

    @Test
    void repairKeepsLookingForAnAllowedReferencedValue() throws Exception {
        var s = repair("/data/amount != /data/large and /data/amount != /data/edge");
        assertEquals("999999999", value(s, "amount"));
        assertEquals(1, s.repairs().size());
        assertEquals("999999999", s.repairs().get(0).after());
        assertEquals(List.of(), s.blockingNotes());
    }

    private static LoadedForm correctable() throws Exception {
        return clockForm("<amount>999999999</amount><other/>",
                bind("amount", "int", "constraint=\". = 999999999 or . = 1000000000\"")
                + bind("other", "string", ""), input("amount") + input("other"));
    }

    @Test
    void aDrawnCorrectionWithOnlyAnOversizedAlternativeFailsWithoutReopening() throws Exception {
        var pair = oneRow(correctable(), "", change("amount", null));
        unchangedExceptWarnings(pair.original(), pair.result());
        assertEquals("999999999", value(pair.result(), "amount"));
        assertWarning(pair.result(), "amount");
    }

    @Test
    void aCorrectionValueGivenByTheUserMayBeTenDigits() throws Exception {
        var pair = oneRow(correctable(), "", change("amount", "1000000000"));
        assertEquals("999999999", value(pair.original(), "amount"));
        assertEquals("1000000000", value(pair.result(), "amount"));
        assertEquals(List.of(), pair.result().warnings());
    }

    @Test
    void aQuestionMadeRelevantByCorrectionCannotBeAnsweredWithATenDigitCandidate() throws Exception {
        var form = clockForm("<show/><answer/>",
                bind("show", "string", "") + bind("answer", "int",
                        "relevant=\"/data/show = 'yes'\" constraint=\". = -1000000000\""),
                input("show") + input("answer"));
        var pair = oneRow(form, "\"fields\":{\"show\":{\"value\":\"no\"}}", change("show", "yes"));
        assertEquals(0, count(pair.original(), "answer"));
        var s = pair.result();
        assertEquals("yes", value(s, "show"));
        assertEquals(1, count(s, "answer"));
        assertEquals("", value(s, "answer"));
        assertWarning(s, "answer", "constraint");
        assertEquals(1, s.unsatisfiedConstraints().size());
        assertEquals("answer", s.unsatisfiedConstraints().get(0).field());
    }

    private static InjectedProblemsTestSupport.Run outliers(String constraint, int min, int max,
                                                            boolean alternative) throws Exception {
        var form = InjectedProblemsTestSupport.fixture("<edge/>" + (alternative ? "<ordinary/>" : ""),
                bind("edge", "int", "constraint=\"" + constraint + "\"")
                + (alternative ? bind("ordinary", "int", "") : ""),
                input("edge") + (alternative ? input("ordinary") : ""));
        var cfg = config8(alternative ? 12 : 1, 1,
                "\"fields\":{\"edge\":{\"min\":" + min + ",\"max\":" + max + "}}")
                .withProblems(new ProblemRates(0, 0, 0, 0, 0, 0, 0, 1, List.of()));
        return InjectedProblemsTestSupport.run(form, cfg);
    }

    @Test
    void anOutlierCannotCrossEitherLimitEvenWhenTheEngineWouldAcceptIt() throws Exception {
        // Width 90 puts each fence 90 from the midpoint. The constraint
        // excludes the inward interval, and the outward one is entirely ten digits.
        for (var run : List.of(
                outliers(". &gt;= 999999900", 999999900, 999999990, false),
                outliers(". &lt;= -999999900", -999999990, -999999900, false))) {
            var s = run.submissions().get(0);
            assertEquals(value(run.clean(1), "edge"), value(s, "edge"));
            assertEquals(List.of(), run.plan().problems());
            assertEquals(1, run.plan().warnings().size());
            assertTrue(run.plan().warnings().get(0).contains("1"));
        }
    }

    @Test
    void theLastNineDigitIntegerCanStillBeInjectedWhenItIsTheOnlyLegalOutlier() throws Exception {
        // The upper fence is 999999899 + 100 = 999999999. Every larger value has ten digits.
        var run = outliers(". &gt;= 999999849", 999999849, 999999949, false);
        assertEquals(1, run.plan().problems().size());
        var problem = run.plan().problems().get(0);
        assertEquals("outlier", problem.problem());
        assertEquals("999999999", problem.value());
        assertEquals("999999999", value(run.target(problem), "edge"));
    }

    @Test
    void outlierInjectionCanStillUseAnotherEligibleQuestion() throws Exception {
        var run = outliers(". &gt;= 999999900", 999999900, 999999990, true);
        assertEquals(12, run.plan().problems().size());
        for (var problem : run.plan().problems()) {
            assertEquals("outlier", problem.problem());
            assertEquals("ordinary", problem.field());
            assertEquals(problem.value(), value(run.target(problem), "ordinary"));
            long edge = Long.parseLong(value(run.target(problem), "edge"));
            assertTrue(edge >= 999999900 && edge <= 999999990);
        }
    }
}
