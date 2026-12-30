package ctosim;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static ctosim.AnswerGeneratorTestSupport.*;
import static ctosim.QuestionKind.DATE;
import static ctosim.QuestionKind.DATETIME;
import static org.junit.jupiter.api.Assertions.*;

class AnswerGeneratorDateTimeMonthYearTest {
    private static final LocalDate THIRTIETH = LocalDate.of(2031, 6, 30);
    private static final LocalDate LAST_OF_JANUARY = LocalDate.of(2027, 1, 31);
    private static final Pattern TIMESTAMP = Pattern.compile(
            "[0-9]{4}-[0-9]{2}-[0-9]{2}T(?:(?:0[6-9]|1[0-9]):[0-5][0-9]|20:00):00");
    private final Random random = new Random(SEED);
    private SimulationConfig config;
    private AnswerGenerator generator;

    @BeforeEach
    void loadRanges() throws Exception {
        String path = "/ctosim/answer-generator/datetime-month-year.json";
        try (InputStream input = AnswerGeneratorDateTimeMonthYearTest.class.getResourceAsStream(path)) {
            assertNotNull(input, path);
            config = SimulationConfig.parse(new String(input.readAllBytes(), StandardCharsets.UTF_8), path);
        }
        generator = new AnswerGenerator(config);
    }

    private static Question required(String field) {
        return new Question(field, DATETIME, List.of(), "month-year", true);
    }

    private static Question optional(String field) {
        return new Question(field, DATETIME, List.of(), "month-year", false);
    }

    private static String datePart(String answer) {
        assertNotNull(answer);
        assertTrue(TIMESTAMP.matcher(answer).matches(), answer);
        return answer.substring(0, 10);
    }

    private String dateOn(String field, LocalDate today) {
        return datePart(generator.generate(required(field), today, random));
    }

    @Test
    void changingInterviewDayCanPutMarchOnEitherSideOfItsSingleAllowedDate() {
        assertEquals("2026-03-30", dateOn("march", THIRTIETH));
        assertEquals("2026-03-01", dateOn("march", THIRTIETH.withDayOfMonth(1)));
        assertEquals("2026-03-31", dateOn("march", LAST_OF_JANUARY));
    }

    @Test
    void thirtiethBecomesTheLastDayOfAnOrdinaryFebruary() {
        assertEquals("2026-02-28", dateOn("february", THIRTIETH));
    }

    @Test
    void leapDayDependsOnTheDrawnYearEvenWhenTheInterviewYearIsNotLeap() {
        assertEquals("2024-02-29", dateOn("leap", LAST_OF_JANUARY));
    }

    @Test
    void leapDayInterviewClampsInANonLeapCentury() {
        assertEquals("2100-02-28", dateOn("century", LocalDate.of(2028, 2, 29)));
    }

    @Test
    void thirtyFirstClampsToAprilThirtieth() {
        assertEquals("2025-04-30", dateOn("april", LAST_OF_JANUARY));
    }

    @Test
    void shorterMonthKeepsAnOrdinaryInterviewDayThatFits() {
        assertEquals("2026-02-17", dateOn("february", LocalDate.of(2030, 7, 17)));
    }

    @Test
    void fieldRateZeroLetsAnOptionalTimestampThroughDespiteGlobalRateOne() {
        String answer = generator.generate(optional("april"), LocalDate.of(2030, 7, 9), random);
        assertEquals("2025-04-09", datePart(answer));
    }

    @Test
    void wholeWordWorksInAnyPositionAmongSpaceSeparatedAppearances() {
        for (String appearance : List.of("month-year quick", "quick  month-year compact", "quick month-year")) {
            Question question = new Question("march", DATETIME, List.of(), appearance, true);
            assertEquals("2026-03-30", datePart(generator.generate(question, THIRTIETH, random)), appearance);
        }
    }

    @Test
    void absentOrEmbeddedWordLeavesTheDrawnDayAlone() {
        for (String appearance : List.of("", "no-month-year", "month-year-extra", "xmonth-yeary", "month year")) {
            Question question = new Question("march", DATETIME, List.of(), appearance, true);
            assertEquals("2026-03-12", datePart(generator.generate(question, THIRTIETH, random)), appearance);
        }
    }

    @Test
    void dateWithoutTimeStillUsesTheFirstEvenWhenTheInterviewDayWouldBeClamped() {
        Question date = new Question("february", DATE, List.of(), "month-year", true);
        assertEquals("2026-02-01", generator.generate(date, THIRTIETH, random));
    }

    @Test
    void explicitRangeReplacesConfiguredFixedValueBeforeChoosingTheMonth() {
        FieldOverride range = config.field("leap").orElseThrow();
        String answer = generator.generate(required("fixed"), THIRTIETH, random, range);
        assertEquals("2024-02-29", datePart(answer));
    }

    @Test
    void optionalBlankComesBeforeBothDrawingAndFixedValue() {
        assertNull(generator.generate(optional("march"), THIRTIETH, random));
        assertNull(generator.generate(optional("fixed"), THIRTIETH, random));
    }

    @Test
    void requiredFixedTimestampKeepsItsOwnDayTimeAndSecondsOnEveryCall() {
        for (LocalDate today : List.of(THIRTIETH, LAST_OF_JANUARY)) {
            assertEquals("2018-07-09T03:04:05", generator.generate(required("fixed"), today, random));
        }
    }

    @Test
    void fieldMissingRateStillAppliesAndEveryNonblankUsesTheInterviewDay() {
        Question question = optional("optional");
        int blanks = 0;
        for (int i = 0; i < DRAWS; i++) {
            String answer = generator.generate(question, THIRTIETH, random);
            if (answer == null) blanks++;
            else assertEquals("2026-03-30", datePart(answer));
        }
        assertRate(blanks, DRAWS, 0.25, "blank timestamps");
    }

    private Map<String, Integer> dateCounts(String field, LocalDate today) {
        Question question = required(field);
        Map<String, Integer> counts = new HashMap<>();
        for (int i = 0; i < DRAWS; i++) {
            counts.merge(datePart(generator.generate(question, today, random)), 1, Integer::sum);
        }
        return counts;
    }

    @Test
    void partialMonthsAcrossNewYearAreWeightedByEligibleDaysBeforeAdjustingTheDay() {
        Map<String, Integer> counts = dateCounts("winter", LAST_OF_JANUARY);
        // Dec 31, all of January, Feb 1-2. The adjusted February date exceeds the maximum.
        Map<String, Integer> days = Map.of("2025-12-31", 1, "2026-01-31", 31, "2026-02-28", 2);
        assertEquals(days.keySet(), counts.keySet());
        days.forEach((date, n) -> assertRate(counts.get(date), DRAWS, n / 34.0, date));
    }

    @Test
    void defaultWindowIncludesOneDayOfThePreviousMarchAndAllOfLeapFebruary() {
        LocalDate today = LocalDate.of(2024, 3, 29);
        Map<String, Integer> counts = dateCounts("unconfigured", today);
        // The 365 eligible dates start on March 31, 2023. Every month here has a 29th.
        Map<String, Integer> days = new HashMap<>();
        for (LocalDate d = LocalDate.of(2023, 3, 31); !d.isAfter(today); d = d.plusDays(1)) {
            days.merge(d.withDayOfMonth(29).toString(), 1, Integer::sum);
        }
        assertEquals(days.keySet(), counts.keySet());
        days.forEach((date, n) -> assertRate(counts.get(date), DRAWS, n / 365.0, date));
    }

    @Test
    void clampedDatesStillDrawUniformWholeMinutesFromSixThroughTwentyInclusive() {
        Question question = required("february");
        int[] minutes = new int[14 * 60 + 1];
        int trials = 2 * DRAWS;
        for (int i = 0; i < trials; i++) {
            String answer = generator.generate(question, THIRTIETH, random);
            assertEquals("2026-02-28", datePart(answer));
            LocalTime time = LocalTime.parse(answer.substring(11));
            minutes[time.toSecondOfDay() / 60 - 6 * 60]++;
        }
        for (int i = 0; i < minutes.length; i++) {
            String label = LocalTime.of(6, 0).plusMinutes(i).toString();
            assertRate(minutes[i], trials, 1.0 / minutes.length, label);
        }
    }

    @Test
    void equalSeedsReplayTheSameTimestampsAndDifferentSeedsChangeTheSequence() {
        Question question = required("winter");
        List<String> answers = draws(generator, question, THIRTIETH, random, 64);
        assertEquals(answers, draws(new AnswerGenerator(config), question, THIRTIETH, new Random(SEED), 64));
        assertNotEquals(answers, draws(new AnswerGenerator(config), question, THIRTIETH, new Random(SEED + 1), 64));
    }
}
