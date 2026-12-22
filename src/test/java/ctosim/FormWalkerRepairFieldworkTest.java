package ctosim;

import java.util.List;
import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerTestSupport.*;
import static ctosim.FormWalkerRepairSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerRepairFieldworkTest {
    @Test void copiedIdentificationCannotBeRepairedOnTheReturnVisit() throws Exception {
        LoadedForm f = form("<district/><found/><other>1</other><stop/>",
                bind("district", "int", "") + bind("found", "string", "") + bind("other", "int", "")
                + gate("stop", "/data/found = '1' and /data/district != 2 and /data/other != 3"),
                input("district") + choice("found", "1", "0") + input("other") + check("stop"));
        SimulationConfig cfg = settings("""
                "submissions":2,"enumerators":1,"interviewsPerDay":1,
                "visits":{"field":"found","revisitRate":1,"unreachedRate":0,"maxVisits":2},
                "fields":{"district":{"value":1}}
                """, rules(rule("stop", "district", "other")));
        Fieldwork plan = new Fieldwork(f, cfg);
        List<Submission> visits = plan.walkAll();
        assertEquals(2, plan.visits().get(1).attempt());
        assertEquals("0", value(visits.get(0), "found"));
        assertTrue(visits.get(0).repairs().isEmpty());
        Submission s = visits.get(1);
        assertEquals("1", value(s, "found"));
        assertEquals("1", value(s, "district"));
        change(s, "stop", "other", "1", "3");
    }

    @Test void aNewBlockOnReopeningCannotUndoTheCorrection() throws Exception {
        LoadedForm f = form("<corrected/><other/><stop/>",
                bind("corrected", "int", "") + bind("other", "int", "")
                + gate("stop", "/data/corrected = 2 and /data/other != 3"),
                input("corrected") + input("other") + check("stop"));
        SimulationConfig cfg = settings("""
                "submissions":1,"enumerators":1,"fields":{"corrected":{"value":1},"other":{"value":1}},
                "corrections":[{"field":"corrected","value":"2","rate":1}]
                """, rules(rule("stop", "corrected", "other")));
        Submission s = new Fieldwork(f, cfg).walkAll().get(0);
        assertEquals("2", value(s, "corrected"));
        change(s, "stop", "other", "1", "3");
    }

    @Test void answerKeyDropsReplacedFaultsAndRetainsUnrelatedOnes() throws Exception {
        LoadedForm f = form(METADATA + "<a/><b/><stop/>",
                METADATA_BINDS + bind("a", "string", "") + bind("b", "string", "")
                + gate("stop", "/data/a = 'DK'"),
                choice("a", "good", "DK") + choice("b", "good", "DK") + check("stop"));
        SimulationConfig cfg = settings("""
                "submissions":120,"enumerators":2,"dontKnowCodes":["DK"],
                "fields":{"a":{"weights":{"good":1}},"b":{"weights":{"good":1}}},
                "problems":{"resent":0,"reinterview":0,"shortDuration":0,"longDuration":0,
                  "offHours":0,"overlap":0,"travel":0,"outliers":0,"leftOpen":0,"faults":["dontKnow"]}
                """, rules(rule("stop", "a")));
        Fieldwork plan = new Fieldwork(f, cfg);
        List<Submission> rows = plan.walkAll();
        int repaired = 0;
        int retained = 0;
        for (Submission s : rows) {
            assertEquals("good", value(s, "a"));
            clean(s);
            if (!s.repairs().isEmpty()) {
                change(s, "stop", "a", "DK", "good");
                repaired++;
            }
            if ("DK".equals(value(s, "b"))) {
                retained++;
                assertTrue(plan.problems().stream().anyMatch(p -> p.submission() == s.number()
                        && p.problem().equals("dontKnow") && p.field().equals("b") && p.value().equals("DK")));
            }
        }
        assertTrue(repaired > 0, "Expected some injected values to be repaired");
        assertTrue(retained > 0, "Expected some unaffected faults");
        assertEquals(retained, plan.problems().size());
        assertFalse(plan.problems().stream().anyMatch(p -> p.field().equals("a")));
    }
}
