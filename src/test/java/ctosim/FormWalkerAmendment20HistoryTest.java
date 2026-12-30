package ctosim;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static ctosim.FieldworkAmendment8Support.change;
import static ctosim.FieldworkAmendment8Support.oneRow;
import static ctosim.FormWalkerAmendment19Support.*;
import static ctosim.FormWalkerLostAnswerSupport.*;
import static ctosim.FormWalkerRepairSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerAmendment20HistoryTest {
    @Test void theFirstInterviewRecordKeepsItsPositionRequiredFlagAndBlankReference() throws Exception {
        var form = filtered("<pick/><initial/><other/><phase/>",
                bind("pick", "string", REQUIRED) + bind("initial", "string", "required=\"/data/phase = 'close'\"")
                        + bind("other", "string", REQUIRED) + PHASE_BIND,
                one("pick", "name = 'a' and " + PHASE)
                        + one("initial", "name = 'absent' and " + PHASE)
                        + one("other", "name = 'missing'") + input("phase"));
        var row = interview(form, CLOSE);
        var records = row.emptyChoiceLists();
        assertEquals(List.of("initial", "other", "pick"), records.stream().map(EmptyChoiceList::field).toList());
        assertFalse(records.get(0).required());
        assertEquals(Map.of("phase", ""), records.get(0).references());
        assertTrue(records.get(2).required());
        assertEquals(Map.of("phase", "close"), records.get(2).references());
        lost(only(row, "pick", LostAnswer.Cause.ERASED), "a", "a");
    }

    @Test void reopeningPreservesEarlierSnapshotsAndAddsTheNewlyBlockedQuestionOnce() throws Exception {
        var form = filtered("<first/><second/><initial/><phase/>",
                bind("first", "string", REQUIRED) + bind("second", "string", REQUIRED)
                        + bind("initial", "string", "") + PHASE_BIND,
                one("first", "name = 'a' and not( /data/phase  = 'close' or  /data/phase  = 'later')")
                        + one("second", "name = 'b' and " + PHASE)
                        + one("initial", "name = 'missing' and " + PHASE) + input("phase"));
        var pair = oneRow(form, fields(CLOSE), change("phase", "later"));
        var before = pair.original();
        assertEquals("b", value(before, "second"));
        assertEquals(List.of("initial", "first"), before.emptyChoiceLists().stream()
                .map(EmptyChoiceList::field).toList());
        var edited = pair.result();
        assertEquals("later", value(edited, "phase"));
        assertEquals("", value(edited, "first"));
        assertEquals("", value(edited, "second"));
        var records = edited.emptyChoiceLists();
        assertEquals(List.of("initial", "first", "second"), records.stream().map(EmptyChoiceList::field).toList());
        assertEquals(before.emptyChoiceLists(), records.subList(0, 2));
        assertEquals(List.of("", "close", "later"),
                records.stream().map(r -> r.references().get("phase")).toList());
        assertEquals(List.of("first", "second"), edited.lostAnswers().stream().map(LostAnswer::field).toList());
        assertTrue(edited.lostAnswers().stream().allMatch(r -> r.cause() == LostAnswer.Cause.ERASED));
    }

    @Test void aCompletedRepairDoesNotHideANewLossAtFinalisation() throws Exception {
        var form = filtered("<mode>bad</mode><stop/><pick/><phase/>",
                bind("mode", "string", "") + gate("stop", "/data/mode = 'bad'")
                        + bind("pick", "string", REQUIRED) + PHASE_BIND,
                choice("mode", "bad", "good") + check("stop")
                        + one("pick", "name = 'a' and " + PHASE) + input("phase"));
        var row = run(form, fields(CLOSE), rules(rule("stop", "mode")));
        assertEquals("good", onlyChange(row).after());
        assertEquals("", value(row, "pick"));
        assertTrue(row.lostAnswers().isEmpty(), "Amendment 19 excludes ERASED after repair");
        assertEquals(1, row.emptyChoiceLists().size());
        var record = row.emptyChoiceLists().get(0);
        assertEquals("pick", record.field());
        assertTrue(record.required());
        assertEquals(Map.of("phase", "close"), record.references());
    }
}
