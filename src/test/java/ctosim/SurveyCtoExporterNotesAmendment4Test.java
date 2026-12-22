package ctosim;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.SurveyCtoExporterTestSupport.*;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;

class SurveyCtoExporterNotesAmendment4Test {
    private static final String MAIN = "Notes.csv";
    private static final String MEMBERS = "Notes-main-member.csv";
    private static final String VISITS = "Notes-detail-visit.csv";
    private static final String BEFORE = "SubmissionDate,welcome__shown,welcome__final,caption,"
            + "early__shown,early__final,late__shown,late__final,";
    private static final String AFTER = "answer,closing__shown,closing__final,instanceID,formdef_version,KEY";
    private static final String MEMBER_HEADER = "status__shown,status__final,SET-OF-visit,"
            + "tail__shown,tail__final,PARENT_KEY,KEY,SET-OF-member";
    private static final String VISIT_HEADER = "alert__shown,alert__final,extra__shown,extra__final,"
            + "PARENT_KEY,KEY,SET-OF-visit";

    @TempDir Path directory;
    private LoadedForm form;
    private FieldCatalog catalog;
    private SurveyCtoExporter exporter;

    @BeforeEach
    void enableNoteColumns() throws Exception {
        form = load(resource("notes.xml"));
        catalog = catalogJson(directory, resource("notes-catalog.json"));
        exporter = new SurveyCtoExporter(catalog, form, "example", true);
    }

    private static Submission interview(LoadedForm definition) throws Exception {
        var config = SimulationConfig.parse(resource("notes-config.json"), "notes-config.json");
        return new FormWalker(definition, config).walk(1);
    }

    private static String key(Submission submission) throws Exception {
        return FormWalkerTestSupport.value(submission, "meta/instanceID");
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void notesOverloadRetainsConstructorValidation(boolean notes) throws Exception {
        var other = catalogJson(directory, resource("notes-catalog.json").replace("export_test", "other"));
        assertAll(
                () -> assertThrows(NullPointerException.class,
                        () -> new SurveyCtoExporter(null, form, "example", notes)),
                () -> assertThrows(NullPointerException.class,
                        () -> new SurveyCtoExporter(catalog, null, "example", notes)),
                () -> assertThrows(NullPointerException.class,
                        () -> new SurveyCtoExporter(catalog, form, null, notes)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new SurveyCtoExporter(catalog, form, "", notes)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new SurveyCtoExporter(catalog, form, "bad.host", notes)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new SurveyCtoExporter(other, form, "example", notes)));
    }

    @Test
    void noteRecognitionIsCaseInsensitive() throws Exception {
        var fields = catalogJson(directory, resource("notes-catalog.json").replace("\"note\"", "\"NoTe\""));
        var mixed = new SurveyCtoExporter(fields, form, "example", true);
        assertEquals(BEFORE + AFTER, mixed.wide(List.of()));
        assertEquals(VISIT_HEADER, mixed.longFiles(List.of()).get(VISITS));
    }

    @Test
    void emptyExportIncludesNoteHeadersEvenInEmptyRepeatFilesButHasNoWideInstances() {
        assertEquals(BEFORE + AFTER, exporter.wide(List.of()));
        assertEquals(Map.of(MAIN, BEFORE + "SET-OF-member," + AFTER,
                        MEMBERS, MEMBER_HEADER, VISITS, VISIT_HEADER),
                exporter.longFiles(List.of()));
    }

    @Test
    void widePairsStayTogetherAtTheirCatalogPositionsWithOuterThenInnerSuffixes() {
        Submission twoMembers = submission(1, "uuid:a", """
                <main>
                  <member><detail><visit/></detail></member>
                  <member/>
                </main>""");
        Submission twoVisits = submission(2, "uuid:b", """
                <main><member><detail><visit/><visit/></detail></member></main>""");
        String wide = exporter.wide(List.of(twoMembers, twoVisits));
        assertEquals(BEFORE
                + "status__shown_1,status__final_1,"
                + "alert__shown_1_1,alert__final_1_1,extra__shown_1_1,extra__final_1_1,"
                + "alert__shown_1_2,alert__final_1_2,extra__shown_1_2,extra__final_1_2,"
                + "tail__shown_1,tail__final_1,"
                + "status__shown_2,status__final_2,"
                + "alert__shown_2_1,alert__final_2_1,extra__shown_2_1,extra__final_2_1,"
                + "alert__shown_2_2,alert__final_2_2,extra__shown_2_2,extra__final_2_2,"
                + "tail__shown_2,tail__final_2," + AFTER, wide.lines().findFirst().orElseThrow());
    }

    @Test
    void bothLayoutsExportAllFourFlagCombinationsAndKeepReadOnlyTextAsText() throws Exception {
        var input = List.of(interview(form));
        // Answering yes hides early and reveals late after the walker has passed both.
        for (String output : List.of(exporter.wide(input), exporter.longFiles(input).get(MAIN))) {
            var cells = row(output, 1);
            assertEquals(List.of("1", "1", "Café, Est", "1", "0", "0", "1", "yes", "0", "0"),
                    Arrays.asList(cells.get("welcome__shown"), cells.get("welcome__final"), cells.get("caption"),
                            cells.get("early__shown"), cells.get("early__final"),
                            cells.get("late__shown"), cells.get("late__final"), cells.get("answer"),
                            cells.get("closing__shown"), cells.get("closing__final")));
        }
    }

    @Test
    void wideUsesBothRepeatIndicesAndLeavesHolesWhereTheEnclosingGroupWasHidden() throws Exception {
        var values = csv(exporter.wide(List.of(interview(form)))).get(1);
        // Each member has status, two visits (alert and extra), then tail.
        // The final answer hides extra and reveals tail in both members.
        assertEquals(List.of(
                "0", "0",   "1", "1", "", "",   "0", "0", "1", "0",   "0", "1",
                "1", "1",   "1", "1", "", "",   "1", "1", "1", "0",   "0", "1"),
                values.subList(8, values.size() - 6));
    }

    @Test
    void longMainKeepsTheSetLinkBetweenTheGroupedAndClosingNotes() throws Exception {
        var s = interview(form);
        String id = key(s);
        var values = csv(exporter.longFiles(List.of(s)).get(MAIN)).get(1);
        assertEquals(List.of("1", "1", "Café, Est", "1", "0", "0", "1",
                        id + "/main-member", "yes", "0", "0"),
                values.subList(1, values.size() - 3));
    }

    @Test
    void memberFilePlacesNotePairsOnEachSideOfTheNestedSetLink() throws Exception {
        var s = interview(form);
        String id = key(s);
        String set = id + "/main-member";
        String first = set + "[1]";
        String second = set + "[2]";
        assertEquals(MEMBER_HEADER
                + "\n0,0," + first + "/detail-visit,0,1," + id + "," + first + "," + set
                + "\n1,1," + second + "/detail-visit,0,1," + id + "," + second + "," + set,
                exporter.longFiles(List.of(s)).get(MEMBERS));
    }

    @Test
    void visitFileRestartsIndicesForEachMemberAndDistinguishesFalseFromAbsent() throws Exception {
        var s = interview(form);
        String first = key(s) + "/main-member[1]";
        String second = key(s) + "/main-member[2]";
        String a = first + "/detail-visit";
        String b = second + "/detail-visit";
        assertEquals(VISIT_HEADER
                + "\n1,1,,," + first + "," + a + "[1]," + a
                + "\n0,0,1,0," + first + "," + a + "[2]," + a
                + "\n1,1,,," + second + "," + b + "[1]," + b
                + "\n1,1,1,0," + second + "," + b + "[2]," + b,
                exporter.longFiles(List.of(s)).get(VISITS));
    }

    @Test
    void recordsForRetiredNotesAndSameNamedNotesUnderAnotherGroupAreIgnored() throws Exception {
        LoadedForm older = load(resource("notes.xml").replace("welcome", "retired").replace("panel", "former"));
        var input = List.of(interview(older));
        for (String output : List.of(exporter.wide(input), exporter.longFiles(input).get(MAIN))) {
            var rows = csv(output);
            assertFalse(rows.get(0).contains("retired__shown"));
            assertFalse(rows.get(0).contains("retired__final"));
            assertEquals(List.of("SubmissionDate", "welcome__shown", "welcome__final", "caption",
                    "early__shown", "early__final", "late__shown", "late__final"),
                    rows.get(0).subList(0, 8));
            assertEquals(List.of("", "", "", "", "", "", ""), rows.get(1).subList(1, 8));
            assertEquals("0", row(output, 1).get("closing__final"));
        }
    }

    @Test
    void xmlTextAndEmptyElementsCannotSupplyFlagsForAnUnrecordedSubmission() throws Exception {
        Submission external = submission(2, "uuid:external", """
                <welcome>1</welcome><panel><caption>北</caption><early/><late>0</late></panel>
                <main><member><status>1</status><detail><visit><alert>1</alert></visit></detail></member></main>
                """);
        var input = List.of(interview(form), external);
        var files = exporter.longFiles(input);
        var wide = csv(exporter.wide(input)).get(2);
        assertEquals(List.of("", "", "北", "", "", "", ""), wide.subList(1, 8));
        // The one real visit and every padded instance must be equally blank.
        assertEquals(java.util.Collections.nCopies(27, ""), wide.subList(8, wide.size() - 3));
        assertEquals(List.of("", "", "北", "", "", "", "", "uuid:external/main-member", "", "", ""),
                csv(files.get(MAIN)).get(2).subList(1, 12));
        assertEquals(List.of("", "", "uuid:external/main-member[1]/detail-visit", "", ""),
                csv(files.get(MEMBERS)).get(3).subList(0, 5));
        assertEquals(List.of("", "", "", ""), csv(files.get(VISITS)).get(5).subList(0, 4));
    }

    @Test
    void identicalInstanceXmlWithoutTheTraceDoesNotReuseCachedFlags() throws Exception {
        var s = interview(form);
        var copy = Submission.of(s.number(), s.instanceXml(), s.start(), s.end(), s.submitted());
        String recorded = exporter.wide(List.of(s));
        assertEquals("1", row(recorded, 1).get("early__shown"));
        assertEquals("", row(exporter.wide(List.of(copy)), 1).get("early__shown"));
        assertEquals(recorded, exporter.wide(List.of(s)));
    }

    @Test
    void noCatalogNotesMeansEvenPopulatedRecordsCannotChangeTheExport() throws Exception {
        var textOnly = catalogJson(directory, resource("notes-catalog.json").replace("\"note\"", "\"text\""));
        var enabled = new SurveyCtoExporter(textOnly, form, "example", true);
        var original = new SurveyCtoExporter(textOnly, form, "example");
        var input = List.of(interview(form));
        assertEquals(original.wide(input), enabled.wide(input));
        assertEquals(original.longFiles(input), enabled.longFiles(input));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void disabledAndOriginalConstructorsOmitAllNoteColumnsRegardlessOfRecords(boolean original)
            throws Exception {
        var plain = original ? new SurveyCtoExporter(catalog, form, "example")
                : new SurveyCtoExporter(catalog, form, "example", false);
        var s = interview(form);
        var input = List.of(s);
        var withoutRecords = List.of(Submission.of(s.number(), s.instanceXml(), s.start(), s.end(), s.submitted()));
        String wide = plain.wide(input);
        var files = plain.longFiles(input);
        assertEquals("SubmissionDate,caption,answer,instanceID,formdef_version,KEY",
                wide.lines().findFirst().orElseThrow());
        assertEquals("SubmissionDate,caption,SET-OF-member,answer,instanceID,formdef_version,KEY",
                files.get(MAIN).lines().findFirst().orElseThrow());
        assertEquals("SET-OF-visit,PARENT_KEY,KEY,SET-OF-member",
                files.get(MEMBERS).lines().findFirst().orElseThrow());
        assertEquals("PARENT_KEY,KEY,SET-OF-visit", files.get(VISITS).lines().findFirst().orElseThrow());
        assertEquals(plain.wide(withoutRecords), wide);
        assertEquals(plain.longFiles(withoutRecords), files);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void writeAllUsesTheRequestedModeForEveryFile(boolean notes) throws Exception {
        var writer = new SurveyCtoExporter(catalog, form, "example", notes);
        var input = List.of(interview(form));
        writer.writeAll(input, directory);
        assertArrayEquals(writer.wide(input).getBytes(UTF_8), Files.readAllBytes(directory.resolve("Notes_WIDE.csv")));
        var files = writer.longFiles(input);
        for (String name : List.of(MAIN, MEMBERS, VISITS)) {
            assertArrayEquals(files.get(name).getBytes(UTF_8), Files.readAllBytes(directory.resolve(name)), name);
        }
    }
}
