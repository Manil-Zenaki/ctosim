package ctosim;

import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.javarosa.core.model.data.SelectOneData;
import org.javarosa.core.model.data.helper.Selection;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.SimulatedChoiceSupport.*;
import static ctosim.SimulatedSessionTestSupport.*;
import static org.javarosa.form.api.FormEntryController.ANSWER_OK;
import static org.junit.jupiter.api.Assertions.*;

class SimulatedChoiceOrderTest {
    @ParameterizedTest
    @ValueSource(strings = {"first", "many"})
    void everyValueAppearsOnceWithItsOwnLabel(String path) throws Exception {
        var labels = Map.of("a", "Árbol", "b", "Birch", "c", "Cedar", "d", "Dogwood",
                "e", "Elm", "f", "Fir", "g", "Ginkgo", "h", "榛");
        var form = choiceForm();
        for (long seed : new long[]{0, SEED, -SEED}) {
            var prompt = prompt(simulated(form, seed), path);
            var choices = prompt.getSelectChoices();
            assertEquals(ALL, choices.stream().map(c -> c.getValue()).sorted().toList());
            for (var choice : choices) {
                assertEquals(labels.get(choice.getValue()), prompt.getSelectChoiceText(choice),
                        choice.getValue());
            }
        }
    }

    @Test
    void distinctSourceItemsWithTheSameValueAreBothOffered() throws Exception {
        String xml = fixture(FORM).replace("<name>h</name>", "<name>a</name>");
        var session = simulated(loadXml(xml), SEED);
        assertEquals(List.of("a", "a", "b", "c", "d", "e", "f", "g"),
                order(session, "first").stream().sorted().toList());
    }

    @Test
    void filtersCanRemoveAllButOneOrAllChoicesAndThenRestoreThem() throws Exception {
        var session = simulated(choiceForm(), SEED);
        var full = order(session, "filtered");
        assertEquals(ALL, full.stream().sorted().toList());
        tick(session, 4);
        var four = order(session, "filtered");
        assertEquals(List.of("a", "c", "d", "g"), four.stream().sorted().toList());
        tick(session, 1);
        assertEquals(List.of("d"), order(session, "filtered"));
        tick(session, 0);
        assertEquals(List.of(), order(session, "filtered"));
        tick(session, 4);
        assertEquals(four, order(session, "filtered"));
        tick(session, 8);
        assertEquals(full, order(session, "filtered"));
        tick(session, 9);
        assertEquals(full, order(session, "filtered"), "Changed input, same eligible choices");
    }

    @Test
    void answeringNavigatingAndAdvancingTimeNeverReshuffleAQuestion() throws Exception {
        var clock = new SimulatedClock(START);
        var session = choiceForm().newSimulatedSession(clock, SEED);
        var first = order(session, "first");
        var many = order(session, "many");
        for (String answer : first) {
            assertEquals(ANSWER_OK, session.answerQuestion(question(session, "first"),
                    new SelectOneData(new Selection(answer)), true));
            clock.advance(Duration.ofHours(3));
            order(session, "second");
            assertEquals(many, order(session, "many"));
            assertEquals(first, order(session, "first"));
        }
    }

    @Test
    void repeatsShareAnOrderButStillApplyEachRowsFilter() throws Exception {
        var session = simulated(choiceForm(), SEED);
        var original = rows(session);
        var outer = original.get(0);
        var middle = original.get(1);
        assertEquals(ALL, outer.pick().stream().sorted().toList());
        assertEquals(ALL, outer.picks().stream().sorted().toList());
        assertEquals(outer, original.get(2));
        assertEquals(outer.pick(), middle.pick());
        assertEquals(SIX, middle.picks().stream().sorted().toList());

        // At this limit every row offers exactly what the middle row offered before.
        tick(session, 6);
        assertEquals(List.of(middle, middle, middle), rows(session));
        tick(session, 8);
        assertEquals(original, rows(session));
    }

    @Test
    void bothRepeatedSelectTypesVaryAcrossSeeds() throws Exception {
        var form = choiceForm();
        Set<List<String>> singles = new HashSet<>();
        Set<List<String>> multiples = new HashSet<>();
        for (long seed = 0; seed < 8; seed++) {
            var session = simulated(form, seed);
            var row = rows(session).get(0);
            singles.add(row.pick());
            multiples.add(row.picks());
        }
        assertTrue(singles.size() > 1, "Repeated select-one never shuffled");
        assertTrue(multiples.size() > 1, "Repeated select-multiple never shuffled");
    }

    @Test
    void differentQuestionsDrawingFromTheSameListGetSeparateOrders() throws Exception {
        var form = choiceForm();
        for (long seed = 0; seed < 12; seed++) {
            var session = simulated(form, seed);
            var first = order(session, "first");
            var second = order(session, "second");
            var many = order(session, "many");
            var filtered = order(session, "filtered");
            var row = rows(session).get(0);
            if (Set.copyOf(List.of(first, second, many, filtered, row.pick(), row.picks())).size() == 6) {
                return;
            }
        }
        fail("No seed gave distinct orders to all five questions");
    }

    @ParameterizedTest
    @ValueSource(strings = {"first", "many", "filtered"})
    void changingTheSeedProducesVariedPermutations(String path) throws Exception {
        var form = choiceForm();
        var allowed = path.equals("filtered") ? SIX : ALL;
        Set<List<String>> orders = new HashSet<>();
        for (int i = 0; i < 64; i++) {
            var session = simulated(form, SEED + i * 0x9E3779B97F4A7C15L);
            if (path.equals("filtered")) tick(session, 6);
            var actual = order(session, path);
            assertEquals(allowed, actual.stream().sorted().toList(), "draw " + i);
            orders.add(actual);
        }
        // Even the smaller list has 720 permutations. Allow collisions, but reject
        // a few canned orders, cyclic shifts, or an item pinned to one position.
        assertTrue(orders.size() >= 32, () -> "Only " + orders.size() + " different orders");
        for (String value : allowed) {
            long positions = orders.stream().map(list -> list.indexOf(value)).distinct().count();
            assertTrue(positions >= allowed.size() - 2, value + " occupied " + positions + " positions");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"fixed", "specified"})
    void anExplicitSeedKeepsTheOrdinaryEnginesOrder(String path) throws Exception {
        var form = choiceForm();
        for (int input : new int[]{7, 23}) {
            var ordinary = form.newEntryController();
            tick(ordinary, input);
            var expected = order(ordinary, path);
            assertEquals(ALL, expected.stream().sorted().toList());
            for (long seed : new long[]{0, 1, -SEED, Long.MAX_VALUE}) {
                var session = simulated(form, seed);
                tick(session, input);
                order(session, "first");
                assertEquals(expected, order(session, path), "seed " + seed + ", tick " + input);
            }
        }
    }

    @Test
    void shufflingNeverReordersTheUnderlyingListForPlainSelects() throws Exception {
        var form = choiceForm();
        var session = simulated(form, SEED);
        order(session, "first");
        tick(session, 4);
        order(session, "filtered");
        assertEquals(ALL, order(session, "plain"));
        assertEquals(ALL, order(form.newEntryController(), "plain"));
    }

    @Test
    void openingIdenticalSimulationsDoesNotSeedOrdinarySessions() throws Exception {
        var form = choiceForm();
        Set<List<String>> ordinaryOrders = new HashSet<>();
        for (int i = 0; i < 12; i++) {
            order(simulated(form, SEED), "first");
            var actual = order(form.newEntryController(), "first");
            assertEquals(ALL, actual.stream().sorted().toList());
            ordinaryOrders.add(actual);
        }
        assertTrue(ordinaryOrders.size() > 1, "Ordinary sessions repeated one order");
    }
}
