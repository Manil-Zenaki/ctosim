package ctosim;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import static ctosim.AuditEvent.Type.*;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

final class TextAuditSupport {
    private TextAuditSupport() {}

    static Path resourcePath(String name) throws Exception {
        return Path.of(TextAuditSupport.class.getResource("/ctosim/text-audits/" + name).toURI());
    }

    static LoadedForm survey() throws Exception {
        return FormLoader.load(resourcePath("survey.xml"), resourcePath("survey.xml").getParent());
    }

    static SimulationConfig enabled(double rate) throws Exception {
        return config("\"seed\":731991,\"missingRate\":0,\"specialRate\":0,\"speedViolationRate\":0,"
                + "\"textAudits\":true,\"goBackRate\":" + rate);
    }

    static TextAudit audit(Path dir, SimulationConfig cfg, String appearance) throws Exception {
        var catalog = SurveyCtoExporterTestSupport.catalog(dir, "Audit", "1",
                new FieldInfo("log", "text audit", "/data/log", 4, appearance));
        return TextAudit.of(catalog, cfg).orElseThrow();
    }

    static List<AuditEvent> visits(Submission s) {
        return s.audit().stream().filter(e -> e.type() == VISIT).toList();
    }

    static List<String> fields(Submission s) {
        return visits(s).stream().map(AuditEvent::field).toList();
    }

    static long finish(AuditEvent visit) {
        return visit.formTime() + visit.duration();
    }

    static void bounded(long low, long actual, long high, String label) {
        assertTrue(low <= actual && actual <= high, () -> label + " expected " + low + ".." + high + ", got " + actual);
    }

    static void sameInterview(Submission a, Submission b) {
        assertSameSubmission(a, b);
        assertEquals(a.submitted(), b.submitted());
        assertEquals(a.notes(), b.notes());
        assertEquals(a.repairs(), b.repairs());
        assertEquals(a.formErrors(), b.formErrors());
        assertEquals(a.unsatisfiedConstraints(), b.unsatisfiedConstraints());
    }

    // closedMs is the total wall time spent outside the form, in whole milliseconds.
    static void clocks(Submission s, long closedMs) {
        var events = s.audit();
        assertFalse(events.isEmpty());
        var start = events.get(0);
        var last = events.get(events.size() - 1);
        assertEquals(START, start.type());
        bounded(0, start.formTime(), 999, "opening timestamp");
        assertEquals(s.start(), start.at().withNano(0));
        assertEquals(FINALIZE, last.type());
        assertEquals(s.end(), last.at().withNano(0));
        assertEquals(seconds(s) - closedMs / 1000, last.formTime() / 1000);
        long closed = 0;
        AuditEvent prev = null;
        for (var e : events) {
            assertEquals(0, e.at().getNano() % 1_000_000, "millisecond precision");
            if (prev != null) {
                assertFalse(e.at().isBefore(prev.at()));
                assertTrue(e.formTime() >= prev.formTime());
            }
            if (e.type() == REOPEN) closed = closedMs; // fixtures have at most one interruption
            assertEquals(s.start().plus(Duration.ofMillis(e.formTime() + closed)), e.at(), e.toString());
            if (e.type() == FINALIZE) {
                assertNotNull(prev);
                assertEquals(EXIT, prev.type());
                assertEquals(prev.at(), e.at());
                assertEquals(prev.formTime(), e.formTime());
            }
            if (e.type() == VISIT) {
                assertTrue(e.duration() > 0, e.toString());
                assertFalse(e.field().isEmpty());
                assertEquals(e.choiceValues().size(), e.choiceLabels().size());
            } else {
                assertEquals("", e.field());
                assertEquals(0, e.duration());
                assertEquals(List.of(), e.choiceValues());
                assertEquals(List.of(), e.choiceLabels());
            }
            prev = e;
        }
    }

    static void continuous(List<AuditEvent> screens, AuditEvent open, AuditEvent exit) {
        bounded(0, screens.get(0).formTime() - open.formTime(), 40_000, "opening");
        for (int i = 1; i < screens.size(); i++) {
            assertEquals(finish(screens.get(i - 1)), screens.get(i).formTime(), "gap at " + i);
        }
        bounded(0, exit.formTime() - finish(screens.get(screens.size() - 1)), 40_000, "closing");
    }
}
