package ctosim;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerAmendment16Support.*;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerEnumeratorQuestionTest {
    private static LoadedForm identity() throws Exception {
        return loadXml(resource("amendment16/identity.xml"));
    }

    @Test void ordinaryWalkUsesTheEnumeratorIdentifiedByTheSessionUsername() throws Exception {
        var walker = new FormWalker(identity(), config("""
                "seed":73289, "enumerators":4, "enumeratorQuestion":"interviewer",
                "missingRate":0, "integerRange":{"min":55,"max":75}
                """));
        assertTrue(walker.configWarnings().isEmpty());
        var seen = new HashSet<String>();
        for (int n = 1; n <= 80; n++) {
            Submission row = walker.walk(n);
            String username = value(row, "operator");
            String answer = value(row, "details/interviewer");
            assertEquals("enumerator0" + answer, username, "submission " + n);
            seen.add(answer);
        }
        assertEquals(Set.of("1", "2", "3", "4"), seen);
    }

    @Test void overrideIsReplacedBeforeRelevanceIsEvaluatedAndOnlyForTheExactName() throws Exception {
        var walker = new FormWalker(identity(), config("""
                "enumeratorQuestion":"interviewer", "missingRate":0,
                "fields":{"interviewer":{"value":81}, "interviewer2":{"value":82},
                          "confirmed":{"value":"yes"}}
                """));
        Submission row = walker.walk(1, visit(2));
        assertEquals("2", value(row, "details/interviewer"));
        assertEquals("82", value(row, "details/interviewer2"));
        assertEquals("yes", value(row, "details/confirmed"));
        assertEquals(3, row.answered());
        assertTrue(row.warnings().isEmpty(), row.warnings().toString());
    }

    @Test void withoutTheSettingEvenAnInterviewerFieldUsesOrdinaryOverridesAndMissingRates() throws Exception {
        var walker = new FormWalker(identity(), config("""
                "missingRate":0, "fields":{"interviewer":{"value":81}, "interviewer2":{"missingRate":1}}
                """));
        assertTrue(walker.configWarnings().isEmpty());
        Submission row = walker.walk(1, visit(2));
        assertEquals("81", value(row, "details/interviewer"));
        assertEquals("", value(row, "details/interviewer2"));
        assertEquals("", value(row, "details/confirmed"));
        assertEquals(1, row.answered());
        assertTrue(row.warnings().isEmpty());
    }

    @Test void textUsesTheUnpaddedNumberAtBothEndsOfTheLargestTeam() throws Exception {
        var walker = assigned(single("string", ""), 10000, "\"missingRate\":1");
        assertEquals("1", value(walker.walk(7, visit(1)), "answer"));
        assertEquals("10000", value(walker.walk(7, visit(10000)), "answer"));
    }

    @Test void aDecimalUsesTheEnumeratorNumberEvenWithFieldMissingRateOne() throws Exception {
        var walker = assigned(single("decimal", ""), 12, """
                "missingRate":0, "fields":{"answer":{"missingRate":1}}
                """);
        Submission row = walker.walk(3, visit(12));
        assertEquals(12.0, Double.parseDouble(value(row, "answer")), 0.0);
        assertEquals(1, row.answered());
    }

    @Test void everyRepeatInstanceUsesTheSameEnumeratorDespiteAConditionalExpression() throws Exception {
        var walker = assigned(repeat(true, false), 3, """
                "missingRate":0, "fields":{"size":{"value":2},
                  "answer":{"when":[{"if":"true()", "expr":"'substitute'"}]}}
                """);
        assertTrue(walker.configWarnings().isEmpty());
        Submission row = walker.walk(5, visit(3));
        assertEquals("3", value(row, "row[1]/answer"));
        assertEquals("3", value(row, "row[2]/answer"));
    }

    @Test void aRejectedNumberFallsBackToTheOverrideOnlyForTheAffectedEnumerator() throws Exception {
        var walker = assigned(single("int", "constraint=\". != 2\""), 2, """
                "missingRate":0, "fields":{"answer":{"value":47}}
                """);
        assertTrue(walker.configWarnings().isEmpty());
        assertFallback(walker.walk(17, visit(2)), "47");
        Submission accepted = walker.walk(17, visit(1));
        assertEquals("1", value(accepted, "answer"));
        assertTrue(accepted.warnings().isEmpty());
    }

    @Test void aRejectedNumberRestoresTheUsualBlankRule() throws Exception {
        var walker = assigned(single("int", "constraint=\". > 10\""), 1, "\"missingRate\":1");
        assertFallback(walker.walk(8), "");
    }

    @Test void aRejectedNumberWithoutAnOverrideFallsBackToTheUsualDraw() throws Exception {
        var walker = assigned(single("int", "constraint=\". > 10\""), 2, """
                "missingRate":0, "integerRange":{"min":37,"max":37}
                """);
        assertFallback(walker.walk(6, visit(2)), "37");
    }

    @Test void aNumberThatCannotBeConvertedToADateFallsBackToTheUsualDate() throws Exception {
        var walker = assigned(single("date", ""), 1, """
                "missingRate":0, "fields":{"answer":{"value":"2026-04-12"}}
                """);
        assertFallback(walker.walk(9), "2026-04-12");
    }

    @Test void anAbsentNameGivesOneConfigurationWarningEvenIfASecondaryInstanceContainsIt() throws Exception {
        var form = form("<observer/>", bind("observer", "string", ""), input("observer"), "",
                "<instance id=\"lookup\"><root><missingStaff/></root></instance>");
        var walker = new FormWalker(form, config("\"enumeratorQuestion\":\"missingStaff\""));
        var warnings = walker.configWarnings();
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).contains("missingStaff"), warnings.toString());
        assertThrows(UnsupportedOperationException.class, warnings::clear);
    }

    @Test void missingEnumeratorWarningIsAdditionalToExistingConfigurationWarnings() throws Exception {
        var walker = new FormWalker(identity(), config("""
                "enumeratorQuestion":"staffID42", "fields":{"absentOverride":{"value":7}}
                """));
        var warnings = walker.configWarnings();
        assertEquals(2, warnings.size());
        assertTrue(warnings.stream().anyMatch(w -> w.contains("staffID42")));
        assertTrue(warnings.stream().anyMatch(w -> w.contains("absentOverride")));
    }

    @Test void anExistingGroupCountsAsAnElementForConfigurationWarnings() throws Exception {
        var walker = new FormWalker(identity(), config("\"enumeratorQuestion\":\"details\""));
        assertTrue(walker.configWarnings().isEmpty());
    }

    @Test void anIrrelevantQuestionIsNotAnsweredOrReportedAsMissing() throws Exception {
        var walker = assigned(single("int", "relevant=\"false()\""), 1, "\"missingRate\":0");
        assertTrue(walker.configWarnings().isEmpty());
        Submission row = walker.walk(4);
        assertEquals("", value(row, "answer"));
        assertEquals(0, row.answered());
        assertTrue(row.warnings().isEmpty());
    }
}
