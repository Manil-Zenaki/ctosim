package ctosim;

import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerAmendment21Support.*;
import static ctosim.FormWalkerRepairSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerAmendment22SearchTest extends FormWalkerBlockingSearchSupport {
    @Test void finalisationStillReanswersAStaleSearchReferencedOnlyByTheGroup() throws Exception {
        // The route offers only a before phase is answered and only b afterwards.
        // The note's own condition cannot be repaired because phase is fixed.
        LoadedForm form = withRoutes("<stage/><pick/><phase/><section><stop/></section>",
                stage("new") + bind("pick", "string", MUST) + PHASE
                        + "<bind nodeset=\"/data/section\" relevant=\"/data/pick = 'a'\"/>"
                        + alert("section/stop", "/data/phase = 'close'"),
                lookup("pick") + input("phase")
                        + "<group ref=\"/data/section\"><label>Route</label>"
                        + input("section/stop") + "</group>");

        Submission row = run(form, CLOSE_PHASE, rules(ANY));
        assertEquals("close", value(row, "phase"));
        assertEquals("b", value(row, "pick"));
        assertEquals(0, count(row, "section"));
        resolved(row);
    }
}
