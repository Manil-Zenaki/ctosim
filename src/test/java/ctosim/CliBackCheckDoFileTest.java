package ctosim;

import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.CliTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** Inspect the generated do-file without requiring Stata or an installed IPA package. */
class CliBackCheckDoFileTest extends CliBackCheckSupport {
    private String script() throws Exception {
        checkedRun();
        return Files.readString(bc.resolve(DO)).toLowerCase(Locale.ROOT);
    }

    private static String commands(String source) {
        return source.replaceAll("(?s)/\\*.*?\\*/", " ")
                .replaceAll("(?m)^\\s*\\*.*$", "")
                .replaceAll("///[^\\n]*\\n", " ")
                .replaceAll("(?m)//.*$", "")
                .replaceAll("[\\t ]+", " ");
    }

    private static String call(String code) {
        var calls = code.lines().filter(line -> line.matches(".*\\bipabcstats\\s*[, ].*")).toList();
        assertEquals(1, calls.size(), code);
        return calls.get(0);
    }

    private static void variables(String call, int type, String... expected) {
        var names = Pattern.compile("\\bt" + type + "vars\\s*\\(([^)]*)\\)").matcher(call);
        if (expected.length == 0) {
            assertFalse(names.find(), call);
            return;
        }
        assertTrue(names.find(), call);
        assertEquals(Arrays.stream(expected).sorted().toList(),
                Arrays.stream(names.group(1).trim().split("\\s+")).sorted().toList(), call);
        assertFalse(names.find(), call);
    }

    @ParameterizedTest @ValueSource(booleans = {true, false})
    void onlyCommonInstancesAndImportableColumnsUpTo29CharactersReachTheCommand(boolean extraInSurvey) throws Exception {
        var longer = (extraInSurvey ? main : follow).form();
        write(longer, Files.readString(longer).replace("<size>2</size>", "<size>3</size>"));
        String source = script();
        String code = commands(source);
        String call = call(code);
        variables(call, 1, "price", "stable");
        variables(call, 2, "fee_1", "fee_2");
        variables(call, 3, "late", "answer", "a1234567890123456789012345678");
        for (String skipped : List.of("bad-name", "b12345678901234567890123456789")) {
            assertTrue(source.contains(skipped), source);
            assertFalse(code.contains(skipped), code);
        }
        assertFalse(call.contains("fee_3"), call);
    }

    @ParameterizedTest @ValueSource(ints = {1, 2, 3})
    void leavesOutBothEmptyTypeOptions(int onlyType) throws Exception {
        for (int t = 1; t <= 3; ++t) plan.remove("type" + t);
        plan.putArray("own").add("local").add("answer").add("Late").add("fee")
                .add("bad-name").add("a1234567890123456789012345678").add("b12345678901234567890123456789");
        ((ObjectNode) plan.get("match")).remove("fee");
        plan.putArray("type" + onlyType).add("Price");
        String call = call(commands(script()));
        for (int t = 1; t <= 3; ++t)
            variables(call, t, t == onlyType ? new String[]{"price"} : new String[0]);
    }

    @Test void importsBothWideFilesAsStringsAndUsesOnlyRelativePaths() throws Exception {
        String code = commands(script()).replace('\\', '/');
        var imports = code.lines().filter(s -> s.matches(".*\\bimport delimited\\b.*")).toList();
        assertEquals(2, imports.size(), code);
        assertTrue(imports.stream().anyMatch(s -> s.contains("../main étude_wide.csv")), code);
        assertTrue(imports.stream().anyMatch(s -> s.contains("visite été_wide.csv") && !s.contains("../")), code);
        for (String line : imports)
            assertTrue(line.matches(".*\\bstringcols?\\s*\\(\\s*_all\\s*\\).*"), line);
        assertFalse(code.contains(dir.toString().replace('\\', '/').toLowerCase(Locale.ROOT)), code);
        assertFalse(code.matches("(?sm).*^\\s*save\\s+(?:using )?\"?[^$\u0060\\s\"]+\\.dta\\b.*"), code);
        if (code.lines().anyMatch(s -> s.stripLeading().startsWith("cd ")))
            assertTrue(code.contains("c(pwd)"), code);
    }

    @Test void renamesIdAndAnswersAndKeepsTheFirstInterviewForDuplicateIds() throws Exception {
        settings.putObject("fields").putObject("quantity").put("min", 1).put("max", 2);
        String code = commands(script());
        for (var pair : List.of("quantity caseid", "basecost price", "cost_1 fee_1", "cost_2 fee_2")) {
            String[] names = pair.split(" ");
            assertTrue(code.lines().anyMatch(s -> s.matches(".*\\bren(?:ame)?\\b.*\\b" + names[0]
                    + "\\b.*\\b" + names[1] + "\\b.*")), code);
        }
        assertTrue(code.lines().anyMatch(s -> s.matches(".*\\bduplicates drop\\b.*\\b(caseid|quantity)\\b.*")
                || s.matches(".*\\b_n\\s*(==\\s*1|>\\s*1|!=\\s*1).*")
                || s.matches(".*\\btag\\(\\s*(caseid|quantity)\\b.*")), code);
        assertTrue(call(code).matches(".*\\bid\\s*\\(\\s*caseid\\s*\\).*"), call(code));
    }

    @Test void comparesUsingLabelledStaffAndSubmissionTimesAndReplacesOnlyTheRequestedWorkbook() throws Exception {
        String code = commands(script());
        String call = call(code);
        assertTrue(call.matches(".*\\bexcludemissing\\b.*"), call);
        assertTrue(call.matches(".*\\bfilename\\s*\\(\\s*\"ipabcstats\\.xlsx\"\\s*\\).*"), call);
        assertTrue(call.matches(".*\\breplace\\b.*"), call);
        for (String staff : List.of("agent", "reviewer"))
            assertTrue(code.matches("(?s).*\\b" + staff + "\\b.*"), code);
        assertTrue(code.contains("encode ") || code.contains("label"), code);
        assertTrue(code.contains("submissiondate"), code);
        assertTrue(code.contains("clock(") || code.contains("clock ("), code);
        assertTrue(code.contains("%tc"), code);
        // Follow generated variable names into options instead of fixing the names of temporaries.
        var generated = Pattern.compile("\\b(?:g|gen|generate|egen)\\s+(?:(?:double|float|long|int|byte) )?(\\w+)\\s*=|"
                + "\\b(?:g|gen|generate)\\s*\\(\\s*(\\w+)\\s*\\)").matcher(code);
        int used = 0;
        while (generated.find()) {
            String name = generated.group(1) == null ? generated.group(2) : generated.group(1);
            if (call.matches(".*\\([^)]*\\b" + name + "\\b[^)]*\\).*")) ++used;
        }
        assertTrue(used >= 4, code);
    }

    @Test void omitsScriptWhenSurveyHasNoConfiguredId() throws Exception {
        settings.remove("id");
        checkedRun();
        noScript("\\bid\\b|identifier");
    }

    @Test void omitsScriptWhenTheSurveyIdDoesNotCorrespondToASharedQuestion() throws Exception {
        ((ObjectNode) plan.get("match")).remove("CaseID");
        checkedRun();
        noScript("\\bid\\b|identifier|quantity");
        assertTrue(warnings(output).stream().anyMatch(s -> s.matches("(?i).*(ipabcstats|do.file|script).*")
                && s.matches("(?i).*(\\bid\\b|identifier|quantity).*")), report(output));
        assertTrue(warnings(output).stream().anyMatch(s -> s.startsWith("back-check: ") && s.contains("quantity")));
    }

    @ParameterizedTest @ValueSource(booleans = {true, false})
    void eitherMissingUsernamePreventsTheScript(boolean survey) throws Exception {
        var withoutUser = fixture(dir, "simple", "without.xml");
        if (survey) main = withoutUser;
        else follow = withoutUser;
        settings.putObject("backcheck").put("share", 1);
        if (survey) ((ObjectNode) settings.get("backcheck")).putObject("match").put("CaseID", "quantity");
        checkedRun();
        noScript("user.?name");
    }

    @Test void sharedIdAloneIsNotAComparison() throws Exception {
        main = fixture(dir, "backcheck/original", "one.xml");
        follow = fixture(dir, "backcheck/revisit", "two.xml");
        settings.put("id", "hid").putObject("backcheck").put("share", 1)
                .putArray("own").add("income").add("vote").add("color").add("hidden").add("omitted");
        checkedRun();
        noScript("compar|nothing|no .*(variable|question|column)");
        assertTrue(section().contains("  compared: 0 questions, 0 differences\n"), section());
    }
}
