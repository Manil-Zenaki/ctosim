package ctosim;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static ctosim.SurveyCtoAudioAmendment5Support.*;
import static ctosim.SurveyCtoExporterTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class SurveyCtoExporterDrawsAmendment5Test {
    @TempDir Path dir;

    private static final String BODY = "<questions><Visit/></questions><a/><b/><z/><q/><stopOnly/><last/>";
    private static final int N = 3072;

    private SurveyCtoExporter mixed() throws Exception {
        return audits(dir, new Audit("z", "p=12.5"), new Audit("q", "s=Visit;p=50"),
                new Audit("a", "p=55;d=25"), new Audit("stopOnly", "p=40;d=Stop;s=1-8"),
                new Audit("b", "p=75"), new Audit("last", "p=100"));
    }

    private static String nextId(Random random) {
        return "uuid:" + new UUID(random.nextLong(), random.nextLong());
    }

    private static void rate(String event, int observed, double probability) {
        // Six binomial standard deviations, with the same random ID sequence on every run.
        double tolerance = 6 * Math.sqrt(N * probability * (1 - probability));
        assertEquals(N * probability, (double) observed, tolerance, event);
    }

    private static List<List<String>> bothLayouts(SurveyCtoExporter exporter, List<Submission> batch) {
        var files = audioFiles(exporter, batch);
        // This catalog has no repeats, so even the order and content of the columns agree.
        assertTrue(files.get(0).equals(files.get(1)), "wide and long must make identical draws");
        var rows = csv(files.get(0));
        assertEquals(batch.size() + 1, rows.size());
        return rows;
    }

    @Test
    void timeAuditsPartitionOneDrawInCatalogOrderAndQuestionDrawsAreIndependent() throws Exception {
        var random = new Random(84517);
        var batch = new ArrayList<Submission>();
        for (int i = 0; i < N; i++) {
            batch.add(interview(1, nextId(random), BODY, START, Duration.ofSeconds(10)));
        }
        var rows = bothLayouts(mixed(), batch);
        var header = rows.get(0);
        int z = header.indexOf("z"), a = header.indexOf("a"), b = header.indexOf("b");
        int q = header.indexOf("q"), stop = header.indexOf("stopOnly"), last = header.indexOf("last");
        int nz = 0, na = 0, nb = 0, nq = 0, ns = 0, bothQuestions = 0, qAndA = 0, stopAndA = 0;
        int changes = 0;
        boolean previous = false;
        for (int i = 1; i <= N; i++) {
            var r = rows.get(i);
            boolean hasZ = !r.get(z).isEmpty(), hasA = !r.get(a).isEmpty(), hasB = !r.get(b).isEmpty();
            assertEquals(1, (hasZ ? 1 : 0) + (hasA ? 1 : 0) + (hasB ? 1 : 0), "time draw " + i);
            assertEquals("", r.get(last), "no interval remains after b");
            if (hasZ) nz++;
            if (hasA) na++;
            if (hasB) nb++;
            boolean hasQ = !r.get(q).isEmpty(), hasStop = !r.get(stop).isEmpty();
            if (hasQ) nq++;
            if (hasStop) ns++;
            if (hasQ && hasStop) bothQuestions++;
            if (hasQ && hasA) qAndA++;
            if (hasStop && hasA) stopAndA++;
            if (i > 1 && previous != hasQ) changes++;
            previous = hasQ;
        }
        rate("z", nz, .125);
        rate("a", na, .55);
        rate("b gets only the remainder", nb, .325);
        rate("field start", nq, .50);
        rate("field stop", ns, .40);
        rate("both questions", bothQuestions, .20);
        rate("field start and a", qAndA, .275);
        rate("field stop and a", stopAndA, .22);
        assertEquals((N - 1) * .5, (double) changes, 3 * Math.sqrt(N), "independent adjacent submissions");
    }

    @Test
    void rangeIsUniformOnBothEndpointsAndUnallocatedTimeDrawsStayEmpty() throws Exception {
        var exporter = audits(dir, new Audit("range", "p=50;s=2-5"));
        var random = new Random(89521);
        var batch = new ArrayList<Submission>();
        var possible = new ArrayList<List<String>>();
        for (int i = 1; i <= N; i++) {
            String id = nextId(random);
            batch.add(interview(i, id, "<range/>", START, Duration.ofSeconds(5)));
            String u = id.substring("uuid:".length());
            String prefix = BASE + "uuid%3A" + u + "&file=AA_" + u + "_AFTER_";
            possible.add(List.of("", prefix + "2S.m4a", prefix + "3S.m4a", prefix + "4S.m4a", prefix + "5S.m4a"));
        }
        var rows = bothLayouts(exporter, batch);
        int index = rows.get(0).indexOf("range");
        int[] frequencies = new int[5];
        for (int i = 0; i < N; i++) {
            String cell = rows.get(i + 1).get(index);
            int outcome = possible.get(i).indexOf(cell);
            assertTrue(outcome >= 0, cell);
            frequencies[outcome]++;
        }
        rate("unused half", frequencies[0], .50);
        for (int k = 1; k <= 4; k++) {
            rate("second " + (k + 1), frequencies[k], .125);
        }
    }

    @Test
    void shorteningAnInterviewSuppressesLateStartsWithoutClippingOrRedrawingThem() throws Exception {
        var exporter = audits(dir, new Audit("mic", "s=2-5"));
        var random = new Random(522);
        var full = new ArrayList<Submission>();
        var shorter = new ArrayList<Submission>();
        for (int i = 1; i <= 128; i++) {
            String id = nextId(random);
            full.add(interview(i, id, "<mic/>", START, Duration.ofSeconds(5)));
            shorter.add(interview(i, id, "<mic/>", START, Duration.ofSeconds(3)));
        }
        var before = bothLayouts(exporter, full);
        var after = bothLayouts(exporter, shorter);
        int index = before.get(0).indexOf("mic");
        int late = 0;
        for (int i = 1; i <= full.size(); i++) {
            String url = before.get(i).get(index);
            assertFalse(url.isEmpty());
            boolean tooLate = url.endsWith("_AFTER_4S.m4a") || url.endsWith("_AFTER_5S.m4a");
            if (tooLate) late++;
            assertEquals(tooLate ? "" : url, after.get(i).get(index));
        }
        assertTrue(late > 0 && late < full.size(), "both early and late starts");
    }

    @Test
    void drawsSurviveReorderingReexportAndIsolationWithNewNumbersTimestampsAndUnrelatedAnswers() throws Exception {
        var exporter = mixed();
        var fresh = mixed();
        var random = new Random(51267);
        var batch = new ArrayList<Submission>();
        var ids = new ArrayList<String>();
        for (int i = 1; i <= 32; i++) {
            String id = nextId(random);
            ids.add(id);
            batch.add(interview(i, id, BODY, START, Duration.ofSeconds(10)));
        }
        var original = bothLayouts(exporter, batch);
        assertEquals(original, bothLayouts(exporter, batch));
        var reversed = new ArrayList<>(batch);
        java.util.Collections.reverse(reversed);
        var reordered = bothLayouts(exporter, reversed);
        for (int i = 0; i < batch.size(); i++) {
            var changed = interview(800 + i, ids.get(i), BODY.replace("<Visit/>", "<Visit>new</Visit>"),
                    START.plusDays(7), Duration.ofSeconds(200));
            var alone = bothLayouts(fresh, List.of(changed));
            assertEquals(original.get(i + 1), reordered.get(batch.size() - i));
            for (String audit : List.of("z", "a", "b", "last", "q", "stopOnly")) {
                int column = original.get(0).indexOf(audit);
                assertEquals(original.get(i + 1).get(column), alone.get(1).get(column), audit + " " + ids.get(i));
            }
        }
    }
}
