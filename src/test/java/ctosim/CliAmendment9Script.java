package ctosim;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** Inspect the generated commands separately for each wide file, in either import order. */
record CliAmendment9Script(String survey, String backCheck, String call) {
    static CliAmendment9Script read(Path file, String surveyName, String checkName) throws IOException {
        String commands = Files.readString(file)
                .replaceAll("(?s)/\\*.*?\\*/", " ")
                .replaceAll("///[^\\r\\n]*\\R", " ")
                .replaceAll("(?m)^\\h*\\*.*$|//.*", "");
        var ipa = Pattern.compile("(?m)^\\h*(?:(?:cap\\w*|qui\\w*|noi\\w*)\\h+)*ipabcstats\\b.*")
                .matcher(commands);
        assertTrue(ipa.find(), commands);
        String survey = null;
        String check = null;
        String[] blocks = commands.substring(0, ipa.start()).split("(?m)(?=^.*\\bimport\\h+delim)");
        for (var block : blocks) {
            String first = block.lines().findFirst().orElse("");
            if (first.contains("../" + surveyName)) survey = block;
            if (first.contains(checkName)) check = block;
        }
        assertNotNull(survey, commands);
        assertNotNull(check, commands);
        return new CliAmendment9Script(survey, check, ipa.group());
    }

    List<String> compared(int type) {
        var values = Pattern.compile("\\bt" + type + "vars\\s*\\(([^)]*)\\)").matcher(call);
        if (!values.find()) return List.of();
        return Arrays.asList(values.group(1).trim().split("\\s+"));
    }

    List<String> allCompared() {
        return Stream.of(1, 2, 3).flatMap(t -> compared(t).stream()).toList();
    }

    void surveyLabelsFrom(String source) {
        assertTrue(labels(survey, source, "enum\\w*"), this::toString);
    }

    void backCheckLabelsFrom(String source) {
        assertTrue(labels(backCheck, source, "(?:backcheck\\w*|bc\\w*)"), this::toString);
    }

    void surveyLabelsFromRenamedQuestion(String original, String renamed) {
        var rename = Pattern.compile("\\bren(?:ame)?\\s+" + original + "\\s+" + renamed + "\\b")
                .matcher(survey);
        assertTrue(rename.find(), survey);
        // Either order is valid, but the name used must exist at the point of encoding.
        assertTrue(labels(survey.substring(0, rename.start()), original, "enum\\w*")
                || labels(survey.substring(rename.end()), renamed, "enum\\w*"), this::toString);
    }

    private boolean labels(String block, String source, String role) {
        // Require the result of the labelled conversion to reach the corresponding IPA option.
        var options = Pattern.compile("\\b" + role + "\\s*\\(\\s*([^\\s)]+)\\s*\\)").matcher(call);
        while (options.find()) {
            String variable = Pattern.quote(options.group(1));
            String encode = "\\benc(?:ode)?\\h+" + source + "\\h*,.*\\bgen(?:erate)?\\h*\\(\\h*"
                    + variable + "\\h*\\)";
            String group = "\\begen\\h+(?:\\w+\\h+)?" + variable + "\\h*=\\h*group\\h*\\(\\h*"
                    + source + "\\h*\\)\\h*,.*\\blabel\\b";
            if (!source.equals(options.group(1)) && Pattern.compile(encode + "|" + group).matcher(block).find())
                return true;
        }
        return false;
    }
}
