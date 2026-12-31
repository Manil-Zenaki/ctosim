package ctosim;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static ctosim.FieldworkAmendment8Support.edit;
import static ctosim.FieldworkAmendment8Support.oneRow;
import static ctosim.FormWalkerAmendment19Support.*;
import static ctosim.FormWalkerAmendment28Support.*;
import static ctosim.FormWalkerLostAnswerSupport.*;
import static ctosim.FormWalkerRepairSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static ctosim.LostAnswer.Cause.ERASED;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerAmendment28VisitsTest {
    @Test void aPartialLossKeepsTheFullDisplayedListIncludingUnselectedChoicesInOrder() throws Exception {
        var form = filtered("<pick/><phase/>", bind("pick", "select", REQUIRED) + PHASE_BIND,
                many("pick", "random() < 1 and (duration() = 0 or zone = 'nord')") + input("phase"));
        String answers = fields("\"pick\":{\"value\":\"a café d\"}", CLOSE);
        var row = run(form, answers, AUDIT);
        assertEquals("a café", value(row, "pick"));
        lost(only(row, "pick", ERASED), "a café d", "d");
        assertEquals(1, displays(row, "pick").size());
        offered(row, "pick", "a", "b", "café", "d");
        silent(row);
        sameData(run(form, answers), row);
    }

    @Test void goingBackOverAnExpiredChoiceChangesNeitherTheAnswerNorItsDisplayedList() throws Exception {
        var form = filtered("<pick/><phase/><seen/>",
                bind("pick", "string", "") + PHASE_BIND + bind("seen", "string", ""),
                one("pick", SWITCH_AT_END) + input("phase") + input("seen"));
        String overrides = fields(CLOSE, "\"seen\":{\"expr\":\"${pick}\"}");
        var plain = new FormWalker(form, settings(overrides));
        var audited = new FormWalker(form, settings(overrides, BACK));
        boolean returned = false;
        for (int n = 1; n <= 12; n++) {
            var row = audited.walk(n);
            sameData(plain.walk(n), row);
            returned |= displays(row, "pick").size() > 1;
            offered(row, "pick", "a");
            assertEquals("a", value(row, "seen"));
            assertEquals("", value(row, "pick"));
            lost(only(row, "pick", ERASED), "a", "a");
            silent(row);
        }
        assertTrue(returned, "exercise at least one back visit");
    }

    @Test void aRepairCanUseAnOptionThatWasAbsentWhenTheQuestionBlockedTheForm() throws Exception {
        var form = filtered("<pick/><stop/>",
                bind("pick", "string", REQUIRED) + gate("stop", "/data/pick = 'a'"),
                one("pick", "random() >= 0 and " + SWITCH_AT_END) + check("stop"));
        String repairs = rules(rule("stop", "pick"));
        var row = run(form, repairs, AUDIT);
        change(row, "stop", "pick", "a", "b");
        assertEquals(List.of("pick", "stop", "pick"), TextAuditSupport.fields(row));
        offered(row, "pick", "b");
        assertTrue(row.emptyChoiceLists().isEmpty());
        assertTrue(row.lostAnswers().isEmpty());
        sameData(run(form, repairs), row);
    }

    private static LoadedForm repairFlag(String attrs) throws Exception {
        return filtered("<flag>a</flag><pick/><stop/><seen/>",
                bind("flag", "string", "") + bind("pick", "string", attrs)
                        + gate("stop", "/data/flag = 'a'") + bind("seen", "string", ""),
                choice("flag", "a", "b") + one("pick", SWITCH_AT_END) + check("stop") + input("seen"));
    }

    @Test void repairingAnotherFieldOnlyPassesTheSelectIfItsConstraintStillHolds() throws Exception {
        var form = repairFlag("");
        String repairs = rules(rule("stop", "flag"));
        String overrides = fields("\"seen\":{\"expr\":\"${pick}\"}");
        var row = run(form, repairs, overrides, AUDIT);
        change(row, "stop", "flag", "a", "b");
        assertEquals("a", value(row, "seen"), "still held after the repair");
        assertEquals("", value(row, "pick"), "erased at finalisation");
        assertEquals(1, displays(row, "pick").size());
        offered(row, "pick", "a");
        assertTrue(row.lostAnswers().isEmpty(), "a repaired block suppresses ERASED");
        sameData(run(form, repairs, overrides), row);
    }

    @Test void anInvalidatedConstraintDuringARepairRequiresANewAnswerFromTheNewList() throws Exception {
        var form = repairFlag("constraint=\". = /data/flag\"");
        var row = run(form, rules(rule("stop", "flag")), fields("\"seen\":{\"expr\":\"${pick}\"}"), AUDIT);
        change(row, "stop", "flag", "a", "b");
        assertEquals("b", value(row, "seen"));
        assertEquals("b", value(row, "pick"));
        assertEquals(2, displays(row, "pick").size());
        offered(row, "pick", "b");
        assertTrue(row.lostAnswers().isEmpty());
    }

    @Test void aDrawnCorrectionUsesTheListAfterTheFormHasReopened() throws Exception {
        // At first finalisation the elapsed time is exactly 61 s. Reopening adds at least 30 s.
        var form = pick("name = if(duration() <= 61, 'a', 'b')", minimum(61));
        String correction = edit("pick", null, 1);
        var pair = oneRow(form, AUDIT + ",\"speedViolationRate\":0", correction);
        assertEquals("a", value(pair.original(), "pick"));
        offered(pair.original(), "pick", "a");
        var row = pair.result();
        assertEquals("b", value(row, "pick"));
        assertEquals(2, displays(row, "pick").size());
        offered(row, "pick", "b");
        assertTrue(row.lostAnswers().isEmpty());
        silent(row);
        sameData(oneRow(form, "\"speedViolationRate\":0", correction).result(), row);
    }

    @Test void aCorrectionCannotChooseAValueOnlyOfferedInTheOriginalInterview() throws Exception {
        var form = pick("name = 'a' or (name = 'café' and duration() <= 61)", minimum(61));
        String config = fields(PICK_A) + ",\"speedViolationRate\":0";
        var pair = oneRow(form, config, edit("pick", "café", 1));
        assertEquals("a", value(pair.original(), "pick"));
        FieldworkAmendment8Support.unchangedExceptWarnings(pair.original(), pair.result());
        assertWarning(pair.result(), "pick", "café");
    }

    @Test void onlyTheSecondFinalisationErasesASelectPassedDuringAnotherCorrection() throws Exception {
        var form = filtered("<pick/><phase/>",
                bind("pick", "string", minimum(61)) + bind("phase", "string", minimum(61)),
                one("pick", "random() < 1 and name = 'a' and duration() <= 122 and "
                        + "not(stop =  /data/phase )") + input("phase"));
        String config = fields("\"phase\":{\"value\":\"open\"}") + ",\"speedViolationRate\":0";
        String correction = edit("phase", "close", 1);
        var pair = oneRow(form, config + "," + AUDIT, correction);
        assertEquals("a", value(pair.original(), "pick"));
        assertTrue(pair.original().lostAnswers().isEmpty());
        var row = pair.result();
        assertEquals("close", value(row, "phase"));
        assertEquals("", value(row, "pick"));
        var record = only(row, "pick", ERASED);
        lost(record, "a", "a");
        assertEquals(Map.of("phase", "close"), record.references());
        assertEquals(1, displays(row, "pick").size());
        offered(row, "pick", "a");
        silent(row);
        sameData(oneRow(form, config, correction).result(), row);
    }

    @Test void searchStillUsesTheAttachmentEvenWhenTheFilterWouldHideItsPlaceholder() throws Exception {
        var file = Path.of(getClass().getResource("/ctosim/form-walker/amendment28/search.xml").toURI());
        var form = FormLoader.load(file, file.getParent());
        var walker = new FormWalker(form, settings(AUDIT));
        assertTrue(walker.configWarnings().isEmpty());
        var row = walker.walk(1);
        assertEquals("café", value(row, "pick"));
        offered(row, "pick", "café");
        assertTrue(row.lostAnswers().isEmpty());
        assertTrue(row.emptyChoiceLists().isEmpty());
        silent(row);
    }
}
