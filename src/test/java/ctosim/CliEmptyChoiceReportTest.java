package ctosim;

import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import static ctosim.CliProtectionSupport.CHOICES;
import static ctosim.CliTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class CliEmptyChoiceReportTest extends CliCorrectionSupport {
    private Run emptyLists() throws Exception {
        write(dir.resolve("villages.csv"), resource("corrections/villages.csv"));
        return simulateForm("empty", 6, "empty");
    }

    @Test
    void firstRequiredOccurrenceSuppliesTheEvidenceEvenAfterOptionalOccurrences() throws Exception {
        Lines lines = emptyLists().problems();
        // The ID permutation is unspecified. With complementary requirements one
        // question starts optional, and both have multiple required occurrences.
        List<String> ids = column(output().resolve("Empty lists_WIDE.csv"), "serial");
        int zulu = ids.indexOf("2");
        int alpha = ids.get(0).equals("2") ? 1 : 0;
        String all = "    submissions (6 of 6): 1, 2, 3, 4, 5, 6";
        lines.expect(EMPTY + ": 7", "  zulu, row 5: " + REQUIRED, all,
                "    choice filter: num = ${serial} and area = ${zone} and name = ${vacant}",
                "    in submission " + (zulu + 1) + ": serial = 2; zone = Québec; vacant = (blank)");
        lines.advice("zulu");
        lines.expect("  alpha, row 8: " + REQUIRED, all,
                "    choice filter: num = ${serial} and area = 'absent'",
                "    in submission " + (alpha + 1) + ": serial = " + ids.get(alpha));
        lines.advice("alpha");
        lines.expect(CHOICES + "serial", "  lookup, row 9: " + OPTIONAL);
    }

    @Test
    void optionalSearchShowsOnlyTheCallAndFirstReferencesAndOmitsAbsentDetails() throws Exception {
        Lines lines = emptyLists().after("  lookup, row 9: " + OPTIONAL);
        List<String> ids = column(output().resolve("Empty lists_WIDE.csv"), "serial");
        lines.expect("    submissions (6 of 6): 1, 2, 3, 4, 5, 6",
                "    search: search('villages', 'matches', 'region', ${zone}, 'id', ${serial})",
                "    in submission 1: zone = Québec; serial = " + ids.get(0));
        lines.advice("lookup");
        lines.expect("  mixed, row 10: " + OPTIONAL, "    submissions (6 of 6): 1, 2, 3, 4, 5, 6",
                "    choice filter: area != ${zone}",
                "    search: search('villages', 'matches', 'id', ${serial}, 'region', ${zone})",
                "    in submission 1: zone = Québec; serial = " + ids.get(0));
        lines.advice("mixed");
    }

    @Test
    void firstOccurrenceDeterminesOrderEvenWhenAnEarlierFieldFailsLater() throws Exception {
        var run = emptyLists();
        List<String> ids = column(output().resolve("Empty lists_WIDE.csv"), "serial");
        boolean inverseFirst = ids.get(0).equals("2");
        var lines = run.after("  mixed, row 10: ");
        lines.starting("    submissions ");
        lines.starting("    choice filter: ");
        lines.starting("    search: ");
        lines.starting("    in submission ");
        lines.advice("mixed");
        sparseEntry(lines, ids, inverseFirst);
        lines.expect("  nowhere: " + OPTIONAL, "    submissions (6 of 6): 1, 2, 3, 4, 5, 6",
                "    choice filter: area = 'absent'");
        lines.advice("nowhere");
        sparseEntry(lines, ids, !inverseFirst);
        lines.expect("Files:");
    }

    private static void sparseEntry(Lines lines, List<String> ids, boolean inverse) {
        var affected = IntStream.range(0, ids.size()).filter(i -> ids.get(i).equals("2") == inverse)
                .boxed().toList();
        int first = affected.get(0);
        String numbers = String.join(", ", affected.stream().map(i -> Integer.toString(i + 1)).toList());
        lines.expect((inverse ? "  inverse, row 12: " : "  delayed, row 11: ") + OPTIONAL,
                "    submissions (" + affected.size() + " of 6): " + numbers,
                "    choice filter: num " + (inverse ? "!=" : "=") + " ${serial}",
                "    in submission " + (first + 1) + ": serial = " + ids.get(first));
        lines.advice(inverse ? "inverse" : "delayed");
    }

    @Test
    void onlyOneSummaryIsAppendedWhenOnlyEmptyChoicesOccur() throws Exception {
        var out = emptyLists().out();
        assertEquals(3, out.size(), out.toString());
        boolean inverseFirst = column(output().resolve("Empty lists_WIDE.csv"), "serial").get(0).equals("2");
        summary(out.get(2), EMPTY, "zulu", "alpha", "lookup", "mixed",
                inverseFirst ? "inverse" : "delayed", "nowhere", inverseFirst ? "delayed" : "inverse");
    }

    @Test
    void inventedFilesAreMentionedAsAPossibleCauseInTheAdviceItself() throws Exception {
        var run = simulateForm("empty", 3, "empty", "--fake-attachments");
        assertTrue(run.report().contains("Fictitious attachments: villages.csv"));
        String advice = run.after("    in submission ").advice("zulu");
        for (String clue : List.of("invent|ficti|fake|simulat|synthetic|made.up|generat|dummy|mock|artificial",
                "attach|file|csv|villages", "may|might|could|possib|perhaps|can |cause|because|due to|explain")) {
            assertTrue(Pattern.compile(clue, Pattern.CASE_INSENSITIVE).matcher(advice).find(), advice);
        }
    }

    @Test
    void aCleanRerunDropsBothChoiceSectionsAndTheirNotices() throws Exception {
        simulateForm("survey", 1, null);
        var clean = simulateForm("clean", 1, null);
        clean.problems().expect("Files:");
        assertEquals(2, clean.out().size(), clean.out().toString());
    }
}
