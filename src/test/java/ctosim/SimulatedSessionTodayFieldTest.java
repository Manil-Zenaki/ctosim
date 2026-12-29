package ctosim;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.TimeZone;
import org.javarosa.form.api.FormEntryController;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.SimulatedSessionTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

@Isolated("Some tests temporarily change the JVM default time zone")
class SimulatedSessionTodayFieldTest {
    private static final LocalDate LEAP_DAY = LocalDate.of(2040, 2, 29);

    private static LoadedForm singleDate(String parameter) throws Exception {
        return expression("date", "jr:preload=\"date\" jr:preloadParams=\"" + parameter + "\"", "");
    }

    private static LoadedForm todayFields() throws Exception {
        return loadXml(fixture("today-fields.xml"));
    }

    @Test
    void sessionsOpenedOneNanosecondApartAcrossNewYearKeepTheirOwnOpeningDates() throws Exception {
        var form = singleDate("today");
        var midnight = LocalDate.of(2031, 1, 1).atStartOfDay();
        var clock = new SimulatedClock(midnight.minusNanos(1));
        var first = form.newSimulatedSession(clock, SEED);
        clock.advance(Duration.ofNanos(1));
        var second = form.newSimulatedSession(clock, SEED);

        assertEquals(LocalDate.of(2030, 12, 31), date(first, "result"));
        assertEquals(LocalDate.of(2031, 1, 1), date(second, "result"));
    }

    @ParameterizedTest
    @CsvSource({
            "GMT+14:00, 2040-02-29T00:01",
            "GMT-11:00, 2040-02-29T23:59"
    })
    void openingDateUsesTheLocalCalendarEvenWhenUtcIsOnAnotherDay(String zone, String start)
            throws Exception {
        TimeZone previous = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone(zone));
            var clock = new SimulatedClock(LocalDateTime.parse(start));
            var session = singleDate("today").newSimulatedSession(clock, SEED);
            assertEquals(LEAP_DAY, date(session, "result"));
        } finally {
            TimeZone.setDefault(previous);
        }
    }

    @Test
    void everyTodayBindIncludingNestedFieldsIsFilledBeforeTheFirstQuestion() throws Exception {
        var clock = new SimulatedClock(START);
        clock.advance(Duration.ofSeconds(2));
        var session = todayFields().newSimulatedSession(clock, SEED, Map.of("username", "Ada"));

        assertEquals(LEAP_DAY, date(session, "today"));
        assertEquals(LEAP_DAY, date(session, "details/opened"));
    }

    @Test
    void initialCalculationsAlreadySeeTheSimulatedOpeningDate() throws Exception {
        var session = todayFields().newSimulatedSession(new SimulatedClock(START), SEED);
        assertEquals("0|2040-02-28|2040-02-28", value(session, "dates"));
    }

    @Test
    void recalculationReadsTheOpeningDateFromTheFieldAndTheCurrentDateFromToday() throws Exception {
        var clock = new SimulatedClock(START);
        var session = todayFields().newSimulatedSession(clock, SEED);
        clock.advance(Duration.ofSeconds(2));
        tick(session, 1);
        assertEquals("1|2040-02-28|2040-02-29", value(session, "dates"));
        assertEquals(START.toLocalDate(), date(session, "details/opened"));
    }

    @Test
    void postProcessingSeveralDaysLaterDoesNotRefreshThePreload() throws Exception {
        var clock = new SimulatedClock(LEAP_DAY.atTime(16, 30));
        var session = todayFields().newSimulatedSession(clock, SEED);
        tick(session, 1);
        clock.advance(Duration.ofDays(3));
        finish(session);
        assertEquals(LEAP_DAY, date(session, "today"));
        assertEquals(LEAP_DAY, date(session, "details/opened"));
    }

    @Test
    void aCalculationOnThePreloadedFieldWinsAtInitialization() throws Exception {
        var session = todayFields().newSimulatedSession(new SimulatedClock(START), SEED);
        assertEquals(LocalDate.of(2001, 2, 3), date(session, "replacement"));
    }

    @Test
    void aCalculationOnThePreloadedFieldCanReplaceItsValueAgainAfterMidnight() throws Exception {
        var clock = new SimulatedClock(START);
        var session = todayFields().newSimulatedSession(clock, SEED);
        clock.advance(Duration.ofMinutes(1));
        tick(session, 1);
        assertEquals(LEAP_DAY, date(session, "replacement"));
        clock.advance(Duration.ofDays(1));
        tick(session, 2);
        finish(session);
        assertEquals(LocalDate.of(2040, 3, 1), date(session, "replacement"));
    }

    @Test
    void theSameOpeningDateIsReproducibleAcrossLoadsAndIndependentOfSeedAndProperties()
            throws Exception {
        var start = LEAP_DAY.atTime(12, 0);
        var form = singleDate("today");
        var first = form.newSimulatedSession(new SimulatedClock(start), SEED);
        var replay = singleDate("today").newSimulatedSession(new SimulatedClock(start), SEED);
        var other = form.newSimulatedSession(new SimulatedClock(start), SEED + 1, Map.of());

        assertEquals(LEAP_DAY, date(first, "result"));
        assertEquals(LEAP_DAY, date(replay, "result"));
        assertEquals(LEAP_DAY, date(other, "result"));
    }

    @Test
    void ordinarySessionsBetweenSimulatedSessionsStillUseTheComputerDate() throws Exception {
        var form = todayFields();
        var clock = new SimulatedClock(START);
        var first = form.newSimulatedSession(clock, SEED);
        LocalDate before = LocalDate.now();
        var ordinary = form.newEntryController();
        LocalDate after = LocalDate.now();
        clock.advance(Duration.ofDays(10));
        var second = form.newSimulatedSession(clock, SEED);

        LocalDate actual = date(ordinary, "today");
        assertTrue(actual.equals(before) || actual.equals(after),
                () -> "Expected the computer date at opening (" + before + " or " + after + "), got " + actual);
        assertEquals(LocalDate.of(2001, 2, 3), date(ordinary, "replacement"));
        assertEquals(START.toLocalDate(), date(first, "today"));
        assertEquals(START.toLocalDate().plusDays(10), date(second, "today"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"tomorrow", "today-extra"})
    void otherDateParametersKeepTheirOrdinaryBehavior(String parameter) throws Exception {
        var form = singleDate(parameter);
        LocalDate before = optionalDate(form.newEntryController());
        var session = form.newSimulatedSession(new SimulatedClock(START), SEED);
        LocalDate actual = optionalDate(session);
        LocalDate after = optionalDate(form.newEntryController());
        // A native date, if supplied, could roll over between openings.
        assertTrue(java.util.Objects.equals(before, actual) || java.util.Objects.equals(after, actual),
                () -> parameter + " produced " + actual + " instead of " + before + " or " + after);
    }

    private static LocalDate optionalDate(FormEntryController session) {
        return value(session, "result") == null ? null : date(session, "result");
    }
}
