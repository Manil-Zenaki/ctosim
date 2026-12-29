package ctosim;

import org.javarosa.form.api.FormEntryController;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.SimulatedSessionTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class SimulatedSessionFilterOrderTest {
    private static FormEntryController open(long seed) throws Exception {
        return loadXml(fixture("order-filters.xml")).newSimulatedSession(new SimulatedClock(START), seed);
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, SEED, Long.MIN_VALUE})
    void nestedCalculationSeesTheEarlierFilterUpdatedAndTheLaterFilterUnchanged(long seed)
            throws Exception {
        var session = open(seed);
        for (int edit = 1; edit <= 4; edit++) {
            boolean toB = edit % 2 == 1;
            tick(session, toB ? 2 : 1);
            assertEquals(toB ? "BA" : "AB", value(session, "group/middle"), "edit " + edit);
        }
    }

    @Test
    void conditionsSeeTheChoiceAtTheirOwnPositionsAroundBothFilterUpdates() throws Exception {
        var session = open(SEED);
        for (int edit = 1; edit <= 16; edit++) {
            boolean toB = edit % 2 == 1;
            tick(session, toB ? 2 : 1);
            assertEquals(toB, node(session, "visible").isRelevant(), "before both on edit " + edit);
            assertEquals(!toB, !node(session, "group/locked").isEnabled(), "between on edit " + edit);
            assertEquals(toB, node(session, "mandatory").isRequired(), "after both on edit " + edit);
        }
    }

    @Test
    void eachConditionOnTheFirstFilterKeepsItsPlaceRelativeToItsCalculation() throws Exception {
        // Both conditions read the first letter. Each may see the old or new
        // letter, but its position relative to the calculation must be fixed.
        Boolean requiredAfter = null;
        Boolean readOnlyAfter = null;
        for (long seed : new long[] {SEED, 0L}) {
            var session = open(seed);
            for (int edit = 1; edit <= 16; edit++) {
                boolean toB = edit % 2 == 1;
                tick(session, toB ? 2 : 1);
                var filter = node(session, "zulu");
                boolean requiredSawNew = filter.isRequired() == toB;
                boolean readOnlySawNew = filter.isEnabled() == toB;
                if (requiredAfter == null) {
                    requiredAfter = requiredSawNew;
                    readOnlyAfter = readOnlySawNew;
                }
                String context = " at seed " + seed + ", edit " + edit;
                assertEquals(requiredAfter.booleanValue(), requiredSawNew, "required moved" + context);
                assertEquals(readOnlyAfter.booleanValue(), readOnlySawNew, "read-only moved" + context);
            }
        }
    }
}
