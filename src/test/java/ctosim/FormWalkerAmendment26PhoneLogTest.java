package ctosim;

import java.util.List;
import org.junit.jupiter.api.Test;

import static ctosim.FieldworkAmendment8Support.change;
import static ctosim.FieldworkAmendment8Support.oneRow;
import static ctosim.FormWalkerAmendment12Support.pause;
import static ctosim.FormWalkerAmendment12Support.pausedSettings;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerAmendment26PhoneLogTest {
    private static LoadedForm calls() throws Exception {
        return loadXml(resource("amendment26/calls.xml"));
    }

    private static String log(long screenSeconds) {
        return "Form started||0\nForm exited||" + screenSeconds;
    }

    @Test
    void noTimeOnScreenStillProducesBothLinesWithNoTrailingNewline() throws Exception {
        var form = form("<calls/><day/>", bind("calls", "string", "calculate=\"phone-call-log()\"")
                + bind("day", "date", ""), """
                <input ref="/data/day" appearance="background"><label>Day</label></input>
                """);
        var s = new FormWalker(form, completeConfig()).walk(1);
        assertEquals(0, seconds(s));
        assertEquals(log(0), value(s, "calls"));
    }

    @Test
    void theLogUsesAllScreenSecondsWhileCallDurationRemainsZero() throws Exception {
        var s = new FormWalker(calls(), completeConfig()).walk(1);
        assertEquals(203, seconds(s));
        assertEquals(log(203), value(s, "calls"));
        assertEquals("0", value(s, "talk"));
        assertEquals(List.of(), s.warnings());
        assertEquals(List.of(), s.formErrors());
    }

    @Test
    void directAndTransitiveReadersSeeTheFinalMultilineText() throws Exception {
        var s = new FormWalker(calls(), completeConfig()).walk(1);
        String decorated = "[" + log(seconds(s)) + "]";
        assertEquals(decorated, value(s, "decorated"));
        assertEquals(Integer.toString(decorated.length()), value(s, "size"));
    }

    @Test
    void aCallInsideAnExpressionWorksWithoutAnyDurationField() throws Exception {
        var form = form("<summary/><answer/>",
                bind("summary", "string", "calculate=\"concat('appels: ', phone-call-log(), ' !')\"")
                + bind("answer", "string", ""), input("answer"));
        var walker = new FormWalker(form, completeConfig());
        var first = walker.walk(1);
        for (var s : List.of(first, walker.walk(2), walker.walk(3))) {
            assertElapsed(s, 1);
            assertEquals("appels: " + log(seconds(s)) + " !", value(s, "summary"));
        }
        assertSameSubmission(first, walker.walk(1));
    }

    @Test
    void everyRepeatInstanceGetsTheSameFinalExitTimeIncludingLaterQuestions() throws Exception {
        var form = form("<row jr:template=\"\"><calls/><answer/></row><after/>",
                bind("row/calls", "string", "calculate=\"phone-call-log()\"")
                + bind("row/answer", "int", "") + bind("after", "string", ""),
                "<repeat nodeset=\"/data/row\">" + input("row/answer") + "</repeat>" + input("after"));
        var s = walk(form, "\"seed\":17,\"missingRate\":0,\"repeats\":{\"min\":2,\"max\":2}");
        assertElapsed(s, 3);
        assertEquals(log(seconds(s)), value(s, "row[1]/calls"));
        assertEquals(log(seconds(s)), value(s, "row[2]/calls"));
    }

    @Test
    void anOvernightPauseIsExcludedFromTheExitTime() throws Exception {
        var s = pause(calls(), pausedSettings("")).submission();
        long screen = Long.parseLong(value(s, "elapsed"));
        assertTrue(screen > 0 && seconds(s) > screen);
        assertEquals(log(screen), value(s, "calls"));
        assertEquals("0", value(s, "talk"));
    }

    @Test
    void aCorrectionRefreshesTheLogAndItsReadersUsingBothSessionsButNoClosedTime() throws Exception {
        var pair = oneRow(calls(), "\"fields\":{\"first\":{\"value\":\"old\"}}", change("first", "new"));
        var s = pair.result();
        assertEquals("new", value(s, "first"));
        long screen = Long.parseLong(value(s, "elapsed"));
        assertTrue(screen > seconds(pair.original()));
        assertTrue(screen < seconds(s));
        assertEquals(log(screen), value(s, "calls"));
        assertEquals("[" + log(screen) + "]", value(s, "decorated"));
        assertEquals("0", value(s, "talk"));
    }
}
