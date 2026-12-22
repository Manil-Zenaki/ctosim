package ctosim;

import java.util.List;
import org.junit.jupiter.api.Test;

import static ctosim.FieldworkAmendment7Support.*;
import static ctosim.FieldworkAmendment8Support.change;
import static ctosim.FieldworkAmendment8Support.corrections;
import static ctosim.FormWalkerAmendment3SearchSupport.items;
import static ctosim.FormWalkerAmendment3SearchSupport.selectControl;
import static ctosim.FormWalkerRankingSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static ctosim.InjectedAmendment1Support.rates;
import static ctosim.InjectedAmendment1Support.settings;
import static ctosim.InjectedAmendment8Support.fixed;
import static ctosim.InjectedAmendment8Support.relevant;
import static ctosim.InjectedProblemsTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerRankingFieldworkTest {
    private static void protectedFrom(String fault) throws Exception {
        String[] codes = {"x", "D", "R", "O", "y"};
        // The partial override makes "other" observable: an ordinary complete
        // permutation already contains O and could never trigger replacement.
        var form = fixture("<ranking/><partial/><detail/><ordinary/><specify/>",
                bind("ranking", "select", "") + bind("partial", "select", "")
                + bind("detail", "string", relevant("partial", "O"))
                + bind("ordinary", "select", "")
                + bind("specify", "string", relevant("ordinary", "O")),
                ranking("ranking", codes)
                + selectControl("select", "partial", PLUGIN + "(numbers=0)", items(codes))
                + input("detail")
                + selectControl("select", "ordinary", "", items(codes)) + input("specify"));
        var config = settings(160, 2, CODES + ","
                + fixed("ranking", "R y O x D", "partial", "y x", "ordinary", "x"));
        var result = run(form, config.withProblems(rates(0, fault)));
        var changes = records(result, fault);
        assertTrue(changes.stream().anyMatch(p -> p.field().equals("ordinary")),
                fault + " should affect the ordinary control");
        assertFalse(changes.stream().anyMatch(p -> List.of("ranking", "partial").contains(p.field())),
                fault + " should have no answer-key entries for rankings");
        for (var row : result.submissions()) {
            assertEquals("R y O x D", value(row, "ranking"));
            assertEquals("y x", value(row, "partial"));
            assertEquals("", value(row, "detail"));
        }
    }

    @Test void dontKnowNeverReplacesARankingWithOneCode() throws Exception {
        protectedFrom("dontKnow");
    }

    @Test void refuseNeverReplacesARankingWithOneCode() throws Exception {
        protectedFrom("refuse");
    }

    @Test void otherCannotSubstituteAChoiceOrTriggerSpecifyForARanking() throws Exception {
        protectedFrom("other");
    }

    @Test void revisitsPreserveTheOrderBeforeAvailabilityButNotLaterRankings() throws Exception {
        var form = form7("<early/><late/>",
                bind("early", "select", "") + bind("late", "select", ""),
                ranking("early", "a", "b", "c"), ranking("late", "a", "b", "c"));
        String override = byAttempt("c a b", "b a c");
        var rows = three(form, field("early", override) + "," + field("late", override));
        values(rows, "early", "c a b", "c a b", "c a b");
        values(rows, "late", "c a b", "b a c", "b a c");
    }

    @Test void revisitsReplayAGeneratedOrderEvenWhenTheOverrideWouldLeaveItBlank() throws Exception {
        var form = one("select", "", ranking("identity", "a", "b", "c", "d"));
        var rows = three(form, field("identity",
                "\"weights\":{\"d\":1},\"when\":[{\"if\":\"/data/attempt > 1\",\"missingRate\":1}]"));
        assertTrue(value(rows.get(0), "identity").startsWith("d "));
        repeatsFirst(rows, "identity");
    }

    @Test void aBlankFirstRankingStaysBlankEvenWhenLaterVisitsWouldAnswer() throws Exception {
        var form = one("select", "", ranking("identity", "a", "b"));
        var rows = three(form, field("identity",
                "\"missingRate\":1,\"when\":[{\"if\":\"/data/attempt > 1\",\"missingRate\":0}]"));
        values(rows, "identity", "", "", "");
    }

    @Test void revisitsUseTheOrderBeforeTheFirstVisitsCorrection() throws Exception {
        // Only the first visit accepts the proposed correction.
        var form = one("select", "constraint=\"/data/attempt = 1 or selected-at(., 0) = 'c'\"",
                ranking("identity", "a", "b", "c"));
        String extra = "\"fields\":{" + field("identity", byAttempt("c b a", "c a b")) + "},"
                + corrections(change("identity", "a b c"));
        var plan = new Fieldwork(form, config7(3, 1, 1, 3, false, extra));
        var rows = plan.walkAll();
        assertEquals(List.of(1, 2, 3), plan.visits().stream().map(Visit::attempt).toList());
        values(rows, "identity", "a b c", "c b a", "c b a");
    }
}
