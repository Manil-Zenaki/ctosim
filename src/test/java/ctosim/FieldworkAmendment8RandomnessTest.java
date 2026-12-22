package ctosim;

import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;

import static ctosim.FieldworkAmendment8Support.*;
import static ctosim.FieldworkTestSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

@Isolated("Changes default locale and time zone")
class FieldworkAmendment8RandomnessTest {
    private static LoadedForm twoFields() throws Exception {
        return clockForm("<answer/><second/>", bind("answer", "string", "") + bind("second", "string", ""),
                input("answer") + input("second"));
    }

    private static final String BOTH = "\"fields\":{\"answer\":{\"value\":\"old\"},\"second\":{\"value\":\"old\"}}";

    @Test void defaultAndConfiguredRatesApplyToEachFieldSeparatelyOnEachSubmission() throws Exception {
        int n = 1600;
        var cfg = config8(n, 5, BOTH, "{\"field\":\"answer\",\"value\":\"new\"}", edit("second", "new", .37));
        var rows = new Fieldwork(twoFields(), cfg).walkAll();
        int defaults = 0, explicit = 0;
        for (var row : rows) {
            var doc = xml(row);
            for (String name : List.of("answer", "second")) {
                String actual = doc.getElementsByTagNameNS("*", name).item(0).getTextContent();
                assertTrue(Set.of("old", "new").contains(actual));
                if (actual.equals("new")) {
                    if (name.equals("answer")) defaults++;
                    else explicit++;
                }
            }
        }
        assertEquals(n * .05, defaults, 6 * Math.sqrt(n * .05 * .95));
        assertEquals(n * .37, explicit, 6 * Math.sqrt(n * .37 * .63));
    }

    private static Set<Integer> changed(List<Submission> rows, String name) throws Exception {
        Set<Integer> numbers = new HashSet<>();
        for (var row : rows) if ("new".equals(value(row, name))) numbers.add(row.number());
        return numbers;
    }

    @Test void dueDrawDependsOnFieldSeedAndNumberAlone() throws Exception {
        String a = edit("answer", "new", .5), b = edit("second", "new", .5);
        var form = twoFields();
        var cfg = config8(64, 2, BOTH, a, b);
        var rows = new Fieldwork(form, cfg).walkAll();
        var selected = changed(rows, "answer");
        assertFalse(selected.isEmpty());
        assertNotEquals(changed(rows, "second"), selected, "field must contribute to the draw");
        assertNotEquals(selected, changed(new Fieldwork(form, cfg.withSeed(9876)).walkAll(), "answer"));
        assertEquals(selected, changed(new Fieldwork(form, config8(64, 2, BOTH, b, a)).walkAll(), "answer"));
        // Change the form, question draws, number of enumerators, plan length, quota and other corrections.
        var other = fixture("<noise/><answer/>", bind("noise", "int", "") + bind("answer", "string", ""),
                input("noise") + input("answer"));
        var longer = new Fieldwork(other, config8(90, 5, ORIGINAL + ",\"interviewsPerDay\":1", a)).walkAll();
        assertEquals(selected, changed(longer.subList(0, 64), "answer"));
    }

    @Test void untouchedSubmissionsMatchTheOriginalPlanInFullEvenAfterReopenings() throws Exception {
        var form = clockForm("<answer/><id/><location/><other/>", bind("answer", "string", "")
                + bind("id", "int", "") + bind("location", "geopoint", "") + bind("other", "string", ""),
                input("id") + input("answer") + input("location") + input("other"));
        String extra = ORIGINAL + ",\"id\":\"id\"";
        var p = compare(form, config8(48, 2, extra), config8(48, 2, extra, edit("answer", "new", .5)));
        assertEquals(p.baseline().visits(), p.plan().visits());
        int edits = 0, following = 0;
        for (int i = 0; i < p.first().size(); i++) {
            var first = p.first().get(i);
            var last = p.last().get(i);
            if (value(last, "answer").equals("new")) {
                edits++;
                assertEquals(first.start(), last.start());
                for (String field : List.of("id", "location", "other", "meta/instanceID"))
                    assertEquals(value(first, field), value(last, field), field);
            } else {
                same(first, last);
                if (edits > 0) following++;
            }
        }
        assertTrue(following > 0);
        assertTrue(p.plan().problems().isEmpty());
    }

    @Test void freshLoadsAndRepeatCallsReproduceGeneratedAnswersWarningsAndTimingAcrossLocales() throws Exception {
        var locale = Locale.getDefault();
        var zone = TimeZone.getDefault();
        try {
            Locale.setDefault(Locale.US);
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
            var cfg = config8(24, 2, "\"fields\":{\"answer\":{\"texts\":[\"I\",\"İ\",\"é\",\"冬\"]},"
                    + "\"second\":{\"value\":\"fixed\"}}", change("answer", null), change("second", null));
            var plan = new Fieldwork(twoFields(), cfg);
            var expected = plan.walkAll();
            var visits = List.copyOf(plan.visits());
            var warnings = List.copyOf(plan.warnings());
            for (var row : expected) {
                assertWarning(row, "second");
                assertTrue(seconds(row) > Long.parseLong(value(row, "elapsed")), "must actually reopen");
            }
            sameRun(expected, plan.walkAll());
            assertEquals(visits, plan.visits());
            assertEquals(warnings, plan.warnings());
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Kiritimati"));
            var fresh = new Fieldwork(twoFields(), cfg);
            sameRun(expected, fresh.walkAll());
            assertEquals(visits, fresh.visits());
            assertEquals(warnings, fresh.warnings());
        } finally {
            Locale.setDefault(locale);
            TimeZone.setDefault(zone);
        }
    }
}
