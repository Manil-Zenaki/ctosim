package ctosim;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static ctosim.CliTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class CliExportNotesRepeatTest {
    @TempDir(factory = WorkspaceTempFactory.class)
    Path temp;

    private Path output() {
        return temp.resolve("out");
    }

    private Path file(String suffix) {
        return output().resolve("Route" + suffix + ".csv");
    }

    private void route(String settings, int n, String... flags) throws Exception {
        var input = fixture(temp, "export-notes/route", "route.xml");
        var configFile = config(temp, resource("export-notes/" + settings + ".json"));
        var options = new ArrayList<>(List.of("-c", configFile.toString(), "-s", "729",
                "-n", String.valueOf(n), "--id", "serial"));
        options.addAll(List.of(flags));
        success(simulate(input, output(), options.toArray(String[]::new)));
    }

    private String section() throws Exception {
        String text = report(output());
        int start = text.indexOf("\nNotes: ");
        int end = text.indexOf("\nFiles:\n");
        assertTrue(start >= 0 && end > start, text);
        return text.substring(start + 1, end + 1);
    }

    // The plan shuffles the unique ids 1..N. Use only the ordinary answer
    // column to identify submissions, independently of the note columns.
    private List<Integer> serials() throws Exception {
        return column(file(""), "serial").stream().map(Integer::parseInt).toList();
    }

    private static String numbers(List<Integer> ids, IntPredicate matches) {
        return IntStream.range(0, ids.size()).filter(i -> matches.test(ids.get(i)))
                .limit(20).mapToObj(i -> Integer.toString(i + 1)).collect(Collectors.joining(", "));
    }

    @Test
    void countsDistinctSubmissionsAndOnlyTheRecordsOfEachNestedNote() throws Exception {
        route("route", 6);
        var ids = serials();
        String even = numbers(ids, id -> id % 2 == 0);
        String odd = numbers(ids, id -> id % 2 == 1);
        String firstTwo = numbers(ids, id -> id <= 2);
        // Two visits with two stops each. Only ids 1..4 reach the panel,
        // so detail has 16 records, including eight that are false.
        assertEquals("""
                Notes: 4
                  reminder, row 4
                    interview: shown in 3 of 6 submissions (6 of 12 repeat instances): %s
                    final form: shown in 3 of 6 submissions (6 of 12 repeat instances): %s
                  early, row 6
                    interview: shown in 6 of 6 submissions (12 of 24 repeat instances): 1, 2, 3, 4, 5, 6
                    final form: shown in 0 of 6 submissions (0 of 24 repeat instances)
                  late, row 7
                    interview: shown in 3 of 6 submissions (12 of 24 repeat instances): %s
                    final form: shown in 3 of 6 submissions (12 of 24 repeat instances): %s
                  detail, row 11
                    interview: shown in 2 of 6 submissions (8 of 16 repeat instances): %s
                    final form: shown in 2 of 6 submissions (8 of 16 repeat instances): %s
                """.formatted(even, even, even, odd, firstTwo, firstTwo), section());
    }

    @Test
    void exactlyTwentyArePrintedAndTheTwentyFirstAddsAnEllipsis() throws Exception {
        route("boundary", 41, "--export-notes");
        var ids = serials();
        String even = numbers(ids, id -> id % 2 == 0);
        String odd = numbers(ids, id -> id % 2 == 1);
        String text = section();
        assertTrue(text.contains("""
                  reminder, row 4
                    interview: shown in 20 of 41 submissions (20 of 41 repeat instances): %s
                    final form: shown in 20 of 41 submissions (20 of 41 repeat instances): %s
                """.formatted(even, even)), text);
        assertTrue(text.contains("""
                  early, row 6
                    interview: shown in 41 of 41 submissions (41 of 41 repeat instances): 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, ...
                    final form: shown in 0 of 41 submissions (0 of 41 repeat instances)
                  late, row 7
                    interview: shown in 20 of 41 submissions (20 of 41 repeat instances): %s
                    final form: shown in 21 of 41 submissions (21 of 41 repeat instances): %s, ...
                """.formatted(even, odd)), text);
    }

    @Test
    void evenWhenAllRepeatsAreEmptyEachNoteHasTwoZeroCounts() throws Exception {
        route("empty", 1, "--export-notes");
        String zero = """
                    interview: shown in 0 of 1 submissions (0 of 0 repeat instances)
                    final form: shown in 0 of 1 submissions (0 of 0 repeat instances)
                """;
        assertEquals("Notes: 4\n  reminder, row 4\n" + zero + "  early, row 6\n" + zero
                + "  late, row 7\n" + zero + "  detail, row 11\n" + zero, section());
        assertEquals(List.of("SubmissionDate", "serial", "instanceID", "formdef_version", "KEY"),
                csv(file("_WIDE")).get(0));
        assertEquals(List.of(List.of("reminder__shown", "reminder__final", "SET-OF-stop",
                "PARENT_KEY", "KEY", "SET-OF-visit")), csv(file("-visit")));
        assertEquals(List.of(STOP_HEADER), csv(file("-stop")));
    }

    private static final List<String> STOP_HEADER = List.of(
            "early__shown", "early__final", "late__shown", "late__final",
            "detail__shown", "detail__final", "reply", "PARENT_KEY", "KEY", "SET-OF-stop");

    @Test
    void withoutTheSettingEvenPopulatedRepeatsHaveNoNoteColumns() throws Exception {
        route("boundary", 2);
        assertFalse(report(output()).contains("Notes:"));
        assertEquals(List.of("SubmissionDate", "serial", "reply_1_1", "instanceID", "formdef_version", "KEY"),
                csv(file("_WIDE")).get(0));
        assertEquals(List.of("SET-OF-stop", "PARENT_KEY", "KEY", "SET-OF-visit"),
                csv(file("-visit")).get(0));
        assertEquals(List.of("reply", "PARENT_KEY", "KEY", "SET-OF-stop"), csv(file("-stop")).get(0));
    }

    @Test
    void longFilesPutNotePairsOnlyInTheirOwnRepeatWithOneRowPerInstance() throws Exception {
        route("route", 6);
        assertEquals(List.of("SubmissionDate", "serial", "SET-OF-visit", "instanceID", "formdef_version", "KEY"),
                csv(file("")).get(0));
        var visits = csv(file("-visit"));
        var stops = csv(file("-stop"));
        assertEquals(List.of("reminder__shown", "reminder__final", "SET-OF-stop",
                "PARENT_KEY", "KEY", "SET-OF-visit"), visits.get(0));
        assertEquals(STOP_HEADER, stops.get(0));
        assertEquals(13, visits.size());
        assertEquals(25, stops.size());
        int visit = 1;
        int stop = 1;
        for (int id : serials()) {
            String reminder = id % 2 == 0 ? "1" : "0";
            for (int v = 1; v <= 2; v++) {
                assertEquals(List.of(reminder, reminder), visits.get(visit++).subList(0, 2), "id " + id);
                for (int s = 1; s <= 2; s++) {
                    assertEquals(stopValues(id, s), stops.get(stop++).subList(0, 7),
                            "id " + id + ", visit " + v + ", stop " + s);
                }
            }
        }
    }

    private static List<String> stopValues(int id, int stop) {
        String detail = id > 4 ? "" : id <= 2 ? "1" : "0";
        return List.of(stop == 1 ? "1" : "0", "0", id % 2 == 0 ? "1" : "0", id % 2 == 1 ? "1" : "0",
                detail, detail, "7");
    }

    @Test
    void wideColumnsUseOuterThenInnerSuffixesAfterShownAndFinal() throws Exception {
        route("route", 6);
        var rows = csv(file("_WIDE"));
        var header = new ArrayList<>(List.of("SubmissionDate", "serial"));
        for (int v = 1; v <= 2; v++) {
            header.add("reminder__shown_" + v);
            header.add("reminder__final_" + v);
            for (int s = 1; s <= 2; s++) {
                for (String field : STOP_HEADER.subList(0, 7)) {
                    header.add(field + "_" + v + "_" + s);
                }
            }
        }
        header.addAll(List.of("instanceID", "formdef_version", "KEY"));
        assertEquals(header, rows.get(0));
        assertEquals(7, rows.size());
        for (var row : rows.subList(1, rows.size())) {
            int id = Integer.parseInt(row.get(1));
            String reminder = id % 2 == 0 ? "1" : "0";
            var visit = new ArrayList<>(List.of(reminder, reminder));
            visit.addAll(stopValues(id, 1));
            visit.addAll(stopValues(id, 2));
            assertEquals(visit, row.subList(2, 18), "visit 1 of id " + id);
            assertEquals(visit, row.subList(18, 34), "visit 2 of id " + id);
        }
    }
}
