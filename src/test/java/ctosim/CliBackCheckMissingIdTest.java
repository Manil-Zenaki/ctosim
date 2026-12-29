package ctosim;

import java.util.List;
import org.junit.jupiter.api.Test;

import static ctosim.CliTestSupport.column;
import static ctosim.CliTestSupport.fixture;
import static org.junit.jupiter.api.Assertions.*;

/** Spec 10, Amendment 9, last paragraph. Only the Stata comparison loses rows. */
class CliBackCheckMissingIdTest extends CliBackCheckSupport {
    private static final String SURVEY = MAIN + "_WIDE.csv";
    private static final String CHECK = "Verification_WIDE.csv";

    @Test
    void blankMappedIdIsFilteredFromTheComparisonWhileZeroIsAValidId() throws Exception {
        var script = runWithMappedId();
        assertEquals(List.of("0", "1"), column(output.resolve(SURVEY), "quantity").stream()
                .sorted().toList());
        assertEquals(List.of("", "0"), column(bc.resolve(CHECK), "CaseID").stream()
                .sorted().toList());
        assertFiltersMissingId(script.backCheck(), "caseid", "caseid");
    }

    @Test
    void surveyAlsoFiltersMissingIdsUsingTheNameInEffectAtThatPoint() throws Exception {
        var script = runWithMappedId();
        assertFiltersMissingId(script.survey(), "quantity", "caseid");
    }

    private CliAmendment9Script runWithMappedId() throws Exception {
        follow = fixture(dir.resolve("other"), "backcheck/optional-id", "verify.xml");
        plan.removeAll().put("share", 1).putObject("match").put("CaseID", "quantity");
        settings.put("submissions", 2);
        var fields = settings.putObject("fields");
        fields.putObject("quantity").put("min", 0).put("max", 1);
        // Zero copies exactly. The check form rejects 1, so ordinary generation
        // applies to that optional answer and always leaves it blank.
        fields.putObject("CaseID").put("missingRate", 1);
        checkedRun();
        return CliAmendment9Script.read(bc.resolve(DO), SURVEY, CHECK);
    }

    @Test
    void idNeverAskedOnTheOnlyBackCheckStillRequiresAComparisonFilter() throws Exception {
        main = fixture(dir.resolve("main"), "backcheck/original", "original.xml");
        follow = fixture(dir.resolve("other"), "backcheck/revisit", "revisit.xml");
        // The revisit has a shared text question named hidden with relevant="false()".
        plan.removeAll().put("share", 1);
        settings.put("submissions", 1).put("id", "hidden");
        settings.putObject("fields").putObject("hidden").put("value", "A17");
        checkedRun();

        assertEquals(List.of("A17"), column(output.resolve("original_WIDE.csv"), "hidden"));
        assertEquals(List.of(""), column(bc.resolve("revisit_WIDE.csv"), "hidden"));
        var script = CliAmendment9Script.read(bc.resolve(DO), "original_WIDE.csv", "revisit_WIDE.csv");
        assertFiltersMissingId(script.backCheck(), "hidden", "hidden");
    }

    // CliAmendment9Script separates the two imports, strips comments and stops at
    // the IPA call. A filter after saving the data would not affect that file.
    private static void assertFiltersMissingId(String block, String original, String mapped) {
        String id = original;
        for (String line : block.lines().toList()) {
            String command = line.strip().replaceAll("\\h+", " ")
                    .replaceFirst("^(?:(?:qui\\w*|noi\\w*|cap\\w*) )+", "");
            if (command.startsWith("save ")) break;
            if (command.matches("ren(?:ame)? " + original + " " + mapped)) {
                id = mapped;
                continue;
            }
            if (filtersMissing(command, id)) return;
        }
        fail("Expected an empty-ID filter for " + original + " before saving or comparing:\n" + block);
    }

    private static boolean filtersMissing(String command, String id) {
        String value = "(?:" + id + "|(?:u?strtrim|trim)\\( *" + id + " *\\))";
        String missing = "mi(?:ssing)? *\\( *" + value + " *\\)";
        String empty = value + " *== *\"\"|\"\" *== *" + value;
        String nonempty = value + " *(?:!=|~=|>) *\"\"|\"\" *(?:!=|~=|<) *" + value;
        return matchesFilter(command, "drop", missing + "|" + empty)
                || matchesFilter(command, "keep", "[!~] *" + missing + "|" + nonempty);
    }

    private static boolean matchesFilter(String command, String action, String predicate) {
        return command.matches(action + " if (?:" + predicate + "|\\( *(?:" + predicate + ") *\\))");
    }
}
