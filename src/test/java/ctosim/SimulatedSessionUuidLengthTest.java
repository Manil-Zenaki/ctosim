package ctosim;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.javarosa.form.api.FormEntryController;
import org.junit.jupiter.api.Test;

import static ctosim.SimulatedChoiceSupport.prompt;
import static ctosim.SimulatedChoiceSupport.simulated;
import static ctosim.SimulatedSessionTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class SimulatedSessionUuidLengthTest {
    private static final String ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ";

    static LoadedForm identifiers() throws Exception {
        return loadXml(fixture("uuid-length.xml"));
    }

    static String code(Object actual, int length) {
        String text = assertInstanceOf(String.class, actual);
        assertEquals(length, text.length(), text);
        assertTrue(text.matches("[0-9A-Z]+"), text);
        return text;
    }

    private static String result(String expression) throws Exception {
        return assertInstanceOf(String.class, value(simulated(calculation("string", expression), SEED), "result"));
    }

    @Test
    void zeroProducesEmptyTextInsideAnExpressionEvenWhenTheLengthChanges() throws Exception {
        // Observe the expression before empty answers can be normalized to missing.
        assertEquals("[]", result("concat('[', uuid(0), ']')"));
        var session = simulated(calculation("string", "concat('[', uuid(/data/tick), ']')"), SEED);
        assertEquals("[]", value(session, "result"));
        tick(session, 1);
        assertTrue(value(session, "result").toString().matches("\\[[0-9A-Z]\\]"));
        tick(session, 0);
        assertEquals("[]", value(session, "result"));
    }

    @Test
    void aLengthArgumentAlwaysRequestsPlainCharactersEvenAtStandardUuidLength() throws Exception {
        for (int length : List.of(1, 8, 35, 36, 37, 257)) {
            code(result("uuid(" + length + ")"), length);
        }
    }

    @Test
    void aLongDrawUsesTheWholeAlphabetAndDoesNotRecycleBlocks() throws Exception {
        String draw = code(result("uuid(2048)"), 2048);
        for (char c : ALPHABET.toCharArray()) {
            assertTrue(draw.indexOf(c) >= 0, "Missing " + c);
        }
        Set<String> blocks = new HashSet<>();
        for (int i = 0; i < draw.length(); i += 16) {
            assertTrue(blocks.add(draw.substring(i, i + 16)), "Repeated block at " + i);
        }
    }

    @Test
    void fieldAndCalculatedLengthsFollowEachEditIncludingTheLaterDependency() throws Exception {
        var session = simulated(identifiers(), SEED);
        code(value(session, "direct"), 16);
        code(value(session, "derived"), 34);
        for (int length : List.of(1, 8, 36, 65, 8)) {
            tick(session, length);
            code(value(session, "direct"), length);
            code(value(session, "derived"), (length + 1) * 2);
        }
    }

    @Test
    void aLengthCanItselfContainAnotherUuidCall() throws Exception {
        var form = calculation("string", "uuid(string-length(uuid(9)) + /data/tick)");
        var first = simulated(form, SEED);
        var replay = simulated(form, SEED);
        tick(first, 7);
        tick(replay, 7);
        assertEquals(code(value(first, "result"), 16), value(replay, "result"));
    }

    @Test
    void firstLoadAndValueChangedActionsUseTheRequestedLengthAndDrawAfresh() throws Exception {
        var session = simulated(identifiers(), SEED);
        String initial = code(value(session, "initial"), 21);
        tick(session, 21);
        String edited = code(value(session, "edited"), 21);
        assertNotEquals(initial, edited);
        tick(session, 1);
        code(value(session, "edited"), 1);
        tick(session, 21);
        assertNotEquals(edited, code(value(session, "edited"), 21));
        assertEquals(initial, value(session, "initial"));
    }

    @Test
    void identicalExpressionsOnTwoNodesAndReturningToAnEarlierLengthMakeFreshDraws() throws Exception {
        var session = simulated(identifiers(), SEED);
        Set<String> draws = new HashSet<>();
        for (int visit = 0; visit < 8; visit++) {
            tick(session, 24);
            for (String field : List.of("direct", "other", "edited")) {
                assertTrue(draws.add(code(value(session, field), 24)), field + " on visit " + visit);
            }
            tick(session, 12);
        }
    }

    @Test
    void twoCallsInsideOneCalculationAreIndependentOnEveryEvaluation() throws Exception {
        var session = simulated(identifiers(), SEED);
        Set<String> draws = new HashSet<>();
        for (int i = 1; i <= 12; i++) {
            tick(session, i);
            String[] pair = assertInstanceOf(String.class, value(session, "pair")).split("[|]", -1);
            assertEquals(2, pair.length);
            for (String part : pair) {
                assertTrue(draws.add(code(part, 20)), "Reused draw " + part);
            }
        }
    }

    @Test
    void bothAritiesCanBeUsedInTheSameExpression() throws Exception {
        var session = simulated(identifiers(), SEED);
        String[] parts = assertInstanceOf(String.class, value(session, "mixed")).split("[|]", -1);
        assertEquals(3, parts.length);
        assertUuid(parts[0]);
        code(parts[1], 18);
        assertUuid(parts[2]);
        assertNotEquals(parts[0], parts[2]);
    }

    @Test
    void repeatRowsUseTheirOwnRelativeLengthAndIndependentCalls() throws Exception {
        var values = snapshot(simulated(identifiers(), SEED));
        String first = code(values.get("/data[0]/row[0]/code[0]"), 19);
        code(values.get("/data[0]/row[1]/code[0]"), 23);
        assertNotEquals(first, code(values.get("/data[0]/row[2]/code[0]"), 19));
    }

    @Test
    void lengthsReadTheFilteredLabelInInstanceOrderInBothKindsOfSession() throws Exception {
        var form = loadXml(fixture("uuid-length-order.xml"));
        for (FormEntryController session : List.of(simulated(form, SEED), form.newEntryController())) {
            tick(session, 2);
            code(value(session, "zBefore"), 2 + "Open".length());
            code(value(session, "aAfter"), 2 + "Closed".length());
            tick(session, 1);
            code(value(session, "zBefore"), 1 + "Closed".length());
            code(value(session, "aAfter"), 1 + "Open".length());
        }
    }

    @Test
    void lengthCallsInConditionsObserveTheFilterAtTheirOwnElements() throws Exception {
        var session = simulated(loadXml(fixture("uuid-length-order.xml")), SEED);
        tick(session, 2);
        assertTrue(node(session, "visible").isRelevant(), "Before the change from Open");
        assertTrue(prompt(session, "locked").isReadOnly(), "After the change to Closed");
        assertTrue(prompt(session, "mandatory").isRequired(), "After the change to Closed");
        tick(session, 1);
        assertFalse(node(session, "visible").isRelevant(), "Before the change from Closed");
        assertFalse(prompt(session, "locked").isReadOnly(), "After the change to Open");
        assertFalse(prompt(session, "mandatory").isRequired(), "After the change to Open");
    }

    @Test
    void neitherArityIsListedAsAStub() throws Exception {
        var form = identifiers();
        assertFalse(form.stubbedFunctions().contains("uuid"));
        simulated(form, SEED);
        assertFalse(form.stubbedFunctions().contains("uuid"));
    }
}
