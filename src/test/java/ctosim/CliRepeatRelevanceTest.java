package ctosim;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CliRepeatRelevanceTest extends CliNeverAskedSupport {
    private static void protectedCounts(Lines lines, String prefix) {
        lines.expect(prefix + NEVER + "2");
        countAdvice(risk(lines, "ownPosition, row 6", "position() != 99"));
        countAdvice(risk(lines, "nestedCall, row 9", "(${size} > 0) and (index() > 0)"));
        lines.expect("Files:");
    }

    @Test void protectedCountsCanStillHaveInstanceDependentRelevances() throws Exception {
        Run result = simulateForm("protectedCounts", 2, "small-counts");
        protectedCounts(result.problems(), "");
        noNotice(result, false);
    }

    @Test void theBackCheckReportsOnlyTheTwoUnsafeRelevancesForProtectedCounts() throws Exception {
        Run result = simulateForm("known", 2, "check-static",
                "--backcheck", form("protectedCounts").form().toString());
        result.problems().starting("Back-check: ");
        protectedCounts(result.after("  differences: "), CHECK);
        noNotice(result, true);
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
