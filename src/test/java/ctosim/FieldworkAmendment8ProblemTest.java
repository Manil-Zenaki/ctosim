package ctosim;

import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.FieldworkAmendment8Support.*;
import static ctosim.FieldworkTestSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static ctosim.InjectedAmendment10Support.problem;
import static org.junit.jupiter.api.Assertions.*;

@Isolated
class FieldworkAmendment8ProblemTest {
    @ParameterizedTest
    @ValueSource(strings = {"resent", "reinterview", "short", "long", "offhours", "overlap", "travel", "outlier", "leftOpen"})
    void onlyActualProblemCarriersAndResentOriginalsAreExcluded(String kind) throws Exception {
        String minimum = kind.equals("overlap") ? "ct:minimum-seconds=\"300\"" : "";
        var form = clockForm("<id/><measurement/><gps/><answer/>", bind("id", "int", minimum)
                + bind("measurement", "int", "") + bind("gps", "geopoint", "") + bind("answer", "string", ""),
                input("id") + input("measurement") + input("gps") + input("answer"));
        String extra = ORIGINAL + ",\"id\":\"id\",\"integerRange\":{\"min\":1,\"max\":10000},"
                + "\"area\":{\"minLatitude\":-20,\"maxLatitude\":20,\"minLongitude\":-20,\"maxLongitude\":20}";
        var rates = problem(kind, .1);
        var p = compare(form, config8(30, 2, extra).withProblems(rates),
                config8(30, 2, extra, change("answer", "new")).withProblems(rates));
        var excluded = new HashSet<String>();
        for (var record : p.baseline().problems()) {
            assertEquals(kind, record.problem());
            excluded.add(record.key());
            if (kind.equals("resent")) excluded.add(record.relatedKey());
        }
        assertFalse(excluded.isEmpty(), "fixture must carry " + kind);
        assertEquals(p.baseline().visits(), p.plan().visits());
        assertEquals(p.baseline().problems(), p.plan().problems());
        int untouched = 0;
        for (int i = 0; i < p.first().size(); i++) {
            var old = p.first().get(i);
            var row = p.last().get(i);
            if (excluded.contains(value(old, "meta/instanceID"))) {
                same(old, row);
                untouched++;
            } else {
                assertEquals("new", value(row, "answer"), "eligible submission " + row.number());
                assertEquals(old.start(), row.start());
            }
        }
        assertEquals(excluded.size(), untouched);
        assertTrue(untouched < p.first().size());
    }

    @Test void aReservedTargetWithoutAnInjectedProblemIsStillEligible() throws Exception {
        var rates = problem("reinterview", 1);
        var plan = new Fieldwork(clockForm(0), config8(4, 1, ORIGINAL,
                change("answer", "new")).withProblems(rates));
        var rows = plan.walkAll();
        assertTrue(plan.problems().isEmpty(), "no survey id for a reinterview");
        for (var row : rows) assertEquals("new", value(row, "answer"));
    }

    private static ProblemRates fault(String name) {
        return new ProblemRates(0, 0, 0, 0, 0, 0, 0, 0, List.of(name));
    }

    @Test void anOverwrittenFaultDisappearsFromTheKeyButUnchangedFaultsStay() throws Exception {
        var form = clockForm("<answer/><other/>", bind("answer", "string", "") + bind("other", "string", ""),
                input("answer") + input("other"));
        String extra = "\"dontKnowCodes\":[\"DK\"],\"fields\":{\"answer\":{\"value\":\"old\"},"
                + "\"other\":{\"value\":\"retained\"}}";
        var rates = fault("dontKnow");
        var p = compare(form, config8(128, 2, extra).withProblems(rates),
                config8(128, 2, extra, change("answer", "new")).withProblems(rates));
        var records = p.baseline().problems();
        var retained = records.stream().filter(r -> r.field().equals("other")).toList();
        assertTrue(records.stream().anyMatch(r -> r.field().equals("answer")));
        assertFalse(retained.isEmpty());
        for (int i = 0; i < p.last().size(); i++) {
            assertEquals("new", value(p.last().get(i), "answer"));
            assertEquals(value(p.first().get(i), "other"), value(p.last().get(i), "other"));
        }
        assertEquals(retained, p.plan().problems());
    }

    @Test void tooFastDurationRecordsIncludeBothSessionsAndExcludeTheWait() throws Exception {
        var form = clockForm(90);
        var rates = fault("tooFast");
        var p = compare(form, config8(24, 2, ORIGINAL).withProblems(rates),
                config8(24, 2, ORIGINAL, change("answer", "new")).withProblems(rates));
        assertEquals(12, p.plan().problems().size());
        for (var record : p.plan().problems()) {
            assertEquals("tooFast", record.problem());
            var row = p.last().get(record.submission() - 1);
            assertEquals("new", value(row, "answer"));
            assertEquals("elapsed", record.field());
            assertEquals(value(row, "elapsed"), record.value());
            long screen = Long.parseLong(record.value());
            between(2 * 90 + 30, 2 * 90 + 180, screen, "both sessions with minimum question times");
            assertTrue(screen < seconds(row));
            between(2 * 90 + 30, 2 * 90 + 180, Long.parseLong(record.cleanValue()),
                    "the clean duration also includes the reopening");
        }
    }
}
