package ctosim;

import java.util.EnumSet;
import org.javarosa.form.api.FormEntryController;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.SimulatedSessionTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class SimulatedSessionDrawOrderTest {
    // Both sessions initialise the same form. One negative answer consumes a
    // single draw, so eight such answers give the sequence for one positive
    // answer without knowing the generator or the initial preload draw count.
    private static final class Sequence {
        final FormEntryController reference;
        final FormEntryController actual;
        int negativeTick;

        Sequence(long seed) throws Exception {
            LoadedForm form = loadXml(fixture("order-draws.xml"));
            reference = form.newSimulatedSession(new SimulatedClock(START), seed);
            actual = form.newSimulatedSession(new SimulatedClock(START), seed);
        }

        double[] advance(int positiveTick) {
            double[] draws = new double[8];
            for (int i = 0; i < draws.length; i++) {
                tick(reference, --negativeTick);
                assertRandom(reference, "reference");
                draws[i] = number(reference, "reference");
            }
            tick(actual, positiveTick);
            return draws;
        }
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, SEED, Long.MIN_VALUE})
    void independentCalculationsTakeTheirDrawsAtTheirPrimaryInstancePositions(long seed)
            throws Exception {
        var sequence = new Sequence(seed);
        for (int edit = 1; edit <= 4; edit++) {
            double[] draws = sequence.advance(edit);
            assertEquals(draws[0], number(sequence.actual, "zulu"), "first draw on edit " + edit);
            assertEquals(draws[2], number(sequence.actual, "group/middle"), "nested draw on edit " + edit);
            assertEquals(draws[7], number(sequence.actual, "alpha"), "last draw on edit " + edit);
        }
    }

    @Test
    void independentConditionsTakeTheirOwnDrawsAmongTheCalculations() throws Exception {
        var sequence = new Sequence(SEED);
        for (int edit = 1; edit <= 16; edit++) {
            double[] draws = sequence.advance(edit);
            assertEquals(draws[1] < 0.5, node(sequence.actual, "visible").isRelevant(),
                    "relevance on edit " + edit);
            assertEquals(draws[3] < 0.6, !node(sequence.actual, "group/locked").isEnabled(),
                    "read-only on edit " + edit);
            assertEquals(draws[4] < 0.4, node(sequence.actual, "group/mandatory").isRequired(),
                    "required on edit " + edit);
        }
    }

    private enum First { REQUIRED, READ_ONLY }

    @Test
    void oneOrderForConditionsOfOneElementExplainsEveryEditAndReload() throws Exception {
        var possible = EnumSet.allOf(First.class);
        for (long seed : new long[] {SEED, 0L}) {
            var sequence = new Sequence(seed);
            for (int edit = 1; edit <= 16; edit++) {
                double[] draws = sequence.advance(edit);
                var pair = node(sequence.actual, "pair");
                boolean required = pair.isRequired();
                boolean readOnly = !pair.isEnabled();
                if (required != (draws[5] < 0.5) || readOnly != (draws[6] >= 0.5)) {
                    possible.remove(First.REQUIRED);
                }
                if (required != (draws[6] < 0.5) || readOnly != (draws[5] >= 0.5)) {
                    possible.remove(First.READ_ONLY);
                }
                assertFalse(possible.isEmpty(), "No consistent order at seed " + seed + ", edit " + edit);
            }
        }
    }
}
