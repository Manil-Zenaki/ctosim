package ctosim;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static ctosim.FieldworkAmendment8Support.oneRow;
import static ctosim.FieldworkAmendment8Support.change;
import static ctosim.FormWalkerAmendment19Support.AUDIT;
import static ctosim.FormWalkerAmendment21Support.*;
import static ctosim.FormWalkerLostAnswerSupport.calc;
import static ctosim.FormWalkerLostAnswerSupport.only;
import static ctosim.FormWalkerRepairSupport.run;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerBlockingNoteContextTest extends FormWalkerBlockingSearchSupport {
    private static final String ROWS = "<size>2</size><stage/>"
            + "<row jr:template=\"\"><pick/><stop/></row><phase/>";
    private static final String ROW_BINDS = bind("size", "int", "") + stage("new")
            + bind("row/pick", "string", MUST) + PHASE;
    private static final String REPEAT = "<repeat nodeset=\"/data/row\" jr:count=\"/data/size\">";

    @Test void referenceInsideARepeatOnlyReachesTheBlockingInstance() throws Exception {
        var form = withRoutes(ROWS, ROW_BINDS + alert("row/stop", "position(..) = 2 and ../pick = 'a'"),
                REPEAT + lookup("row/pick") + input("row/stop") + "</repeat>" + input("phase"));
        var row = run(form, CLOSE_PHASE);
        assertEquals("a", value(row, "row[1]/pick"));
        assertEquals("b", value(row, "row[2]/pick"));
        path("row[1]/pick", only(row, "pick", LostAnswer.Cause.RETURN).path());
        clearOfBlocks(row);
        noIntervention(row);
    }

    @Test void referenceOutsideARepeatReachesItsInstancesInOrder() throws Exception {
        var form = withRoutes(ROWS + "<check/>",
                ROW_BINDS + alert("check", "contains(join(' ', /data/row/pick ), 'a')"),
                REPEAT + lookup("row/pick") + "</repeat>" + input("phase") + input("check"));
        var row = run(form, CLOSE_PHASE, AUDIT);
        assertEquals(List.of("row[1]/pick", "row[2]/pick", "phase", "check",
                "check", "row[1]/pick", "row[2]/pick"), TextAuditSupport.fields(row));
        assertEquals("b", value(row, "row[1]/pick"));
        assertEquals("b", value(row, "row[2]/pick"));
        resolved(row);
    }

    @Test void enclosingGroupRelevanceCanBeTheOnlyLinkToTheSearch() throws Exception {
        var form = withRoutes("<stage/><pick/><phase/><panel><stop/></panel>",
                stage("new") + bind("pick", "string", MUST) + PHASE
                + "<bind nodeset=\"/data/panel\" relevant=\"/data/pick = 'a'\"/>" + alert("panel/stop", ""),
                lookup("pick") + input("phase") + "<group ref=\"/data/panel\">" + input("panel/stop") + "</group>");
        var row = run(form, CLOSE_PHASE);
        assertEquals("b", value(row, "pick"));
        resolved(row);
    }

    @Test void enclosingRepeatRelevanceCanBeTheOnlyLinkToTheSearch() throws Exception {
        var form = withRoutes("<size>2</size><stage/><pick/><phase/><row jr:template=\"\"><stop/></row>",
                bind("size", "int", "") + stage("new") + bind("pick", "string", MUST) + PHASE
                + "<bind nodeset=\"/data/row\" relevant=\"/data/pick = 'a'\"/>" + alert("row/stop", ""),
                lookup("pick") + input("phase") + REPEAT + input("row/stop") + "</repeat>");
        var row = run(form, CLOSE_PHASE);
        assertEquals("b", value(row, "pick"));
        resolved(row);
    }

    @Test void aCorrectionThatChangesTheListCanSendTheEnumeratorBackToTheSearch() throws Exception {
        var form = withRoutes("<stage/><pick/><phase>open</phase><stop/>",
                stage("new") + bind("pick", "string", MUST) + PHASE + alert("stop", STALE),
                lookup("pick") + input("phase") + input("stop"));
        var pair = oneRow(form, AUDIT, change("phase", "close"));
        assertEquals("a", value(pair.original(), "pick"));
        resolved(pair.original());
        var row = pair.result();
        assertEquals("close", value(row, "phase"));
        assertEquals("b", value(row, "pick"));
        int reopen = row.audit().stream().map(AuditEvent::type).toList().lastIndexOf(AuditEvent.Type.REOPEN);
        assertTrue(reopen >= 0);
        assertEquals(List.of("phase", "stop", "pick"), row.audit().stream().skip(reopen + 1L)
                .filter(e -> e.type() == AuditEvent.Type.VISIT).map(AuditEvent::field).toList());
        resolved(row);
    }

    @Test void aSuccessfulFirstFinalisationIsRetainedAcrossAnUnrelatedCorrection() throws Exception {
        var form = withRoutes("<stage/><pick/><phase/><stop/><answer>old</answer>",
                stage("new") + bind("pick", "string", MUST) + PHASE + alert("stop", STALE)
                + bind("answer", "string", MUST), lookup("pick") + input("phase") + input("stop") + input("answer"));
        var pair = oneRow(form, CLOSE_PHASE + "," + AUDIT, change("answer", "new"));
        var row = pair.result();
        assertEquals("new", value(row, "answer"));
        assertEquals("b", value(row, "pick"));
        int firstEnd = row.audit().stream().map(AuditEvent::type).toList().indexOf(AuditEvent.Type.FINALIZE);
        assertTrue(firstEnd >= 0);
        assertEquals(List.of("pick", "phase", "stop", "answer", "stop", "pick"),
                row.audit().subList(0, firstEnd).stream().filter(e -> e.type() == AuditEvent.Type.VISIT)
                        .map(AuditEvent::field).toList());
        resolved(row);
    }

    @Test void aCorrectedSearchAnswerIsProtectedEvenWhenItMakesItselfUnavailable() throws Exception {
        // Both values are initially offered. Selecting b changes the list to a alone.
        var form = withRoutes("<stage/><pick>a</pick><stop/>",
                calc("stage", "if(/data/pick = 'b', 'old', 'both')") + bind("pick", "string", MUST)
                + alert("stop", "/data/pick = 'b'"), lookup("pick") + input("stop"));
        var pair = oneRow(form, "", change("pick", "b"));
        assertEquals("a", value(pair.original(), "pick"));
        resolved(pair.original());
        var row = pair.result();
        assertEquals("old", value(row, "stage"));
        assertEquals("b", value(row, "pick"));
        assertEquals(Map.of("pick", "b"), singleBlock(row, "stop").references());
        only(row, "pick", LostAnswer.Cause.RETURN);
        noIntervention(row);
    }
}
