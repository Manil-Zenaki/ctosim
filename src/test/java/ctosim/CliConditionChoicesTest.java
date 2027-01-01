package ctosim;

import org.junit.jupiter.api.Test;

class CliConditionChoicesTest extends CliConditionSupport {
    private static final String ANSWER = " in answer, row 2: its choices are 1, 2";
    private static final String TAGS = " in tagsChosen, row 4: its choices are blue, red";

    @Test
    void missingChoicesMustRuleOutEveryBranchWithUsualPrecedenceAndNegation() throws Exception {
        Lines lines = section("logic", NEVER + "5");
        String advice = impossible(lines, "both, row 7",
                "${age} > 1 and (9 = ${answer} or selected(${tagsChosen}, 'green'))",
                "9" + ANSWER, "green" + TAGS);
        mentions(advice, "correct|fix|chang|replac|edit|use|adjust|updat|check|revis");
        mentions(advice, "relevan|expression|condition|value|code|comparison|test");
        mentions(advice, "add|inser|includ|creat|extend|put|supply|provid");
        mentions(advice, "choice|list|option");
        impossible(lines, "nested, row 10", "not(not(selected(${answer}, '7')) or ${age} = 2)",
                "7" + ANSWER);
        impossible(lines, "parentheses, row 12", "(${age} = 3 or ${answer} = 9) and ${answer} = 8",
                "9" + ANSWER, "8" + ANSWER);
        impossible(lines, "reused, row 18",
                "selected(${tagsChosen}, '9') or ${answer} = 9 or \"9\" = ${tagsChosen}"
                        + " or ${answer} = -3 or selected(${answer}, '9')",
                "9" + TAGS, "9" + ANSWER, "-3" + ANSWER);
        impossible(lines, "negatedEither, row 21", "not(${age} = 1 or not(${answer} = 7))",
                "7" + ANSWER);
        lines.expect("Files:");
    }

    @Test
    void onlyThePrintedInventoryStopsAtTenDistinctValuesAndEqualityChecksEachWord() throws Exception {
        Lines lines = section("inventory", NEVER + "3");
        String many = " in longList, row 3: its choices are 8, 2, 1, 5, 6, 4, 3, 7, 9, 0, ...";
        impossible(lines, "atLimit, row 5", "\"absent\" = ${tenItems}",
                "absent in tenItems, row 2: its choices are z, b, a, d, t, x, f, j, k, s");
        impossible(lines, "pastLimit, row 6", "selected(${longList}, '999')", "999" + many);
        impossible(lines, "word, row 8", "${longList} = '2 absent 1'", "absent" + many);
        lines.expect("Files:");
    }

    @Test
    void labelSuggestionsIgnoreCaseAndLanguageWhileDuplicateLabelsUseTheFormDefault() throws Exception {
        Run run = conditions("translations", "--language", "French");
        Lines lines = run.problems();
        lines.expect(NEVER + "2");
        String choices = " in location, row 5: its choices are id77, id42, id91";
        containsWord(impossible(lines, "translated, row 7", "${location} = 'éCOLE'",
                "éCOLE" + choices), "id91");
        containsWord(impossible(lines, "primary, row 9", "${location} = 'mArKeT'",
                "mArKeT" + choices), "id91");
        lines.expect(SHARED + "1", "  places, used by location, row 5",
                "    value id77: North ${city} | South Station",
                "    value id42: Café (3 times)");
        String advice = guidance(lines);
        repeatedLabel(advice);
        differentLabels(advice);
        lines.expect("Files:");
    }

    @Test
    void firstEligibleUseOrdersListsAndOnlyEligibleUsersCountAgainstFive() throws Exception {
        Lines lines = section("users", SHARED + "3");
        lines.expect("  beta, used by secondList, row 4; betaTwo, row 11; betaThree, row 13;"
                        + " betaFour, row 16; betaFive, row 18",
                "    value b: Left | Right",
                "    value a: Up | Down");
        differentLabels(guidance(lines));
        lines.expect("  alpha, used by firstList, row 8; alphaTwo, row 10; alphaThree, row 12;"
                        + " alphaFour, row 15; alphaFive, row 17; and 2 more",
                "    value z: One |  | Three",
                "    value q: Same (2 times)");
        String advice = guidance(lines);
        differentLabels(advice);
        repeatedLabel(advice);
        lines.expect("  gamma, used by twins, row 9", "    value a: a (2 times)");
        repeatedLabel(guidance(lines));
        lines.expect("Files:");
    }
}
