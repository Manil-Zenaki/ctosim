package ctosim;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerAmendment3SearchSupport.*;
import static ctosim.FormWalkerRankingSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static ctosim.InjectedAmendment8Support.fixed;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerRankingTest {
    @Test void nonListOrderFeedsEveryPositionAndTheFirstChoicesLabel() throws Exception {
        var row = answer(fixture13("ordered"), "\"value\":\"10 2 3\"");
        assertOrder(row, "10 2 3");
        assertEquals(1, row.answered());
        assertTrue(row.warnings().isEmpty(), row.warnings()::toString);
    }

    @Test void weightedWinnerReachesTheCalculationsEvenWithMissingRateOneAndAllowdef() throws Exception {
        var row = walk(fixture13("ordered"), "\"seed\":497,\"missingRate\":1,"
                + fields("\"weights\":{\"2\":1}"));
        String order = assertRanking(row, "3", "10", "2");
        assertTrue(order.startsWith("2 "));
        assertOrder(row, order);
    }

    @Test void generatedOrdersVaryAndReplayAcrossWalkersRegardlessOfHistory() throws Exception {
        var walker = new FormWalker(fixture13("ordered"), completeConfig());
        var replay = new FormWalker(fixture13("ordered"), completeConfig());
        var other = new FormWalker(fixture13("ordered"), config("\"seed\":725,\"missingRate\":0,\"specialRate\":0"));
        Set<String> orders = new HashSet<>();
        boolean differs = false;
        var first = walker.walk(1);
        for (int n = 2; n <= 144; n++) {
            var row = walker.walk(n);
            String order = assertRanking(row, "3", "10", "2");
            orders.add(order);
            differs |= !order.equals(value(other.walk(n), "ranking"));
        }
        assertEquals(6, orders.size());
        assertTrue(differs, "Changing the seed should vary the sequence of orders");
        assertSameSubmission(first, replay.walk(1));
        assertSameSubmission(first, walker.walk(1));
    }

    @Test void generatedAnswerIncludesEachDistinctCodeEvenWithSpecialAndOtherRatesOne() throws Exception {
        var form = form("<ranking/>", bind("ranking", "select", ""),
                ranking("ranking", "x", "S", "R", "x", "D", "O", "y"));
        var row = walk(form, CODES + ",\"missingRate\":0,\"specialRate\":1,\"otherRate\":1");
        assertRanking(row, "x", "S", "R", "D", "O", "y");
    }

    @Test void standalonePluginWordHonorsMissingRateUnlessAllowdefIsOne() throws Exception {
        var form = form("<missing/><shown/>",
                bind("missing", "select", "") + bind("shown", "select", ""),
                selectControl("select", "missing", PLUGIN + "(allowdef=0)", items("x", "y"))
                + selectControl("select", "shown", PLUGIN + "( allowdef = '1' )", items("only")));
        var row = walk(form, "\"missingRate\":1");
        assertEquals("", value(row, "missing"));
        assertEquals("only", value(row, "shown"));
        assertEquals(1, row.answered());
    }

    @Test void labelAppearanceLeavesRankingBlankEvenAtMissingRateZero() throws Exception {
        var form = form("<heading/>", bind("heading", "select", ""),
                selectControl("select", "heading", PLUGIN + " label", items("x", "y")));
        var row = new FormWalker(form, completeConfig()).walk(1);
        assertEquals("", value(row, "heading"));
        assertEquals(0, row.answered());
    }

    @Test void embeddedOrExtendedPluginNamesKeepOrdinaryMultipleSelection() throws Exception {
        for (String appearance : new String[]{"x" + PLUGIN, PLUGIN + "-extra"}) {
            var form = form("<ranking/>", bind("ranking", "select", ""),
                    selectControl("select", "ranking", appearance, items("x", "S", "y")));
            var row = walk(form, CODES + ",\"specialRate\":1,\"missingRate\":0");
            assertEquals("S", value(row, "ranking"), appearance);
        }
    }

    @Test void choiceFilterUsesTheEarlierAnswerOfThisWalk() throws Exception {
        var form = fixture13("filtered");
        var large = walk(form, "\"missingRate\":0," + fixed("pool", "large"));
        assertRanking(large, "z", "a", "c");
        var alternate = walk(form, "\"missingRate\":0," + fixed("pool", "alternate"));
        assertRanking(alternate, "z", "a", "t");
    }

    @Test void filterOfferingNothingLeavesAnUnansweredRanking() throws Exception {
        var row = walk(fixture13("filtered"), "\"missingRate\":0," + fixed("pool", "none"));
        assertEquals("", value(row, "ranking"));
        assertEquals(1, row.answered());
        assertTrue(row.unsatisfiedConstraints().isEmpty());
    }

    @Test void searchRanksDistinctNonemptyMatchesAndBothStaticChoices() throws Exception {
        var row = walk(fixture13("search"), "\"missingRate\":0," + fixed("region", "west"));
        assertRanking(row, "1", "W03", "W01", "W02", "99");
        assertTrue(row.warnings().isEmpty(), row.warnings()::toString);
    }

    @Test void searchConvertsLoadedCodesInAnswerOrder() throws Exception {
        var row = walk(fixture13("search"), "\"missingRate\":0,"
                + fixed("region", "east", "ranking", "99 E01 1"));
        assertEquals("99 E01 1", value(row, "ranking"));
        assertEquals(2, row.answered());
    }

    @Test void searchWithoutMatchesStillRanksStaticChoices() throws Exception {
        var row = walk(fixture13("search"), "\"missingRate\":0," + fixed("region", "south"));
        assertRanking(row, "1", "99");
        assertTrue(row.warnings().isEmpty(), row.warnings()::toString);
    }
}
