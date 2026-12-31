package ctosim;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CliNeverAskedReportTest extends CliNeverAskedSupport {
    private static final String SUBJECT = "selected-at(${products}, index() - 1) != 'coffee'";

    private static void corrections(Lines lines, String prefix, String source) {
        lines.expect(prefix + CORRECTIONS + "2",
                "  members, row 4" + STAYS,
                "    repeat count: ${size}",
                "    depends on: size, row 2",
                GUARD + "${size}");
        guidance(lines);
        lines.expect("  z_orders, row 9" + MOVES,
                "    relevance of " + source + ": " + SUBJECT,
                "    depends on: products, row 7");
        moveProtection(lines, "products");
    }

    private static void mixedSections(Lines lines, String prefix) {
        corrections(lines, prefix, "z_orders, row 9");
        lines.expect(prefix + NEVER + "2");
        countAdvice(risk(lines, "z_orders, row 9", SUBJECT));
        countAdvice(risk(lines, "a_rounds, row 13", "index() = 2"));
        lines.expect(prefix + BLANK + "1",
                "  stamp, row 18: never displayed, so the enumerator never answers it",
                "    appearance: background");
        guidance(lines);
    }

    @Test
    void putsTheChoiceGuardOnAnInnerGroupButKeepsTheCountGuardOnTheRepeat() throws Exception {
        var run = survey(form(MIXED));
        corrections(run.problems(), "", "z_orders, row 9");
        assertFalse(run.report().stream().anyMatch(line -> line.contains(UNTRIED)));
    }

    @Test
    void theRevisedChoiceProtectionAlsoAppliesWhenOnlyTheQuestionUsesSelectedAt() throws Exception {
        var input = variant(MIXED, s -> s.replace("z_orders\" relevant=", "z_orders/amount\" type=\"int\" relevant=")
                .replace("<bind nodeset=\"/data/z_orders/amount\" type=\"int\"/>", "")
                .replace("index() = 2", "index() &lt;= 2"));
        var run = survey(input);
        var lines = run.problems();
        corrections(lines, "", "amount, row 10");
        lines.expect(BLANK + "1");
        assertFalse(run.report().stream().anyMatch(line -> line.startsWith(NEVER)));
    }

    @Test
    void anIndexCallProtectsTheCountButCanStillHideLaterInstances() throws Exception {
        var input = variant(VISITS, s -> s
                .replace("jr:count=\"/data/visits_count\"", "jr:count=\"/data/limit\""));
        var lines = survey(input).problems();
        lines.expect(NEVER + "1");
        countAdvice(risk(lines, "visits, row 17", "index() != 2"));
        lines.expect("Files:");
    }

    @Test
    void countsOverlappingRisksIndependentlyAndListsRepeatsInFormOrderBeforeBlankFields() throws Exception {
        var run = survey(form(MIXED));
        var lines = run.problems();
        mixedSections(lines, "");
        lines.expect("Files:");
        noNotice(run, false);
    }

    @Test
    void onlyTheBackCheckHasARiskAndItDoesNotTriggerAProblemNotice() throws Exception {
        var main = variant(VISITS, s -> s.replace(RELEVANCE, ""));
        var run = withBackCheck(main, form(MIXED));
        run.problems().starting("Back-check: ");
        var lines = run.after("  differences: ");
        mixedSections(lines, CHECK);
        lines.expect("Files:");
        assertFalse(run.report().stream().anyMatch(line -> line.contains(UNTRIED)));
        noNotice(run, true);
    }

    @Test
    void backCheckWithoutCorrectionsStartsWithItsOwnSingleRiskAfterTheComparison() throws Exception {
        var run = withBackCheck(form(MIXED), form(VISITS));
        var main = run.problems();
        mixedSections(main, "");
        main.starting("Back-check: ");
        var follow = run.after("  differences: ");
        follow.expect(CHECK + NEVER + "1");
        countAdvice(risk(follow, "visits, row 17", "index() != 2"));
        follow.expect("Files:");
        noNotice(run, true);
    }

    @Test
    void backCheckWithOnlyATrailingCutoffHasNoSectionEvenWhenTheSurveyHasOne() throws Exception {
        var follow = variant(VISITS, s -> s.replace("index() != 2", "index() &lt;= 2"));
        var run = withBackCheck(form(MIXED), follow);
        run.after("  differences: ").expect("Files:");
        assertFalse(run.report().stream().anyMatch(line -> line.startsWith(CHECK + NEVER)));
        noNotice(run, true);
    }
}
