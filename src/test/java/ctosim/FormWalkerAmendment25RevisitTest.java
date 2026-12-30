package ctosim;

import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerAmendment19Support.*;
import static ctosim.FormWalkerLostAnswerSupport.*;
import static ctosim.FormWalkerRepairSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** Spec 07 Amendment 25 with the ordinary repair, constraint and choice rules. */
class FormWalkerAmendment25RevisitTest {
    private static final String PHASE_CALC = "calculate=\"concat('at-', /data/phase)\"";
    private static final String REPAIR_PHASE = rules(rule("stop", "phase"));

    private static LoadedForm withRepair(String attributes) throws Exception {
        return form("<phase>open</phase><answer/><copy/><stop/><later/>",
                PHASE_BIND + bind("answer", "string", PHASE_CALC + " " + attributes)
                + calc("copy", "concat(/data/answer, '/', /data/phase)")
                + gate("stop", "/data/phase = 'open'") + bind("later", "string", ""),
                choice("phase", "open", "close") + input("answer") + check("stop") + input("later"));
    }

    @Test void repairingAnInputRevisitsButDoesNotRecalculateAnAlreadyKeptAnswer() throws Exception {
        var s = run(withRepair(""), REPAIR_PHASE, fields("\"later\":{\"expr\":\"/data/copy\"}"));
        change(s, "stop", "phase", "open", "close");
        assertEquals("at-open", value(s, "answer"));
        assertEquals("at-open/close", value(s, "later"));
        assertEquals("at-open/close", value(s, "copy"));
    }

    @Test void firstEditableVisitDuringRepairUsesTheNewCalculationOfAPreviouslySkippedField() throws Exception {
        var s = run(withRepair("relevant=\"/data/phase = 'close'\""), REPAIR_PHASE);
        change(s, "stop", "phase", "open", "close");
        assertEquals("at-close", value(s, "answer"));
        assertEquals("at-close/close", value(s, "copy"));
    }

    @Test void repairCanChangeTheAnswerItselfAndLaterInputsCannotUndoTheRepair() throws Exception {
        var form = form("<answer/><phase/><copy/><stop/>",
                bind("answer", "string", "calculate=\"if(/data/phase = 'close', 'late', 'early')\"")
                + PHASE_BIND + calc("copy", "concat('=', /data/answer)")
                + gate("stop", "/data/answer = 'early'"),
                choice("answer", "early", "fixed") + check("stop") + input("phase"));
        var walker = new FormWalker(form, settings(rules(rule("stop", "answer")), fields(CLOSE)));
        assertTrue(walker.configWarnings().isEmpty(), walker.configWarnings()::toString);
        var s = walker.walk(1);
        change(s, "stop", "answer", "early", "fixed");
        assertEquals("close", value(s, "phase"));
        assertEquals("=fixed", value(s, "copy"));
    }

    @Test void ordinaryRepairDiscoveryCanTargetAnEditableCalculatedAnswer() throws Exception {
        var form = form("<answer/><stop/>",
                calc("answer", "'early'") + gate("stop", "/data/answer = 'early'"),
                choice("answer", "early", "fixed") + check("stop"));
        var s = run(form, rules(ANY));
        change(s, "stop", "answer", "early", "fixed");
    }

    private static Submission hideAndRestore(String... overrides) throws Exception {
        // Both switches move only forward. The second repair cannot re-enable the first gate.
        var form = form("<hide>no</hide><show>no</show><answer/><first/><second/><copy/>",
                bind("hide", "string", "") + bind("show", "string", "")
                + bind("answer", "string", "relevant=\"/data/hide = 'no' or /data/show = 'yes'\" "
                        + "calculate=\"concat(/data/hide, '-', /data/show)\"")
                + gate("first", "/data/hide = 'no'") + gate("second", "/data/show = 'no'")
                + calc("copy", "concat('=', /data/answer)"),
                choice("hide", "no", "yes") + choice("show", "no", "yes") + input("answer")
                + check("first") + check("second"));
        var s = run(form, rules(rule("first", "hide"), rule("second", "show")), fields(overrides));
        assertEquals(2, s.repairs().size());
        assertEquals("hide", s.repairs().get(0).field());
        assertEquals("show", s.repairs().get(1).field());
        assertEquals("yes", value(s, "hide"));
        assertEquals("yes", value(s, "show"));
        silent(s);
        return s;
    }

    @Test void anAnswerHiddenByOneRepairReturnsWithItsOriginalValueAfterTheNext() throws Exception {
        var s = hideAndRestore();
        assertEquals("no-no", value(s, "answer"));
        assertEquals("=no-no", value(s, "copy"));
    }

    @Test void returningToAnEditedQuestionRestoresTheEditWithoutRunningItsOverrideAgain() throws Exception {
        var s = hideAndRestore("\"answer\":{\"expr\":\"concat('typed-', /data/hide, /data/show)\"}");
        assertEquals("typed-nono", value(s, "answer"));
        assertEquals("=typed-nono", value(s, "copy"));
    }

    @Test void aConstraintBrokenByRepairStillForcesANewAnswerDuringTheReplay() throws Exception {
        var s = run(withRepair("constraint=\"/data/phase = 'open' or . = 'valid'\""),
                REPAIR_PHASE, fields("\"later\":{\"expr\":\"/data/copy\"}"));
        change(s, "stop", "phase", "open", "close");
        assertEquals("valid", value(s, "answer"));
        assertEquals("valid/close", value(s, "later"));
    }

    private static LoadedForm constrained(String constraint) throws Exception {
        return form("<answer/><phase>open</phase><copy/>",
                bind("answer", "string", "calculate=\"if(/data/phase = 'open', 'old', 'wrong')\" "
                        + "required=\"true()\" constraint=\"" + constraint + "\"")
                + PHASE_BIND + calc("copy", "concat('=', /data/answer)"),
                choice("answer", "old", "wrong", "valid") + input("phase"));
    }

    @Test void finalConstraintCheckCanReplaceAKeptValueWithoutCountingANewAnswer() throws Exception {
        var s = run(constrained("/data/phase = 'open' or . = 'valid'"), fields(CLOSE));
        assertEquals("valid", value(s, "answer"));
        assertEquals("=valid", value(s, "copy"));
        assertEquals(1, s.answered());
        silent(s);
    }

    @Test void finalConstraintCheckCanClearAnAnswerThatCannotBeReplaced() throws Exception {
        var s = run(constrained("/data/phase = 'open'"), fields(CLOSE));
        failed(s, "answer", true);
        assertEquals("=", value(s, "copy"));
    }

    private static LoadedForm filteredPrefill(String extra) throws Exception {
        return switching("calculate=\"if(/data/phase = 'close', 'b', 'a')\" " + extra);
    }

    @Test void optionalChoiceIsErasedAtFinalisationInsteadOfFollowingTheNewPrefill() throws Exception {
        var s = run(filteredPrefill(""), fields(CLOSE));
        lost(only(s, "pick", LostAnswer.Cause.ERASED), "a", "a");
        assertEquals("", value(s, "pick"));
        silent(s);
    }

    @Test void requiredChoiceIsAnsweredAgainOnlyAfterLosingTheHeldChoice() throws Exception {
        var s = run(filteredPrefill(REQUIRED), fields(CLOSE));
        lost(only(s, "pick", LostAnswer.Cause.ERASED), "a", "a");
        assertEquals("b", value(s, "pick"));
        silent(s);
    }

    @Test void filteringAMultipleChoiceKeepsOnlyTheStillOfferedPartOfTheOriginalAnswer() throws Exception {
        var form = filtered("<pick/><phase/>",
                calc("pick", "if(/data/phase = 'close', 'b d', 'a b')") + PHASE_BIND,
                many("pick", FormWalkerLostAnswerSupport.PHASE) + input("phase"));
        var s = run(form, fields(CLOSE));
        lost(only(s, "pick", LostAnswer.Cause.ERASED), "a b", "a");
        assertEquals("b", value(s, "pick"));
        silent(s);
    }

    @Test void unofferedPrefillRemovedAtTheVisitStaysBlankEvenWhenAnOfferedValueIsComputed() throws Exception {
        var s = run(switching("calculate=\"if(/data/phase = 'close', 'b', 'd')\""), fields(CLOSE));
        lost(only(s, "pick", LostAnswer.Cause.PREFILLED), "d", "d");
        assertEquals("", value(s, "pick"));
        silent(s);
    }
}
