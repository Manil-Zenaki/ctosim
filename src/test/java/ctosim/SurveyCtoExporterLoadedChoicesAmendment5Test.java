package ctosim;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static ctosim.SurveyCtoExporterTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class SurveyCtoExporterLoadedChoicesAmendment5Test {
    private SurveyCtoExporter exporter;

    @BeforeEach
    void setUp(@TempDir Path dir) throws Exception {
        exporter = new SurveyCtoExporter(catalog(dir, "Choices", "v5",
                field("places", "select_multiple locations", "places", 2),
                field("codes", "select_multiple locations", "codes", 3),
                field("plain", "select_multiple fixed", "plain", 4),
                field("area", "begin repeat", "area", 5),
                field("visit", "begin repeat", "area/visit", 6),
                field("picks", "select_multiple items", "area/visit/picks", 7)),
                load(resource("loaded-choices-a5.xml")), "example");
    }

    private void assertHeadersWithoutAreaInstances(List<Submission> batch, String... choices) {
        var header = new ArrayList<>(List.of("SubmissionDate"));
        header.addAll(List.of(choices));
        header.addAll(List.of("plain", "plain_2", "plain_1"));
        var longHeader = new ArrayList<>(header);
        longHeader.add("SET-OF-area");
        var suffix = List.of("instanceID", "formdef_version", "KEY");
        header.addAll(suffix);
        longHeader.addAll(suffix);
        assertEquals(header, csv(exporter.wide(batch)).get(0));
        assertEquals(longHeader, csv(exporter.longFiles(batch).get("Choices.csv")).get(0));
    }

    @Test
    void eachQuestionGetsOnlyItsObservedValuesWithSignedIntegersBeforeCharacterOrder() {
        var first = submission(5, "uuid:a",
                "<places>é Z 10 -2 west-coast-1 0 2</places><codes>99</codes><plain>1</plain>");
        var last = submission(2, "uuid:b",
                "<places>2 -11 a 1 10 3b</places><codes>xyz 7</codes><plain>3</plain>");
        for (var batch : List.of(List.of(first, last), List.of(last, first))) {
            assertHeadersWithoutAreaInstances(batch, "places", "places__11", "places__2", "places_0", "places_1",
                    "places_2", "places_10", "places_3b", "places_Z", "places_a", "places_west_coast_1",
                    "places_é", "codes", "codes_7", "codes_99", "codes_xyz");
        }
    }

    @Test
    void ownColumnKeepsSelectionOrderAndDummiesMatchWholeItemsIncludingRepeatedOnes() {
        var batch = List.of(
                submission(1, "a", "<places>10 2 10</places><codes>north-east</codes>"),
                submission(2, "b", "<places>1 -2</places><codes/>"),
                submission(3, "c", "<places/>"),
                submission(4, "d", ""));
        for (String file : List.of(exporter.wide(batch), exporter.longFiles(batch).get("Choices.csv"))) {
            var table = csv(file);
            assertEquals(List.of("places", "places__2", "places_1", "places_2", "places_10",
                    "codes", "codes_north_east"), table.get(0).subList(1, 8));
            assertEquals(List.of("10 2 10", "0", "0", "1", "1", "north-east", "1"), table.get(1).subList(1, 8));
            assertEquals(List.of("1 -2", "1", "1", "0", "0", "", "0"), table.get(2).subList(1, 8));
            assertEquals(List.of("", "0", "0", "0", "0", "", ""), table.get(3).subList(1, 8));
            assertEquals(List.of("", "", "", "", "", "", ""), table.get(4).subList(1, 8));
        }
    }

    @Test
    void exportingSubsetsRebuildsTheHeaderEvenWhenEveryValueDisappears() {
        var a = submission(1, "a", "<places>4</places>");
        var b = submission(2, "b", "<places>8</places><codes>foo</codes>");
        assertHeadersWithoutAreaInstances(List.of(a, b), "places", "places_4", "places_8", "codes", "codes_foo");
        assertHeadersWithoutAreaInstances(List.of(a), "places", "places_4", "codes");
        List<Submission> empty = List.of();
        for (var batch : List.of(List.of(submission(3, "c", "<places/><codes/>"), submission(4, "d", "")), empty)) {
            assertHeadersWithoutAreaInstances(batch, "places", "codes");
            assertEquals(List.of(List.of("picks", "PARENT_KEY", "KEY", "SET-OF-visit")),
                    csv(exporter.longFiles(batch).get("Choices-visit.csv")));
        }
    }

    private static List<Submission> visits() {
        return List.of(
                submission(1, "a", """
                        <area><visit_count>1</visit_count>
                          <visit><picks>8</picks></visit><visit><picks>X-y 8</picks></visit>
                        </area>
                        <area><visit_count>0</visit_count><visit><picks>2</picks></visit></area>
                        """),
                submission(2, "b", """
                        <area><visit_count>2</visit_count><visit><picks/></visit><visit/></area>
                        <area><visit_count>1</visit_count><visit><picks>-1 2</picks></visit></area>
                        """));
    }

    @Test
    void everyWideBlockUsesTheUnionAcrossParentsSubmissionsAndRetainedVisits() {
        var rows = csv(exporter.wide(visits()));
        var expected = new ArrayList<String>();
        for (int area = 1; area <= 2; area++) {
            expected.add("visit_count_" + area);
            for (int visit = 1; visit <= 2; visit++) {
                for (String name : List.of("picks", "picks__1", "picks_2", "picks_8", "picks_X_y")) {
                    expected.add(name + "_" + area + "_" + visit);
                }
            }
        }
        // Date, two empty loaded questions and the three fixed-choice columns precede area.
        assertEquals(expected, rows.get(0).subList(6, rows.get(0).indexOf("instanceID")));
        assertEquals(List.of("1", "8", "0", "0", "1", "0", "X-y 8", "0", "0", "1", "1",
                             "0", "2", "0", "1", "0", "0", "", "", "", "", ""), rows.get(1).subList(6, 28));
        assertEquals(List.of("2", "", "0", "0", "0", "0", "", "", "", "", "",
                             "1", "-1 2", "1", "1", "0", "0", "", "", "", "", ""), rows.get(2).subList(6, 28));
    }

    @Test
    void longRowsUseTheSameChoiceUniverseIncludingBlankAbsentAndRetainedVisits() {
        var rows = csv(exporter.longFiles(visits()).get("Choices-visit.csv"));
        assertEquals(List.of("picks", "picks__1", "picks_2", "picks_8", "picks_X_y",
                "PARENT_KEY", "KEY", "SET-OF-visit"), rows.get(0));
        assertEquals(List.of(
                List.of("8", "0", "0", "1", "0"),
                List.of("X-y 8", "0", "0", "1", "1"),
                List.of("2", "0", "1", "0", "0"),
                List.of("", "0", "0", "0", "0"),
                List.of("", "", "", "", ""),
                List.of("-1 2", "1", "1", "0", "0")),
                rows.stream().skip(1).map(r -> r.subList(0, 5)).toList());
    }

    @Test
    void hiddenCountComesFromEachSubmittedParentEvenWhenTheCalculationWouldGiveOne() {
        var rows = csv(exporter.longFiles(visits()).get("Choices-area.csv"));
        assertEquals(List.of("visit_count", "SET-OF-visit", "PARENT_KEY", "KEY", "SET-OF-area"), rows.get(0));
        assertEquals(List.of(List.of("1", "a/area[1]/visit"), List.of("0", "a/area[2]/visit"),
                             List.of("2", "b/area[1]/visit"), List.of("1", "b/area[2]/visit")),
                rows.stream().skip(1).map(r -> r.subList(0, 2)).toList());
    }
}
