package ctosim;

import org.junit.jupiter.api.Test;

class CliConditionDependenciesTest extends CliConditionSupport {
    @Test
    void followCalculationChainsThenKeepOnlyLaterAnswerableLeavesInFormOrder() throws Exception {
        Lines lines = section("later", LATER + "3");
        String all = "earliest, row 13; middle, row 14; last, row 17";
        later(lines, "first, row 4",
                "${last} = 4 or ${link} = 3 or ${middle} = 2 or ${last} = 1", all);
        later(lines, "second, row 6", "${link} > 0", all);
        later(lines, "justBefore, row 16", "${link} = 4", "last, row 17");
        lines.expect("Files:");
    }

    @Test
    void screenExemptionRequiresTheSameFieldListOrTableListOnBothSides() throws Exception {
        Lines lines = section("screens", LATER + "3");
        later(lines, "outside, row 2", "${local} = 1", "local, row 6");
        later(lines, "both, row 5", "${local} = 2 or ${other} = 4", "other, row 11");
        later(lines, "inside, row 15", "${nextOne} = 9", "nextOne, row 17");
        lines.expect("Files:");
    }

    @Test
    void indexedRepeatExemptsOnlyReferencesConfinedToTheCallIncludingInsideCalculations() throws Exception {
        Lines lines = section("indexed", LATER + "2");
        String call = "indexed-repeat(${price}, ${visits}, 1)";
        later(lines, "mixed, row 6", call + " = 2 or ${after} = 9", "after, row 12");
        later(lines, "inVisit, row 9", call + " = 5 or ${price} = 4", "price, row 10");
        lines.expect("Files:");
    }

    @Test
    void comparisonsKeepLiteralSpellingAndExpressionOrderButDependenciesUseFormOrder() throws Exception {
        Lines lines = conditions("ticks").after(SINGLE + "4");
        single(lines, "testAll, row 10",
                "'blue' != ${colours} or ${codes} = 2 or ${colours} = \"red\" or 2 = ${codes}"
                        + " or ${colours} != 'blue' or ${codes} != 2 or ${codes} = 1",
                "codes, row 3; colours, row 6",
                "${colours} != 'blue': not(selected(${colours}, 'blue'))",
                "${codes} = 2: selected(${codes}, '2')",
                "${colours} = \"red\": selected(${colours}, 'red')",
                "${codes} != 2: not(selected(${codes}, '2'))",
                "${codes} = 1: selected(${codes}, '1')");
        String equality = single(lines, "positive, row 12", "'vert' = ${colours}", "colours, row 6",
                "${colours} = 'vert': selected(${colours}, 'vert')");
        mentions(equality, "false|fail|no longer|not (?:true|match|hold)|only|alone|stop|break|miss|hide");
        String inequality = single(lines, "negative, row 14", "${codes} != '3'", "codes, row 3",
                "${codes} != '3': not(selected(${codes}, '3'))");
        mentions(inequality, "true|succeed|pass|match|hold|show|display|satisf|met|allow");
        single(lines, "part, row 16", "${codes} = 5 or ${colours} = 'red' or ${colours} != 'missing'",
                "colours, row 6", "${colours} = 'red': selected(${colours}, 'red')");
        lines.expect("Files:");
    }

    @Test
    void missingMultiValueGoesOnlyInTheImpossibleSectionEvenWhenOtherComparisonsAreValid() throws Exception {
        Run run = conditions("ticks");
        Lines lines = run.problems();
        lines.expect(NEVER + "1");
        impossible(lines, "missingOnly, row 17", "${codes} = 5",
                "5 in codes, row 3: its choices are 1, 2, 3");
        lines.expect(SINGLE + "4");
    }

    @Test
    void onlyTheComparedQuestionsOwnCountSelectedConstraintWithThatValueExemptsIt() throws Exception {
        Lines lines = section("alone", SINGLE + "4");
        single(lines, "mixed, row 11", "${byNumber} = '99' or ${byNumber} = 10 or ${byText} != 'none'",
                "byNumber, row 2", "${byNumber} = 10: selected(${byNumber}, '10')");
        single(lines, "textOnly, row 12", "${noCount} = 'none'", "noCount, row 5",
                "${noCount} = 'none': selected(${noCount}, 'none')");
        single(lines, "countOnly, row 13", "${quantity} = 99", "quantity, row 6",
                "${quantity} = 99: selected(${quantity}, '99')");
        single(lines, "other, row 14", "${plain} != 'none'", "plain, row 7",
                "${plain} != 'none': not(selected(${plain}, 'none'))");
        lines.expect("Files:");
    }
}
