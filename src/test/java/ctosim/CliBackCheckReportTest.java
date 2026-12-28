package ctosim;

import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.file.Files;
import java.util.List;
import org.junit.jupiter.api.Test;

import static ctosim.CliTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class CliBackCheckReportTest extends CliBackCheckSupport {
    @Test void noEligibleInterviewsStillProducesHeadersAndAZeroSummary() throws Exception {
        main = fixture(dir, "backcheck/original", "one.xml");
        follow = fixture(dir, "backcheck/revisit", "two.xml");
        settings.put("id", "hid").putObject("backcheck").put("share", 1);
        settings.putObject("visits").put("field", "vote").put("available", "yes")
                .put("unreachedRate", 1).put("revisitRate", 0);
        var result = checkedRun("-n", "1");
        assertTrue(section().startsWith("Back-check: 0 of 1 interviews checked, revisit (revisit, version none)\n"
                + "  compared: 5 questions, 0 differences\n"), section());
        for (var name : List.of("revisit_WIDE.csv", "revisit.csv")) {
            var rows = csv(bc.resolve(name));
            assertEquals(1, rows.size(), name);
            assertTrue(rows.get(0).containsAll(List.of("hid", "income", "KEY")), name);
        }
        assertEquals(HEADER, Files.readString(bc.resolve(DIFF)));
        assertEquals("Back-check: 0 interviews checked, 0 differences; see backcheck/differences.csv",
                result.out().lines().toList().get(2));
    }

    @Test void listsQuestionsInFormOrderSeparatingExactClassifiedAndUnclassified() throws Exception {
        var result = checkedRun();
        assertEquals("""
                Back-check: 4 of 4 interviews checked, Visite été (followup, version 009)
                  compared: 8 questions, 0 differences
                  type 1 (2): Price, stable
                  type 2 (1): fee
                  type 3 (1): Late
                  type 3 because not classified (4): answer, bad-name, a1234567890123456789012345678, b12345678901234567890123456789
                  not compared (5): CaseID, retained, local, checker, extra
                  differences: 0 drawn, 0 from injected problems, 0 blank on one side, 0 other
                """, section());
        assertEquals(HEADER, Files.readString(bc.resolve(DIFF)));
        var lines = result.out().lines().toList();
        assertEquals(3, lines.size(), result.out());
        assertTrue(lines.get(1).contains("run-report.txt"));
        assertEquals("Back-check: 4 interviews checked, 0 differences; see backcheck/differences.csv", lines.get(2));
        assertEquals(List.of(MAIN + "_WIDE.csv", MAIN + ".csv", MAIN + "-member.csv",
                "backcheck/Visite été_WIDE.csv", "backcheck/Visite été.csv", "backcheck/Visite été-member.csv",
                "backcheck/differences.csv", "backcheck/ipabcstats.do", "run-report.txt"), reportFiles(output));
    }

    @Test void exactDifferencesStayInCsvButOnlyComparedOnesCountByReason() throws Exception {
        main = fixture(dir, "backcheck/original", "a.xml");
        follow = fixture(dir, "backcheck/revisit", "b.xml");
        settings = (ObjectNode) JSON.readTree(resource("backcheck/reasons.json"));
        var result = checkedRun();
        assertEquals("""
                Back-check: 1 of 1 interviews checked, revisit (revisit, version none)
                  compared: 4 questions, 4 differences
                  type 1 (1): vote
                  type 2 (0)
                  type 3 (0)
                  type 3 because not classified (3): income, hidden, color
                  not compared (2): hid, omitted
                  differences: 1 drawn, 1 from injected problems, 1 blank on one side, 1 other
                """, section());
        assertTrue(report(output).contains("Problems: 1 injected, listed in answer-key.csv\n" + section()));
        var file = bc.resolve(DIFF);
        assertEquals(List.of("income", "vote", "hidden", "omitted", "color"), column(file, "variable"));
        assertEquals(List.of("outlier", "rate", "blank", "blank", "unplanned"), column(file, "reason"));
        var lines = result.out().lines().toList();
        assertTrue(lines.contains("Back-check: 1 interviews checked, 4 differences; see backcheck/differences.csv"),
                result.out());
        assertTrue(lines.stream().anyMatch(s -> s.contains("answer-key.csv")));
    }

    @Test void repeatedDifferencesCountPerCellAndDuplicateIdsReduceOnlyTheNumerator() throws Exception {
        settings.putObject("fields").putObject("quantity").put("min", 1).put("max", 2);
        ((ObjectNode) plan.get("rates")).put("type2", 1);
        var result = checkedRun("-n", "5");
        assertTrue(section().startsWith("Back-check: 2 of 5 interviews checked, Visite été (followup, version 009)\n"
                + "  compared: 8 questions, 4 differences\n"), section());
        assertTrue(section().endsWith("  differences: 4 drawn, 0 from injected problems, 0 blank on one side, 0 other\n"));
        var file = bc.resolve(DIFF);
        assertEquals(List.of("fee_1", "fee_2", "fee_1", "fee_2"), column(file, "variable"));
        assertEquals(List.of("cost_1", "cost_2", "cost_1", "cost_2"), column(file, "main_variable"));
        var keys = column(output.resolve(MAIN + "_WIDE.csv"), "KEY");
        assertEquals(List.of(keys.get(0), keys.get(0), keys.get(1), keys.get(1)), column(file, "main_KEY"));
        assertEquals("Back-check: 2 interviews checked, 4 differences; see backcheck/differences.csv",
                result.out().lines().toList().get(2));
    }

    @Test void nothingSharedStillExportsChecksAndAllEmptyTypeLinesEndAtParentheses() throws Exception {
        follow = fixture(dir, "repeats", "unrelated.xml");
        settings.putObject("backcheck").put("share", 1);
        checkedRun("-n", "1");
        assertEquals("""
                Back-check: 1 of 1 interviews checked, Repeat CLI (repeat_cli, version none)
                  compared: 0 questions, 0 differences
                  type 1 (0)
                  type 2 (0)
                  type 3 (0)
                  type 3 because not classified (0)
                  not compared (2): item, value
                  differences: 0 drawn, 0 from injected problems, 0 blank on one side, 0 other
                """, section());
        assertEquals(List.of(MAIN + "_WIDE.csv", MAIN + ".csv", MAIN + "-member.csv",
                "backcheck/Repeat CLI_WIDE.csv", "backcheck/Repeat CLI.csv", "backcheck/Repeat CLI-zeta.csv",
                "backcheck/Repeat CLI-alpha.csv", "backcheck/differences.csv", "run-report.txt"), reportFiles(output));
        assertEquals(HEADER, Files.readString(bc.resolve(DIFF)));
    }

    @Test void noIdAndAllQuestionsSharedLeavesNotComparedEmpty() throws Exception {
        main = follow = fixture(dir, "repeats", "again.xml");
        settings.remove("id");
        settings.putObject("backcheck").put("share", 1);
        checkedRun("-n", "1");
        assertTrue(section().contains("  type 3 because not classified (2): item, value\n  not compared (0)\n"),
                section());
    }

    @Test void exportsMatchPublicPipelineWithNontrivialSamplingOverridesAndProblems() throws Exception {
        settings.put("enumerators", 3);
        plan.put("share", 0.5).put("backcheckers", 3).put("minDays", 2).put("maxDays", 2);
        ((ObjectNode) plan.get("rates")).put("type2", 0.6);
        settings.set("problems", JSON.readTree(resource("backcheck/reasons.json")).get("problems"));
        checkedRun("-n", "15", "-s", "-723", "--server", "field");
        var config = SimulationConfig.parse(settings.put("submissions", 15).put("seed", -723).toString(), "settings.json");
        var survey = FormLoader.load(main.form());
        var check = FormLoader.load(follow.form(), main.form().getParent());
        var work = new Fieldwork(survey, config);
        var interviews = work.walkAll();
        var expected = new BackCheck(survey, check, config).run(interviews, work.visits(), work.problems());
        var exporter = new SurveyCtoExporter(FieldCatalog.load(follow.catalog()), check, "field");
        assertEquals(9, csv(bc.resolve(exporter.wideFileName())).size() - 1);
        assertEquals(exporter.wide(expected.submissions()), Files.readString(bc.resolve(exporter.wideFileName())));
        for (var entry : exporter.longFiles(expected.submissions()).entrySet())
            assertEquals(entry.getValue(), Files.readString(bc.resolve(entry.getKey())), entry.getKey());
        assertEquals(BackCheck.csv(expected.differences()), Files.readString(bc.resolve(DIFF)));
    }

    @Test void optionPreservesSurveyBytesAndRerunsReplaceOnlyTheirOwnFiles() throws Exception {
        var plain = dir.resolve("plain");
        success(simulate(main, plain, "-c", config(dir, settings.toString()).toString()));
        checkedRun();
        for (String suffix : List.of("_WIDE.csv", ".csv", "-member.csv")) {
            String name = MAIN + suffix;
            assertArrayEquals(Files.readAllBytes(plain.resolve(name)), Files.readAllBytes(output.resolve(name)), name);
        }
        var expected = snapshot(bc);
        for (String name : expected.keySet()) write(bc.resolve(name), "obsolete");
        write(bc.resolve("keep.txt"), "mine");
        checkedRun();
        var actual = snapshot(bc);
        assertArrayEquals("mine".getBytes(java.nio.charset.StandardCharsets.UTF_8), actual.remove("keep.txt"));
        identical(expected, actual);
        var other = dir.resolve("another");
        success(child(dir.resolve("different cwd"), java.util.Map.of(), "Pacific/Auckland",
                main.form().toString(), "-o", other.toString(), "--backcheck", follow.form().toString(),
                "-c", dir.resolve("settings.json").toString()));
        identical(snapshot(output), snapshot(other));
        identical(expected, snapshot(other.resolve("backcheck")));
    }
}
