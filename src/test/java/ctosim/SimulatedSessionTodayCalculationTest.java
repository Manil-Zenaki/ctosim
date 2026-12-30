package ctosim;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;
import org.javarosa.form.api.FormEntryController;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.SimulatedSessionTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class SimulatedSessionTodayCalculationTest {
    private static final LocalDateTime PHONE_DATE = LocalDateTime.of(2026, 12, 30, 13, 15);
    private static final LocalDate OVERRIDE = LocalDate.of(2000, 2, 29);

    private static LoadedForm todayCalculation(String xpath) throws Exception {
        return expression("date", "jr:preload=\"date\" jr:preloadParams=\"today\" calculate=\""
                + attribute(xpath) + "\"", "");
    }

    private static FormEntryController formattedFields() throws Exception {
        return loadXml(fixture("today-calculation.xml"))
                .newSimulatedSession(new SimulatedClock(PHONE_DATE), SEED);
    }

    private static LoadedForm editableCalculation() throws Exception {
        return loadXml(fixture("today-recalculation.xml"));
    }

    private static void assertBlank(FormEntryController session, String path) {
        Object actual = value(session, path);
        assertTrue(actual == null || "".equals(actual),
                () -> "Expected a blank " + path + " but found " + actual);
    }

    @Test
    void thePhoneFormatLeavesTheOpeningDateInTheInstanceThroughPostProcessing() throws Exception {
        var session = formattedFields();
        assertEquals(PHONE_DATE.toLocalDate(), date(session, "info/opened"));
        finish(session);
        assertEquals(PHONE_DATE.toLocalDate(), date(session, "info/opened"));
    }

    @Test
    void aPlainDateEvenOneNamedTodayStillClearsOnUnreadableText() throws Exception {
        assertBlank(formattedFields(), "today");
    }

    @Test
    void aCalculateFieldKeepsTheFormattedText() throws Exception {
        assertEquals("2026-Dec-30", value(formattedFields(), "computed"));
    }

    @Test
    void aTextQuestionKeepsTheFormattedText() throws Exception {
        assertEquals("2026-Dec-30", value(formattedFields(), "description"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"'x'", "'日期不明'", "concat('1999-', 'Dec-30')"})
    void anyUnreadableNonblankTextFallsBackEvenWhenUnrelatedToToday(String xpath) throws Exception {
        var session = todayCalculation(xpath).newSimulatedSession(new SimulatedClock(START), SEED);
        assertEquals(START.toLocalDate(), date(session, "result"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"date('2000-02-29')", "'2000-02-29'", "concat('2000-', '02-29')"})
    void aDateOrReadableTextOverridesTheOpeningDate(String xpath) throws Exception {
        var session = todayCalculation(xpath).newSimulatedSession(new SimulatedClock(START), SEED);
        assertEquals(OVERRIDE, date(session, "result"));
    }

    @Test
    void emptyTextClearsThePreloadAtInitialization() throws Exception {
        var session = todayCalculation("''").newSimulatedSession(new SimulatedClock(START), SEED);
        assertBlank(session, "result");
    }

    @Test
    void aDateValuedRecalculationCanMovePastTheOpeningDay() throws Exception {
        var clock = new SimulatedClock(START);
        var session = todayCalculation("if(/data/tick = 0, date('2000-02-29'), today())")
                .newSimulatedSession(clock, SEED);
        clock.advance(Duration.ofSeconds(2));
        tick(session, 1);
        assertEquals(START.toLocalDate().plusDays(1), date(session, "result"));
    }

    @Test
    void unreadableTextAfterMidnightRestoresTheOpeningDayEvenAfterAValidOverride() throws Exception {
        var clock = new SimulatedClock(START);
        var session = editableCalculation().newSimulatedSession(clock, SEED);
        assertEquals(OVERRIDE, date(session, "opened"));
        clock.advance(Duration.ofSeconds(2));
        answer(session, "unreadable");
        assertEquals(START.toLocalDate(), date(session, "opened"));
    }

    @Test
    void aDependentCalculationReadsTheRestoredDateOnTheSameAnswerChange() throws Exception {
        var session = editableCalculation().newSimulatedSession(new SimulatedClock(START), SEED);
        answer(session, "unknown");
        assertEquals(START.toLocalDate().toString(), value(session, "observed"));
    }

    @Test
    void aBlankCanClearTheFallbackAndLaterUnreadableTextRestoresIt() throws Exception {
        var session = editableCalculation().newSimulatedSession(new SimulatedClock(START), SEED);
        answer(session, "unknown");
        assertEquals(START.toLocalDate(), date(session, "opened"));
        answer(session, "clear");
        assertBlank(session, "opened");
        answer(session, "unknown again");
        assertEquals(START.toLocalDate(), date(session, "opened"));
    }

    @Test
    void readableTextCanReplaceTheFallbackOnTheNextAnswer() throws Exception {
        var session = editableCalculation().newSimulatedSession(new SimulatedClock(START), SEED);
        answer(session, "unknown");
        answer(session, "1999-12-31");
        assertEquals(LocalDate.of(1999, 12, 31), date(session, "opened"));
    }

    @Test
    void sessionsSharingAFormAndClockEachUseTheDateAtTheirOwnOpening() throws Exception {
        var form = editableCalculation();
        var clock = new SimulatedClock(START);
        clock.advance(Duration.ofSeconds(2));
        var first = form.newSimulatedSession(clock, SEED);
        clock.advance(Duration.ofDays(1));
        var second = form.newSimulatedSession(clock, SEED, Map.of("username", "fieldworker"));
        clock.advance(Duration.ofDays(1));
        answer(first, "unknown");
        answer(second, "unknown");
        assertEquals(START.toLocalDate().plusDays(1), date(first, "opened"));
        assertEquals(START.toLocalDate().plusDays(2), date(second, "opened"));
    }

    @Test
    void ordinarySessionsStillClearUnreadableTextAtOpeningEvenAfterASimulatedSession() throws Exception {
        var form = todayCalculation("'2026-Dec-30'");
        form.newSimulatedSession(new SimulatedClock(START), SEED);
        assertBlank(form.newEntryController(), "result");
    }

    @Test
    void anOpenOrdinarySessionDoesNotAcquireTheSimulatedFallbackOnRecalculation() throws Exception {
        var form = editableCalculation();
        var ordinary = form.newEntryController();
        var simulated = form.newSimulatedSession(new SimulatedClock(START), SEED);
        answer(simulated, "unknown");
        answer(ordinary, "unknown");
        assertBlank(ordinary, "opened");
    }
}
