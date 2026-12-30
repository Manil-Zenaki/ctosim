package ctosim;

import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerAmendment21Support.*;
import static ctosim.FormWalkerRepairSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

class FormWalkerConstrainedNoteSearchTest extends FormWalkerBlockingSearchSupport {
    @Test void finalisationStillRevisitsAStaleSearchNamedOnlyByTheEnclosingGroup() throws Exception {
        // Closing the phase changes the only offered route from a to b and reveals the note.
        // Its dot constraint excludes the group from ordinary repair, not from the search revisit.
        LoadedForm form = withRoutes("<stage/><pick/><section><stop/></section><phase/>",
                stage("new") + bind("pick", "string", MUST)
                + "<bind nodeset=\"/data/section\" relevant=\"" + STALE + "\"/>"
                + bind("section/stop", "string", READ_ONLY + MUST + "constraint=\". != ''\"") + PHASE,
                lookup("pick") + "<group ref=\"/data/section\"><label>Review</label>"
                + input("section/stop") + "</group>" + input("phase"));

        Submission row = run(form, CLOSE_PHASE, rules(ANY));
        assertEquals("close", value(row, "phase"));
        assertEquals("b", value(row, "pick"));
        resolved(row);
    }
}
