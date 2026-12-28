package ctosim;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import static ctosim.BackCheckSupport.*;
import static ctosim.FormWalkerAmendment3SearchSupport.items;
import static ctosim.FormWalkerAmendment3SearchSupport.selectControl;
import static ctosim.FormWalkerRankingSupport.PLUGIN;
import static ctosim.FormWalkerTestSupport.bind;
import static ctosim.FormWalkerTestSupport.value;
import static org.junit.jupiter.api.Assertions.*;

class BackCheckRankingTest {
    private static Part multiple(String name, String appearance, String attrs, String... codes) {
        return new Part("<" + name + "/>", bind(name, "select", attrs),
                selectControl("select", name, appearance, items(codes)));
    }

    private static BackCheck.Result revisit(LoadedForm main, LoadedForm follow,
                                            String plan, String fields) throws Exception {
        var config = settings(1, 1, ALL + "," + plan, "\"fields\":{" + fields + "}");
        var interview = walkVisits(main, config,
                List.of(at(1, LocalDateTime.of(2026, 3, 2, 9, 0), null)));
        return interview.check(new BackCheck(main, follow, config));
    }

    @Test
    void aCertainChangeSwapsTwoRanksAndReportsBothOrders() throws Exception {
        var main = survey(multiple("priority", PLUGIN,
                "constraint=\"selected-at(., 0) = '10'\"", "2", "10"));
        var follow = survey(multiple("priority", PLUGIN, "", "2", "10"));
        var result = revisit(main, follow, ALWAYS, "");

        assertEquals("2 10", value(result.submissions().get(0), "priority"));
        assertEquals(1, result.differences().size());
        var diff = result.differences().get(0);
        assertEquals("priority", diff.variable());
        assertEquals("10 2", diff.value());
        assertEquals("2 10", diff.backCheckValue());
        assertEquals("rate", diff.reason());
    }

    @Test
    void zeroRateKeepsTheInterviewOrderEvenWhenTheMenusDifferInOrder() throws Exception {
        var main = survey(multiple("original", PLUGIN, "", "a", "b", "c"));
        var follow = survey(multiple("priority", PLUGIN, "", "c", "b", "a"));
        var result = revisit(main, follow, NEVER + ",\"match\":{\"priority\":\"original\"}",
                "\"original\":{\"value\":\"b c a\"}");

        assertEquals("b c a", value(result.submissions().get(0), "priority"));
        assertEquals(List.of(), result.differences());
    }

    @Test
    void aSingleChoiceHasNoDifferentRankingEvenAtFullRate() throws Exception {
        var main = survey(multiple("priority", PLUGIN, "", "only"));
        var follow = survey(multiple("priority", PLUGIN, "", "only"));
        var result = revisit(main, follow, ALWAYS, "");

        assertEquals("only", value(result.submissions().get(0), "priority"));
        assertEquals(List.of(), result.differences());
    }

    @Test
    void swappingOnlyMiddleRanksCountsEvenForAnExactMappedQuestion() throws Exception {
        String appearance = "randomized custom-rankingchoices(allowdef=1, numbers=0)";
        var main = survey(multiple("original", appearance, "", "a", "b", "c", "é"));
        var follow = survey(multiple("again", appearance,
                "constraint=\"selected-at(., 1) = 'é'\"", "a", "b", "c", "é"));
        // The constraint rejects the exact copy. Ordinary filling supplies the other order.
        var result = revisit(main, follow,
                NEVER + ",\"match\":{\"again\":\"original\"},\"same\":[\"again\"]",
                "\"original\":{\"value\":\"c b é a\"},\"again\":{\"value\":\"c é b a\"}");

        assertEquals("c é b a", value(result.submissions().get(0), "again"));
        assertEquals(1, result.differences().size());
        var diff = result.differences().get(0);
        assertEquals("original", diff.mainVariable());
        assertEquals("again", diff.variable());
        assertEquals("c b é a", diff.value());
        assertEquals("c é b a", diff.backCheckValue());
        assertEquals("unplanned", diff.reason());
    }

    @Test
    void onlyTheRankingCountsWhenSeveralMultiSelectsReverseTheSameTwoValues() throws Exception {
        String firstB = "constraint=\"selected-at(., 0) = 'b'\"";
        String ranking = "custom-rankingchoices compact";
        var main = survey(
                multiple("ticks", "", "", "a", "b"),
                multiple("order", ranking, "", "a", "b"),
                multiple("prefix", "xcustom-rankingchoices", "", "a", "b"),
                multiple("suffix", "custom-rankingchoices-extra", "", "a", "b"));
        var follow = survey(
                multiple("ticks2", "", firstB, "b", "a"),
                multiple("order2", ranking, firstB, "b", "a"),
                multiple("prefix2", "xcustom-rankingchoices", firstB, "b", "a"),
                multiple("suffix2", "custom-rankingchoices-extra", firstB, "b", "a"));
        var result = revisit(main, follow, NEVER + """
                ,"match":{"ticks2":"ticks","order2":"order","prefix2":"prefix","suffix2":"suffix"}
                """, """
                "ticks":{"value":"a b"}, "ticks2":{"value":"b a"},
                "order":{"value":"a b"}, "order2":{"value":"b a"},
                "prefix":{"value":"a b"}, "prefix2":{"value":"b a"},
                "suffix":{"value":"a b"}, "suffix2":{"value":"b a"}
                """);

        for (String name : List.of("ticks2", "order2", "prefix2", "suffix2")) {
            assertEquals("b a", value(result.submissions().get(0), name), name);
        }
        assertEquals(List.of("order2"),
                result.differences().stream().map(BackCheck.Difference::variable).toList());
    }
}
