package ctosim;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.javarosa.form.api.FormEntryController;
import org.junit.jupiter.api.Test;

import static ctosim.SimulatedSessionTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class SimulatedSessionDeviceInfoTest {
    private static final String ID = "android-0123456789abcdef";
    private static final Map<String, String> DEVICE = Map.of("deviceid", ID);

    private static LoadedForm form() throws Exception {
        return loadXml(fixture("device-info.xml"));
    }

    private static String opening(FormEntryController session) {
        return assertInstanceOf(String.class, value(session, "opening"));
    }

    private static void assertCollectFormat(String info) {
        String[] parts = info.split("\\|", -1);
        assertEquals(4, parts.length, info);
        assertAll(info,
                () -> assertFalse(parts[0].isEmpty(), "missing brand"),
                () -> assertFalse(parts[1].isEmpty(), "missing model"),
                () -> assertTrue(parts[2].matches("[0-9]+"), "expected whole Android version"),
                () -> assertTrue(parts[3].matches("SurveyCTO Collect [0-9]+\\.[0-9]+\\.[0-9]+ \\([0-9a-f]{7}\\)"),
                        "expected Collect version and seven lowercase hexadecimal digits"));
    }

    // Including the answer in each result makes a stale calculation or action observable.
    private static void assertFreshRead(FormEntryController session, int answer, String expected) {
        tick(session, answer);
        String tagged = answer + ":" + expected;
        assertAll(
                () -> assertEquals(tagged, value(session, "recalculated"), "bind calculation"),
                () -> assertEquals(tagged, value(session, "changed"), "value-changed action"));
    }

    @Test
    void ordinarySessionsReturnCollectDeviceInformation() throws Exception {
        assertCollectFormat(opening(form().newEntryController()));
    }

    @Test
    void simulatedSessionsWithoutADeviceReturnCollectDeviceInformation() throws Exception {
        LoadedForm loaded = form();
        assertCollectFormat(opening(loaded.newSimulatedSession(new SimulatedClock(START), SEED)));
        assertCollectFormat(opening(loaded.newSimulatedSession(new SimulatedClock(START), SEED, Map.of())));
    }

    @Test
    void deviceIdsIncludingEmptyAndUnicodeValuesGiveStableWellFormedText() throws Exception {
        LoadedForm loaded = form();
        for (String id : List.of(ID, "x", "", " ", "téléphone|東京|📱", "polygenelubricants")) {
            String info = opening(loaded.newSimulatedSession(new SimulatedClock(START), SEED,
                    Map.of("deviceid", id)));
            assertCollectFormat(info);
            String again = opening(loaded.newSimulatedSession(new SimulatedClock(START.plusYears(1)), -SEED,
                    Map.of("deviceid", new String(id))));
            assertEquals(info, again, "deviceid = [" + id + "]");
        }
    }

    @Test
    void changingOnlyTheSeedKeepsTheEntireDeviceText() throws Exception {
        LoadedForm loaded = form();
        String expected = opening(loaded.newSimulatedSession(new SimulatedClock(START), SEED, DEVICE));
        for (long seed : new long[] {0, 1, -1, Long.MIN_VALUE, Long.MAX_VALUE, SEED + 1}) {
            assertEquals(expected, opening(loaded.newSimulatedSession(new SimulatedClock(START), seed, DEVICE)),
                    "seed = " + seed);
        }
    }

    @Test
    void changingTheStartOrAdvancingTheLiveClockKeepsTheDeviceText() throws Exception {
        LoadedForm loaded = form();
        SimulatedClock clock = new SimulatedClock(START);
        var session = loaded.newSimulatedSession(clock, SEED, DEVICE);
        String expected = opening(session);
        clock.advance(Duration.ofSeconds(3));
        assertFreshRead(session, 1, expected);
        clock.advance(Duration.ofDays(400));
        assertFreshRead(session, 2, expected);
        assertEquals(expected, opening(loaded.newSimulatedSession(new SimulatedClock(clock.now()), SEED, DEVICE)));
    }

    @Test
    void otherPropertiesCannotChangeTheProfileOfTheSameDevice() throws Exception {
        LoadedForm loaded = form();
        String expected = opening(loaded.newSimulatedSession(new SimulatedClock(START), SEED, DEVICE));
        var properties = Map.of("deviceid", ID, "username", "Renée", "subscriberid", "sub-9",
                "simserial", "123", "phonenumber", "+123456", "device-info", "override",
                "DeviceID", "other", "brand", "brand|model");
        assertEquals(expected, opening(loaded.newSimulatedSession(new SimulatedClock(START), SEED, properties)));
    }

    @Test
    void theSameDeviceHasTheSameTextAcrossLoadsAndDifferentForms() throws Exception {
        String expected = opening(form().newSimulatedSession(new SimulatedClock(START), SEED, DEVICE));
        assertEquals(expected, opening(form().newSimulatedSession(new SimulatedClock(START), SEED, DEVICE)));
        var other = calculation("string", "device-info()").newSimulatedSession(new SimulatedClock(START), SEED, DEVICE);
        assertEquals(expected, value(other, "result"));
    }

    @Test
    void ordinarySessionsKeepOneDefaultAcrossLoadsAndLaterEvaluations() throws Exception {
        LoadedForm loaded = form();
        var first = loaded.newEntryController();
        String expected = opening(first);
        assertEquals(expected, opening(loaded.newEntryController()));
        assertEquals(expected, opening(form().newEntryController()));
        assertFreshRead(first, 1, expected);
        assertFreshRead(first, 2, expected);
    }

    @Test
    void omittingDeviceIdUsesTheOrdinaryDefaultRegardlessOfOtherPropertiesClockOrSeed() throws Exception {
        LoadedForm loaded = form();
        String expected = opening(loaded.newEntryController());
        assertEquals(expected, opening(loaded.newSimulatedSession(new SimulatedClock(START), SEED)));
        assertEquals(expected, opening(loaded.newSimulatedSession(new SimulatedClock(START), 0, Map.of())));
        var unrelated = Map.of("username", "other", "subscriberid", ID, "DeviceID", ID, "deviceid ", ID);
        var session = loaded.newSimulatedSession(new SimulatedClock(START.minusYears(12)), -SEED, unrelated);
        assertEquals(expected, opening(session));
        assertFreshRead(session, 1, expected);
    }

    @Test
    void laterEvaluationsUseTheDevicePropertiesAsTheyWereAtOpening() throws Exception {
        LoadedForm loaded = form();
        var properties = new HashMap<>(DEVICE);
        var identified = loaded.newSimulatedSession(new SimulatedClock(START), SEED, properties);
        String expected = opening(identified);
        properties.clear();
        assertFreshRead(identified, 1, expected);
        var anonymous = loaded.newSimulatedSession(new SimulatedClock(START), SEED, properties);
        String fallback = opening(anonymous);
        properties.put("deviceid", "replacement");
        assertFreshRead(identified, 2, expected);
        assertFreshRead(anonymous, 1, fallback);
    }

    @Test
    void interleavedSessionsRetainTheirOwnDeviceText() throws Exception {
        LoadedForm loaded = form();
        var ordinary = loaded.newEntryController();
        String fallback = opening(ordinary);
        var anonymous = loaded.newSimulatedSession(new SimulatedClock(START), SEED);
        var first = loaded.newSimulatedSession(new SimulatedClock(START), SEED, DEVICE);
        String firstInfo = opening(first);
        var second = loaded.newSimulatedSession(new SimulatedClock(START), SEED, Map.of("deviceid", "second"));
        String secondInfo = opening(second);
        // Different device IDs are allowed to produce identical strings.
        assertFreshRead(first, 1, firstInfo);
        assertFreshRead(ordinary, 1, fallback);
        assertFreshRead(anonymous, 1, fallback);
        assertEquals(fallback, opening(loaded.newEntryController()));
        assertFreshRead(second, 1, secondInfo);
        assertFreshRead(first, 2, firstInfo);
    }
}
