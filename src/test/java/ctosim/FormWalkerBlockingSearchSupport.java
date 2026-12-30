package ctosim;

import java.nio.file.Files;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;

import static ctosim.FormWalkerAmendment21Support.*;
import static ctosim.FormWalkerLostAnswerSupport.calc;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

abstract class FormWalkerBlockingSearchSupport extends FormWalkerAmendment3SearchSupport {
    static final String STALE = "/data/pick = 'a' and /data/phase = 'close'";
    static final String ROUTE = "search('routes','matches','phase', /data/stage )";
    static final String PHASE = bind("phase", "string", MUST);

    @BeforeEach void addRoutes() throws Exception {
        Files.writeString(media.resolve("routes.csv"), resource("amendment21/routes.csv"));
    }

    static String stage(String after) {
        return calc("stage", "if(/data/phase = 'close', '" + after + "', 'old')");
    }

    static String lookup(String path, String expression) {
        return selectControl("select1", path, expression,
                "<item><label>label</label><value>code</value></item>");
    }

    static String lookup(String path) {
        return lookup(path, ROUTE);
    }

    LoadedForm withRoutes(String nodes, String binds, String controls) throws Exception {
        return attached(METADATA + nodes, METADATA_BINDS + binds, controls, "");
    }

    LoadedForm switchAtEnd(String after, String attrs, String condition) throws Exception {
        return withRoutes("<stage/><pick/><phase/><stop/>",
                stage(after) + bind("pick", "string", attrs) + PHASE + alert("stop", condition),
                lookup("pick") + input("phase") + input("stop"));
    }

    static void resolved(Submission row) {
        clearOfBlocks(row);
        noIntervention(row);
        assertEquals(List.of(), row.lostAnswers());
        assertEquals(List.of(), row.emptyChoiceLists());
    }
}
