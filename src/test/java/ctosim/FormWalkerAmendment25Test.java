package ctosim;

import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerAmendment19Support.PHASE_BIND;
import static ctosim.FormWalkerAmendment19Support.silent;
import static ctosim.FormWalkerLostAnswerSupport.*;
import static ctosim.FormWalkerRepairSupport.choice;
import static ctosim.FormWalkerRepairSupport.failed;
import static ctosim.FormWalkerRepairSupport.run;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** Spec 07 Amendment 25. Observe the value on both sides of the editable visit. */
class FormWalkerAmendment25Test {
    private static Submission visits(String... extra) throws Exception {
        var form = loadXml(resource("amendment25/visits.xml"));
        String drivers = """
                "seed":{"value":"new"}, "phase":{"value":"closed"},
                "before":{"expr":"${answer}"}, "after":{"expr":"${combined}"},
                "followup":{"value":"seen"}
                """;
        return run(form, fields(drivers + (extra.length == 0 ? "" : "," + String.join(",", extra))));
    }

    @Test void calculationTracksEarlierAnswersUntilItsOwnVisitAndThenKeepsThatValue() throws Exception {
        var s = visits();
        assertEquals("new-open", value(s, "before"));
        assertEquals("closed", value(s, "phase"));
        assertEquals("new-open", value(s, "answer"));
        assertEquals("seen", value(s, "followup"));
        assertEquals(5, s.answered()); // seed, before, phase, after, followup
        silent(s);
    }

    @Test void dependentCalculationsAndALaterAnswerSeeTheHeldValueWhileOtherInputsAdvance() throws Exception {
        var s = visits();
        assertEquals("[new-open]", value(s, "mirror"));
        assertEquals("[new-open]/closed", value(s, "after"));
        assertEquals("[new-open]/closed", value(s, "combined"));
    }

    @Test void fixedOverrideReplacesThePrefillBeforeAnySubsequentQuestionUsesIt() throws Exception {
        var s = visits("\"answer\":{\"value\":\"Été 東京\"}");
        assertEquals("new-open", value(s, "before"));
        assertEquals("Été 東京", value(s, "answer"));
        assertEquals("[Été 東京]/closed", value(s, "after"));
        assertEquals(0, count(s, "followup"));
        assertEquals(5, s.answered());
        silent(s);
    }

    @Test void anExpressionOverrideCanUseTheCurrentPrefillAndReplaceItOnce() throws Exception {
        var s = visits("\"answer\":{\"expr\":\"concat(${answer}, '!')\"}");
        assertEquals("new-open!", value(s, "answer"));
        assertEquals("[new-open!]/closed", value(s, "after"));
        silent(s);
    }

    @Test void aBlankOverrideClearsThePrefillAndTheNextChangeDoesNotRestoreIt() throws Exception {
        var s = visits("\"answer\":{\"missingRate\":1}");
        assertEquals("new-open", value(s, "before"));
        assertEquals(1, count(s, "answer"));
        assertEquals("", value(s, "answer"));
        assertEquals("[]/closed", value(s, "after"));
        assertEquals(4, s.answered());
        silent(s);
    }

    @Test void readOnlyCalculationKeepsUpdatingButCalculateHereRunsOnlyAtItsPosition() throws Exception {
        var s = visits("\"live\":{\"value\":\"ignored\"}");
        assertEquals("new-closed", value(s, "live"));
        assertEquals("new-open", value(s, "atVisit"));
        silent(s);
    }

    @Test void keepingACalculatedZeroTakesNoTimeEvenWithCertainMissingness() throws Exception {
        var s = walk(single("int", "calculate=\"0\""), "\"seed\":13,\"missingRate\":1");
        assertEquals("0", value(s, "answer"));
        assertEquals(0, s.answered());
        assertElapsed(s, 0);
        silent(s);
    }

    @Test void anOverrideThatOnlySetsMissingnessStillDisablesKeepingAndTakesTime() throws Exception {
        var s = run(single("string", "calculate=\"'existing'\""), fields("\"answer\":{\"missingRate\":1}"));
        assertEquals("", value(s, "answer"));
        assertEquals(0, s.answered());
        assertElapsed(s, 1);
        silent(s);
    }

    private static LoadedForm initiallyEmpty(String attrs) throws Exception {
        return form("<answer/><phase/><copy/>",
                bind("answer", "string", "calculate=\"string(/data/phase)\" " + attrs)
                + bind("phase", "string", "required=\"true()\"") + calc("copy", "concat('=', /data/answer)"),
                choice("answer", "early", "close") + input("phase"));
    }

    @Test void anEmptyCalculationIsAnsweredNormallyAndTheGeneratedAnswerSticks() throws Exception {
        // Accept either choice at finalisation so a retry cannot mask recalculation.
        var s = run(initiallyEmpty("required=\"true()\" constraint=\". = 'early' or /data/phase = 'close'\""),
                fields(CLOSE));
        assertEquals("close", value(s, "phase"));
        assertEquals("early", value(s, "answer"));
        assertEquals("=early", value(s, "copy"));
        assertEquals(2, s.answered());
        assertElapsed(s, 2);
        silent(s);
    }

    @Test void aSkippedOptionalAnswerRemainsEmptyEvenWhenItsCalculationLaterHasAValue() throws Exception {
        var s = walk(initiallyEmpty(""), "\"seed\":17,\"missingRate\":1," + fields(CLOSE));
        assertEquals("close", value(s, "phase"));
        assertEquals(1, count(s, "answer"));
        assertEquals("", value(s, "answer"));
        assertEquals("=", value(s, "copy"));
        assertEquals(1, s.answered());
        assertElapsed(s, 2);
        silent(s);
    }

    @Test void anInvalidPrefillIsReplacedAtTheVisitEvenIfItWouldLaterBeValid() throws Exception {
        var form = form("<answer/><phase/>",
                bind("answer", "string", "calculate=\"if(/data/phase = 'close', 'late', 'bad')\" "
                        + "constraint=\". = 'early' or /data/phase = 'close'\"")
                + PHASE_BIND, choice("answer", "early", "bad", "late") + input("phase"));
        var s = run(form, fields(CLOSE));
        assertEquals("early", value(s, "answer"));
        assertEquals(2, s.answered());
        silent(s);
    }

    @Test void aFailedRequiredAnswerIsNotRefilledWhenTheConstraintLaterRelaxes() throws Exception {
        var s = run(initiallyEmpty("required=\"true()\" constraint=\"/data/phase = 'close'\""), fields(CLOSE));
        failed(s, "answer", false);
        assertEquals("=", value(s, "copy"));
        assertEquals(1, s.answered());
    }

    @Test void readOnlyIsDecidedAtTheVisitEvenWhenItChangesBeforeAndAfterIt() throws Exception {
        var form = form("<mode>locked</mode><editable/><locked/><phase>open</phase>",
                bind("mode", "string", "") + PHASE_BIND
                + bind("editable", "string", "calculate=\"concat('e-', /data/phase)\" "
                        + "readonly=\"/data/mode = 'locked' or /data/phase = 'close'\"")
                + bind("locked", "string", "calculate=\"concat('l-', /data/phase)\" "
                        + "readonly=\"/data/mode = 'free' and /data/phase = 'open'\""),
                input("mode") + input("editable") + input("locked") + input("phase"));
        var s = run(form, fields("\"mode\":{\"value\":\"free\"}", CLOSE));
        assertEquals("e-open", value(s, "editable"));
        assertEquals("l-close", value(s, "locked"));
        assertEquals(2, s.answered());
        silent(s);
    }

    @Test void finalDurationRefreshSkipsKeptEditedAndBlankQuestionsButUpdatesTheirReaders() throws Exception {
        String duration = "calculate=\"duration()\"";
        var form = form("<kept/><edited/><blank/><locked/><total/><later/><sum/><indirect/>",
                bind("kept", "int", duration) + bind("edited", "int", duration)
                + bind("blank", "int", duration) + bind("locked", "int", duration + " readonly=\"true()\"")
                + bind("total", "int", duration) + bind("later", "string", "")
                + bind("sum", "int", "calculate=\"/data/total + /data/edited + /data/kept\"")
                + bind("indirect", "int", "calculate=\"/data/total + 1\""),
                input("kept") + input("edited") + input("blank") + input("locked")
                + input("indirect") + input("later"));
        var s = run(form, fields("\"edited\":{\"value\":999}", "\"blank\":{\"expr\":\"''\"}"));
        assertElapsed(s, 3);
        assertEquals(2, s.answered());
        assertEquals("0", value(s, "kept"));
        assertEquals("999", value(s, "edited"));
        assertEquals("", value(s, "blank"));
        assertEquals("1", value(s, "indirect"));
        assertEquals(Long.toString(seconds(s)), value(s, "locked"));
        assertEquals(Long.toString(seconds(s)), value(s, "total"));
        assertEquals(Long.toString(seconds(s) + 999), value(s, "sum"));
        silent(s);
    }
}
