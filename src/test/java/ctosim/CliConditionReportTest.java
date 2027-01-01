package ctosim;

import org.junit.jupiter.api.Test;

class CliConditionReportTest extends CliConditionSupport {
    @Test
    void aSkippedNoteCanHaveThreeProblemsAndItsListIsReportedOnceForTheWholeRun() throws Exception {
        Run run = conditions("overview");
        Lines lines = run.problems();
        overview(lines);
        lines.expect("Files:");
        silent(run, false);
    }

    @Test
    void eachFormHasItsOwnOrderedSectionsButNeitherAddsAnOutputNotice() throws Exception {
        var follow = form("conditions/review");
        Run run = conditions("overview", "--backcheck", follow.form().toString());
        Lines lines = run.problems();
        overview(lines);
        lines.starting("Back-check: ");
        lines = run.after("  differences: ");
        lines.expect(CHECK + FILTERS + "1");
        unknown(lines, "filtered, row 25", "absent", "absent = ''");
        String expression = "${palette} = 'ghost' and ${total} > 0 and ${palette} = 'b'";
        lines.expect(CHECK + NEVER + "1");
        impossible(lines, "verify, row 30", expression, "ghost in palette, row 27: its choices are a, b");
        lines.expect(CHECK + SHARED + "1", "  colors, used by palette, row 27",
                "    value a: First | Third");
        differentLabels(guidance(lines));
        lines.expect(CHECK + LATER + "1");
        later(lines, "verify, row 30", expression, "total, row 32");
        lines.expect(CHECK + SINGLE + "1");
        single(lines, "verify, row 30", expression, "palette, row 27",
                "${palette} = 'b': selected(${palette}, 'b')");
        lines.expect("Files:");
        silent(run, true);
    }

    @Test
    void backCheckWithoutAnUnknownFilterKeepsSameNamedQuestionsAtDifferentPathsDistinct() throws Exception {
        var follow = form("conditions/paths");
        Run run = conditions("overview", "--backcheck", follow.form().toString());
        Lines lines = run.after("  differences: ");
        String both = "pick, row 5; pick, row 9";
        lines.expect(CHECK + NEVER + "1");
        String condition = "selected(${pick}, 'gold') or selected(${pick}, 'gold')";
        impossible(lines, "checkBoth, row 3", condition,
                "gold in pick, row 9: its choices are b, r",
                "gold in pick, row 5: its choices are b, r");
        lines.expect(CHECK + SHARED + "1", "  options, used by " + both
                        + "; third, row 12; fourth, row 13; fifth, row 14; and 1 more",
                "    value b: Blue | Black");
        differentLabels(guidance(lines));
        lines.expect(CHECK + LATER + "1");
        later(lines, "checkBoth, row 3", condition, both);
        lines.expect(CHECK + SINGLE + "1");
        single(lines, "compareBoth, row 11", "${pick} = 'r' or ${pick} = 'b'", both,
                "${pick} = 'r': selected(${pick}, 'r')", "${pick} = 'b': selected(${pick}, 'b')");
        lines.expect("Files:");
        silent(run, true);
    }

    private static void overview(Lines lines) {
        lines.expect(FILTERS + "1");
        unknown(lines, "filtered, row 5", "absent", "absent = ''");
        String expression = "${basket} = 'ghost' and ${amount} > 0 and ${basket} = 'b'";
        lines.expect(NEVER + "1");
        impossible(lines, "reminder, row 10", expression, "ghost in basket, row 7: its choices are a, b");
        lines.expect(SHARED + "1", "  fruit, used by basket, row 7", "    value a: First | Third");
        differentLabels(guidance(lines));
        lines.expect(LATER + "1");
        later(lines, "reminder, row 10", expression, "amount, row 12");
        lines.expect(SINGLE + "1");
        single(lines, "reminder, row 10", expression, "basket, row 7",
                "${basket} = 'b': selected(${basket}, 'b')");
    }

    @Test
    void onlyOwnRelevanceCountsAndContainersNeedADisplayedDescendant() throws Exception {
        Lines lines = section("elements", NEVER + "2");
        String condition = "${flags} = 'lost' and ${laterValue} > 1 and ${flags} = 'yes'";
        String[] containers = {"container, row 4", "visits, row 9"};
        for (String element : containers) {
            impossible(lines, element, condition, "lost in flags, row 2: its choices are yes, no");
        }
        lines.expect(LATER + "2");
        for (String element : containers) later(lines, element, condition, "laterValue, row 26");
        lines.expect(SINGLE + "3");
        single(lines, containers[0], condition, "flags, row 2", "${flags} = 'yes': selected(${flags}, 'yes')");
        single(lines, "own, row 6", "${flags} = 'no'", "flags, row 2", "${flags} = 'no': selected(${flags}, 'no')");
        single(lines, containers[1], condition, "flags, row 2", "${flags} = 'yes': selected(${flags}, 'yes')");
        lines.expect("Files:");
    }

    @Test
    void missingCatalogEntriesOmitRowSuffixesOnElementsAndReferences() throws Exception {
        Lines lines = section("uncatalogued", NEVER + "1");
        String condition = "${many} = 'green' and ${many} != 'red' and ${number} = 5";
        impossible(lines, "unlisted", condition, "green in many: its choices are red, blue");
        lines.expect(LATER + "1");
        later(lines, "unlisted", condition, "number");
        lines.expect(SINGLE + "1");
        single(lines, "unlisted", condition, "many", "${many} != 'red': not(selected(${many}, 'red'))");
        lines.expect("Files:");
    }

    @Test
    void noSectionsForExemptSourcesValidChoicesOrNonliteralComparisons() throws Exception {
        Run run = conditions("exceptions");
        run.problems().expect("Files:");
        silent(run, false);
    }
}
