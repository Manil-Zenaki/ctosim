package ctosim;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static ctosim.CliTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class CliUnknownChoiceColumnTest extends CliStaticReportSupport {
    @Test void aColumnPresentOnlyOnTheSecondChoiceIsKnown() throws Exception {
        Run result = simulateForm("known", 1, null);
        result.problems().expect("Files:");
        assertEquals(List.of("bean"), column(output().resolve("Known_WIDE.csv"), "good"));
        noStaticNotice(result, false);
    }

    @Test void hiddenFiltersUseTheirOwnListsAndReportOnlyColumnNamesInFirstUseOrder() throws Exception {
        Run result = simulateForm("unseen", 2, null);
        Lines lines = result.problems();
        lines.expect(FILTERS + "3");
        unseenEntries(lines);
        lines.expect("Files:");
        noStaticNotice(result, false);
    }

    private static void unseenEntries(Lines lines) {
        unknown(lines, "zLast, row 6", "district, missing_2",
                "district = ${crop} or (zone = 'east' and missing_2 != \"quoted words\") "
                + "or contains(district, 'value') or 2 mod 2 = 0");
        unknown(lines, "aFirst, row 10", "zone", "zone = 'west' and district != 'never'");
        unknown(lines, "uncatalogued", "typo", "typo != 'typo'");
    }

    @Test void unknownColumnsAloneOnTheBackCheckGiveNoProblemNotice() throws Exception {
        Run result = simulateForm("interview", 2, "check-static",
                "--backcheck", form("unseen").form().toString());
        result.problems().starting("Back-check: ");
        Lines lines = result.after("  differences: ");
        lines.expect(CHECK + FILTERS + "3");
        unseenEntries(lines);
        lines.expect("Files:");
        noStaticNotice(result, true);
    }

    @Test void valueIsBlankForBothComparisonsEvenWhenACodeMatchesTheCrop() throws Exception {
        Run result = simulateForm("observed", 48, "small-counts");
        var file = output().resolve("Observed_WIDE.csv");
        assertEquals(Set.of("bean", "maize"), Set.copyOf(column(file, "keep")));
        assertEquals(Set.of(""), Set.copyOf(column(file, "drop")));
        result.problems().expect(EMPTY + ": 1", "  drop, row 4: " + OPTIONAL);
        assertEquals(3, result.out().size(), result.out().toString());
        summary(result.out().get(2), EMPTY, "drop");
    }

    @Test void bothValueFiltersNeedAdviceEvenWhenOnlyOneLeavesNoChoices() throws Exception {
        Run result = simulateForm("observed", 3, "small-counts");
        Lines lines = result.after(FILTERS + "2");
        unknown(lines, "keep, row 3", "value", "value != ${crop}");
        unknown(lines, "drop, row 4", "value", "value = ${crop}");
        lines.expect("Files:");
    }
}
