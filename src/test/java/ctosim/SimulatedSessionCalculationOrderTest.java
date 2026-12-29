package ctosim;

import java.util.Map;
import org.javarosa.form.api.FormEntryController;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static ctosim.SimulatedSessionTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class SimulatedSessionCalculationOrderTest {
    enum Session {
        ORDINARY, SIMULATED, WITH_PROPERTIES;

        FormEntryController open(String resource) throws Exception {
            LoadedForm form = loadXml(fixture(resource));
            return switch (this) {
                case ORDINARY -> form.newEntryController();
                case SIMULATED -> form.newSimulatedSession(new SimulatedClock(START), SEED);
                case WITH_PROPERTIES -> form.newSimulatedSession(new SimulatedClock(START), SEED,
                        Map.of("username", "Zoë"));
            };
        }
    }

    @ParameterizedTest
    @EnumSource(Session.class)
    void earlierReaderSeesThePreviousFilterEvenThoughItIsBoundLast(Session mode) throws Exception {
        var session = mode.open("order-choices.xml");
        tick(session, 2);
        assertEquals("before-2-Open", value(session, "z/labelBefore"));
        tick(session, 1);
        assertEquals("before-1-Closed", value(session, "z/labelBefore"));
    }

    @ParameterizedTest
    @EnumSource(Session.class)
    void earlierReaderThatExplicitlyUsesTheFilterFieldWaitsForItsNewValue(Session mode) throws Exception {
        var session = mode.open("order-choices.xml");
        tick(session, 2);
        assertEquals("2-2-Closed", value(session, "dependentReader"));
        tick(session, 1);
        assertEquals("1-1-Open", value(session, "dependentReader"));
    }

    @ParameterizedTest
    @EnumSource(Session.class)
    void laterReaderSeesTheUpdatedFilterOnEveryEdit(Session mode) throws Exception {
        var session = mode.open("order-choices.xml");
        tick(session, 2);
        assertEquals("after-2-Closed", value(session, "a/labelAfter"));
        tick(session, 1);
        assertEquals("after-1-Open", value(session, "a/labelAfter"));
    }

    @ParameterizedTest
    @EnumSource(Session.class)
    void relevanceRunsAtEachTargetInInstanceOrder(Session mode) throws Exception {
        var session = mode.open("order-choices.xml");
        tick(session, 2);
        assertTrue(node(session, "z/visible").isRelevant(), "Open before the change");
        assertTrue(node(session, "a/visible").isRelevant(), "Closed after the change");
        tick(session, 1);
        assertFalse(node(session, "z/visible").isRelevant(), "Closed before the change");
        assertFalse(node(session, "a/visible").isRelevant(), "Open after the change");
    }

    @ParameterizedTest
    @EnumSource(Session.class)
    void readOnlyRunsAtEachTargetInInstanceOrder(Session mode) throws Exception {
        var session = mode.open("order-choices.xml");
        tick(session, 2);
        assertFalse(node(session, "z/locked").isEnabled(), "Open before the change");
        assertFalse(node(session, "a/locked").isEnabled(), "Closed after the change");
        tick(session, 1);
        assertTrue(node(session, "z/locked").isEnabled(), "Closed before the change");
        assertTrue(node(session, "a/locked").isEnabled(), "Open after the change");
    }

    @ParameterizedTest
    @EnumSource(Session.class)
    void requiredRunsAtEachTargetInInstanceOrder(Session mode) throws Exception {
        var session = mode.open("order-choices.xml");
        tick(session, 2);
        assertTrue(node(session, "z/mandatory").isRequired(), "Open before the change");
        assertTrue(node(session, "a/mandatory").isRequired(), "Closed after the change");
        tick(session, 1);
        assertFalse(node(session, "z/mandatory").isRequired(), "Closed before the change");
        assertFalse(node(session, "a/mandatory").isRequired(), "Open after the change");
    }

    @ParameterizedTest
    @EnumSource(Session.class)
    void identicalRequiredExpressionsCannotBeDeferredToTheLastTarget(Session mode) throws Exception {
        var session = mode.open("order-choices.xml");
        // 'last' is bound first. Even if the two binds share one evaluation,
        // 'first' must see the label that precedes the change of phase.
        tick(session, 2);
        assertTrue(node(session, "first").isRequired());
        tick(session, 1);
        assertFalse(node(session, "first").isRequired());
    }

    @ParameterizedTest
    @EnumSource(Session.class)
    void initialCalculationsRespectDependenciesEvenWithConsumersFirst(Session mode) throws Exception {
        var session = mode.open("order-dependencies.xml");
        assertEquals("initial/0-initial:0|initial:0-initial/0", value(session, "report"));
    }

    @ParameterizedTest
    @EnumSource(Session.class)
    void changingEitherInputRefreshesBothBranchesBeforeTheirCommonConsumer(Session mode) throws Exception {
        var session = mode.open("order-dependencies.xml");
        tick(session, 2);
        assertReport(session, 2, "initial");
        answer(session, "café雪");
        assertReport(session, 2, "café雪");
        tick(session, -1);
        assertReport(session, -1, "café雪");
        answer(session, "initial");
        assertReport(session, -1, "initial");
    }

    private static void assertReport(FormEntryController session, int tick, String text) {
        String base = tick + "-" + text;
        String left = base + ":" + tick;
        String right = text + ":" + base;
        String joined = left + "|" + right;
        assertEquals(base, value(session, "base"), "base");
        assertEquals(left, value(session, "left"), "left branch");
        assertEquals(right, value(session, "right"), "right branch");
        assertEquals(joined, value(session, "joined"), "join");
        assertEquals(text + "/" + joined + "/" + tick, value(session, "report"), "report");
    }

    @ParameterizedTest
    @EnumSource(Session.class)
    void conditionsWaitForTheCalculationsTheyUseEvenWhenAlsoTriggeredDirectly(Session mode)
            throws Exception {
        var session = mode.open("order-dependencies.xml");
        answer(session, "new");
        tick(session, 2);
        var target = node(session, "dependent");
        assertTrue(target.isRelevant(), "left branch");
        assertFalse(target.isEnabled(), "right branch");
        assertTrue(target.isRequired(), "joined branches");

        // The conditions have no direct reference to the changed text.
        answer(session, "old");
        target = node(session, "dependent");
        assertFalse(target.isRelevant(), "left branch");
        assertTrue(target.isEnabled(), "right branch");
        assertFalse(target.isRequired(), "joined branches");
    }
}
