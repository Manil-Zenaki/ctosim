package ctosim;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static ctosim.CliTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class CliExportNotesTest {
    private static final String FLAG = "--export-notes";
    private static final List<String> EXPORTS = List.of("Visibilité_WIDE.csv", "Visibilité.csv");

    @TempDir(factory = WorkspaceTempFactory.class)
    Path temp;

    private Path output() {
        return temp.resolve("out");
    }

    private Input visibility() throws Exception {
        return fixture(temp, "export-notes/visibility", "visibility.xml");
    }

    private String settings(String file) throws Exception {
        return config(temp, resource("export-notes/" + file + ".json")).toString();
    }

    @Test
    void usageNamesTheFlagAndHelpStillIgnoresDuplicates() {
        var result = run(FLAG, "--help", FLAG);
        success(result);
        usage(result.out());
        assertTrue(result.out().contains(FLAG), result.out());
    }

    @Test
    void duplicatesSeparatedByTheFormAreRejectedBeforeOpeningInputs() {
        var result = run(FLAG, temp.resolve("missing.xml").toString(), "-o", output().toString(),
                "-c", temp.resolve("missing.json").toString(), FLAG);
        failure(result, 2);
        assertFalse(Files.exists(output()));
    }

    @Test
    void aSeparateBooleanIsAnExtraPositionalArgument() throws Exception {
        failure(simulate(visibility(), output(), FLAG, "false"), 2);
        assertFalse(Files.exists(output()));
    }

    @Test
    void anAttachedBooleanIsNotAnOption() throws Exception {
        failure(simulate(visibility(), output(), "--export-notes=true"), 2);
        assertFalse(Files.exists(output()));
    }

    @Test
    void theFlagDoesNotMaskAnInvalidSettingInTheConfiguration() throws Exception {
        failureAt(simulate(visibility(), output(), "-c", settings("invalid"), FLAG),
                "settings.json", "config", "exportnotes");
        assertFalse(Files.exists(output().resolve("run-report.txt")));
    }

    @Test
    void flagBeforeFormOverridesFalseAndPreservesOtherSettings() throws Exception {
        var input = visibility();
        success(run(FLAG, input.form().toString(), "-o", output().toString(),
                "-c", settings("disabled")));
        assertTrue(report(output()).contains("\nNotes: 5\n"), report(output()));
        assertEquals(List.of("7", "7", "7"), column(output().resolve(EXPORTS.get(0)), "reply"));
        assertEquals(List.of("1", "1", "1"), column(output().resolve(EXPORTS.get(1)), "welcome__shown"));
    }

    @Test
    void configuredTrueSurvivesOverridesAndOneExplicitFlagIsRedundant() throws Exception {
        var input = visibility();
        String file = settings("enabled");
        success(simulate(input, output(), "-c", file, "-n", "2", "-s", "17"));
        String text = report(output());
        assertTrue(text.contains("\nSeed: 17\nSubmissions: 2\n"), text);
        assertTrue(text.contains("\nNotes: 5\n  welcome, row 2\n"
                + "    interview: shown in 2 of 2 submissions: 1, 2\n"), text);
        for (String name : EXPORTS) {
            assertEquals(List.of("1", "1"), column(output().resolve(name), "welcome__final"));
        }
        Path both = temp.resolve("both");
        success(simulate(input, both, FLAG, "-c", file, "-n", "2", "-s", "17"));
        identical(snapshot(output()), snapshot(both));
    }

    @Test
    void oneSubmissionListsEveryNoteInCatalogOrderEvenWhenNeverReached() throws Exception {
        var result = simulate(visibility(), output(), "-n", "1", "-s", "32", FLAG);
        success(result);
        var run = new CliCorrectionSupport.Run(List.of(report(output()).split("\n", -1)),
                result.out().lines().toList());
        var lines = run.problems();
        // Dependencies follow form order (west, east), notes follow catalog order (east, west).
        lines.expect(CliConditionSupport.LATER + "2");
        CliConditionSupport.later(lines, "alert, row 6", "string-length(${reply}) = 0", "reply, row 16");
        CliConditionSupport.later(lines, "alert, row 10", "string-length(${reply}) > 0", "reply, row 16");
        lines.expect("""
                Notes: 5
                  welcome, row 2
                    interview: shown in 1 of 1 submissions: 1
                    final form: shown in 1 of 1 submissions: 1
                  alert, row 10
                    interview: shown in 0 of 1 submissions
                    final form: shown in 1 of 1 submissions: 1
                  alert, row 6
                    interview: shown in 1 of 1 submissions: 1
                    final form: shown in 0 of 1 submissions
                  quiet, row 12
                    interview: shown in 0 of 1 submissions
                    final form: shown in 0 of 1 submissions
                  absent, row 14
                    interview: shown in 0 of 1 submissions
                    final form: shown in 0 of 1 submissions
                Files:
                """.split("\n"));
        assertEquals(1, run.report().stream().filter(line -> line.startsWith("Notes:")).count());
    }

    @Test
    void bothLayoutsKeepNamesakesSeparateAndDistinguishFalseFromNoRecord() throws Exception {
        success(simulate(visibility(), output(), "-n", "1", FLAG));
        for (String name : EXPORTS) {
            var rows = csv(output().resolve(name));
            assertEquals(List.of("SubmissionDate", "welcome__shown", "welcome__final", "edition",
                    "alert__shown", "alert__final", "alert__shown", "alert__final",
                    "quiet__shown", "quiet__final", "absent__shown", "absent__final",
                    "reply", "instanceID", "formdef_version", "KEY"), rows.get(0), name);
            assertEquals(List.of("1", "1", "5", "0", "1", "1", "0", "0", "0", "", ""),
                    rows.get(1).subList(1, 12), name);
        }
    }

    @Test
    void defaultsOmitNotes() throws Exception {
        success(simulate(visibility(), output(), "-n", "1"));
        assertDisabled();
    }

    @Test
    void explicitFalseOmitsNotes() throws Exception {
        success(simulate(visibility(), output(), "-c", settings("disabled")));
        assertDisabled();
    }

    private void assertDisabled() throws Exception {
        String text = report(output());
        assertFalse(text.contains("Notes:"), text);
        for (String name : EXPORTS) {
            assertEquals(List.of("SubmissionDate", "edition", "reply", "instanceID", "formdef_version", "KEY"),
                    csv(output().resolve(name)).get(0), name);
        }
    }

    @Test
    void enablingNotesOnlyAddsTheSectionAndColumnsAndRerunningRemovesThem() throws Exception {
        var input = visibility();
        var off = simulate(input, output(), "-n", "3", "-s", "90");
        success(off);
        var original = snapshot(output());
        String before = report(output());
        var wide = csv(output().resolve(EXPORTS.get(0)));

        var on = simulate(input, output(), "-n", "3", "-s", "90", FLAG);
        success(on);
        assertEquals(off.out(), on.out());
        assertEquals(original.keySet(), snapshot(output()).keySet());
        String after = report(output());
        int notes = after.indexOf("Notes: 5\n");
        assertTrue(notes >= 0, after);
        assertEquals(before, after.substring(0, notes) + after.substring(after.indexOf("Files:\n")));
        for (String name : EXPORTS) {
            var actual = csv(output().resolve(name));
            assertEquals(wide.size(), actual.size());
            for (int i = 0; i < wide.size(); i++) {
                var row = actual.get(i);
                assertEquals(List.of(row.get(0), row.get(3), row.get(12), row.get(13), row.get(14), row.get(15)),
                        wide.get(i), name + " row " + i);
            }
        }
        success(simulate(input, output(), "-n", "3", "-s", "90"));
        identical(original, snapshot(output()));
    }

    @Test
    void readOnlyQuestionsAloneDoNotCreateANotesSectionOrColumns() throws Exception {
        var input = fixture(temp, "repairs/nested", "nested.xml");
        String empty = settings("empty");
        var off = simulate(input, output(), "-n", "1", "-c", empty);
        success(off);
        var original = snapshot(output());
        var on = simulate(input, output(), "-n", "1", "-c", empty, FLAG);
        success(on);
        assertFalse(report(output()).contains("Notes:"));
        assertEquals(off.out(), on.out());
        identical(original, snapshot(output()));
    }

    @Test
    void repairedAndUnsatisfiedBlocksPrecedeNotesAndStdoutIsUnchanged() throws Exception {
        var input = fixture(temp, "export-notes/blocks", "blocks.xml");
        String file = settings("blocks");
        var off = simulate(input, output(), "-c", file, "-n", "1");
        success(off);
        String before = report(output());
        int unsatisfied = before.indexOf("\nUnsatisfied constraints: 1\n");
        int repaired = before.indexOf("\nRepaired blocks: 1\n");
        int files = before.indexOf("Files:\n");
        assertTrue(unsatisfied >= 0 && unsatisfied < repaired && repaired < files, before);

        var on = simulate(input, output(), "-c", file, "-n", "1", FLAG);
        success(on);
        assertEquals(off.out(), on.out());
        assertEquals(before.substring(0, files) + """
                Notes: 1
                  notice, row 5
                    interview: shown in 1 of 1 submissions: 1
                    final form: shown in 0 of 1 submissions
                """ + before.substring(files), report(output()));
    }
}
