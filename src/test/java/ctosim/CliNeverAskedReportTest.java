package ctosim;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CliNeverAskedReportTest extends CliNeverAskedSupport {
    private static final String SUBJECT = "selected-at(${products}, index() - 1) != 'coffee'";

    private static String corrections(Lines lines, String prefix, String source) {
        lines.expect(prefix + CORRECTIONS + "2",
                "  members, row 4" + STAYS,
                "    repeat count: ${size}",
                "    depends on: size, row 2",
                GUARD + "${size}");
        guidance(lines);
        lines.expect("  z_orders, row 9" + MOVES,
                "    relevance of " + source + ": " + SUBJECT,
                "    depends on: products, row 7",
                GROUP + "relevance selected(${products}, <code of the instance>)");
        return guidance(lines);
    }

    private static void subjectAdvice(String advice) {
        mentions(advice, "choices?|options?|list|items?|codes?|values?");
        mentions(advice, "\\ball\\b|every|each|whole|entire|full|complete|one per|one for");
        mentions(advice, "index\\(\\)");
        mentions(advice, "only|alone|sole|just|exclusiv|nothing else|independent|fixed|stable|constant");
        mentions(advice, "begin[ _-]+repeat");
        String prohibition = "(?:\\bnot\\b|never|avoid|don['’]t|mustn['’]t|off|instead of|remove|"
                + "move .* from|away from|leave|forbid|without)";
        mentions(advice, prohibition + ".*begin[ _-]+repeat|begin[ _-]+repeat.*"
                + "(?:must not|should not|never|avoid|blank|empty|free of|wrong|unsafe|stops|loses)");
        mentions(advice, "\\bcount\\s*\\(");
        mentions(advice, "un(?:tick|check|select|mark|chosen)|not (?:tick|check|select|chosen|mark)"
                + "|(?:tick\\w*|check\\w*|select\\w*|chosen|mark\\w*) or not|regardless|whether"
                + "|even .*not|including .*hidden|irrespective");
    }

    private static void mixedSections(Lines lines, String prefix) {
        subjectAdvice(corrections(lines, prefix, "z_orders, row 9"));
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
        subjectAdvice(corrections(run.problems(), "", "z_orders, row 9"));
        assertFalse(run.report().stream().anyMatch(line -> line.contains(UNTRIED)));
    }

    @Test
    void theRevisedChoiceProtectionAlsoAppliesWhenOnlyTheQuestionUsesSelectedAt() throws Exception {
        var input = variant(MIXED, s -> s.replace("z_orders\" relevant=", "z_orders/amount\" type=\"int\" relevant=")
                .replace("<bind nodeset=\"/data/z_orders/amount\" type=\"int\"/>", "")
                .replace("index() = 2", "index() &lt;= 2"));
        var run = survey(input);
        var lines = run.problems();
        subjectAdvice(corrections(lines, "", "amount, row 10"));
        lines.expect(BLANK + "1");
        assertFalse(run.report().stream().anyMatch(line -> line.startsWith(NEVER)));
    }

    @Test
    void aRepeatWithAnInternalReferenceCanAlsoNeedTheCountProtection() throws Exception {
        var input = variant(VISITS, s -> s
                .replace("jr:count=\"/data/visits_count\"", "jr:count=\"/data/limit\"")
                .replace("index() != 2", " /data/visits/marker  != 2"));
        var lines = survey(input).problems();
        lines.expect(CORRECTIONS + "1",
                "  visits, row 17" + STAYS,
                "    repeat count: ${limit}",
                "    depends on: limit, row 3",
                GUARD + "${limit}");
        existingRelevance(lines);
        lines.expect(NEVER + "1");
        countAdvice(risk(lines, "visits, row 17", "${marker} != 2"));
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
