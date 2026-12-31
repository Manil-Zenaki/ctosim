package ctosim;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerAmendment19Support.*;
import static ctosim.FormWalkerAmendment28Support.*;
import static ctosim.FormWalkerLostAnswerSupport.*;
import static ctosim.FormWalkerRepairSupport.run;
import static ctosim.FormWalkerTestSupport.*;
import static ctosim.LostAnswer.Cause.ERASED;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerAmendment28ClockTest {
    @Test void theFirstDisplayAndFinalisationEachUseTheirOwnScreenTime() throws Exception {
        var form = filtered("<before/><pick/>",
                bind("before", "string", minimum(70)) + bind("pick", "string", minimum(70)),
                input("before") + one("pick", "name = if(duration() = 70, 'café', 'd')"));
        var row = run(form, AUDIT, "\"speedViolationRate\":0");
        assertEquals(140, seconds(row));
        offered(row, "pick", "café");
        assertEquals("", value(row, "pick"));
        lost(only(row, "pick", ERASED), "café", "café");
        assertTrue(row.emptyChoiceLists().isEmpty());
        silent(row);
    }

    @Test void nowChangesWithinTheSameDayEvenWithoutAnyFieldReference() throws Exception {
        // Starts differ by whole minutes. Two 61-second answers end at second 02.
        var form = filtered("<before/><pick/>",
                bind("before", "string", minimum(61)) + bind("pick", "string", minimum(61)),
                input("before") + one("pick", "name = if(format-date-time(now(), '%S') = '01', 'a', 'b')"));
        var row = run(form, "\"start\":\"2040-02-28T08:00:00\"", "\"speedViolationRate\":0", AUDIT);
        offered(row, "pick", "a");
        lost(only(row, "pick", ERASED), "a", "a");
        assertEquals("", value(row, "pick"));
        silent(row);
    }

    @Test void todayTracksTheSimulatedDateAtDisplayAndAfterAnotherMidnight() throws Exception {
        var form = filtered("<before/><pick/>",
                bind("before", "string", minimum(86400)) + bind("pick", "string", minimum(86400)),
                input("before") + one("pick", "name = if(today() = date('2040-02-29'), 'b', 'a')"));
        var row = run(form, "\"start\":\"2040-02-28T08:00:00\",\"fieldworkDays\":1",
                "\"speedViolationRate\":0", AUDIT);
        offered(row, "pick", "b");
        lost(only(row, "pick", ERASED), "b", "b");
        assertEquals("", value(row, "pick"));
        silent(row);
    }

    @Test void allVisitsShowTheReplacementListWhenTheEnumeratorMustAnswerAgain() throws Exception {
        var form = pick(SWITCH_AT_END, REQUIRED);
        var row = run(form, AUDIT);
        assertEquals(List.of("pick", "pick"), TextAuditSupport.fields(row));
        offered(row, "pick", "b");
        lost(only(row, "pick", ERASED), "a", "a");
        assertEquals("b", value(row, "pick"));
        assertTrue(row.emptyChoiceLists().isEmpty());
        silent(row);
        sameData(run(form), row);
    }

    @Test void anEmptyReturnListReplacesEveryAuditLineAndFollowsInterviewEmpties() throws Exception {
        String filter = "name = 'a' and duration() = 0 and not(stop =  /data/phase )";
        var form = filtered("<pick/><other/><phase/>",
                bind("pick", "string", REQUIRED) + bind("other", "select", "") + PHASE_BIND,
                one("pick", filter) + many("other", "duration() < 0") + input("phase"));
        var row = run(form, AUDIT, fields(CLOSE));
        assertEquals("", value(row, "pick"));
        lost(only(row, "pick", ERASED), "a", "a");
        assertTrue(displays(row, "pick").size() >= 2);
        offered(row, "pick");
        offered(row, "other");
        var empty = row.emptyChoiceLists();
        assertEquals(List.of("other", "pick"), empty.stream().map(EmptyChoiceList::field).toList());
        assertFalse(empty.get(0).required());
        var blocked = empty.get(1);
        assertTrue(blocked.required());
        assertEquals(row.number(), blocked.submission());
        assertEquals("name = 'a' and duration() = 0 and not(stop = ${phase})", blocked.choiceFilter());
        assertEquals(Map.of("phase", "close"), blocked.references());
        assertEquals("", blocked.search());
        sameData(run(form, fields(CLOSE)), row);
    }

    @Test void aRequiredSelectWithNothingAtFirstDisplayIsRecordedWithoutAnErasure() throws Exception {
        var form = pick("random() < 0", REQUIRED);
        var row = run(form, AUDIT);
        assertEquals("", value(row, "pick"));
        assertTrue(row.lostAnswers().isEmpty());
        assertEquals(1, row.emptyChoiceLists().size());
        var empty = row.emptyChoiceLists().get(0);
        assertEquals("pick", empty.field());
        assertTrue(empty.required());
        assertEquals("random() < 0", empty.choiceFilter());
        assertEquals(Map.of(), empty.references());
        offered(row, "pick");
        silent(row);
    }

    @Test void repeatedErasureStopsWithTheFirstLossAndARequiredWarning() throws Exception {
        // Only a is offered initially, only b on each return, neither while an answer is held.
        var form = pick("random() < 1 and " + SWITCH_AT_END + " and string( /data/pick ) = ''", REQUIRED);
        var row = run(form, AUDIT);
        assertEquals("", value(row, "pick"));
        assertWarning(row, "pick", "required");
        assertTrue(displays(row, "pick").size() > 1);
        offered(row, "pick", "b");
        var record = only(row, "pick", ERASED);
        lost(record, "a", "a");
        assertEquals(Map.of("pick", "a"), record.references());
        assertTrue(row.emptyChoiceLists().isEmpty(), "check availability after clearing the answer");
    }

    @Test void differentRepeatInstancesRetainTheirOwnLastAnswerLists() throws Exception {
        var form = filtered("<row jr:template=\"\"><pick/></row>", bind("row/pick", "string", ""),
                "<repeat nodeset=\"/data/row\">" + one("row/pick", SWITCH_AT_END) + "</repeat>");
        var row = run(form, AUDIT, "\"repeats\":{\"min\":2,\"max\":2}");
        assertEquals(2, count(row, "row"));
        offered(row, "row[1]/pick", "a");
        offered(row, "row[2]/pick", "b");
        assertEquals("", value(row, "row[1]/pick"));
        assertEquals("b", value(row, "row[2]/pick"));
        var record = only(row, "pick", ERASED);
        assertTrue(record.path().contains("row[1]/"), record::path);
        lost(record, "a", "a");
        silent(row);
    }

    @Test void rankingsStillKeepTheCompleteListOfferedWhenAsked() throws Exception {
        var form = filtered("<ranking/>", bind("ranking", "select", ""),
                selectFrom("select", "ranking", "duration() = 0 and zone = 'nord'",
                        FormWalkerRankingSupport.PLUGIN));
        var row = run(form);
        FormWalkerRankingSupport.assertRanking(row, "a", "café");
        assertTrue(row.lostAnswers().isEmpty());
        silent(row);
    }
}
