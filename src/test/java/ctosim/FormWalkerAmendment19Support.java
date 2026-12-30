package ctosim;

import static ctosim.FormWalkerLostAnswerSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

final class FormWalkerAmendment19Support {
    private FormWalkerAmendment19Support() {}

    static final String REQUIRED = "required=\"true()\"";
    static final String PHASE_BIND = bind("phase", "string", "");
    static final String SWITCH = "name = if( /data/phase  = 'close', 'b', 'a')";
    static final String LABEL = "jr:choice-name(/data/pick, '/data/pick')";
    static final String AUDIT = "\"textAudits\":true,\"goBackRate\":0";

    static LoadedForm filtered(String nodes, String binds, String body) throws Exception {
        return survey(METADATA + nodes, METADATA_BINDS + binds, body);
    }

    static LoadedForm switching(String attributes) throws Exception {
        return filtered("<pick/><phase/>", bind("pick", "string", attributes) + PHASE_BIND,
                one("pick", SWITCH) + input("phase"));
    }

    static void silent(Submission row) {
        assertEquals(java.util.List.of(), row.formErrors());
        FormWalkerRepairSupport.clean(row);
    }

    static void lost(LostAnswer record, String answer, String... removed) {
        assertEquals(answer, record.answer());
        assertEquals(java.util.List.of(removed), record.lost());
    }
}
