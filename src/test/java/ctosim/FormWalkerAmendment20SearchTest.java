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

class FormWalkerAmendment20SearchTest extends FormWalkerAmendment3SearchSupport {
    private static final String CALL = "search('search','matches','name',/data/needle,'region',/data/region)";
    private static final String REPORTED = "search('search','matches','name',${needle},'region',${region})";
    private static final String CHECK = " constraint=\"not(/data/phase = 'close') or . = 'V02'\"";
    private static final String WHEN_CLOSED = "required=\"/data/phase = 'close'\"";

    // The attached CSV supplies just V03 for Alpha in region 1, and no match for Été.
    private LoadedForm withSearch(String nodes, String binds, String body) throws Exception {
        return attached(METADATA + "<region>1</region><needle/>" + nodes,
                METADATA_BINDS + bind("region", "string", "")
                        + calc("needle", "if(/data/phase = 'close', 'Été', 'Alpha')") + binds,
                body, options());
    }

    private String lookup(String... codes) {
        return selectControl("select1", "lookup", "minimal " + CALL, items(codes));
    }

    private LoadedForm beforePhase(String attributes, String... codes) throws Exception {
        return withSearch("<lookup/><phase/>", bind("lookup", "string", attributes) + PHASE_BIND,
                lookup(codes) + input("phase"));
    }

    private static void assertSearchRecord(Submission row, EmptyChoiceList record) {
        assertTrue(record.path().matches("(?:.*/)?lookup(\\[1\\])?"), record::path);
        assertEquals(new EmptyChoiceList(row.number(), "lookup", record.path(), true, "", REPORTED,
                Map.of("needle", "Été", "region", "1")), record);
        assertEquals(List.of("needle", "region"), List.copyOf(record.references().keySet()));
    }

    @Test void failedFinalConstraintWithNoMatchRecordsSearchInputsAndKeepsConstraintWarnings() throws Exception {
        var row = interview(beforePhase(WHEN_CLOSED + CHECK, "code"), CLOSE);
        assertEquals("", value(row, "lookup"));
        assertEquals(List.of(), row.lostAnswers());
        assertWarning(row, "lookup", "does not hold at the end");
        assertWarning(row, "lookup", "required");
        assertEquals(2, row.warnings().size(), row.warnings()::toString);
        assertTrue(row.formErrors().isEmpty());
        assertEquals(1, row.emptyChoiceLists().size());
        assertSearchRecord(row, row.emptyChoiceLists().get(0));
    }

    @Test void anOptionalSearchClearedForTheSameReasonDoesNotBlockFinalisation() throws Exception {
        var row = interview(beforePhase("required=\"not(/data/phase = 'close')\"" + CHECK, "code"), CLOSE);
        assertEquals("", value(row, "lookup"));
        assertWarning(row, "lookup", "does not hold at the end");
        assertTrue(row.lostAnswers().isEmpty());
        assertTrue(row.emptyChoiceLists().isEmpty());
    }

    @Test void aStaticChoiceStillOfferedButRejectedByTheConstraintIsNotAnEmptyList() throws Exception {
        var row = interview(beforePhase(REQUIRED + CHECK, "code", "9"), CLOSE);
        assertEquals("", value(row, "lookup"));
        assertWarning(row, "lookup", "does not hold at the end");
        assertTrue(row.lostAnswers().isEmpty());
        assertTrue(row.emptyChoiceLists().isEmpty());
    }

    @Test void aMultipleSearchWithNoRemainingMatchesAlsoRecordsTheBlockedQuestion() throws Exception {
        var form = withSearch("<lookup/><phase/>",
                bind("lookup", "string", REQUIRED
                        + " constraint=\"not(/data/phase = 'close') or selected(., 'V02')\"") + PHASE_BIND,
                selectControl("select", "lookup", CALL, items("code")) + input("phase"));
        var row = interview(form, CLOSE);
        assertEquals("", value(row, "lookup"));
        assertTrue(row.lostAnswers().isEmpty());
        assertEquals(1, row.emptyChoiceLists().size());
        assertSearchRecord(row, row.emptyChoiceLists().get(0));
    }

    @Test void bothKindsOfFinalLossFollowInterviewRecordsInBodyOrder() throws Exception {
        String closes = "name = 'a' and " + PHASE;
        var form = withSearch("<alpha/><lookup/><zeta/><during/><phase/><after/>",
                bind("alpha", "string", REQUIRED) + bind("lookup", "string", REQUIRED + CHECK)
                        + bind("zeta", "string", REQUIRED) + bind("during", "string", "")
                        + PHASE_BIND + bind("after", "string", REQUIRED),
                one("zeta", closes) + one("during", "name = 'missing'") + lookup("code")
                        + one("alpha", closes) + input("phase") + one("after", closes));
        var row = interview(form, CLOSE);
        var empty = row.emptyChoiceLists();
        assertEquals(List.of("during", "after", "zeta", "lookup", "alpha"),
                empty.stream().map(EmptyChoiceList::field).toList());
        assertEquals(List.of(false, true, true, true, true),
                empty.stream().map(EmptyChoiceList::required).toList());
        assertSearchRecord(row, empty.get(3));
        assertEquals(List.of("zeta", "alpha"), row.lostAnswers().stream().map(LostAnswer::field).toList());
        for (var loss : row.lostAnswers()) {
            assertEquals(LostAnswer.Cause.ERASED, loss.cause());
            lost(loss, "a", "a");
        }
    }

    @Test void aCorrectionThatBreaksTheConstraintCanBlockTheSecondFinalisation() throws Exception {
        var form = withSearch("<phase>open</phase><lookup/>",
                PHASE_BIND + bind("lookup", "string", WHEN_CLOSED + CHECK), input("phase") + lookup("code"));
        var pair = oneRow(form, "", change("phase", "close"));
        assertEquals("V03", value(pair.original(), "lookup"));
        assertTrue(pair.original().emptyChoiceLists().isEmpty());
        var edited = pair.result();
        assertEquals("close", value(edited, "phase"));
        assertEquals("", value(edited, "lookup"));
        assertTrue(edited.lostAnswers().isEmpty());
        assertEquals(1, edited.emptyChoiceLists().size());
        assertSearchRecord(edited, edited.emptyChoiceLists().get(0));
    }

    @Test void losingAllSearchMatchesOnCorrectionWithoutBreakingTheConstraintKeepsTheAnswer() throws Exception {
        var form = withSearch("<phase>open</phase><lookup/>",
                PHASE_BIND + bind("lookup", "string", REQUIRED + " constraint=\". = 'V03'\""),
                input("phase") + lookup("code"));
        var edited = oneRow(form, "", change("phase", "close")).result();
        assertEquals("Été", value(edited, "needle"));
        assertEquals("V03", value(edited, "lookup"));
        lost(only(edited, "lookup", LostAnswer.Cause.RETURN), "V03", "V03");
        assertTrue(edited.emptyChoiceLists().isEmpty());
        silent(edited);
    }

    @Test void revisitingQuestionsAfterRepairRecordsNewlyEmptyFilteredAndSearchLists() throws Exception {
        var form = withSearch("<phase>open</phase><pick/><lookup/><empty/><stop/>",
                PHASE_BIND + bind("pick", "string", REQUIRED) + bind("lookup", "string", REQUIRED + CHECK)
                        + bind("empty", "string", "") + gate("stop", "/data/phase = 'open'"),
                choice("phase", "open", "close") + one("pick", "name = 'a' and " + PHASE)
                        + lookup("code") + one("empty", "name = 'absent'") + check("stop"));
        var row = run(form, rules(rule("stop", "phase")));
        var repair = onlyChange(row);
        assertEquals("open", repair.before());
        assertEquals("close", repair.after());
        assertEquals("", value(row, "pick"));
        assertEquals("", value(row, "lookup"));
        var records = row.emptyChoiceLists();
        assertEquals(List.of("empty", "pick", "lookup"), records.stream().map(EmptyChoiceList::field).toList());
        assertTrue(records.get(1).required());
        assertEquals(Map.of("phase", "close"), records.get(1).references());
        assertSearchRecord(row, records.get(2));
        assertTrue(row.lostAnswers().isEmpty());
    }
}
