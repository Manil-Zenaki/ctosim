package ctosim;

import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.javarosa.core.model.data.IntegerData;
import org.javarosa.form.api.FormEntryController;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static ctosim.SimulatedChoiceSupport.order;
import static ctosim.SimulatedChoiceSupport.simulated;
import static ctosim.SimulatedSessionTestSupport.*;
import static ctosim.SimulatedSessionUuidLengthTest.*;
import static org.javarosa.form.api.FormEntryController.ANSWER_CONSTRAINT_VIOLATED;
import static org.javarosa.form.api.FormEntryController.ANSWER_OK;
import static org.junit.jupiter.api.Assertions.*;

class SimulatedSessionUuidLengthReplayTest {
    private static List<Map<String, Object>> trace(LoadedForm form, long seed, LocalDateTime start) {
        var clock = new SimulatedClock(start);
        var session = form.newSimulatedSession(clock, seed);
        var states = new ArrayList<Map<String, Object>>();
        states.add(snapshot(session));
        for (int length : List.of(8, 1, 32, 8)) {
            clock.advance(Duration.ofSeconds(length));
            tick(session, length);
            states.add(snapshot(session));
        }
        finish(session);
        states.add(snapshot(session));
        return states;
    }

    @Test
    void everyNodeReplaysFromInitializationThroughFinalizationOnTheSameLoad() throws Exception {
        var form = identifiers();
        var expected = trace(form, SEED, START);
        trace(form, SEED + 1, START);
        assertEquals(expected, trace(form, SEED, START));
    }

    @Test
    void everyNodeReplaysAcrossIndependentLoads() throws Exception {
        assertEquals(trace(identifiers(), 0L, START), trace(identifiers(), 0L, START));
    }

    @Test
    void theClockDoesNotParticipateInSeedingIdentifiers() throws Exception {
        var form = identifiers();
        assertEquals(trace(form, SEED, START), trace(form, SEED, START.plusYears(5)));
    }

    @Test
    void differentSeedsChangeEachCalculationAndEachAction() throws Exception {
        var form = identifiers();
        List<Long> seeds = List.of(0L, 1L, -1L, 1L << 32, Long.MIN_VALUE, Long.MAX_VALUE);
        var sessions = seeds.stream().map(seed -> simulated(form, seed)).toList();
        for (var session : sessions) {
            tick(session, 22);
        }
        for (String path : List.of("direct", "other", "derived", "initial", "edited")) {
            Set<String> draws = new HashSet<>();
            for (var session : sessions) {
                assertTrue(draws.add(assertInstanceOf(String.class, value(session, path))),
                        "Different seeds reused a value for " + path);
            }
        }
    }

    @Test
    void interleavedSessionsCannotResetOrConsumeAnotherSessionsDraws() throws Exception {
        var form = identifiers();
        var reference = simulated(form, SEED);
        var expected = new ArrayList<Map<String, Object>>();
        List<Integer> edits = List.of(19, 4, 19, 30);
        for (int edit : edits) {
            tick(reference, edit);
            expected.add(snapshot(reference));
        }
        var subject = simulated(form, SEED);
        var ordinary = form.newEntryController();
        for (int i = 0; i < edits.size(); i++) {
            tick(ordinary, 11 + i);
            tick(simulated(form, SEED + i), 28);
            tick(subject, edits.get(i));
            assertEquals(expected.get(i), snapshot(subject), "Edit " + i);
        }
    }

    @Test
    void ordinarySessionsKeepNativeRandomnessAcrossRepeatedSimulatedStarts() throws Exception {
        var form = identifiers();
        Set<String> initial = new HashSet<>();
        Set<String> edited = new HashSet<>();
        for (int i = 0; i < 5; i++) {
            simulated(form, SEED);
            var ordinary = form.newEntryController();
            assertTrue(initial.add(code(value(ordinary, "initial"), 21)));
            simulated(form, SEED);
            tick(ordinary, 24);
            assertTrue(edited.add(code(value(ordinary, "edited"), 24)));
        }
        var zero = calculation("string", "concat('a', uuid(0), 'b')");
        assertEquals("ab", value(zero.newEntryController(), "result"));
    }

    @Test
    void additionalLengthCallsLeaveExistingDrawsPreloadsAndShufflesAlone() throws Exception {
        String xml = fixture(SimulatedChoiceSupport.FORM)
                .replace("<draw/>", "<extra/><draw/>")
                .replace("<bind nodeset=\"/data/draw\"",
                        "<bind nodeset=\"/data/extra\" type=\"string\" calculate=\"uuid(/data/tick)\"/>"
                        + "<bind nodeset=\"/data/draw\"");
        var baseline = simulated(loadXml(xml.replace("uuid(/data/tick)", "''")), SEED);
        var withCalls = simulated(loadXml(xml), SEED);
        for (int length : List.of(8, 6, 17, 8)) {
            if (length != number(baseline, "tick")) {
                tick(baseline, length);
                tick(withCalls, length);
            }
            code(value(withCalls, "extra"), length);
            for (String path : List.of("meta/instanceID", "draw", "identifier", "initial")) {
                assertNotNull(value(baseline, path), path);
                assertEquals(value(baseline, path), value(withCalls, path), path);
            }
            assertEquals(order(baseline, "first"), order(withCalls, "first"));
        }
    }

    @Test
    void aConditionalCallCannotAdvanceTheDrawsOfAnotherExpression() throws Exception {
        var form = loadXml(fixture("uuid-length.xml").replace(
                "calculate=\"uuid(/data/tick)\"",
                "calculate=\"if(/data/tick = 9, 'skip', uuid(20))\""));
        var skipped = simulated(form, SEED);
        var taken = simulated(form, SEED);
        tick(skipped, 9);
        tick(taken, 10);
        assertEquals("skip", value(skipped, "direct"));
        code(value(taken, "direct"), 20);
        assertEquals(value(skipped, "pair"), value(taken, "pair"));
        tick(skipped, 24);
        tick(taken, 24);
        assertEquals(value(skipped, "pair"), value(taken, "pair"));
    }

    @Test
    void aConstraintUsingAnIdentifierReplaysItsAcceptAndRejectDecisions() throws Exception {
        var form = expression("int",
                "constraint=\"contains('0123456789ABCDEFGH', uuid(if(. > 0, 1, 0)))\"", "");
        var decisions = constraintDecisions(simulated(form, SEED));
        assertTrue(decisions.contains(ANSWER_OK));
        assertTrue(decisions.contains(ANSWER_CONSTRAINT_VIOLATED));
        assertEquals(decisions, constraintDecisions(simulated(form, SEED)));
        assertNotEquals(decisions, constraintDecisions(simulated(form, SEED + 1)));
    }

    private static List<Integer> constraintDecisions(FormEntryController session) {
        List<Integer> decisions = new ArrayList<>();
        var index = question(session, "result");
        for (int i = 1; i <= 64; i++) {
            decisions.add(session.answerQuestion(index, new IntegerData(i), true));
        }
        return decisions;
    }

    @Test
    void identifiersReplayAcrossProgramRuns(
            @TempDir(factory = CliTestSupport.WorkspaceTempFactory.class) Path directory) throws Exception {
        assertEquals(childTrace(directory.resolve("one"), "UTC"),
                childTrace(directory.resolve("two"), "Asia/Tokyo"));
    }

    private static String childTrace(Path directory, String zone) throws Exception {
        var result = CliTestSupport.childMain(directory, Map.of(), zone,
                SimulatedSessionUuidLengthReplayTest.class.getName());
        CliTestSupport.success(result);
        return result.out().lines().filter(line -> line.startsWith("UUID-TRACE ")).findFirst()
                .orElseThrow(() -> new AssertionError("Missing trace in " + result.out()));
    }

    public static void main(String[] args) throws Exception {
        System.out.println("UUID-TRACE " + trace(identifiers(), SEED, START));
    }
}
