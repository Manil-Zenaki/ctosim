package ctosim;

import org.javarosa.core.model.data.IntegerData;
import org.javarosa.form.api.FormEntryController;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.SurveyCtoTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class SurveyCtoAmendment6ExpressionSitesTest {
    private static FormEntryController withTarget(String attributes) throws Exception {
        return SurveyCtoAmendment5Support.form("", attributes, "", "").newEntryController();
    }

    @ParameterizedTest
    @ValueSource(strings = {"ordinary", "simulated", "properties"})
    void aLateArgumentIsADependencyInEverySession(String kind) throws Exception {
        var form = SurveyCtoAmendment5Support.calculation("coalesce('', '', /data/blank, /data/number)");
        var session = SurveyCtoAmendment5Support.session(form, kind);
        var result = child(root(session), "result");
        assertEquals("[3]", value(result));
        answer(session, child(root(session), "number"), new IntegerData(8));
        assertEquals("[8]", value(result));
        answer(session, child(root(session), "blank"), new IntegerData(0));
        assertEquals("[0]", value(result));
    }

    @Test
    void relevanceUsesTheFallbackUntilAnEarlierFieldIsAnswered() throws Exception {
        var session = withTarget("relevant=\"coalesce(../blank, '', ../number) = 1\"");
        var target = child(root(session), "target");
        assertFalse(target.isRelevant());
        answer(session, child(root(session), "blank"), new IntegerData(1));
        assertTrue(target.isRelevant());
    }

    @Test
    void requiredUsesTheFirstNonblankField() throws Exception {
        var session = withTarget("required=\"coalesce('', ../blank, ../number, 7) = 3\"");
        var target = child(root(session), "target");
        assertTrue(target.isRequired());
        answer(session, child(root(session), "blank"), new IntegerData(7));
        assertFalse(target.isRequired());
    }

    @Test
    void readOnlyTracksTheSelectedArgument() throws Exception {
        var session = withTarget("readonly=\"coalesce(../blank, '', 1) = 1\"");
        var target = child(root(session), "target");
        assertFalse(target.isEnabled());
        answer(session, child(root(session), "blank"), new IntegerData(2));
        assertTrue(target.isEnabled());
    }

    @Test
    void aConstraintCanSelectTheProposedAnswerInItsOwnContext() throws Exception {
        var session = withTarget("constraint=\"coalesce(../blank, '', ., 99) = ../number\"");
        var target = child(root(session), "target");
        assertEquals(FormEntryController.ANSWER_CONSTRAINT_VIOLATED,
                session.answerQuestion(questionIndex(session, target), new IntegerData(99), true));
        answer(session, target, new IntegerData(3));
    }

    @Test
    void modelSetvalueCanSelectALateArgumentAtInitialization() throws Exception {
        String action = SurveyCtoAmendment5Support.setvalue("odk-instance-first-load",
                "coalesce('', /data/blank, 'initial', 'later')");
        var form = SurveyCtoAmendment5Support.form("", "", action, "");
        assertEquals("[initial]", value(child(root(form.newEntryController()), "result")));
    }

    @Test
    void bodySetvalueUsesTheNewAnswerOnEachChange() throws Exception {
        String action = SurveyCtoAmendment5Support.setvalue("xforms-value-changed",
                "coalesce('', /data/blank, /data/number, 99)");
        var session = SurveyCtoAmendment5Support.form("", "", "", action).newEntryController();
        var number = child(root(session), "number");
        var result = child(root(session), "result");
        answer(session, number, new IntegerData(4));
        assertEquals("[4]", value(result));
        answer(session, number, new IntegerData(6));
        assertEquals("[6]", value(result));
    }

    private static Submission walkFixture(String name) throws Exception {
        var form = load(fixture(name));
        return new FormWalker(form, FormWalkerTestSupport.completeConfig()).walk(1);
    }

    @Test
    void calculateHereEvaluatesTheNestedCallAtTheQuestion() throws Exception {
        var submission = walkFixture("amendment6-here.xml");
        assertEquals("local!", FormWalkerTestSupport.value(submission, "here"));
    }

    @Test
    void theChoiceFilterEvaluatesRelativeArgumentsForEachCandidate() throws Exception {
        var session = load(fixture("amendment6-filter.xml")).newEntryController();
        var index = questionIndex(session, child(root(session), "pick"));
        var choices = session.getModel().getQuestionPrompt(index).getSelectChoices();
        assertEquals(1, choices.size());
        assertEquals("second", choices.get(0).getValue());
    }

    @Test
    void createdRepeatInstancesEvaluateTheCallInTheirOwnRow() throws Exception {
        var submission = walkFixture("amendment6-repeat.xml");
        assertEquals("first", FormWalkerTestSupport.value(submission, "row[1]/result"));
        assertEquals("row-2", FormWalkerTestSupport.value(submission, "row[2]/result"));
    }
}
