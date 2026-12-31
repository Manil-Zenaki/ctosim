package ctosim;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CliRepeatRelevanceTest extends CliStaticReportSupport {
    @Test void aCallInTheRepeatRelevanceProtectsEvenWithoutGuardsOnItsChildren() throws Exception {
        Run result = simulateForm("protectedCounts", 2, "small-counts");
        result.problems().expect("Files:");
        noStaticNotice(result, false);
    }

    @Test void protectedRepeatsAreOmittedFromTheBackCheckToo() throws Exception {
        Run result = simulateForm("known", 2, "check-static",
                "--backcheck", form("protectedCounts").form().toString());
        result.problems().starting("Back-check: ");
        result.after("  differences: ").expect("Files:");
        noStaticNotice(result, true);
    }

    @Test void outerGroupPartialCoverageAndAConstraintDoNotProtectTheRepeat() throws Exception {
        Run result = simulateForm("openCounts", 2, "small-counts");
        Lines lines = result.problems();
        lines.expect(CORRECTIONS + "2",
                "  items, row 5" + STAYS,
                "    repeat count: ${size}",
                "    depends on: size, row 2",
                GUARD + "${size}");
        guidance(lines);
        lines.expect("  more, row 12" + STAYS,
                "    repeat count: ${size} + 1",
                "    depends on: size, row 2",
                GUARD + "(${size} + 1)");
        existingRelevance(lines);
        lines.expect("Files:");
        assertFalse(result.report().stream().anyMatch(s -> s.contains(UNTRIED)));
        noStaticNotice(result, false);
    }
}
