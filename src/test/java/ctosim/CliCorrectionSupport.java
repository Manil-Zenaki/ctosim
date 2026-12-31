package ctosim;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import org.junit.jupiter.api.io.TempDir;

import static ctosim.CliTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

abstract class CliCorrectionSupport {
    static final String EMPTY = "QUESTIONS WITHOUT ANY CHOICE";
    static final String LOST = "ANSWERS ERASED BY THE FORM";
    static final String ERRORS = "FORM ERRORS (an enumerator would be blocked)";
    static final String CHECK = "Back-check form: ";
    static final String REQUIRED = "required, an enumerator would be blocked";
    static final String OPTIONAL = "not required, left blank";
    static final String ERASED = "    erased when the form is finalised, in submissions";
    static final String PREFILLED = "    pre-filled but not offered, in submissions";
    static final String ORDER = "    may be erased, depending on the order of calculations, in submissions";
    static final String RETURN = "    kept although no longer offered (erased if the enumerator comes back), in submissions";

    @TempDir(factory = WorkspaceTempFactory.class)
    Path dir;

    Path output() {
        return dir.resolve("output");
    }

    Input form(String name) throws Exception {
        return fixture(dir, "corrections/" + name, name + ".xml");
    }

    Run simulateForm(String name, int n, String settings, String... options) throws Exception {
        var args = new ArrayList<>(List.of("-s", "4711", "-n", Integer.toString(n)));
        if (settings != null) {
            args.add("-c");
            args.add(config(dir, resource("corrections/" + settings + ".json")).toString());
        }
        args.addAll(List.of(options));
        var result = simulate(form(name), output(), args.toArray(String[]::new));
        success(result);
        return new Run(report(output()).lines().toList(), result.out().lines().toList());
    }

    record Run(List<String> report, List<String> out) {
        Lines problems() {
            return after("Enumerators: ");
        }

        Lines after(String prefix) {
            int index = 0;
            while (index < report.size() && !report.get(index).startsWith(prefix)) index++;
            assertTrue(index < report.size(), () -> "Missing " + prefix + " in " + report);
            return new Lines(report, index + 1);
        }
    }

    // Consume consecutive lines, including the next heading, so unexpected details fail too.
    static final class Lines {
        private final List<String> lines;
        private int index;

        Lines(List<String> lines, int index) {
            this.lines = lines;
            this.index = index;
        }

        String starting(String prefix) {
            assertTrue(index < lines.size(), () -> "Expected " + prefix + " after " + lines);
            String line = lines.get(index++);
            assertTrue(line.startsWith(prefix), () -> "Expected prefix <" + prefix + "> in <" + line + ">");
            return line.substring(prefix.length());
        }

        void expect(String... expected) {
            for (String line : expected) assertEquals(line, starting(""), "Report line " + index);
        }

        String advice(String field) {
            String text = starting("    to correct: ");
            containsWord(text, field);
            String rest = text.replace(field, "");
            assertTrue(Pattern.compile("(?i)\\b(?:check|look|review|inspect|verify|compare|correct|fix|"
                    + "change|adjust|edit|ensure|make|see|add|use|remove|avoid|allow|revise|update|"
                    + "examine|test|confirm|match|revisit|validate|xlsform|survey|choices?|list|filter|"
                    + "search|expression|constraint|condition|calculation|relevance|required|repeat|"
                    + "pattern|formula|regex|column|row|rule|value|answer|field|question|reference)\\b")
                    .matcher(rest).find(), "Expected guidance on what to inspect in the form: " + text);
            return text;
        }
    }

    // Expected text gives every fixed line. Each two-space field heading starts
    // an entry whose final line is free-form advice for that field.
    static void assertCorrectedSection(String expected, String actual) {
        List<String> lines = List.of(actual.split("\n", -1));
        Lines report = new Lines(lines, 0);
        String field = null;
        // Keep the trailing empty string to check the final LF and close the last entry.
        for (String line : expected.split("\n", -1)) {
            if (!line.startsWith("    ")) {
                if (field != null) report.advice(field);
                field = line.startsWith("  ") ? line.substring(2).split("[:,]", 2)[0] : null;
            }
            report.expect(line);
        }
        assertEquals(lines.size(), report.index, actual);
    }

    static void containsWord(String text, String word) {
        assertTrue(Pattern.compile("\\b" + Pattern.quote(word) + "\\b", Pattern.UNICODE_CHARACTER_CLASS)
                .matcher(text).find(), text);
    }

    static void summary(String line, String title, String... fields) {
        assertTrue(line.startsWith(title + ":"), line);
        assertTrue(line.contains("run-report.txt"), line);
        containsWord(line, Integer.toString(fields.length));
        int from = title.length() + 1;
        for (String field : fields) {
            var name = Pattern.compile("\\b" + Pattern.quote(field) + "\\b").matcher(line);
            assertTrue(name.find(from), () -> "Missing or out of order: " + field + " in " + line);
            from = name.end();
        }
    }

    static void checkNotice(String line) {
        assertTrue(line.startsWith(CHECK), line);
        assertTrue(line.contains("run-report.txt"), line);
        assertTrue(Pattern.compile("(?i)problem|issue|error|warning|attention|correct|fix|invalid|"
                + "unsatisfied|blocked|erased|no choice|trouble|fail|review").matcher(line).find(), line);
    }
}
