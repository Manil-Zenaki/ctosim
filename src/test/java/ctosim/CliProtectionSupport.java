package ctosim;

import java.util.List;
import java.util.regex.Pattern;

import static ctosim.CliTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** Amendments 12 and 13. Check each question in its own section, including empty tails. */
abstract class CliProtectionSupport extends CliCorrectionSupport {
    static final String MAKE_REQUIRED = "    protection, required: yes";
    static final String FILL = "    protection, choices sheet: fill in column ";
    static final String CHOICES = "    protection, choices sheet: at least one choice for every value of ";
    static final String ROW = "    protection, attached file: at least one row of ";
    private static final String GIVE_EACH = "    protection, attached file: give each ";
    static final String MARKET_ID_CONFLICT = GIVE_EACH + "code one value of id only; p has 1, 3";
    static final String CONSTRAINT = "    protection, constraint: ";
    private static final String ADVICE = "    to correct: ";

    Run filtered() throws Exception {
        return simulateForm("protection-filter", 1, "protection");
    }

    Run searches() throws Exception {
        attach("outlets.csv");
        return simulateForm("protection-search", 1, "protection");
    }

    void attach(String file) throws Exception {
        write(dir.resolve(file), resource("corrections/" + file));
    }

    record Entry(String heading, List<String> details, String advice, List<String> tail) {
        void detail(String prefix) {
            assertTrue(details.stream().anyMatch(line -> line.startsWith(prefix)),
                    () -> heading + " missing " + prefix + " in " + details);
        }

        void protections(String... expected) {
            assertEquals(List.of(expected), tail, heading);
            if (tail.stream().anyMatch(line -> line.startsWith(CONSTRAINT) || line.startsWith(GIVE_EACH))) {
                warnsRequiredIsInsufficient();
            }
        }

        private void warnsRequiredIsInsufficient() {
            // Allow rephrasing and either order ("required alone ...", "don't rely on required").
            assertTrue(Pattern.compile("(?i)\\brequir|mandatory|compulsory|obligatory|must be answered")
                    .matcher(advice).find(), advice);
            assertTrue(Pattern.compile("(?i)\\b(not(?! (?:offered|available|required))|never|cannot|alone|"
                    + "insufficient|inadequate|still|even|despite|merely|only checks|more than|beyond|"
                    + "by itself|on its own|also need|also use|no guarantee)\\b|n['’]t")
                    .matcher(advice).find(), advice);
        }
    }

    static Entry entry(Run run, String section, String field) {
        List<String> lines = run.report();
        int i = 0;
        while (i < lines.size() && !lines.get(i).startsWith(section + ": ")) i++;
        assertTrue(i < lines.size(), () -> "Missing " + section + " in " + lines);
        for (i++; i < lines.size() && lines.get(i).startsWith("  "); i++) {
            String heading = lines.get(i);
            if (!heading.startsWith("  " + field + ", row ")) continue;
            int start = i + 1;
            int end = start;
            while (end < lines.size() && lines.get(end).startsWith("    ")) end++;
            int advice = start;
            while (advice < end && !lines.get(advice).startsWith(ADVICE)) advice++;
            assertTrue(advice < end, "Missing to correct line for " + heading);
            var details = lines.subList(start, advice);
            assertFalse(details.stream().anyMatch(line -> line.stripLeading().startsWith("protection,")),
                    "Protection before advice for " + heading);
            return new Entry(heading, details, lines.get(advice).substring(ADVICE.length()),
                    lines.subList(advice + 1, end));
        }
        return fail("Missing " + field + " in " + section + ": " + lines);
    }

    static Entry loss(Run run, String field, String cause) {
        Entry result = entry(run, LOST, field);
        result.detail(cause);
        return result;
    }

    static Entry emptyList(Run run, String field, String status) {
        Entry result = entry(run, EMPTY, field);
        assertTrue(result.heading().endsWith(": " + status), result.heading());
        return result;
    }
}
