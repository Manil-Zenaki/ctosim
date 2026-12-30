package ctosim;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import static ctosim.CliProtectionSupport.MAKE_REQUIRED;
import static org.junit.jupiter.api.Assertions.*;

class CliLostAnswerReportTest extends CliCorrectionSupport {
    @Test
    void finalisationLossesPrecedeCalculationOrderRisksWithSeparateLists() throws Exception {
        // Swap red and green without changing the seeded survey ID permutation.
        compareWithInterviewRecords("empty");
        compareWithInterviewRecords("reverse");
    }

    @Test
    void laterExclusionStillTakesPriorityOverOrderRiskWithoutTheSelfExcludingChoice() throws Exception {
        compareWithInterviewRecords("order");
        compareWithInterviewRecords("reverse-order");
    }

    private void compareWithInterviewRecords(String settings) throws Exception {
        // Red excludes itself and green is excluded later. Blue is offered once mirror updates.
        var run = simulateForm("causes", 6, settings);
        var config = SimulationConfig.load(dir.resolve("settings.json")).withSeed(4711).withSubmissions(6);
        var plan = new Fieldwork(FormLoader.load(dir.resolve("causes.xml")), config);
        var records = plan.walkAll().stream().flatMap(s -> s.lostAnswers().stream())
                .filter(loss -> loss.field().equals("pick")).toList();
        var example = records.stream().min(Comparator.comparingInt((LostAnswer loss) -> switch (loss.cause()) {
            case ERASED -> 0;
            case PREFILLED -> 1;
            case ORDER -> 2;
            case RETURN -> 3;
        }).thenComparingInt(LostAnswer::submission)).orElseThrow();

        Lines lines = run.problems();
        String value = example.lost().get(0);
        lines.expect(LOST + ": 2", "  pick, row 5: " + value + " is not always offered");
        causeLine(lines, records, LostAnswer.Cause.ERASED, ERASED);
        causeLine(lines, records, LostAnswer.Cause.PREFILLED, PREFILLED);
        causeLine(lines, records, LostAnswer.Cause.ORDER, ORDER);
        causeLine(lines, records, LostAnswer.Cause.RETURN, RETURN);
        lines.expect("    choice filter: " + example.choiceFilter(),
                "    in submission " + example.submission() + ", answer " + example.answer() + ": "
                        + pairs(example.references()),
                "    choice " + value + ": " + pairs(example.choice()),
                "    choices read again by: z_reader, row 7; a_reader, row 11");
        lines.advice("pick");

        lines.expect("  extra, row 13: blue is not always offered",
                ERASED + " (6 of 6): 1, 2, 3, 4, 5, 6",
                "    choice filter: name = 'green' or ${later} != 'done'",
                "    in submission 1, answer blue: later = done", "    choice blue: name = blue");
        lines.advice("extra");
        lines.expect(MAKE_REQUIRED, "Files:");
        assertEquals(3, run.out().size(), run.out().toString());
        summary(run.out().get(2), LOST, "pick", "extra");
    }

    private static void causeLine(Lines lines, List<LostAnswer> records, LostAnswer.Cause cause, String title) {
        var numbers = records.stream().filter(loss -> loss.cause() == cause)
                .map(loss -> String.valueOf(loss.submission())).distinct().toList();
        if (!numbers.isEmpty()) {
            lines.expect(title + " (" + numbers.size() + " of 6): " + String.join(", ", numbers));
        }
    }

    private static String pairs(Map<String, String> values) {
        return values.entrySet().stream()
                .map(e -> e.getKey() + " = " + (e.getValue().isEmpty() ? "(blank)" : e.getValue()))
                .collect(Collectors.joining("; "));
    }
}
