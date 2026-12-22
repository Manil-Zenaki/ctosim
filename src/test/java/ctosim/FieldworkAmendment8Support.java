package ctosim;

import java.time.Duration;
import java.util.List;

import static ctosim.FieldworkAmendment7Support.quote;
import static ctosim.FieldworkTestSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** Spec 13 Amendment 8. Compare to a separate plan with the corrections key omitted. */
final class FieldworkAmendment8Support {
    private FieldworkAmendment8Support() {}

    static final String ORIGINAL = "\"fields\":{\"answer\":{\"value\":\"old\"}}";

    static String edit(String name, String value, double rate) {
        return "{\"field\":" + quote(name) + ",\"rate\":" + rate
                + (value == null ? "" : ",\"value\":" + quote(value)) + "}";
    }

    static String change(String name, String value) {
        return edit(name, value, 1);
    }

    static String corrections(String... entries) {
        return "\"corrections\":[" + String.join(",", entries) + "]";
    }

    static SimulationConfig config8(int n, int e, String other, String... entries) throws Exception {
        return settings("\"submissions\":" + n + ",\"enumerators\":" + e
                + (other.isEmpty() ? "" : "," + other)
                + (entries.length == 0 ? "" : "," + corrections(entries)));
    }

    static LoadedForm clockForm(String nodes, String binds, String controls) throws Exception {
        return FormWalkerAmendment12Support.fixture(nodes, binds, controls);
    }

    static LoadedForm clockForm(int minimum) throws Exception {
        return clockForm("<answer/>", bind("answer", "string", "ct:minimum-seconds=\"" + minimum + "\""),
                input("answer"));
    }

    record Pair(Fieldwork baseline, List<Submission> first, Fieldwork plan, List<Submission> last) {
        Submission original() { return first.get(0); }
        Submission result() { return last.get(0); }
    }

    static Pair compare(LoadedForm form, SimulationConfig plain, SimulationConfig edited) {
        var baseline = new Fieldwork(form, plain);
        var plan = new Fieldwork(form, edited);
        var first = baseline.walkAll();
        var last = plan.walkAll();
        assertEquals(plain.submissions(), first.size());
        assertEquals(first.size(), last.size());
        return new Pair(baseline, first, plan, last);
    }

    static Pair oneRow(LoadedForm form, String other, String... entries) throws Exception {
        return compare(form, config8(1, 1, other), config8(1, 1, other, entries));
    }

    static void unchangedExceptWarnings(Submission first, Submission last) {
        assertEquals(first.instanceXml(), last.instanceXml());
        assertEquals(first.start(), last.start());
        assertEquals(first.end(), last.end());
        assertEquals(first.submitted(), last.submitted());
        assertEquals(first.answered(), last.answered());
        assertEquals(first.number(), last.number());
    }

    static long editingSeconds(Submission first, Submission last) throws Exception {
        return Long.parseLong(value(last, "elapsed")) - Long.parseLong(value(first, "elapsed"));
    }

    static void between(long low, long high, long actual, String label) {
        assertTrue(low <= actual && actual <= high, () -> label + " expected " + low + ".." + high + ", got " + actual);
    }

    static void checkUpload(Submission first, Submission last) {
        between(1, 240, wholeMinutes(last.end(), last.submitted()), "minutes to upload");
        assertEquals(Duration.between(first.end(), first.submitted()), Duration.between(last.end(), last.submitted()),
                "upload delay depends only on seed and number");
    }
}
