package ctosim;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerAmendment19Support.filtered;
import static ctosim.FormWalkerAmendment19Support.PHASE_BIND;
import static ctosim.FormWalkerAmendment19Support.lost;
import static ctosim.FormWalkerAmendment19Support.silent;
import static ctosim.FormWalkerAmendment28Support.assertErasureWarning;
import static ctosim.FormWalkerLostAnswerSupport.*;
import static ctosim.FormWalkerTestSupport.bind;
import static ctosim.FormWalkerTestSupport.config;
import static ctosim.FormWalkerTestSupport.input;
import static ctosim.SimulatedChoiceSupport.order;
import static ctosim.SimulatedChoiceSupport.simulated;
import static ctosim.SimulatedSessionTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class SimulatedChoiceFilterTest {
    private static final String DAY = "format-date-time(today(), '%Y-%m-%d')";
    private static final String TIME = "format-date-time(now(), '%Y-%m-%d %H:%M:%S')";

    private static LoadedForm choices(String single, String multiple) throws Exception {
        return survey("<tick/><pick/><picks/>",
                bind("tick", "int", "") + bind("pick", "select1", "") + bind("picks", "select", ""),
                input("tick") + one("pick", single) + many("picks", multiple));
    }

    @Test
    void todayRefreshesAfterMidnightOnlyWhenAReferencedAnswerChanges() throws Exception {
        var form = choices("/data/tick > 0 and zone = if(" + DAY + " = '2040-02-28', 'nord', 'sud')",
                "/data/tick > 0 and " + DAY + " = '2040-02-29' and tag = 'brown'");
        var clock = new SimulatedClock(START);
        var session = form.newSimulatedSession(clock, SEED);
        tick(session, 1);
        assertEquals(List.of("a", "café"), order(session, "pick"));
        assertEquals(List.of(), order(session, "picks"));
        clock.advance(Duration.ofSeconds(2));
        assertEquals(List.of("a", "café"), order(session, "pick"));
        assertEquals(List.of(), order(session, "picks"));
        // The answer changes, but the positive-number condition stays true.
        tick(session, 2);
        assertEquals(List.of("b"), order(session, "pick"));
        assertEquals(List.of("d"), order(session, "picks"));
        clock.advance(Duration.ofDays(1));
        assertEquals(List.of("d"), order(session, "picks"));
        tick(session, 3);
        assertEquals(List.of(), order(session, "picks"));
    }

    @Test
    void nowUsesTheTimeOfFirstRequestAndOfEachAnswerTriggeredEvaluation() throws Exception {
        var form = choices("/data/tick > 0 and now() < date('2040-02-29') and name = 'a'",
                "/data/tick > 0 and name = if(" + TIME + " = '2040-02-28 23:59:59', 'b', "
                        + "if(" + TIME + " = '2040-02-29 00:00:00', 'd', ''))");
        var clock = new SimulatedClock(START);
        var session = form.newSimulatedSession(clock, SEED);
        tick(session, 1);
        clock.advance(Duration.ofSeconds(1));
        assertEquals(List.of("b"), order(session, "picks"));
        assertEquals(List.of("a"), order(session, "pick"));
        clock.advance(Duration.ofSeconds(1));
        assertEquals(List.of("b"), order(session, "picks"));
        assertEquals(List.of("a"), order(session, "pick"));
        tick(session, 2);
        assertEquals(List.of("d"), order(session, "picks"));
        assertEquals(List.of(), order(session, "pick"));
        clock.advance(Duration.ofSeconds(1));
        assertEquals(List.of("d"), order(session, "picks"));
        tick(session, 3);
        assertEquals(List.of(), order(session, "picks"));
    }

    @Test
    void aPredicateInsideRandomizeUsesBothTheRepeatRowAndTheCurrentDate() throws Exception {
        String cap = "level &lt;= current()/../cap";
        var form = loadXml(fixture(SimulatedChoiceSupport.FORM).replace(cap,
                cap + " and (" + DAY + " = '2040-02-28' or name = 'b')"));
        var clock = new SimulatedClock(START);
        var session = form.newSimulatedSession(clock, SEED);
        var before = SimulatedChoiceSupport.rows(session);
        assertEquals(SimulatedChoiceSupport.ALL, before.get(0).picks().stream().sorted().toList());
        assertEquals(SimulatedChoiceSupport.SIX, before.get(1).picks().stream().sorted().toList());
        assertEquals(before.get(0).picks(), before.get(2).picks());
        clock.advance(Duration.ofSeconds(2));
        // Only b survives the date clause, and its level (7) exceeds the middle row's cap.
        var after = SimulatedChoiceSupport.rows(session);
        assertEquals(List.of("b"), after.get(0).picks());
        assertEquals(List.of(), after.get(1).picks());
        assertEquals(List.of("b"), after.get(2).picks());
    }

    @Test
    void sessionsOfOneFormUseTheirOwnClockAndPropertiesInThePredicate() throws Exception {
        var form = choices("zone = username() and " + DAY + " = '2040-02-28'",
                "/data/tick > 0 and name = if(duration() = 0, 'b', if(duration() = 2, 'd', ''))");
        var clock = new SimulatedClock(START);
        var first = form.newSimulatedSession(clock, SEED, Map.of("username", "nord"));
        var second = form.newSimulatedSession(new SimulatedClock(START), SEED, Map.of("username", "sud"));
        tick(first, 1);
        tick(second, 1);
        assertEquals(List.of("a", "café"), order(first, "pick"));
        assertEquals(List.of("b"), order(second, "pick"));
        clock.advance(Duration.ofMillis(999));
        assertEquals(List.of("b"), order(first, "picks"));
        clock.advance(Duration.ofMillis(1001));
        assertEquals(List.of("b"), order(first, "picks"));
        assertEquals(List.of("a", "café"), order(first, "pick"));
        // Only the duration filter refers to tick.
        tick(first, 2);
        assertEquals(List.of("d"), order(first, "picks"));
        assertEquals(List.of("b"), order(second, "picks"));
        assertEquals(List.of("a", "café"), order(first, "pick"));
        assertEquals(List.of("b"), order(second, "pick"));
        assertEquals(Set.of("duration", "username"), form.stubbedFunctions());
    }

    @Test
    void ordinaryFiltersReadTheRealLocalDayAndMinuteEvenAfterASimulation() throws Exception {
        var minute = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm", Locale.ROOT);
        // Discard a measurement that straddles a minute boundary, including midnight.
        for (int attempt = 0; attempt < 3; attempt++) {
            var before = LocalDateTime.now();
            var form = choices(DAY + " = '" + before.toLocalDate() + "' and name = 'b'",
                    "format-date-time(now(), '%Y-%m-%d %H:%M') = '" + before.format(minute) + "' and name = 'd'");
            var simulated = form.newSimulatedSession(new SimulatedClock(before.plusYears(8)), SEED);
            assertEquals(List.of(), order(simulated, "pick"));
            assertEquals(List.of(), order(simulated, "picks"));
            var ordinary = form.newEntryController();
            var dayChoices = order(ordinary, "pick");
            var minuteChoices = order(ordinary, "picks");
            if (!before.format(minute).equals(LocalDateTime.now().format(minute))) continue;
            assertEquals(List.of("b"), dayChoices);
            assertEquals(List.of("d"), minuteChoices);
            return;
        }
        fail("Could not obtain a reading within one wall-clock minute");
    }

    @Test
    void ordinaryPredicatesPreserveSourceOrderAndFollowChangedAnswers() throws Exception {
        var form = choices("zone = if(/data/tick = 1, 'nord', 'sud')",
                "/data/tick > 0 and name != 'b'");
        for (var session : List.of(form.newEntryController(), simulated(form, SEED), simulated(form, -1))) {
            tick(session, 1);
            assertEquals(List.of("a", "café"), order(session, "pick"));
            assertEquals(List.of("a", "café", "d"), order(session, "picks"));
            tick(session, 0);
            assertEquals(List.of("b"), order(session, "pick"));
            assertEquals(List.of(), order(session, "picks"));
        }
    }

    @Test
    void textThatLooksLikeFunctionCallsRemainsLiteral() throws Exception {
        var form = choices("name = 'a' and 'today() now()' = concat('today', '() now()')",
                "name = 'd' and 'random() uuid()' = concat('random()', ' uuid', '()')");
        var session = simulated(form, SEED);
        assertEquals(List.of("a"), order(session, "pick"));
        assertEquals(List.of("d"), order(session, "picks"));
    }

    private static FormWalker walker() throws Exception {
        String predicate = "not(stop = /data/phase) and (random() < 1)";
        var form = filtered("<zfirst/><pick/><phase/>",
                bind("zfirst", "string", "") + bind("pick", "string", "") + PHASE_BIND,
                many("zfirst", predicate) + one("pick", predicate) + input("phase"));
        return new FormWalker(form, config("\"seed\":31,\"missingRate\":0,\"specialRate\":0,"
                + fields("\"zfirst\":{\"value\":\"a\"}", PICK_A, CLOSE)));
    }

    @Test
    void walkerStillWarnsOncePerRandomFilterInFormOrder() throws Exception {
        var warnings = walker().configWarnings();
        assertEquals(2, warnings.size(), warnings::toString);
        assertErasureWarning(warnings.get(0), "zfirst");
        assertErasureWarning(warnings.get(1), "pick");
    }

    @Test
    void finalisationErasesBothOptionalSelectionsExcludedByTheLastAnswer() throws Exception {
        var row = walker().walk(1);
        assertEquals("close", FormWalkerTestSupport.value(row, "phase"));
        assertEquals("", FormWalkerTestSupport.value(row, "zfirst"));
        assertEquals("", FormWalkerTestSupport.value(row, "pick"));
        assertEquals(List.of("zfirst", "pick"), row.lostAnswers().stream().map(LostAnswer::field).toList());
        for (var record : row.lostAnswers()) {
            assertEquals(LostAnswer.Cause.ERASED, record.cause());
            lost(record, "a", "a");
            assertEquals(Map.of("phase", "close"), record.references());
        }
        silent(row);
    }
}
