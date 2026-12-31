package ctosim;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CliRepeatSubjectTest extends CliNeverAskedSupport {
    @Test void fallingCountsAndShiftingChoicesAreTwoDifferentRisksForOneRepeat() throws Exception {
        Run result = simulateForm("moving", 3, null);
        bothRisksThenBlankAndFilter(result.problems(), "");
        assertFalse(result.report().stream().anyMatch(line -> line.contains(UNTRIED)));
        noStaticNotice(result, false);
    }

    @Test void theBackCheckHasItsOwnRowsProtectionAndSectionOrderWithoutAProblemNotice() throws Exception {
        Run result = simulateForm("known", 2, "check-static",
                "--backcheck", form("moving").form().toString());
        result.problems().starting("Back-check: ");
        bothRisksThenBlankAndFilter(result.after("  differences: "), CHECK);
        noStaticNotice(result, true);
    }

    private static void bothRisksThenBlankAndFilter(Lines lines, String prefix) {
        lines.expect(prefix + CORRECTIONS + "2",
                "  lines, row 7" + STAYS,
                "    repeat count: count-selected(${products})",
                "    depends on: products, row 3",
                GUARD + "(count-selected(${products}))");
        existingRelevance(lines);
        lines.expect("  lines, row 7" + MOVES,
                "    calculation of product, row 8: selected-at(${products}, index() - 1)",
                "    depends on: products, row 3");
        moveProtection(lines, "products");
        lines.expect(prefix + BLANK + "1",
                "  clock, row 12: never displayed, so the enumerator never answers it",
                "    appearance: background");
        guidance(lines);
        lines.expect(prefix + FILTERS + "1");
        unknown(lines, "skip, row 13", "value, code", "value != 'x' or code = 'a'");
        lines.expect("Files:");
    }

    @Test void countProtectionDoesNotPreventSubjectChangesEvenWhenThereAreNoInstances() throws Exception {
        Run result = simulateForm("subjectColumns", 1, null);
        Lines lines = result.problems();
        lines.expect(CORRECTIONS + "1",
                "  details, row 5" + MOVES,
                "    relevance of details, row 5: selected-at(${extras}, index() - 1) != ''",
                "    repeat count of details, row 5: 0 * string-length(selected-at(${extras}, position() - 1))",
                "    relevance of block, row 6: selected-at(${products}, position() - 1) != 'bean'",
                "    calculation of code, row 8: concat(selected-at(${extras}, index() - 1), "
                        + "selected-at(${products}, index() - 1))",
                "    relevance of quantity, row 10: selected-at(${products}, index() - 1) != ''",
                "    constraint of quantity, row 10: . >= 0 or selected-at(${extras}, position() - 1) = 'bean'",
                "    required of quantity, row 10: selected-at(${products}, index() - 1) = 'bean'",
                "    read only of quantity, row 10: selected-at(${extras}, floor(index() - 1)) = 'maize'",
                "    choice filter of pick, row 11: name = selected-at(${products}, position() - 1)",
                "    depends on: products, row 2; extras, row 4");
        moveProtection(lines, "products");
        lines.expect(NEVER + "1");
        countAdvice(risk(lines, "details, row 5", "selected-at(${extras}, index() - 1) != ''"));
        lines.expect("Files:");
        noNotice(result, false);
    }

    @Test void onlyTheInnerRepeatOwnsItsCalculationAndItsOuterSelectIsExternal() throws Exception {
        Run result = simulateForm("nestedSubjects", 1, "no-instances");
        Lines lines = result.problems();
        lines.expect(CORRECTIONS + "1",
                "  parts, row 7" + MOVES,
                "    calculation of which: concat(selected-at(${extras}, index() - 1), "
                        + "selected-at(${products}, position() - 1))",
                "    depends on: products, row 2; extras, row 5");
        moveProtection(lines, "products");
        lines.expect("Files:");
        noStaticNotice(result, false);
    }

    @Test void positionAloneQualifiesAndEachRepeatKeepsItsOwnDependenciesInFormOrder() throws Exception {
        Run result = simulateForm("positionOnly", 2, "no-instances");
        Lines lines = result.problems();
        lines.expect(CORRECTIONS + "2",
                "  zones, row 6" + MOVES,
                "    relevance of zones, row 6: selected-at(${seeds}, position() - 1) = 'maize'",
                "    depends on: seeds, row 3");
        moveProtection(lines, "seeds");
        lines.expect("  allocations" + MOVES,
                "    choice filter of replacement, row 12: value != selected-at(${foods}, position() - 1)",
                "    depends on: foods");
        moveProtection(lines, "foods");
        lines.expect(FILTERS + "1");
        unknown(lines, "replacement, row 12", "value", "value != selected-at(${foods}, position() - 1)");
        lines.expect("Files:");
        noStaticNotice(result, false);
    }

    @Test void wrongSourceWrongArgumentQuotedCallsAndDisplayOnlyRepeatsDoNotQualify() throws Exception {
        Run result = simulateForm("stableSubjects", 1, "no-instances");
        result.problems().expect("Files:");
        noStaticNotice(result, false);
    }
}
