package ctosim;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static ctosim.AuditEvent.Type.REOPEN;
import static ctosim.FieldworkAmendment8Support.change;
import static ctosim.FieldworkAmendment8Support.config8;
import static ctosim.FormWalkerAmendment19Support.REQUIRED;
import static ctosim.FormWalkerLostAnswerSupport.*;
import static ctosim.FormWalkerRepairSupport.rule;
import static ctosim.FormWalkerRepairSupport.rules;
import static ctosim.FormWalkerTestSupport.*;
import static ctosim.TextAuditSupport.resourcePath;
import static ctosim.TextAuditSupport.visits;
import static org.junit.jupiter.api.Assertions.*;

/** Spec 16, Amendment 1. The last display is local to one submission and indexed path. */
class TextAuditLastDisplayTest {
    private static final String AUDIT = "\"textAudits\":true,\"goBackRate\":0";
    private static final String BACK = "\"textAudits\":true,\"goBackRate\":1";
    private static final String CLOSED = " /data/next/phase = 'close'";
    private static final String NORTH = "zone = if(" + CLOSED + ", 'nord', 'sud')";
    private static final List<String> NORTH_CODES = List.of("a", "café");
    private static final List<String> NORTH_LABELS = List.of("Apple", "Coffee");

    private static TextAudit writer(SimulationConfig config, String name) throws Exception {
        var catalog = FieldCatalog.load(resourcePath("last-display/" + name + ".json"));
        return TextAudit.of(catalog, config).orElseThrow();
    }

    private static List<List<String>> choiceRows(String csv, String field) {
        // The existing exporter CSV reader expects the final LF to be removed.
        var rows = SurveyCtoExporterTestSupport.csv(csv.stripTrailing());
        var header = rows.get(0);
        int path = header.indexOf("Field name");
        int codes = header.indexOf("Choice values");
        int labels = header.indexOf("Choice labels");
        return rows.stream().skip(1).filter(row -> row.get(path).equals(field))
                .map(row -> List.of(row.get(codes), row.get(labels))).toList();
    }

    private static List<AuditEvent> displays(Submission row, String field) {
        return visits(row).stream().filter(e -> e.field().equals(field)).toList();
    }

    private static void assertDisplays(Submission row, SimulationConfig config, String field,
                                       int count, List<String> codes, List<String> labels) throws Exception {
        var events = displays(row, field);
        assertEquals(count, events.size(), field);
        for (var event : events) {
            assertEquals(codes, event.choiceValues(), event::toString);
            assertEquals(labels, event.choiceLabels(), event::toString);
        }
        var cells = List.of(String.join("]|[", codes), String.join("]|[", labels));
        assertEquals(Collections.nCopies(count, cells),
                choiceRows(writer(config, "eventlog").csv(row), field), "eventlog for " + field);
        assertEquals(List.of(cells),
                choiceRows(writer(config, "summary").csv(row), field), "summary for " + field);
    }

    // Two answered questions on the second screen put it above the six-second threshold.
    // There is only one earlier screen, so the length of a go-back cannot vary.
    private static LoadedForm twoScreens(String control, String filter, String appearance) throws Exception {
        return survey(METADATA + "<pick/><next><phase/><comment/></next><log/>",
                METADATA_BINDS + bind("pick", "string", "") + bind("next/phase", "string", "")
                        + bind("next/comment", "string", "") + bind("log", "string", ""),
                selectFrom(control, "pick", filter, appearance)
                        + "<group ref=\"/data/next\" appearance=\"field-list\"><label>Update</label>"
                        + input("next/phase") + input("next/comment") + "</group>");
    }

    private static SimulationConfig closing(String audit) throws Exception {
        return config8(1, 1, audit + "," + fields(CLOSE));
    }

    @Test void goingBackReplacesTheFirstSelectOneListWithTheNewFilteredList() throws Exception {
        var config = closing(BACK);
        var row = new FormWalker(twoScreens("select1", NORTH, ""), config).walk(1);
        assertDisplays(row, config, "pick", 2, NORTH_CODES, NORTH_LABELS);
    }

    @Test void aChangedFilterWithoutAnotherVisitDoesNotRewriteTheLastDisplay() throws Exception {
        var config = closing(AUDIT);
        var row = new FormWalker(twoScreens("select1", NORTH, ""), config).walk(1);
        assertEquals("close", value(row, "next/phase"));
        assertDisplays(row, config, "pick", 1, List.of("b"), List.of("Banana"));
    }

    @Test void selectMultipleReplacesDroppedChoicesAndKeepsOverlappingChoicesInDisplayOrder() throws Exception {
        var config = closing(BACK);
        var form = twoScreens("select", "name = 'd' or " + NORTH, "");
        var row = new FormWalker(form, config).walk(1);
        assertDisplays(row, config, "pick", 2,
                List.of("a", "café", "d"), List.of("Apple", "Coffee", "Date"));
    }

    @Test void anEmptyLastDisplayClearsBothColumnsEvenOnEarlierVisits() throws Exception {
        var config = closing(BACK);
        var form = twoScreens("select", "name = 'b' and not(" + CLOSED + ")", "");
        assertDisplays(new FormWalker(form, config).walk(1), config, "pick", 2, List.of(), List.of());
    }

    @Test void aBlankFirstVisitWithNoChoicesAcquiresTheSingleChoiceShownOnReturn() throws Exception {
        var config = closing(BACK);
        var form = twoScreens("select1", "name = 'd' and " + CLOSED, "");
        assertDisplays(new FormWalker(form, config).walk(1), config, "pick", 2,
                List.of("d"), List.of("Date"));
    }

    @Test void earlierVisitsUseTheSeededPermutationOfTheReplacementList() throws Exception {
        var config = closing(BACK);
        var once = closing(AUDIT);
        for (int seed : List.of(5, 17, 31, 93)) {
            String appearance = "randomized(" + seed + ")";
            // Same seed and final choices, displayed just once on a separate walk.
            var reference = twoScreens("select", "not(name = 'd')", appearance);
            var expected = displays(new FormWalker(reference, once).walk(1), "pick").get(0);
            var labels = Map.of("a", "Apple", "b", "Banana", "café", "Coffee");
            assertEquals(List.of("a", "b", "café"), expected.choiceValues().stream().sorted().toList());
            var changing = twoScreens("select", "not(name = 'd') and " + CLOSED, appearance);
            var row = new FormWalker(changing, config).walk(1);
            assertDisplays(row, config, "pick", 2, expected.choiceValues(),
                    expected.choiceValues().stream().map(labels::get).toList());
        }
    }

    private static LoadedForm markets() throws Exception {
        var file = resourcePath("last-display/search.xml");
        return FormLoader.load(file, file.getParent());
    }

    @Test void searchReplacesLabelsEvenWhenTheCodesAndTheirOrderStayTheSame() throws Exception {
        var config = closing(BACK);
        var row = new FormWalker(markets(), config).walk(1);
        assertDisplays(row, config, "pick", 2,
                List.of("M2", "M1"), List.of("Marché, Est", "Rue \"Bleue\""));
    }

    @Test void searchReordersTheSamePairsOnEveryLineWhenOnlyFileOrderChanges() throws Exception {
        var config = config8(1, 1, BACK + "," + fields("\"phase\":{\"value\":\"later\"}"));
        var row = new FormWalker(markets(), config).walk(1);
        assertDisplays(row, config, "pick", 2,
                List.of("M1", "M2"), List.of("Original one", "Original two"));
    }

    @Test void identicalPathsInDifferentSubmissionsKeepTheirOwnLastChoices() throws Exception {
        var config = config8(32, 1, BACK);
        var rows = new Fieldwork(markets(), config).walkAll();
        var summary = writer(config, "summary");
        var files = summary.files(rows);
        var byPeriod = Map.of(
                "close", List.of("M2]|[M1", "Marché, Est]|[Rue \"Bleue\""),
                "later", List.of("M1]|[M2", "Original one]|[Original two"));
        var periods = new java.util.HashSet<String>();
        for (var row : rows) {
            String period = value(row, "next/phase");
            periods.add(period);
            var cells = byPeriod.get(period);
            assertNotNull(cells, period);
            var picks = displays(row, "pick");
            assertEquals(2, picks.size());
            for (var pick : picks) {
                assertEquals(cells.get(0), String.join("]|[", pick.choiceValues()), row::toString);
                assertEquals(cells.get(1), String.join("]|[", pick.choiceLabels()), row::toString);
            }
            var csv = files.get(summary.fileName(row));
            assertNotNull(csv, summary.fileName(row));
            assertEquals(List.of(cells), choiceRows(csv, "pick"), summary.fileName(row));
        }
        assertEquals(byPeriod.keySet(), periods, "Both last displays should occur in the seeded batch");
    }

    private static LoadedForm blocked() throws Exception {
        // Entering ready narrows phase to a,b. Only b unblocks stop, changing both downstream lists.
        return survey(METADATA + "<phase>a</phase><ready/><pick/><stop/><log/>",
                METADATA_BINDS + bind("phase", "string", "") + bind("ready", "string", REQUIRED)
                        + bind("pick", "string", REQUIRED)
                        + bind("stop", "string", REQUIRED + " constraint=\" /data/phase = 'b'\"")
                        + bind("log", "string", ""),
                one("phase", "string-length( /data/ready ) = 0 or name = 'a' or name = 'b'")
                        + input("ready")
                        + one("pick", "name = if( /data/phase = 'b', 'b', 'a')")
                        + one("stop", "zone = if( /data/phase = 'b', 'nord', 'est')"));
    }

    @Test void repairRewritesTheBlockedVisitAndTheEarlierQuestionAnsweredAgain() throws Exception {
        var config = config8(1, 1, AUDIT + "," + rules(rule("stop", "phase")));
        var row = new FormWalker(blocked(), config).walk(1);
        assertEquals(1, row.repairs().size());
        assertDisplays(row, config, "phase", 2, List.of("a", "b"), List.of("Apple", "Banana"));
        assertDisplays(row, config, "stop", 2, NORTH_CODES, NORTH_LABELS);
        assertDisplays(row, config, "pick", 2, List.of("b"), List.of("Banana"));
    }

    @Test void reopeningSupersedesBothTheOriginalAndTheFirstFinalisationDisplay() throws Exception {
        // Required pick offers a initially, b at first finalisation, d after correction.
        var form = survey(METADATA + "<pick/><phase/><log/>",
                METADATA_BINDS + bind("pick", "string", REQUIRED) + bind("phase", "string", "")
                        + bind("log", "string", ""),
                one("pick", "name = if( /data/phase = 'later', 'd', if( /data/phase = 'close', 'b', 'a'))")
                        + input("phase"));
        var config = config8(1, 1, AUDIT + "," + fields(CLOSE), change("phase", "later"));
        var row = new Fieldwork(form, config).walkAll().get(0);
        assertDisplays(row, config, "pick", 3, List.of("d"), List.of("Date"));
        var picks = displays(row, "pick");
        var reopen = row.audit().stream().filter(e -> e.type() == REOPEN).findFirst().orElseThrow();
        assertTrue(picks.get(1).formTime() < reopen.formTime());
        assertTrue(reopen.formTime() < picks.get(2).formTime());
    }

    @Test void reopeningDoesNotReviseChoicesOfAQuestionThatWasNeverRedisplayed() throws Exception {
        var form = survey(METADATA + "<phase/><pick/><log/>",
                METADATA_BINDS + bind("phase", "string", "") + bind("pick", "string", REQUIRED)
                        + bind("log", "string", ""),
                input("phase") + one("pick", "name = 'a' or (name = 'b' and /data/phase = 'later')"));
        var config = config8(1, 1, AUDIT + "," + fields(CLOSE), change("phase", "later"));
        var row = new Fieldwork(form, config).walkAll().get(0);
        assertEquals("later", value(row, "phase"));
        assertDisplays(row, config, "pick", 1, List.of("a"), List.of("Apple"));
    }

    @Test void correctingOneNestedRepeatKeepsBothOuterAndInnerPositionsInTheKey() throws Exception {
        var form = survey(METADATA + "<size>2</size><family jr:template=\"\">"
                        + "<member jr:template=\"\"><phase/><pick/></member></family><log/>",
                METADATA_BINDS + bind("size", "int", "") + bind("family/member/phase", "string", "")
                        + bind("family/member/pick", "string", REQUIRED) + bind("log", "string", ""),
                "<repeat nodeset=\"/data/family\" jr:count=\"/data/size\">"
                        + "<repeat nodeset=\"/data/family/member\" jr:count=\"/data/size\">"
                        + input("family/member/phase")
                        + one("family/member/pick", "zone = if(current()/../phase = 'later', 'nord', 'sud')")
                        + "</repeat></repeat>");
        var correction = FieldworkAmendment9Support.rule("phase", "later", 1, "[1,2]", null);
        var config = config8(1, 1, AUDIT + "," + fields(CLOSE), correction);
        var row = new Fieldwork(form, config).walkAll().get(0);
        assertDisplays(row, config, "family[1]/member[2]/pick", 2, NORTH_CODES, NORTH_LABELS);
        for (var path : List.of("family[1]/member[1]/pick", "family[2]/member[1]/pick",
                                "family[2]/member[2]/pick")) {
            assertDisplays(row, config, path, 1, List.of("b"), List.of("Banana"));
        }
    }

    @Test void aResentCopySharesAllRevisedEventsAndBothFilesUseTheLastDisplay() throws Exception {
        // With two interviews and one enumerator, only #2 can be the target.
        var config = config8(2, 1, BACK + "," + fields(CLOSE))
                .withProblems(InjectedProblemsTestSupport.only("resent", 0.5));
        var rows = new Fieldwork(markets(), config).walkAll();
        assertDisplays(rows.get(0), config, "pick", 2,
                List.of("M2", "M1"), List.of("Marché, Est", "Rue \"Bleue\""));
        assertEquals(rows.get(0).audit(), rows.get(1).audit());
        var writer = writer(config, "eventlog");
        var files = writer.files(rows);
        assertEquals(2, files.size());
        for (var row : rows) {
            assertEquals(writer.csv(rows.get(0)), files.get(writer.fileName(row)));
        }
    }
}
