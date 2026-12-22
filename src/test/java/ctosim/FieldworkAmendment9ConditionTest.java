package ctosim;

import java.util.List;

import org.junit.jupiter.api.Test;

import static ctosim.FieldworkAmendment8Support.*;
import static ctosim.FieldworkAmendment9Support.*;
import static ctosim.FieldworkTestSupport.*;
import static ctosim.FormWalkerTestSupport.assertWarning;
import static ctosim.FormWalkerTestSupport.value;
import static org.junit.jupiter.api.Assertions.*;

class FieldworkAmendment9ConditionTest {
    @Test
    void xpathBooleanTreatsANonemptyStringAsTrueAndZeroAsFalse() throws Exception {
        var run = jobsWith(when("region", "'false'"), when("marker", "0"));
        assertEquals("fixed", value(run.result(), "region"));
        assertEquals(answers(run.original(), "marker"), answers(run.result(), "marker"));
        assertEquals(List.of(), run.result().warnings());
        oneMissReport(run.plan(), "marker", 1);
    }

    @Test
    void anEmptyStringIsFalseAndAnAbsentProfileIsTheEmptyString() throws Exception {
        var run = jobsWith(when("region", "profile() = ''"), when("job_code", "''"));
        assertEquals("fixed", value(run.result(), "region"));
        assertEquals(answers(run.original(), "job_code"), answers(run.result(), "job_code"));
        oneMissReport(run.plan(), "job_code", 1);
    }

    @Test
    void theCurrentNodeAndFieldReferencesResolveWithinEachJob() throws Exception {
        var run = jobsWith(when("job_code",
                ". = 'c3' and ${job_code} = 'c3' and ${marker} = 'm3' and ${region} = 'Nord'"));
        assertEquals(List.of("", "c2", "fixed", "c4"), answers(run.result(), "job_code"));
        noMisses(run.plan());
    }

    @Test
    void matchingAnotherJobCannotSatisfyTheConditionOnTheSelectedOne() throws Exception {
        var run = jobsWith(rule("job_code", "x", 1, "2", "${marker} = 'm3'"));
        same(run.original(), run.result());
        oneMissReport(run.plan(), "job_code", 1);
    }

    @Test
    void theChosenJobMaySatisfyTheConditionEvenWhenEarlierOnesDoNot() throws Exception {
        var run = jobsWith(rule("job_code", "x", 1, "[4]", "${job_code} = 'c4'"));
        assertEquals(List.of("", "c2", "c3", "x"), answers(run.result(), "job_code"));
        noMisses(run.plan());
    }

    @Test
    void editsCannotInvalidateAPreviouslyTrueConditionOrEnableAFalseOne() throws Exception {
        String move = change("region", "Sud");
        String originallyTrue = rule("marker", "yes", 1, "2", "${region} = 'Nord'");
        String originallyFalse = when("job_code", "${region} = 'Sud'");
        for (var run : List.of(jobsWith(move, originallyTrue, originallyFalse),
                               jobsWith(originallyFalse, originallyTrue, move))) {
            assertEquals("Sud", value(run.result(), "region"));
            assertEquals(List.of("m1", "yes", "m3", "m4"), answers(run.result(), "marker"));
            assertEquals(answers(run.original(), "job_code"), answers(run.result(), "job_code"));
            oneMissReport(run.plan(), "job_code", 1);
        }
    }

    @Test
    void conditionsOnTwoCorrectedSiblingsSeeEachOthersOriginalValues() throws Exception {
        var run = jobsWith(when("marker", "${job_code} = 'c2'"),
                           when("job_code", "${marker} = 'm2'"));
        assertEquals(List.of("m1", "fixed", "m3", "m4"), answers(run.result(), "marker"));
        assertEquals(List.of("", "fixed", "c3", "c4"), answers(run.result(), "job_code"));
        noMisses(run.plan());
    }

    @Test
    void aCorrectionUsesTheProfileAlreadyDrawnForEachInterview() throws Exception {
        String profiles = """
                "profiles":{"Montréal":1,"Lima":1},
                "fields":{"answer":{"expr":"profile()"}}
                """;
        var form = question("string", "");
        var run = compare(form, config8(64, 2, profiles),
                config8(64, 2, profiles, when("answer", "profile() = 'Montréal'")));
        int missed = 0;
        for (int i = 0; i < run.first().size(); i++) {
            var first = run.first().get(i);
            var last = run.last().get(i);
            if ("Montréal".equals(value(first, "answer"))) {
                assertEquals("fixed", value(last, "answer"));
                assertTrue(last.end().isAfter(first.end()));
            } else {
                assertEquals("Lima", value(first, "answer"));
                same(first, last);
                missed++;
            }
        }
        assertTrue(missed > 0 && missed < 64);
        oneMissReport(run.plan(), "answer", missed);
    }

    @Test
    void anUnknownFunctionCountsAsFalseAndWarnsOnEachSubmission() throws Exception {
        String condition = "unknownFunction(.)";
        var run = compare(question("string", ""), config8(3, 1, ORIGINAL),
                config8(3, 1, ORIGINAL, when("answer", condition)));
        for (int i = 0; i < run.first().size(); i++) {
            var last = run.last().get(i);
            unchangedExceptWarnings(run.first().get(i), last);
            assertWarning(last, "answer", condition);
        }
        oneMissReport(run.plan(), "answer", 3);
    }

    @Test
    void unknownReferencesAreReportedBeforeWalkingAndFailClosedAtEvaluation() throws Exception {
        String condition = "${zUnknown} = 'a' or ${aUnknown} = 'b' or ${zUnknown} = 'c'";
        var form = question("string", "");
        var plan = new Fieldwork(form, config8(1, 1, ORIGINAL, when("answer", condition)));
        var warnings = plan.configWarnings();
        assertEquals(2, warnings.size(), warnings.toString());
        warning(List.of(warnings.get(0)), "aUnknown");
        warning(List.of(warnings.get(1)), "zUnknown");
        var last = plan.walkAll().get(0);
        var first = new Fieldwork(form, config8(1, 1, ORIGINAL)).walkAll().get(0);
        unchangedExceptWarnings(first, last);
        assertWarning(last, "answer", condition);
        oneMissReport(plan, "answer", 1);
    }

    @Test
    void aConditionErrorSurvivesReopeningForADifferentField() throws Exception {
        String condition = "unknownFunction(.)";
        var run = jobsWith(when("region", condition), at("marker", "4"));
        assertWarning(run.result(), "region", condition);
        assertEquals("Nord", value(run.result(), "region"));
        assertEquals(List.of("m1", "m2", "m3", "fixed"), answers(run.result(), "marker"));
        oneMissReport(run.plan(), "region", 1);
    }

    @Test
    void directWalkDoesNotEvaluateCorrectionConditions() throws Exception {
        var form = jobs();
        var plain = new FormWalker(form, config8(1, 1, JOBS));
        var edited = new FormWalker(form, config8(1, 1, JOBS,
                when("region", "unknownFunction(.)"), at("marker", "2")));
        same(plain.walk(1, visit(1)), edited.walk(1, visit(1)));
    }
}
