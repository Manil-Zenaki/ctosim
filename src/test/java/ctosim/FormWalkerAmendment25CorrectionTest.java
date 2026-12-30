package ctosim;

import org.junit.jupiter.api.Test;

import static ctosim.FieldworkAmendment8Support.change;
import static ctosim.FieldworkAmendment8Support.oneRow;
import static ctosim.FormWalkerAmendment19Support.silent;
import static ctosim.FormWalkerLostAnswerSupport.calc;
import static ctosim.FormWalkerLostAnswerSupport.fields;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** Spec 07 Amendment 25 through spec 13's reopening entry point. */
class FormWalkerAmendment25CorrectionTest {
    private static LoadedForm editable() throws Exception {
        return form(METADATA + "<source>old</source><answer/><mirror/><elapsed/><live/>",
                METADATA_BINDS + bind("source", "string", "")
                + calc("answer", "concat('from-', /data/source)")
                + calc("mirror", "concat(/data/answer, '/', /data/source)")
                + bind("elapsed", "int", "calculate=\"duration()\"")
                + bind("live", "int", "calculate=\"duration()\" readonly=\"true()\""),
                input("source") + input("answer") + input("elapsed") + input("live"));
    }

    @Test void correctingAnInputLeavesTheKeptPrefillAloneAcrossBothFinalisations() throws Exception {
        var pair = oneRow(editable(), "", change("source", "new"));
        assertEquals("from-old/old", value(pair.original(), "mirror"));
        var s = pair.result();
        assertEquals("new", value(s, "source"));
        assertEquals("from-old", value(s, "answer"));
        assertEquals("from-old/new", value(s, "mirror"));
        assertEquals("0", value(s, "elapsed"));
        assertTrue(Integer.parseInt(value(s, "live")) >= 30);
        silent(s);
    }

    @Test void correctionDoesNotReevaluateTheExpressionThatOverrodeAPrefill() throws Exception {
        var pair = oneRow(editable(), fields("\"answer\":{\"expr\":\"concat('typed-', /data/source)\"}"),
                change("source", "new"));
        assertEquals("typed-old", value(pair.original(), "answer"));
        assertEquals("typed-old/new", value(pair.result(), "mirror"));
        silent(pair.result());
    }

    @Test void aBlankLeftByTheInterviewerSurvivesCorrectionOfItsInput() throws Exception {
        var pair = oneRow(editable(), fields("\"answer\":{\"missingRate\":1}"), change("source", "new"));
        assertEquals("", value(pair.original(), "answer"));
        assertEquals("", value(pair.result(), "answer"));
        assertEquals("/new", value(pair.result(), "mirror"));
        silent(pair.result());
    }

    @Test void anEditableCalculationCanItselfBeCorrectedAndItsReadersFollow() throws Exception {
        var pair = oneRow(editable(), "", change("answer", "corrected"));
        assertTrue(pair.plan().configWarnings().isEmpty(), pair.plan().configWarnings()::toString);
        assertEquals("from-old", value(pair.original(), "answer"));
        assertEquals("corrected", value(pair.result(), "answer"));
        assertEquals("corrected/old", value(pair.result(), "mirror"));
        silent(pair.result());
    }

    @Test void correctingADurationAnswerSurvivesTheSecondDurationRefresh() throws Exception {
        var pair = oneRow(editable(), "", change("elapsed", "9999"));
        assertEquals("0", value(pair.original(), "elapsed"));
        assertEquals("9999", value(pair.result(), "elapsed"));
        assertTrue(Integer.parseInt(value(pair.result(), "live")) >= 30);
        silent(pair.result());
    }

    @Test void aQuestionNewlyRelevantOnReopeningGetsItsFirstPrefillThen() throws Exception {
        var form = form(METADATA + "<source>old</source><answer/>",
                METADATA_BINDS + bind("source", "string", "")
                + bind("answer", "string", "relevant=\"/data/source = 'new'\" "
                        + "calculate=\"concat('from-', /data/source)\""),
                input("source") + input("answer"));
        var pair = oneRow(form, "", change("source", "new"));
        assertEquals(0, count(pair.original(), "answer"));
        assertEquals("from-new", value(pair.result(), "answer"));
        silent(pair.result());
    }

    private static LoadedForm countedRows(int initialSize) throws Exception {
        return form(METADATA + "<size>" + initialSize + "</size>"
                        + "<row jr:template=\"\"><answer/><copy/></row>",
                METADATA_BINDS + bind("size", "int", "")
                + calc("row/answer", "concat('size-', /data/size)")
                + calc("row/copy", "concat(../answer, '/', /data/size)"),
                input("size") + "<repeat nodeset=\"/data/row\" jr:count=\"/data/size\">"
                + input("row/answer") + "</repeat>");
    }

    @Test void growingARepeatOnCorrectionPrefillsOnlyTheNewInstancesFromTheNewSize() throws Exception {
        var pair = oneRow(countedRows(1), "", change("size", "3"));
        assertEquals(1, count(pair.original(), "row"));
        assertEquals("size-1", value(pair.original(), "row[1]/answer"));
        var s = pair.result();
        assertEquals(3, count(s, "row"));
        assertEquals("size-1/3", value(s, "row[1]/copy"));
        assertEquals("size-3/3", value(s, "row[2]/copy"));
        assertEquals("size-3/3", value(s, "row[3]/copy"));
        silent(s);
    }

    @Test void correctingOneCalculatedAnswerLeavesBothItsRepeatNeighboursUntouched() throws Exception {
        var pair = oneRow(countedRows(3), "",
                "{\"field\":\"answer\",\"rate\":1,\"value\":\"edited\",\"instance\":2}");
        assertEquals("size-3", value(pair.original(), "row[2]/answer"));
        var s = pair.result();
        assertEquals("size-3/3", value(s, "row[1]/copy"));
        assertEquals("edited", value(s, "row[2]/answer"));
        assertEquals("edited/3", value(s, "row[2]/copy"));
        assertEquals("size-3/3", value(s, "row[3]/copy"));
        silent(s);
    }
}
