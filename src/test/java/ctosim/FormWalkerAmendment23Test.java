package ctosim;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.FormWalkerAmendment3SearchSupport.attribute;
import static ctosim.FormWalkerAmendment8Support.onlyRecord;
import static ctosim.FormWalkerAmendment21Support.alert;
import static ctosim.FormWalkerAmendment21Support.path;
import static ctosim.FormWalkerRepairSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerAmendment23Test {
    private static final String OPEN = "/data/consent = '1'";
    private static final String BLOCK = "section/block";
    private static final String SELF = ". != 0";
    private static final String BEFORE_CLOSE = "string-length(/data/phase) = 0";

    // Consent is an ordinary answer here. Configured consent would already be
    // protected by Amendment 14 and would mask changes to candidate selection.
    private static LoadedForm interview(String group, String binding, String control) throws Exception {
        return loadXml(resource("amendment23/interview.xml")
                .replace("__GROUP__", attribute(group))
                .replace("__BLOCK_BIND__", binding)
                .replace("__BLOCK_CONTROL__", control));
    }

    private static String required(String field, String constraint, String relevance) {
        return bind(field, "string", "required=\"true()\" constraint=\"" + attribute(constraint) + "\""
                + (relevance.isEmpty() ? "" : " relevant=\"" + attribute(relevance) + "\""));
    }

    private static LoadedForm question(String group, String constraint, String relevance) throws Exception {
        return interview(group, required(BLOCK, constraint, relevance), choice(BLOCK, "0"));
    }

    private static Submission automatic(String constraint, String relevance) throws Exception {
        return run(question(OPEN, constraint, relevance), rules(ANY));
    }

    private static void stillOpen(Submission s) throws Exception {
        assertEquals("1", value(s, "consent"));
        assertEquals("kept", value(s, "section/marker"));
        assertEquals("close", value(s, "phase"));
    }

    private static UnsatisfiedConstraint blocked(Submission s, String fieldPath, boolean atEnd)
            throws Exception {
        assertEquals(List.of(), s.repairs());
        assertEquals("", value(s, fieldPath));
        UnsatisfiedConstraint record = onlyRecord(s);
        assertEquals("block", record.field());
        path(fieldPath, record.path());
        assertEquals(atEnd, record.atEndOfForm());
        assertWarning(s, "block", atEnd ? "does not hold at the end" : "could not be satisfied");
        assertWarning(s, "block", "required");
        return record;
    }

    @Test
    void aConstraintOnTheAnswerAloneCannotBeRepairedByWithdrawingConsent() throws Exception {
        Submission s = automatic(SELF, "");
        stillOpen(s);
        UnsatisfiedConstraint record = blocked(s, BLOCK, false);
        assertEquals(SELF, record.constraint());
        assertEquals(Map.of(), record.references());
    }

    @Test
    void anAbsoluteReferenceToTheQuestionAlsoCountsAsItsOwnAnswer() throws Exception {
        Submission s = run(question(OPEN, "/data/section/block = 'unavailable'", ""),
                rules(rule("block")));
        stillOpen(s);
        assertEquals(Map.of(), blocked(s, BLOCK, false).references());
    }

    @Test
    void aRelativeReferenceCountsEvenWhenNoValueOfTheFieldWouldWork() throws Exception {
        Submission s = automatic("../../part = '2'", "");
        stillOpen(s);
        assertEquals("1", value(s, "part"));
        assertEquals(Map.of("part", "1"), blocked(s, BLOCK, false).references());
    }

    @Test
    void aCalculationWithoutAnyMutableInputsStillCountsAsAField() throws Exception {
        Submission s = automatic("/data/target = 0", "");
        stillOpen(s);
        assertEquals(Map.of("target", "50001"), blocked(s, BLOCK, false).references());
    }

    @Test
    void aProtectedReferenceInOwnRelevanceDoesNotEnableGroupFallback() throws Exception {
        Submission s = run(question(OPEN, "1=0", "/data/part = '1'"),
                rules(rule("block")), "\"fields\":{\"part\":{\"value\":\"1\"}}");
        stillOpen(s);
        assertEquals("1", value(s, "part"));
        assertEquals(Map.of(), blocked(s, BLOCK, false).references());
    }

    @Test
    void anUnrepairableOwnCalculationCannotUseInputsOfTheGroupCalculation() throws Exception {
        Submission s = run(question("/data/derived = 3", "1=0", "/data/target > 0"), rules(ANY));
        assertEquals("1", value(s, "part"));
        assertEquals("3", value(s, "derived"));
        stillOpen(s);
        blocked(s, BLOCK, false);
    }

    @Test
    void anUnsuccessfulSearchThroughBothExpressionsLeavesAllThreeAnswersIntact() throws Exception {
        Submission s = automatic("/data/part = '2'", "/data/total >= 0 or /data/total < 0");
        stillOpen(s);
        assertEquals("1", value(s, "part"));
        assertEquals("1", value(s, "total"));
        assertEquals(Map.of("part", "1"), blocked(s, BLOCK, false).references());
    }

    @Test
    void theConstraintCanBeMetByChangingTheInputOfANestedCalculation() throws Exception {
        Submission s = automatic("/data/derived = 2", "");
        change(s, "block", "part", "1", "0");
        stillOpen(s);
        assertEquals("2", value(s, "derived"));
        assertEquals("0", value(s, BLOCK));
    }

    @Test
    void ownRelevanceCanHideOnlyTheBlockerThroughANestedCalculation() throws Exception {
        Submission s = automatic("1=0", "/data/derived = 3");
        change(s, "block", "part", "1", "0");
        stillOpen(s);
        assertEquals("2", value(s, "derived"));
        assertEquals("", value(s, BLOCK));
    }

    @Test
    void directConstraintReferenceComesBeforeDirectOwnRelevance() throws Exception {
        Submission s = automatic("/data/part = '0'", "/data/total != 0");
        change(s, "block", "part", "1", "0");
        stillOpen(s);
        assertEquals("1", value(s, "total"));
        assertEquals("0", value(s, BLOCK));
    }

    @Test
    void directOwnRelevanceComesBeforeAnIndirectConstraintReference() throws Exception {
        Submission s = automatic("/data/derived = 2", "/data/total != 0");
        change(s, "block", "total", "1", "0");
        stillOpen(s);
        assertEquals("1", value(s, "part"));
        assertEquals("", value(s, BLOCK));
    }

    @Test
    void anImpossibleConstraintDoesNotPreventTryingOwnRelevance() throws Exception {
        Submission s = automatic("/data/part = '2'", "/data/total != 0");
        change(s, "block", "total", "1", "0");
        stillOpen(s);
        assertEquals("1", value(s, "part"));
    }

    @Test
    void aFieldMentionedByBothConstraintAndGroupRemainsEligible() throws Exception {
        Submission s = automatic("/data/consent = '0'", "");
        change(s, "block", "consent", "1", "0");
        assertEquals("", value(s, "section/marker"));
    }

    @Test
    void aSelfConstraintStillAllowsARepairViaTheQuestionsOwnRelevance() throws Exception {
        Submission s = automatic(SELF, "/data/part = '1'");
        change(s, "block", "part", "1", "0");
        stillOpen(s);
        assertEquals("", value(s, BLOCK));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "true()", "2.5 > 1", "'/data/part' != '.'"})
    void noReferencesInEitherExpressionPermitsTheGroupRepair(String relevance) throws Exception {
        Submission s = automatic("1=0", relevance);
        change(s, "block", "consent", "1", "0");
        assertEquals("", value(s, "section/marker"));
        assertEquals("close", value(s, "phase"));
    }

    @Test
    void decimalPointsAndQuotedPathsInTheConstraintAreNotReferences() throws Exception {
        Submission s = automatic("1.5 = 2 or '/data/part' = '.'", "");
        change(s, "block", "consent", "1", "0");
    }

    @Test
    void aReferenceFreeBlockCanBeRepairedThroughTheGroupCalculation() throws Exception {
        Submission s = run(question("/data/derived = 3", "1=0", ""), rules(rule("block")));
        change(s, "block", "part", "1", "0");
        assertEquals("2", value(s, "derived"));
        assertEquals("", value(s, "section/marker"));
    }

    @Test
    void theSameSeedAndSubmissionGiveTheSameLocalRepairAndInterview() throws Exception {
        String constraint = "/data/total = 2 or /data/total = 3";
        Submission first = automatic(constraint, "");
        Submission second = automatic(constraint, "");
        assertEquals("total", onlyChange(first).field());
        assertEquals(first.repairs(), second.repairs());
        assertSameSubmission(first, second);
    }

    @Test
    void aLateFailureClearsTheAnswerAndKeepsTheSurroundingInterview() throws Exception {
        // The only answer to phase arrives after block and invalidates its accepted answer.
        Submission s = automatic(BEFORE_CLOSE, "");
        stillOpen(s);
        UnsatisfiedConstraint record = blocked(s, BLOCK, true);
        assertEquals("string-length(${phase}) = 0", record.constraint());
        assertEquals(Map.of("phase", "close"), record.references());
    }

    @Test
    void aLateBlockCanStillBeRepairedThroughTheConstraintsCalculation() throws Exception {
        Submission s = automatic(BEFORE_CLOSE + " or /data/derived = 2", "");
        change(s, "block", "part", "1", "0");
        stillOpen(s);
        assertEquals("0", value(s, BLOCK));
        assertEquals("2", value(s, "derived"));
    }

    private static LoadedForm repeated(String group, String repeat, String constraint) throws Exception {
        String row = "outer/row";
        String field = row + "/block";
        return form("<consent>1</consent><visit>1</visit><size>1</size>"
                        + "<outer><row jr:template=\"\"><block/></row></outer>",
                bind("consent", "string", "") + bind("visit", "string", "") + bind("size", "int", "")
                        + "<bind nodeset=\"/data/outer\" relevant=\"" + attribute(group) + "\"/>"
                        + "<bind nodeset=\"/data/outer/row\" relevant=\"" + attribute(repeat) + "\"/>"
                        + required(field, constraint, ""),
                choice("consent", "1", "0") + choice("visit", "1", "0")
                        + "<group ref=\"/data/outer\"><label>Visits</label>"
                        + "<repeat nodeset=\"/data/outer/row\" jr:count=\"/data/size\">"
                        + choice(field, "0") + "</repeat></group>");
    }

    @Test
    void neitherTheRepeatNorTheOuterGroupCanHideASelfConstraint() throws Exception {
        Submission s = run(repeated(OPEN, "/data/visit = '1'", SELF), rules(ANY));
        assertEquals("1", value(s, "consent"));
        assertEquals("1", value(s, "visit"));
        assertEquals(1, count(s, "outer/row"));
        blocked(s, "outer/row[1]/block", false);
    }

    @Test
    void aConstantBlockCanUseTheRelevanceOfTheRepeatItself() throws Exception {
        Submission s = run(repeated("true()", "/data/visit = '1'", "1=0"), rules(ANY));
        change(s, "block", "visit", "1", "0");
        path("outer/row[1]/block", onlyChange(s).blockerPath());
    }

    @Test
    void aConstantBlockCanReachTheGroupOutsideTheRepeat() throws Exception {
        Submission s = run(repeated(OPEN, "true()", "1=0"), rules(ANY));
        change(s, "block", "consent", "1", "0");
        path("outer/row[1]/block", onlyChange(s).blockerPath());
    }

    @Test
    void explicitFixMayStillCloseTheGroupEvenWhenTheConstraintIsRepairable() throws Exception {
        Submission s = run(question(OPEN, "/data/part = '0'", ""),
                rules(ANY, rule("block", "consent", "part")));
        change(s, "block", "consent", "1", "0");
        assertEquals("1", value(s, "part"));
        assertEquals("", value(s, "section/marker"));
    }

    @Test
    void explicitFixStillTriesAValueFoundOnlyInGroupRelevance() throws Exception {
        // 50001 is well outside the default integer draws and first search level.
        LoadedForm f = question("/data/total != /data/target", SELF, "");
        Submission s = run(f, rules(rule("block", "total")));
        change(s, "block", "total", "1", "50001");
        assertEquals("", value(s, "section/marker"));
    }

    @Test
    void anUnsuccessfulFixDoesNotFallBackToEitherLocalOrGroupAnswers() throws Exception {
        Submission s = run(question(OPEN, "/data/part = '0'", ""), rules(rule("block", "total")));
        stillOpen(s);
        assertEquals("1", value(s, "part"));
        assertEquals("1", value(s, "total"));
        blocked(s, BLOCK, false);
    }

    @Test
    void aNoteWithConstantOwnRelevanceStillCannotUseTheGroup() throws Exception {
        Submission s = run(interview(OPEN, alert(BLOCK, "true()"), input(BLOCK)), rules(ANY));
        stillOpen(s);
        assertEquals(List.of(), s.repairs());
        clean(s);
        assertEquals(1, s.blockingNotes().size());
        BlockingNote note = s.blockingNotes().get(0);
        assertEquals("block", note.field());
        path(BLOCK, note.path());
        assertEquals("true()", note.relevance());
        assertEquals(Map.of("consent", "1"), note.references());
    }

    @Test
    void aNoteWithoutOwnRelevanceStillCanUseTheGroup() throws Exception {
        Submission s = run(interview(OPEN, alert(BLOCK, ""), input(BLOCK)), rules(ANY));
        change(s, "block", "consent", "1", "0");
        assertEquals(List.of(), s.blockingNotes());
    }
}
