package ctosim;

import java.util.List;
import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerAmendment19Support.*;
import static ctosim.FormWalkerAmendment28Support.*;
import static ctosim.FormWalkerLostAnswerSupport.*;
import static ctosim.FormWalkerRepairSupport.settings;
import static ctosim.FormWalkerTestSupport.*;
import static ctosim.LostAnswer.Cause.*;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerAmendment28DrawsTest {
    // Half of the possible leading hex digits of a version-4 UUID.
    private static final String UUID_COIN = "name = 'a' and regex(uuid(), '^[0-7].*')";

    private static LoadedForm coins() throws Exception {
        return filtered("<single/><multi/>", bind("single", "string", "") + bind("multi", "select", ""),
                one("single", COIN) + many("multi", UUID_COIN));
    }

    private static void frequency(int count, int trials, double p, String description) {
        double tolerance = 5.5 * Math.sqrt(trials * p * (1 - p)) + 1;
        assertEquals(trials * p, count, tolerance, description + " in " + trials + " trials");
    }

    private static final class Outcomes {
        int offeredCount;
        int keptCount;

        void observe(Submission row, String field) throws Exception {
            var choices = displays(row, field);
            assertEquals(1, choices.size());
            var losses = row.lostAnswers().stream().filter(r -> r.field().equals(field)).toList();
            var empty = row.emptyChoiceLists().stream().filter(r -> r.field().equals(field)).toList();
            String answer = value(row, field);
            if (choices.get(0).choiceValues().isEmpty()) {
                offered(row, field);
                assertEquals("", answer);
                assertTrue(losses.isEmpty());
                assertEquals(1, empty.size());
                assertFalse(empty.get(0).required());
                return;
            }
            offeredCount++;
            offered(row, field, "a");
            assertTrue(empty.isEmpty());
            if (answer.isEmpty()) {
                assertEquals(1, losses.size());
                assertEquals(ERASED, losses.get(0).cause());
                lost(losses.get(0), "a", "a");
            } else {
                keptCount++;
                assertEquals("a", answer);
                assertTrue(losses.isEmpty());
            }
        }

        void check(int n, String function) {
            frequency(offeredCount, n, 0.5, function + " offered on display");
            frequency(keptCount, offeredCount, 0.5, function + " retained given it was offered");
        }
    }

    @Test void eachFunctionGetsOneDisplayListAndOneIndependentFinalList() throws Exception {
        var walker = new FormWalker(coins(), settings(AUDIT));
        var random = new Outcomes();
        var uuid = new Outcomes();
        int n = 384;
        for (int i = 1; i <= n; i++) {
            var row = walker.walk(i);
            silent(row);
            random.observe(row, "single");
            uuid.observe(row, "multi");
        }
        random.check(n, "random()");
        uuid.check(n, "uuid()");
    }

    @Test void anOptionalAnswerMustSurviveBothAttemptsWhenARequiredAnswerIsReplaced() throws Exception {
        // optional is certain at t=0. must is reached at t=5..60 and leaves at t>=70.
        // Its first answer expires once. Keeping optional then needs two independent successes.
        var form = filtered("<optional/><must/>",
                bind("optional", "string", "") + bind("must", "string", REQUIRED + " " + minimum(65)),
                one("optional", "name = 'a' and (duration() = 0 or random() < 0.5)")
                        + one("must", "name = if(duration() < 65, 'a', 'b')"));
        var walker = new FormWalker(form, settings("\"speedViolationRate\":0"));
        int kept = 0;
        int n = 640;
        for (int i = 1; i <= n; i++) {
            var row = walker.walk(i);
            silent(row);
            assertEquals("b", value(row, "must"));
            var records = row.lostAnswers();
            if (value(row, "optional").isEmpty()) {
                assertEquals(List.of("optional", "must"), records.stream().map(LostAnswer::field).toList());
                lost(records.get(0), "a", "a");
            } else {
                kept++;
                assertEquals("a", value(row, "optional"));
                only(row, "must", ERASED);
            }
            assertTrue(records.stream().allMatch(r -> r.cause() == ERASED));
            lost(records.get(records.size() - 1), "a", "a");
            assertTrue(row.emptyChoiceLists().isEmpty());
        }
        frequency(kept, n, 0.25, "optional answer retained after two finalisations");
    }

    @Test void aReturnAfterRandomErasureMakesAFreshDrawAndChecksTheReplacementAgain() throws Exception {
        // First answer certain. Thereafter an independent coin at each finalisation and display.
        var form = pick("name = 'a' and (duration() = 0 or random() < 0.5)", REQUIRED);
        var walker = new FormWalker(form, settings(AUDIT));
        int returned = 0;
        int emptyOnReturn = 0;
        int returnedAgain = 0;
        int recovered = 0;
        int n = 320;
        for (int i = 1; i <= n; i++) {
            var row = walker.walk(i);
            int visits = displays(row, "pick").size();
            if (visits == 1) {
                offered(row, "pick", "a");
                assertEquals("a", value(row, "pick"));
                assertTrue(row.lostAnswers().isEmpty());
                assertTrue(row.emptyChoiceLists().isEmpty());
                continue;
            }
            returned++;
            lost(only(row, "pick", ERASED), "a", "a");
            if (visits > 2) returnedAgain++;
            if (!row.emptyChoiceLists().isEmpty()) {
                assertEquals(1, row.emptyChoiceLists().size());
                assertTrue(row.emptyChoiceLists().get(0).required());
                assertEquals("", value(row, "pick"));
                offered(row, "pick");
                if (visits == 2) emptyOnReturn++;
            } else {
                offered(row, "pick", "a");
                if (value(row, "pick").isEmpty()) {
                    assertWarning(row, "pick", "required");
                } else {
                    recovered++;
                    assertEquals("a", value(row, "pick"));
                }
            }
        }
        frequency(returned, n, 0.5, "initial loss");
        frequency(emptyOnReturn, returned, 0.5, "empty first return");
        frequency(returnedAgain, returned, 0.25, "new answer lost at the next finalisation");
        assertTrue(recovered > 0, "some replacements survive finalisation");
    }

    @Test void prefilledValuesArePrunedByIndependentDrawsBeforeTheListOpensUp() throws Exception {
        var form = filtered("<pick>a b café d</pick><phase/>", bind("pick", "select", "") + PHASE_BIND,
                many("pick", " /data/phase  = 'close' or random() < 0.5") + input("phase"));
        var walker = new FormWalker(form, settings(fields(CLOSE)));
        var original = List.of("a", "b", "café", "d");
        int removed = 0;
        int partial = 0;
        int n = 128;
        for (int i = 1; i <= n; i++) {
            var row = walker.walk(i);
            silent(row);
            var lostCodes = row.lostAnswers().isEmpty() ? List.<String>of() : only(row, "pick", PREFILLED).lost();
            assertEquals(original.stream().filter(lostCodes::contains).toList(), lostCodes);
            var kept = original.stream().filter(c -> !lostCodes.contains(c)).toList();
            assertEquals(String.join(" ", kept), value(row, "pick"));
            assertEquals(kept.isEmpty() ? 1 : 0, row.emptyChoiceLists().size());
            removed += lostCodes.size();
            if (!kept.isEmpty() && !lostCodes.isEmpty()) partial++;
        }
        frequency(removed, 4 * n, 0.5, "removed prefilled codes");
        frequency(partial, n, 14.0 / 16, "partial prefills");
    }

    @Test void randomAndUuidListsAreReproducibleAcrossWalkOrderAndIndependentOfAuditVisits() throws Exception {
        var form = coins();
        var plain = new FormWalker(form, settings());
        var back = new FormWalker(form, settings(BACK));
        var again = new FormWalker(coins(), settings(BACK));
        var noBack = new FormWalker(form, settings(AUDIT));
        var different = new FormWalker(form, config("\"seed\":89,\"missingRate\":0,\"specialRate\":0," + BACK));
        boolean changedSingle = false;
        boolean changedMulti = false;
        boolean revisited = false;
        for (int i = 1; i <= 36; i++) {
            var row = back.walk(i);
            var direct = noBack.walk(i);
            sameData(plain.walk(i), row);
            sameData(direct, row);
            again.walk(i + 100);
            var replay = again.walk(i);
            sameData(row, replay);
            assertEquals(row.audit(), replay.audit());
            var other = different.walk(i);
            for (String field : List.of("single", "multi")) {
                var expected = displays(direct, field).get(0).choiceValues();
                offered(row, field, expected.toArray(String[]::new));
            }
            revisited |= displays(row, "single").size() > 1;
            changedSingle |= !displays(row, "single").get(0).choiceValues()
                    .equals(displays(other, "single").get(0).choiceValues());
            changedMulti |= !displays(row, "multi").get(0).choiceValues()
                    .equals(displays(other, "multi").get(0).choiceValues());
        }
        assertTrue(revisited);
        assertTrue(changedSingle, "random() varies with seed");
        assertTrue(changedMulti, "uuid() varies with seed");
    }
}
