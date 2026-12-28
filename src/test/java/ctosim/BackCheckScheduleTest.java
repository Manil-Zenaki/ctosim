package ctosim;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.BackCheckSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class BackCheckScheduleTest {
    private static void workingHours(SimulationConfig cfg, Visit visit, Submission row) {
        assertEquals(visit.start(), row.start());
        var opening = cfg.start().toLocalTime();
        var time = visit.start().toLocalTime();
        assertFalse(time.isBefore(opening));
        assertFalse(time.isAfter(opening.plusHours(9)));
    }

    @Test void checkNumbersDriveRotationUsernamesAndStableDistinctDevices() throws Exception {
        var main = survey(field("house", "int"));
        var follow = withDevice(field("house", "int"), field("who", "int"));
        var cfg = settings(21, 2, """
                "share":0.6,"backcheckers":3,"backchecker":"who"
                """, "\"id\":\"house\"");
        var data = fieldwork(main, cfg);
        var result = data.check(new BackCheck(main, follow, cfg));
        var devices = new HashMap<Integer,String>();
        assertEquals(result.interviews().size(), result.visits().size());
        assertEquals(result.interviews().size(), result.submissions().size());
        for (int i = 0; i < result.interviews().size(); i++) {
            var source = data.visits().get(result.interviews().get(i) - 1);
            var visit = result.visits().get(i);
            var row = result.submissions().get(i);
            int who = 1 + i % 3;
            assertEquals(i + 1, row.number());
            assertEquals(who, visit.enumerator());
            assertEquals("backchecker0" + who, value(row, "username"));
            assertEquals(Integer.toString(who), value(row, "who"));
            var device = value(row, "device");
            assertTrue(device.matches("[0-9a-f]{16}"), device);
            assertEquals(device, devices.computeIfAbsent(who, k -> device));
            assertEquals(source.id(), visit.id());
            assertEquals(source.latitude(), visit.latitude());
            assertEquals(source.longitude(), visit.longitude());
            assertEquals(1, visit.attempt());
            assertTrue(visit.found());
            workingHours(cfg, visit, row);
        }
        assertEquals(3, new HashSet<>(devices.values()).size());
    }

    @Test void usernameWidthUsesFullTeamSizeEvenWhenOnlyOnePersonWorks() throws Exception {
        var form = withDevice(textField("who"));
        var cfg = settings(1, 1, "\"backcheckers\":10000,\"backchecker\":\"who\"", "");
        var row = check(form, form, cfg).submissions().get(0);
        assertEquals("backchecker00001", value(row, "username"));
        assertEquals("1", value(row, "who"));
    }

    @Test void selectAssignsStableOrdinaryChoicesDistinctWhileSuppliesLast() throws Exception {
        var main = survey(binary("item"));
        var follow = survey(one("who", "special", "ali", "lea", "jo"));
        for (int size : List.of(3, 5)) {
            var cfg = settings(15, 1, ALL + ",\"backcheckers\":" + size + ",\"backchecker\":\"who\"",
                    "\"specialValues\":[\"special\"]");
            var result = check(main, follow, cfg);
            Map<Integer, String> choices = new HashMap<>();
            for (int i = 0; i < 15; i++) {
                int person = i % size;
                String answer = value(result.submissions().get(i), "who");
                assertTrue(List.of("ali", "lea", "jo").contains(answer));
                assertEquals(answer, choices.computeIfAbsent(person, k -> answer));
            }
            if (size == 3) assertEquals(3, new HashSet<>(choices.values()).size());
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 365})
    void singleDueDateIsMeasuredFromEndDayEvenAcrossMidnight(int days) throws Exception {
        var main = survey(field("slow", "string", "ct:minimum-seconds=\"180\""));
        var follow = survey(binary("q"));
        var cfg = settings(1, 1, "\"minDays\":" + days + ",\"maxDays\":" + days, "\"speedViolationRate\":0");
        var data = walkVisits(main, cfg, List.of(at(1, LocalDateTime.of(2028, 2, 28, 23, 59), null)));
        var result = data.check(new BackCheck(main, follow, cfg));
        var visit = result.visits().get(0);
        assertEquals(data.rows().get(0).end().toLocalDate().plusDays(days), visit.start().toLocalDate());
        workingHours(cfg, visit, result.submissions().get(0));
        assertTrue(result.warnings().isEmpty());
    }

    @Test void isolatedChecksUseUniformInclusiveDayOffsetsAndDefaultRange() throws Exception {
        var form = survey(binary("q"));
        int n = 280;
        for (boolean defaults : List.of(true, false)) {
            int min = defaults ? 1 : 2, max = defaults ? 7 : 5;
            var cfg = settings(n, 1, defaults ? ALL : ALL + ",\"minDays\":2,\"maxDays\":5", "");
            List<Visit> visits = new ArrayList<>();
            for (int i = 0; i < n; i++) visits.add(at(1, cfg.start().plusDays(i * 10L), null));
            var data = walkVisits(form, cfg, visits);
            var result = data.check(new BackCheck(form, form, cfg));
            int[] counts = new int[max - min + 1];
            for (int i = 0; i < n; i++) {
                var v = result.visits().get(i);
                int lag = (int) ChronoUnit.DAYS.between(data.rows().get(i).end().toLocalDate(), v.start().toLocalDate());
                assertTrue(lag >= min && lag <= max, "lag " + lag);
                counts[lag - min]++;
                workingHours(cfg, v, result.submissions().get(i));
            }
            for (int count : counts) {
                assertTrue(count > 0, "every day, including both endpoints, must be reachable");
                double p = 1.0 / counts.length;
                assertEquals(n * p, count, 5.5 * Math.sqrt(n * p * (1 - p)), "calendar offset");
            }
            assertTrue(result.warnings().isEmpty());
        }
    }

    @Test void overloadedTeamDefersWorkAndReportsLateCountAfterWalkWarnings() throws Exception {
        var main = survey(binary("mainQ"));
        var follow = survey(field("slow", "string", "ct:minimum-seconds=\"33000\""),
                field("missing", "string", "required=\"true()\" constraint=\"false()\""));
        var cfg = settings(8, 8, ALL + ",\"backcheckers\":2,\"minDays\":1,\"maxDays\":1",
                "\"speedViolationRate\":0");
        var data = fieldwork(main, cfg);
        var result = data.check(new BackCheck(main, follow, cfg));
        int late = 0;
        List<String> walks = new ArrayList<>();
        Map<Integer, List<Submission>> byWorker = new HashMap<>();
        for (int i = 0; i < 8; i++) {
            var row = result.submissions().get(i);
            var visit = result.visits().get(i);
            workingHours(cfg, visit, row);
            var due = data.rows().get(i).end().toLocalDate().plusDays(1);
            assertFalse(row.start().toLocalDate().isBefore(due));
            if (row.start().toLocalDate().isAfter(due)) late++;
            byWorker.computeIfAbsent(visit.enumerator(), k -> new ArrayList<>()).add(row);
            assertWarning(row, "missing");
            walks.addAll(row.warnings());
        }
        for (var rows : byWorker.values()) {
            rows.sort(java.util.Comparator.comparing(Submission::start));
            for (int i = 1; i < rows.size(); i++)
                assertFalse(rows.get(i).start().isBefore(rows.get(i - 1).end().plusMinutes(10)));
        }
        assertEquals(6, late);
        assertEquals(walks.size() + 1, result.warnings().size());
        assertEquals(walks, result.warnings().subList(0, walks.size()));
        assertTrue(Pattern.compile("\\b" + late + "\\b").matcher(result.warnings().get(walks.size())).find());
    }

    @Test void sameDayStartsAllowAtLeastTenMinutesAfterPreviousEnd() throws Exception {
        var form = survey(field("slow", "string", "ct:minimum-seconds=\"600\""));
        var cfg = settings(8, 8, ALL + ",\"minDays\":0,\"maxDays\":0,\"backcheckers\":1",
                "\"speedViolationRate\":0,\"interviewsPerDay\":12");
        var result = check(form, form, cfg);
        var ordered = result.submissions().stream().sorted(java.util.Comparator.comparing(Submission::start)).toList();
        for (int i = 1; i < 8; i++) {
            assertEquals(ordered.get(0).start().toLocalDate(), ordered.get(i).start().toLocalDate());
            assertFalse(ordered.get(i).start().isBefore(ordered.get(i - 1).end().plusMinutes(10)));
        }
        assertTrue(result.warnings().isEmpty());
    }
}
