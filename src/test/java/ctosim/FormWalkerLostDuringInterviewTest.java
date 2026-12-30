package ctosim;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerLostAnswerSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static ctosim.LostAnswer.Cause.*;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerLostDuringInterviewTest {
    private static final String SELF = "not(name =  current()/../pick )";
    private static final String READ = "jr:choice-name(/data/pick, '/data/pick')";
    private static final String READ_FIRST = "jr:choice-name(selected-at(/data/pick, 0), '/data/pick')";

    @Test void rereadingTheChoicesAsTheAnswerIsAcceptedErasesItSilently() throws Exception {
        LoadedForm form = survey("<pick/><caption/>",
                bind("pick", "string", "") + calc("caption", READ),
                one("pick", SELF));
        Submission s = interview(form, PICK_A);
        assertEquals("", value(s, "pick"));
        assertEquals(1, s.answered(), "The engine accepted the answer");
        assertEquals(List.of(), s.warnings());
        LostAnswer loss = only(s, "pick", ERASED);
        assertEquals("a", loss.answer());
        assertEquals(List.of("a"), loss.lost());
        assertEquals("not(name = ${pick})", loss.choiceFilter());
        assertEquals(Map.of("pick", "a"), loss.references());
        assertEquals(Map.of("name", "a"), loss.choice());
        assertEquals(List.of("caption"), loss.readers());
    }

    @Test void erasuresUseFinalisationValuesAndRecordsFollowFormOrder() throws Exception {
        LoadedForm form = survey("<earlier/><pick/><phase>open</phase><caption/><after/>",
                bind("earlier", "string", "") + bind("pick", "string", "")
                + bind("phase", "string", "")
                + calc("caption", "if(/data/phase = 'close', " + READ + ", '')")
                + bind("after", "string", ""),
                one("earlier", PHASE) + one("pick", PHASE + " and not(tag =  /data/after )")
                + input("phase") + input("after"));
        Submission s = interview(form, "\"earlier\":{\"value\":\"café\"}", PICK_A, CLOSE,
                "\"after\":{\"value\":\"yellow\"}");
        assertEquals("", value(s, "earlier"));
        assertEquals("", value(s, "pick"));
        assertEquals("close", value(s, "phase"));
        assertEquals(List.of(), s.warnings());
        assertEquals(List.of("earlier", "pick"), s.lostAnswers().stream().map(LostAnswer::field).toList());
        LostAnswer first = s.lostAnswers().get(0);
        assertEquals(ERASED, first.cause());
        assertEquals("café", first.answer());
        assertEquals(Map.of("phase", "close"), first.references());
        assertEquals(List.of(), first.readers());
        LostAnswer loss = s.lostAnswers().get(1);
        assertEquals(ERASED, loss.cause());
        assertEquals("a", loss.answer());
        assertEquals(List.of("a"), loss.lost());
        assertEquals(Map.of("phase", "close", "after", "yellow"), loss.references());
        assertEquals(Map.of("stop", "close", "tag", "red"), loss.choice());
        assertEquals(List.of("caption"), loss.readers());
    }

    private static Submission twoClosures(String answer, String readWhen) throws Exception {
        LoadedForm form = survey("<pick/><phase/><second/><caption/>",
                bind("pick", "string", "") + bind("phase", "string", "") + bind("second", "string", "")
                + calc("caption", "if(" + readWhen + ", " + READ_FIRST + ", '')"),
                many("pick", PHASE + " and not(stop =  /data/second )")
                + input("phase") + input("second"));
        return interview(form, "\"pick\":{\"value\":\"" + answer + "\"}", CLOSE,
                "\"second\":{\"value\":\"later\"}");
    }

    @Test void twoFilterChangesProduceOnePartialErasureInStoredOrder() throws Exception {
        Submission s = twoClosures("a b café d", "/data/phase = 'close' or /data/second = 'later'");
        assertEquals("d", value(s, "pick"));
        assertEquals(List.of(), s.warnings());
        LostAnswer loss = only(s, "pick", ERASED);
        assertEquals("a b café d", loss.answer());
        assertEquals(List.of("a", "b", "café"), loss.lost());
        assertEquals(Map.of("phase", "close", "second", "later"), loss.references());
        assertEquals(Map.of("stop", "close"), loss.choice());
        assertEquals(List.of("caption"), loss.readers());
    }

    @Test void finalisationErasesAllSelectionsWhenNeitherIsStillOffered() throws Exception {
        Submission s = twoClosures("a b", "/data/phase = 'close'");
        assertEquals("", value(s, "pick"));
        LostAnswer loss = only(s, "pick", ERASED);
        assertEquals("a b", loss.answer());
        assertEquals(List.of("a", "b"), loss.lost());
        assertEquals(Map.of("phase", "close", "second", "later"), loss.references());
    }

    // The reader depends on the updated allowance. At actual read time 'a' is
    // offered. With the same answer and the preceding allowance it is hidden.
    private static final String ALLOW = "if(string(/data/pick) = '', 'before', string(/data/pick))";
    private static final String LUCK = "(" + SELF + " or name =  /data/allow )";
    private static final String AFTER_ALLOW = "if(/data/allow = 'before', '', " + READ + ")";

    private static LoadedForm lucky(boolean calculationsFirst, String attrs, boolean readAgain) throws Exception {
        String calculations = "<zTitle/><allow/><aTitle/>";
        String binds = calc("zTitle", AFTER_ALLOW) + calc("allow", ALLOW)
                + calc("aTitle", "concat(" + AFTER_ALLOW + ", " + AFTER_ALLOW + ")");
        String question = bind("pick", "string", attrs);
        return survey((calculationsFirst ? calculations + "<pick/>" : "<pick/>" + calculations)
                        + "<phase/><plain/><other/><unrelated/>" + (readAgain ? "<late/>" : ""),
                (calculationsFirst ? binds + question : question + binds)
                        + bind("phase", "string", "") + calc("plain", "string(/data/pick)")
                        + bind("other", "string", "")
                        + calc("unrelated", "jr:choice-name(/data/pick, '/data/other')")
                        + (readAgain ? calc("late", "if(/data/phase = 'close', " + READ + ", '')") : ""),
                one("pick", LUCK + " and " + PHASE) + one("other", "") + input("phase"));
    }

    private static Submission luckyInterview(boolean first, String attrs, boolean again, String phase)
            throws Exception {
        return interview(lucky(first, attrs, again), PICK_A, "\"other\":{\"value\":\"b\"}",
                "\"phase\":{\"value\":\"" + phase + "\"}");
    }

    private static void assertOrder(Submission s) throws Exception {
        assertEquals("a", value(s, "pick"));
        assertEquals("a", value(s, "allow"));
        assertEquals(List.of(), s.warnings());
        LostAnswer loss = only(s, "pick", ORDER);
        assertEquals("a", loss.answer());
        assertEquals(List.of("a"), loss.lost());
        assertEquals("(not(name = ${pick}) or name = ${allow}) and not(stop = ${phase})",
                loss.choiceFilter());
        assertEquals(Map.of("pick", "a", "allow", "before", "phase", ""), loss.references());
        assertEquals(List.of("pick", "allow", "phase"), List.copyOf(loss.references().keySet()));
        assertEquals(Map.of("name", "a", "stop", "close"), loss.choice());
        assertEquals(List.of("zTitle", "aTitle"), loss.readers(),
                "Once per computed field, in form order, only readers of this list via this question");
    }

    @Test void orderRiskWithReadersAndAllowanceBeforeTheQuestion() throws Exception {
        assertOrder(luckyInterview(true, "", false, "open"));
    }

    @Test void orderRiskWithReadersAndAllowanceAfterTheQuestion() throws Exception {
        assertOrder(luckyInterview(false, "", false, "open"));
    }

    @Test void orderChecksEveryComputedFieldAtItsEarlierValueAndOnlyLosesSomeSelections() throws Exception {
        String filter = "not(selected( current()/../pick , name)) or tag = 'yellow'"
                + " or  /data/first  = 'yes' or  /data/second  = 'yes'";
        LoadedForm form = survey("<pick/><first/><second/><caption/>",
                bind("pick", "string", "")
                + calc("first", "if(count-selected(/data/pick) > 0, 'yes', 'no')")
                + calc("second", "if(/data/first = 'yes', 'yes', 'waiting')")
                + calc("caption", "if(/data/second = 'yes', " + READ_FIRST + ", '')"),
                many("pick", filter));
        Submission s = interview(form, "\"pick\":{\"value\":\"a b café\"}");
        assertEquals("a b café", value(s, "pick"));
        assertEquals("yes", value(s, "first"));
        assertEquals("yes", value(s, "second"));
        LostAnswer loss = only(s, "pick", ORDER);
        assertEquals("a b café", loss.answer());
        assertEquals(List.of("a", "café"), loss.lost());
        assertEquals(Map.of("first", "no", "second", "waiting", "pick", "a b café"), loss.references());
        assertEquals(Map.of("name", "a", "tag", "red"), loss.choice());
        assertEquals(List.of("caption"), loss.readers());
    }

    @Test void firstOrderSurvivesRepairThatReplacesItWithAnotherAtRiskAnswer() throws Exception {
        LoadedForm form = survey("<pick/><allow/><caption/><stopper/>",
                bind("pick", "string", "constraint=\". = 'a' or . = 'b'\"")
                + calc("allow", ALLOW) + calc("caption", AFTER_ALLOW)
                + FormWalkerRepairSupport.gate("stopper", "/data/pick = 'a'"),
                one("pick", LUCK) + FormWalkerRepairSupport.check("stopper"));
        Submission s = FormWalkerRepairSupport.run(form, fields(PICK_A),
                FormWalkerRepairSupport.rules(FormWalkerRepairSupport.rule("stopper", "pick")));
        FormWalkerRepairSupport.change(s, "stopper", "pick", "a", "b");
        LostAnswer loss = only(s, "pick", ORDER);
        assertEquals("a", loss.answer());
        assertEquals(List.of("a"), loss.lost());
        assertEquals(Map.of("pick", "a", "allow", "before"), loss.references());
    }

    @Test void erasureTakesPrecedenceOverOrderEvenWithoutALaterReader() throws Exception {
        Submission s = luckyInterview(false, "", false, "close");
        assertEquals("", value(s, "pick"));
        assertEquals(List.of(), s.warnings());
        LostAnswer loss = only(s, "pick", ERASED);
        assertEquals("a", loss.answer());
        assertEquals(List.of("a"), loss.lost());
        assertEquals(Map.of("pick", "a", "allow", "a", "phase", "close"), loss.references());
        assertEquals(List.of("zTitle", "aTitle"), loss.readers());
    }

    @Test void laterErasureReplacesOrderWithItsOwnSnapshot() throws Exception {
        Submission s = luckyInterview(false, "", true, "close");
        assertEquals("", value(s, "pick"));
        LostAnswer loss = only(s, "pick", ERASED);
        assertEquals(Map.of("pick", "a", "allow", "a", "phase", "close"), loss.references());
        assertEquals(List.of("zTitle", "aTitle", "late"), loss.readers());
    }

    @Test void walkerClearingAnAnswerAtFinalValidationPreservesOrderAndItsWarningPath() throws Exception {
        Submission s = luckyInterview(false, "constraint=\"string(/data/phase) != 'reject'\"",
                false, "reject");
        assertEquals("", value(s, "pick"));
        LostAnswer loss = only(s, "pick", ORDER);
        assertEquals("a", loss.answer());
        assertEquals(Map.of("pick", "a", "allow", "before", "phase", ""), loss.references());
        assertEquals(1, s.unsatisfiedConstraints().size());
        assertEquals(s.unsatisfiedConstraints().get(0).path(), loss.path());
        assertEquals(1, s.warnings().size());
        assertWarning(s, loss.path(), "does not hold at the end");
    }

    @Test void aReaderAloneDoesNotImplyOrderWhenTheHeldAnswerWasStillOffered() throws Exception {
        // Read the label while hidden, then offer the choice again so ERASED cannot mask a false ORDER.
        LoadedForm form = survey("<pick/><caption/><phase/><restore/>",
                bind("pick", "string", "") + calc("caption", "if(/data/phase = 'close', " + READ + ", '')")
                + bind("phase", "string", "") + bind("restore", "string", ""),
                one("pick", PHASE + " or label = /data/restore") + input("phase") + input("restore"));
        Submission s = interview(form, PICK_A, CLOSE, "\"restore\":{\"expr\":\"${caption}\"}");
        assertEquals("Apple", value(s, "restore"));
        assertEquals("a", value(s, "pick"));
        assertEquals(List.of(), s.lostAnswers());
    }

    @Test void computedAllowanceWithoutAReaderOfThisQuestionDoesNotCreateOrder() throws Exception {
        LoadedForm form = survey("<pick/><allow/><other/><unrelated/>",
                bind("pick", "string", "") + calc("allow", ALLOW) + bind("other", "string", "")
                + calc("unrelated", "jr:choice-name(/data/pick, '/data/other')"),
                one("pick", LUCK) + one("other", ""));
        Submission s = interview(form, PICK_A, "\"other\":{\"value\":\"b\"}");
        assertEquals("a", value(s, "pick"));
        assertEquals(List.of(), s.lostAnswers());
    }
}
