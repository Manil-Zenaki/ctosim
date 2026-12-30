package ctosim;

import org.junit.jupiter.api.Test;

class CliRepeatedChoiceReportTest extends CliCorrectionSupport {
    private static final String TWENTY = "1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20";

    @Test
    void repeatInstancesCountOnceAndExactlyTwentySubmissionsHaveNoEllipsis() throws Exception {
        checkRepeated(20, TWENTY);
    }

    @Test
    void theTwentyFirstDistinctSubmissionCountsButIsAbbreviatedInBothSections() throws Exception {
        checkRepeated(21, TWENTY + ", ...");
    }

    private void checkRepeated(int count, String numbers) throws Exception {
        Lines lines = simulateForm("repeated", count, null).problems();
        String list = " (" + count + " of " + count + "): " + numbers;
        lines.expect(EMPTY + ": 2", "  site, row 4: " + OPTIONAL, "    submissions" + list,
                "    choice filter: name = 'none'");
        lines.advice("site");
        lines.expect("  site, row 8: " + REQUIRED, "    submissions" + list,
                "    choice filter: name = 'missing'");
        lines.advice("site");
        // First answer keeps 'keep', loses b then a, despite a preceding b in the list.
        lines.expect(LOST + ": 2", "  basket, row 5: b is not always offered", ERASED + list,
                "    choice filter: area = 'OK' or tag = 'x' or ${stop} != 'yes'",
                "    in submission 1, answer keep b a: stop = yes",
                "    choice b: area = Côte Sud; tag = (blank)");
        lines.advice("basket");
        lines.expect("    protection, choices sheet: fill in column tag of choice b",
                "    protection, required: yes");
        // Another path with the same name has neither a catalog row nor a matching choice.
        lines.expect("  basket: obsolete is not always offered", ERASED + list,
                "    choice filter: name != ${stop}",
                "    in submission 1, answer obsolete: stop = yes");
        lines.advice("basket");
        lines.expect("    protection, required: yes");
        lines.expect("Files:");
    }
}
