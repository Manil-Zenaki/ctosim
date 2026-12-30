package ctosim;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static ctosim.FieldworkAmendment8Support.change;
import static ctosim.FieldworkAmendment8Support.oneRow;
import static ctosim.FormWalkerAmendment19Support.*;
import static ctosim.FormWalkerLostAnswerSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static ctosim.LostAnswer.Cause.*;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerAmendment19CorrectionTest {
    private static final String OPEN = "\"phase\":{\"value\":\"open\"}";
    private static final String CORRECT = change("phase", "close");

    @Test void reopeningCombinesInterviewPrefillsWithNewErasuresInFormOrder() throws Exception {
        LoadedForm form = filtered("<pick/><defaulted>a</defaulted><phase/>",
                bind("pick", "string", "") + bind("defaulted", "string", "") + PHASE_BIND,
                one("pick", SWITCH) + one("defaulted", "name = 'b'") + input("phase"));
        var pair = oneRow(form, fields(OPEN), CORRECT);
        assertEquals("a", value(pair.original(), "pick"));
        LostAnswer prefilled = only(pair.original(), "defaulted", PREFILLED);
        lost(prefilled, "a", "a");

        Submission row = pair.result();
        assertEquals("close", value(row, "phase"));
        assertEquals("", value(row, "pick"));
        assertEquals("", value(row, "defaulted"));
        assertEquals(2, row.lostAnswers().size());
        LostAnswer first = row.lostAnswers().get(0);
        assertEquals("pick", first.field());
        assertEquals(ERASED, first.cause());
        lost(first, "a", "a");
        assertEquals(Map.of("phase", "close"), first.references());
        assertEquals(prefilled, row.lostAnswers().get(1));
        silent(row);
    }

    @Test void reopeningRevisitsARequiredQuestionAfterTheCorrectionThatInvalidatedIt() throws Exception {
        var pair = oneRow(switching(REQUIRED), AUDIT + "," + fields(OPEN), CORRECT);
        assertEquals("a", value(pair.original(), "pick"));
        Submission row = pair.result();
        assertEquals("close", value(row, "phase"));
        assertEquals("b", value(row, "pick"));
        lost(only(row, "pick", ERASED), "a", "a");
        assertEquals(List.of("pick", "phase", "phase", "pick"), TextAuditSupport.fields(row));
        assertEquals(2L, row.audit().stream().filter(e -> e.type() == AuditEvent.Type.FINALIZE).count());
        silent(row);
    }

    @Test void aSecondFinalisationErasureDisplacesTheInterviewPrefillForTheSameQuestion() throws Exception {
        LoadedForm form = filtered("<pick>d</pick><phase/>",
                bind("pick", "string", REQUIRED) + PHASE_BIND,
                one("pick", SWITCH) + input("phase"));
        var pair = oneRow(form, fields(OPEN), CORRECT);
        lost(only(pair.original(), "pick", PREFILLED), "d", "d");
        assertEquals("a", value(pair.original(), "pick"));
        assertEquals("b", value(pair.result(), "pick"));
        LostAnswer r = only(pair.result(), "pick", ERASED);
        lost(r, "a", "a");
        assertEquals(Map.of("phase", "close"), r.references());
        silent(pair.result());
    }

    @Test void aSelectFirstReachedDuringCorrectionCannotProduceAnInterviewPrefillRecord() throws Exception {
        LoadedForm form = filtered("<phase/><pick>a</pick>", PHASE_BIND
                        + bind("pick", "string", REQUIRED + " relevant=\"/data/phase = 'close'\""),
                input("phase") + one("pick", SWITCH));
        var pair = oneRow(form, fields(OPEN), CORRECT);
        assertEquals(List.of(), pair.original().lostAnswers());
        assertEquals("close", value(pair.result(), "phase"));
        assertEquals("b", value(pair.result(), "pick"));
        assertTrue(pair.result().lostAnswers().stream().noneMatch(r -> r.cause() == PREFILLED));
        silent(pair.result());
    }

    @Test void aCorrectionPrunesAMultipleWithoutRegeneratingTheStillValidSubset() throws Exception {
        LoadedForm form = filtered("<pick>a b café</pick><phase/>",
                bind("pick", "select", REQUIRED) + PHASE_BIND, many("pick", PHASE) + input("phase"));
        var pair = oneRow(form, fields(OPEN), CORRECT);
        assertEquals("a b café", value(pair.original(), "pick"));
        assertEquals("b", value(pair.result(), "pick"));
        lost(only(pair.result(), "pick", ERASED), "a b café", "a", "café");
        silent(pair.result());
    }

    @Test void aRankingIsGivenAgainInsteadOfKeepingAnIncompleteOrObsoleteOrder() throws Exception {
        String filter = "zone = if( /data/phase = 'close', 'sud', 'nord')";
        LoadedForm form = filtered("<ranking/><phase/>", bind("ranking", "select", REQUIRED) + PHASE_BIND,
                selectFrom("select", "ranking", filter, FormWalkerRankingSupport.PLUGIN) + input("phase"));
        var pair = oneRow(form, fields(OPEN), CORRECT);
        FormWalkerRankingSupport.assertRanking(pair.original(), "a", "café");
        FormWalkerRankingSupport.assertRanking(pair.result(), "b");
        assertEquals(List.of(), pair.result().lostAnswers());
        silent(pair.result());
    }

    @Test void finalisationLeavesARankingAsRankedWhenTheQuestionWasReached() throws Exception {
        LoadedForm form = filtered("<ranking/><phase/>", bind("ranking", "select", REQUIRED) + PHASE_BIND,
                selectFrom("select", "ranking", PHASE, FormWalkerRankingSupport.PLUGIN) + input("phase"));
        Submission row = interview(form, CLOSE);
        FormWalkerRankingSupport.assertRanking(row, "a", "b", "café", "d");
        assertEquals(List.of(), row.lostAnswers());
        silent(row);
    }
}
