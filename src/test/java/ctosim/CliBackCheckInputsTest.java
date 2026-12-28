package ctosim;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.CliTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class CliBackCheckInputsTest extends CliBackCheckSupport {
    @Test void backCheckAttachmentUrlsUseItsOwnKeysAndTheConfiguredServer() throws Exception {
        follow = fixture(dir, "simple", "photo.xml");
        settings.putObject("backcheck").put("share", 1);
        checkedRun("-n", "1", "--server", "field");
        for (String file : List.of(WIDE, LONG)) {
            var export = bc.resolve(file);
            String key = column(export, "KEY").get(0);
            String encoded = java.net.URLEncoder.encode(key, java.nio.charset.StandardCharsets.UTF_8);
            assertEquals(List.of("https://field.surveycto.com/view/submission-attachment/?uuid="
                    + encoded + "&file=portrait.jpg"), column(export, "photo"));
        }
    }

    @ParameterizedTest @ValueSource(booleans = {false, true})
    void converterUsesSeparateDestinationsAndListsEachConvertedPairInPlace(boolean convertSurvey) throws Exception {
        var env = converterEnvironment();
        env.put("CTOSIM_PYTHON", "must-be-overridden");
        Path source = convertSurvey ? workbook(main.form().getParent(), "main survey.xlsx",
                "{\"fixture\":\"backcheck/survey\",\"warnings\":[\"survey message\"]}") : main.form();
        Path other = workbook(follow.form().getParent(), "other form.XlSx",
                "{\"fixture\":\"backcheck/follow\",\"warnings\":[\"first\",\"second\"]}");
        var result = child(dir, env, "UTC", source.toString(), "--python", python().toString(),
                "-o", output.toString(), "-c", config(dir, settings.toString()).toString(),
                "--backcheck", other.toString());
        success(result);
        var messages = new ArrayList<String>();
        var names = new ArrayList<>(List.of(MAIN + "_WIDE.csv", MAIN + ".csv", MAIN + "-member.csv"));
        if (convertSurvey) {
            messages.add("survey message");
            names.addAll(List.of("form.xml", "form.fields.json"));
            assertEquals(resource("backcheck/survey.xml"), Files.readString(output.resolve("form.xml")));
            assertEquals(resource("backcheck/survey.fields.json"), Files.readString(output.resolve("form.fields.json")));
        }
        messages.addAll(List.of("back-check: first", "back-check: second"));
        assertEquals(messages, warnings(output));
        assertTrue(result.out().lines().toList().get(1).matches(".*\\b" + messages.size() + "\\b.*"), result.out());
        names.addAll(List.of("backcheck/Visite été_WIDE.csv", "backcheck/Visite été.csv",
                "backcheck/Visite été-member.csv", "backcheck/differences.csv", "backcheck/ipabcstats.do",
                "backcheck/form.xml", "backcheck/form.fields.json", "run-report.txt"));
        assertEquals(names, reportFiles(output));
        for (String name : names) assertTrue(Files.isRegularFile(output.resolve(name)), name);
        for (String ext : List.of(".xml", ".fields.json"))
            assertEquals(resource("backcheck/follow" + ext), Files.readString(bc.resolve("form" + ext)));
        var args = JSON.readTree(other.resolveSibling("converter-invocation.json").toFile()).get("args");
        assertEquals(other, Path.of(args.get(0).asText()).normalize());
        assertEquals("-o", args.get(1).asText());
        assertEquals(bc.resolve("form.xml"), Path.of(args.get(2).asText()).normalize());
    }

    @Test void failedBackCheckConversionIncludesTheConvertersDiagnostic() throws Exception {
        var source = workbook(dir, "bad.xlsx", "{\"exit\":23}");
        var result = child(dir, converterEnvironment(), "UTC", main.form().toString(), "-n", "1",
                "--python", python().toString(), "-o", output.toString(), "--backcheck", source.toString());
        failure(result, 1, "controlled conversion failure for bad.xlsx");
        assertFalse(Files.exists(output.resolve("run-report.txt")));
    }

    @Test void missingInterpreterNamesTheExecutableEvenWhenSurveyIsXml() throws Exception {
        var source = workbook(dir, "visit.xlsx", "{}");
        failure(simulate(main, output, "-n", "1", "--python", dir.resolve("no-such-python").toString(),
                "--backcheck", source.toString()), 1, "no-such-python");
        assertFalse(Files.exists(output.resolve("run-report.txt")));
    }

    private void lookups() throws Exception {
        main = fixture(dir.resolve("main"), "warnings", "with-attachments.xml");
        follow = fixture(dir.resolve("other"), "backcheck/lookup", "lookup.xml");
        settings.remove("id");
        settings.put("submissions", 1);
        settings.putObject("backcheck").put("share", 1).putArray("type1").add("unknownName");
    }

    @Test void allSurveyWarningsPrecedePrefixedConfigurationWalkAndLoadingWarnings() throws Exception {
        lookups();
        var result = checkedRun();
        var messages = warnings(output);
        assertEquals(List.of("attached file a_people.csv not found", "attached file z_people.csv not found",
                "function a_cli_unknown() is not implemented by the simulator; it returns a fixed value",
                "function z_cli_unknown() is not implemented by the simulator; it returns a fixed value"),
                messages.subList(0, 4));
        var survey = FormLoader.load(main.form());
        var check = FormLoader.load(follow.form(), main.form().getParent());
        var config = SimulationConfig.load(dir.resolve("settings.json"));
        var work = new Fieldwork(survey, config);
        var interviews = work.walkAll();
        var runner = new BackCheck(survey, check, config);
        var expected = new ArrayList<>(runner.configWarnings());
        expected.addAll(runner.run(interviews, work.visits(), work.problems()).warnings());
        var later = messages.subList(4, messages.size());
        var prefixed = expected.stream().map(w -> "back-check: " + w).toList();
        assertEquals(prefixed, later.stream().filter(prefixed::contains).toList());
        assertTrue(later.stream().anyMatch(w -> w.startsWith("back-check: ") && w.contains("unknownName")), messages.toString());
        assertTrue(later.stream().anyMatch(w -> w.startsWith("back-check: ") && w.contains("broken")), messages.toString());
        assertTrue(later.contains("back-check: attached file only_here.csv not found"), messages.toString());
        assertTrue(later.contains("back-check: attached file z_people.csv not found"), messages.toString());
        assertTrue(result.out().lines().toList().get(1).matches(".*\\b" + messages.size() + "\\b.*"), result.out());
    }

    private void supply(Path media, String file, String name) throws Exception {
        write(media.resolve(file + ".csv"), resource("backcheck/people.csv").replace("Zoé réelle", name));
    }

    @ParameterizedTest @ValueSource(booleans = {false, true})
    void usesSurveyMediaEvenWhenCheckLivesBesideADifferentCsv(boolean explicit) throws Exception {
        lookups();
        Path media = explicit ? dir.resolve("chosen") : main.form().getParent();
        supply(media, "z_people", "Zoé réelle");
        supply(media, "only_here", "André");
        supply(follow.form().getParent(), "only_here", "wrong");
        if (explicit) supply(main.form().getParent(), "only_here", "also wrong");
        checkedRun(explicit ? new String[]{"--media", media.toString()} : new String[0]);
        Path wide = bc.resolve("Lookup_WIDE.csv");
        assertEquals(List.of("Zoé réelle"), column(wide, "z_people"));
        assertEquals(List.of("André"), column(wide, "only_here"));
        assertFalse(Files.exists(output.resolve("attachments")));
        assertTrue(warnings(output).stream().noneMatch(s -> s.startsWith("back-check: attached file")));
    }

    private String generatedNameForK0001(Path file) throws Exception {
        var rows = CliAmendment2Support.fictitiousCsv(file);
        assertEquals(51, rows.size(), file.toString());
        int id = rows.get(0).indexOf("id");
        int name = rows.get(0).indexOf("name");
        assertTrue(id >= 0 && name >= 0, "Expected id and name columns in " + file);
        return rows.stream().skip(1)
                .filter(row -> row.get(id).equals("K0001"))
                .map(row -> row.get(name))
                .findFirst().orElseThrow(() -> new AssertionError("Missing K0001 in " + file));
    }

    @ParameterizedTest @ValueSource(booleans = {true, false})
    void fillsBackCheckOnlyFileWhetherOrNotTheSurveyNeededFakes(boolean missingShared) throws Exception {
        lookups();
        var media = Files.createDirectories(dir.resolve("media"));
        supply(media, "a_people", "Available");
        String sharedName = "Zoé réelle";
        if (!missingShared) supply(media, "z_people", sharedName);
        var result = checkedRun("--media", media.toString(), "--fake-attachments");
        var attachments = output.resolve("attachments");
        var shared = attachments.resolve("z_people.csv");
        var extra = attachments.resolve("only_here.csv");
        if (missingShared) {
            sharedName = generatedNameForK0001(shared);
            var plain = dir.resolve("plain");
            success(simulate(main, plain, "-c", dir.resolve("settings.json").toString(),
                    "--media", media.toString(), "--fake-attachments"));
            assertArrayEquals(Files.readAllBytes(plain.resolve("attachments/z_people.csv")), Files.readAllBytes(shared));
        } else {
            assertArrayEquals(Files.readAllBytes(media.resolve("z_people.csv")), Files.readAllBytes(shared));
        }
        var wide = bc.resolve("Lookup_WIDE.csv");
        assertEquals(List.of(sharedName), column(wide, "z_people"));
        assertEquals(List.of(generatedNameForK0001(extra)), column(wide, "only_here"));
        assertFalse(Files.exists(media.resolve("only_here.csv")));
        assertTrue(warnings(output).stream().noneMatch(w -> w.contains("attached file")), report(output));
        if (missingShared) {
            String report = report(output);
            int start = report.indexOf("Fictitious attachments:");
            assertTrue(start >= 0 && start < report.indexOf("Back-check:"), report);
            assertTrue(reportFiles(output).contains("attachments/z_people.csv"));
        }
        assertTrue(result.out().lines().anyMatch(s -> s.startsWith("Back-check: ")), result.out());
    }

    @Test void failureWritingAnAttachmentUsedOnlyByTheBackCheckFailsTheRun() throws Exception {
        lookups();
        Files.createDirectories(output.resolve("attachments/only_here.csv"));
        var result = simulate(main, output, "--fake-attachments", "-n", "1",
                "--backcheck", follow.form().toString());
        failureAt(result, "only_here.csv", "attachment", "back-check", "backcheck", "write", "output");
        assertFalse(Files.exists(output.resolve("run-report.txt")));
    }
}
