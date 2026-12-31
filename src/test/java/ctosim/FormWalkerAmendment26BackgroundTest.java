package ctosim;

import java.util.List;
import org.junit.jupiter.api.Test;

import static ctosim.FieldworkAmendment8Support.*;
import static ctosim.FormWalkerTestSupport.*;
import static ctosim.TextAuditSupport.fields;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerAmendment26BackgroundTest {
    private static final String AUDIT = "\"textAudits\":true,\"goBackRate\":0";
    private static final String OVERRIDES = """
            "fields":{"day":{"value":"2030-01-02"},"clock":{"value":"19:42:00"}}
            """;

    private static LoadedForm background() throws Exception {
        return loadXml(resource("amendment26/background.xml"));
    }

    private static String control(String name, String appearance) {
        return "<input ref=\"/data/" + name + "\" appearance=\"" + appearance
                + "\"><label>" + name + "</label></input>";
    }

    private static void noIssues(Submission s) {
        assertAll(() -> assertEquals(List.of(), s.warnings()),
                () -> assertEquals(List.of(), s.formErrors()),
                () -> assertEquals(List.of(), s.unsatisfiedConstraints()),
                () -> assertEquals(List.of(), s.blockingNotes()),
                () -> assertEquals(List.of(), s.repairs()));
    }

    @Test
    void requiredBackgroundQuestionsStayBlankWithoutCountingOrBlocking() throws Exception {
        var s = new FormWalker(background(), completeConfig()).walk(1);
        for (String field : List.of("day", "clock")) {
            assertEquals(1, count(s, field), field);
            assertEquals("", value(s, field), field);
        }
        assertFalse(value(s, "shown").isEmpty());
        assertEquals(1, s.answered());
        noIssues(s);
    }

    @Test
    void requiredReadOnlyBackgroundControlsAreNotBlockingNotes() throws Exception {
        String required = "readonly=\"true()\" required=\"true()\"";
        var form = form("<day/><clock/><shown/>",
                bind("day", "date", required) + bind("clock", "time", required)
                + bind("shown", "string", ""),
                control("day", "background") + control("clock", "background") + input("shown"));
        var s = walk(form, AUDIT + ",\"missingRate\":0");
        assertEquals(List.of("shown"), fields(s));
        noIssues(s);
    }

    @Test
    void onlyTheVisibleQuestionHasAVisitTimeAndSpeedViolation() throws Exception {
        var s = walk(background(), AUDIT + ",\"seed\":331,\"missingRate\":0,\"speedViolationRate\":1");
        assertAll(() -> assertEquals(List.of("shown"), fields(s)),
                () -> assertEquals(90, seconds(s)),
                () -> assertEquals("90", value(s, "elapsed")),
                () -> assertEquals("shown", value(s, "violations")));
    }

    @Test
    void overridesCannotFillBlankBackgroundControls() throws Exception {
        var walker = new FormWalker(background(), config(OVERRIDES));
        assertEquals(List.of(), walker.configWarnings());
        var s = walker.walk(1);
        assertEquals("", value(s, "day"));
        assertEquals("", value(s, "clock"));
        noIssues(s);
    }

    @Test
    void ignoredOverridesAreNotConvertedOrReported() throws Exception {
        var walker = new FormWalker(background(), config("""
                "fields":{"day":{"value":"bad-date"},"clock":{"value":"bad-time"}}
                """));
        assertEquals(List.of(), walker.configWarnings());
        noIssues(walker.walk(1));
    }

    private static LoadedForm defaults(String attributes) throws Exception {
        return clockForm("<day>2024-02-29</day><clock>12:34:00</clock><shown/>",
                bind("day", "date", attributes) + bind("clock", "time", attributes)
                        + bind("shown", "string", ""),
                control("day", "background compact") + control("clock", "minimal background")
                        + input("shown"));
    }

    private static void defaultsRemain(Submission s) throws Exception {
        assertEquals("2024-02-29", value(s, "day"));
        assertTrue(value(s, "clock").startsWith("12:34:00"), s.instanceXml());
        assertEquals(List.of("shown"), fields(s));
        noIssues(s);
    }

    @Test
    void theFormDefaultsSurviveEvenWhenAnOverrideWouldReplaceThem() throws Exception {
        defaultsRemain(walk(defaults(""), AUDIT + "," + OVERRIDES));
    }

    @Test
    void constraintsOnUndisplayedDefaultsCannotTriggerReansweringOrClearing() throws Exception {
        defaultsRemain(walk(defaults("required=\"true()\" constraint=\"false()\""),
                AUDIT + ",\"repairs\":[{\"blocker\":\"*\"}]"));
    }

    @Test
    void correctionsToBackgroundDefaultsAreIgnoredWithoutReopeningOrReportingAnError() throws Exception {
        var pair = oneRow(defaults(""), AUDIT,
                change("day", "2031-12-30"), change("clock", "08:15:00"));
        assertEquals(List.of(), pair.plan().configWarnings());
        assertEquals(List.of(), pair.plan().warnings());
        assertEquals(List.of(), pair.plan().problems());
        unchangedExceptWarnings(pair.original(), pair.result());
        defaultsRemain(pair.result());
    }

    @Test
    void aRealCorrectionDoesNotApplyADrawnBackgroundCorrectionAlongsideIt() throws Exception {
        var pair = oneRow(defaults(""), AUDIT + ",\"fields\":{\"shown\":{\"value\":\"before\"}}",
                change("shown", "after"), change("day", null), change("clock", null));
        var s = pair.result();
        assertEquals("after", value(s, "shown"));
        assertEquals(value(pair.original(), "day"), value(s, "day"));
        assertEquals(value(pair.original(), "clock"), value(s, "clock"));
        assertFalse(fields(s).contains("day"));
        assertFalse(fields(s).contains("clock"));
        assertEquals(List.of(), pair.plan().configWarnings());
        noIssues(s);
    }

    @Test
    void backgroundCalculationsStillFollowALaterAnswerAndFeedTheirReaders() throws Exception {
        var form = form("<day/><clock/><shown/><copy/>",
                bind("day", "date", "calculate=\"if(/data/shown = 'yes', '2024-02-29', '2024-01-01')\"")
                + bind("clock", "time", "calculate=\"if(/data/shown = 'yes', '12:34:00', '06:00:00')\"")
                + bind("shown", "string", "") + bind("copy", "string", "calculate=\"string(/data/day)\""),
                control("day", "background") + control("clock", "background") + input("shown"));
        var s = walk(form, AUDIT + """
                ,"fields":{"shown":{"value":"yes"},"day":{"value":"2030-03-01"},"clock":{"value":"09:00:00"}}
                """);
        defaultsRemain(s);
        assertEquals("2024-02-29", value(s, "copy"));
        assertEquals(1, s.answered());
    }

    @Test
    void eachRepeatSkipsOnlyTheUndisplayedControlsOfItsScreen() throws Exception {
        var form = form("<row jr:template=\"\"><screen><day/><shown/><clock/></screen></row>",
                bind("row/screen/day", "date", "required=\"true()\"") + bind("row/screen/clock", "time", "")
                + bind("row/screen/shown", "int", ""),
                "<repeat nodeset=\"/data/row\"><group ref=\"/data/row/screen\" appearance=\"field-list\">"
                + "<label>Row</label>" + control("row/screen/day", "background") + input("row/screen/shown")
                + control("row/screen/clock", "background")
                + "</group></repeat>");
        var s = walk(form, AUDIT + ",\"repeats\":{\"min\":2,\"max\":2},\"missingRate\":0");
        assertEquals(List.of("row[1]/screen[1]/shown", "row[2]/screen[1]/shown"), fields(s));
        assertEquals(2, s.answered());
        for (int i = 1; i <= 2; i++) {
            assertEquals("", value(s, "row[" + i + "]/screen/day"));
            assertEquals("", value(s, "row[" + i + "]/screen/clock"));
        }
        noIssues(s);
    }

    @Test
    void aSubstringIsNotTheWordAndOtherTypesWithTheWordAreStillAsked() throws Exception {
        var form = form("<day/><clock/><stamp/><gps/><text/>",
                bind("day", "date", "") + bind("clock", "time", "") + bind("stamp", "dateTime", "")
                + bind("gps", "geopoint", "") + bind("text", "string", ""),
                control("day", "backgrounded") + control("clock", "nonbackground")
                + control("stamp", "background") + control("gps", "background") + control("text", "background"));
        var s = walk(form, AUDIT + ",\"missingRate\":0,\"seed\":231");
        var visible = List.of("day", "clock", "stamp", "gps", "text");
        assertEquals(visible, fields(s));
        assertEquals(visible.size(), s.answered());
        for (String name : visible) assertFalse(value(s, name).isBlank(), name);
        noIssues(s);
    }
}
