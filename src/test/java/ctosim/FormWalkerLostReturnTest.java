package ctosim;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerLostAnswerSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static ctosim.LostAnswer.Cause.ERASED;
import static ctosim.LostAnswer.Cause.PREFILLED;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerLostReturnTest {
    @Test void aChoiceHiddenByALaterAnswerIsErasedAtFinalisationWithoutWarning() throws Exception {
        Submission s = interview(closingForm(), PICK_A, CLOSE);
        assertEquals("", value(s, "pick"));
        assertEquals(2, s.answered());
        assertEquals(List.of(), s.warnings());

        LostAnswer loss = only(s, "pick", ERASED);
        assertEquals("", loss.search());
        assertEquals("a", loss.answer());
        assertEquals(List.of("a"), loss.lost());
        assertEquals("not(stop = ${phase})", loss.choiceFilter());
        assertEquals(Map.of("phase", "close"), loss.references());
        assertEquals(Map.of("stop", "close"), loss.choice());
        assertEquals(List.of(), loss.readers());
    }

    @Test void partialLossUsesStoredOrderAndOnlyTheFirstLostRowsFilterColumns() throws Exception {
        String filter = "(" + PHASE + " or tag = 'brown') and zone != 'ouest'";
        LoadedForm form = survey("<pick>b café d a</pick><phase/>",
                bind("pick", "string", "") + bind("phase", "string", ""),
                many("pick", filter) + input("phase"));
        Submission s = interview(form, CLOSE);
        assertEquals(1, s.answered(), "Kept instance default");
        assertEquals("b d", value(s, "pick"));
        LostAnswer loss = only(s, "pick", ERASED);
        assertEquals("b café d a", loss.answer());
        assertEquals(List.of("café", "a"), loss.lost());
        assertEquals(Map.of("stop", "close", "tag", "", "zone", "nord"), loss.choice());
        assertEquals("(not(stop = ${phase}) or tag = 'brown') and zone != 'ouest'", loss.choiceFilter());
    }

    @Test void aCalculatedPrefillAbsentFromTheEntireListHasNoChoiceRow() throws Exception {
        LoadedForm form = survey("<phase/><pick/>",
                bind("phase", "string", "") + calc("pick", "if(/data/phase = 'close', 'missing', '')"),
                input("phase") + one("pick", "zone = 'nord'"));
        Submission s = interview(form, CLOSE);
        assertEquals("", value(s, "pick"));
        assertEquals(List.of(), s.warnings());
        LostAnswer loss = only(s, "pick", PREFILLED);
        assertEquals("missing", loss.answer());
        assertEquals(List.of("missing"), loss.lost());
        assertEquals("zone = 'nord'", loss.choiceFilter());
        assertEquals(Map.of(), loss.choice());
        assertEquals(Map.of(), loss.references());
    }

    @Test void selfExclusionErasesTheAnswerEvenWithoutAChoiceNameReader() throws Exception {
        LoadedForm form = survey("<pick/><copy/>",
                bind("pick", "string", "") + calc("copy", "string(/data/pick)"),
                one("pick", "not(name =  current()/../pick )"));
        Submission s = interview(form, PICK_A);
        assertEquals("", value(s, "pick"));
        LostAnswer loss = only(s, "pick", ERASED);
        assertEquals("a", loss.answer());
        assertEquals("not(name = ${pick})", loss.choiceFilter());
        assertEquals(Map.of("pick", "a"), loss.references());
        assertEquals(Map.of("name", "a"), loss.choice());
        assertEquals(List.of(), loss.readers());
    }

    @Test void filterKeepsLiteralPathsAndInternalSpacesAndReferencesFollowFirstAppearance() throws Exception {
        String filter = "not(stop =  current()/../phase ) and (zone =  /data/area "
                + " or tag =  current()/../empty ) and  /data/area  != '/data/decoy'";
        LoadedForm form = survey("<area>nord</area><empty/><decoy>red</decoy><pick/><phase/>",
                bind("pick", "string", "") + bind("phase", "string", ""),
                one("pick", filter) + input("phase"));
        LostAnswer loss = only(interview(form, PICK_A, CLOSE), "pick", ERASED);
        assertEquals("not(stop = ${phase}) and (zone = ${area} or tag = ${empty})"
                + " and ${area} != '/data/decoy'", loss.choiceFilter());
        assertEquals(Map.of("phase", "close", "area", "nord", "empty", ""), loss.references());
        assertEquals(List.of("phase", "area", "empty"), List.copyOf(loss.references().keySet()));
        assertThrows(UnsupportedOperationException.class, () -> loss.references().put("area", "est"));
        assertEquals(Map.of("zone", "nord", "tag", "red", "stop", "close"), loss.choice());
    }

    @Test void filterWithNoItemColumnStillHasReferencesButNoChoiceDetails() throws Exception {
        LoadedForm form = survey("<pick/><phase/>",
                bind("pick", "string", "") + bind("phase", "string", ""),
                one("pick", "string( /data/phase ) != 'close'") + input("phase"));
        LostAnswer loss = only(interview(form, PICK_A, CLOSE), "pick", ERASED);
        assertEquals("string(${phase}) != 'close'", loss.choiceFilter());
        assertEquals(Map.of("phase", "close"), loss.references());
        assertEquals(Map.of(), loss.choice());
    }

    @Test void formOrderIncludesEveryInstanceWithLocalAndAcrossRepeatReferenceValues() throws Exception {
        LoadedForm form = survey("<row jr:template=\"\"><area/><fruit/><drink/></row><outside/><phase/>",
                calc("row/area", "if(position(..) = 1, 'nord', 'sud')")
                + bind("row/fruit", "string", "") + bind("row/drink", "string", "")
                + bind("outside", "string", "") + bind("phase", "string", ""),
                "<repeat nodeset=\"/data/row\">"
                + one("row/fruit", "zone =  current()/../area  and string( /data/phase ) != 'close'")
                + one("row/drink", PHASE) + "</repeat>"
                + one("outside", "count( /data/row/area ) = 2 and " + PHASE) + input("phase"));
        Submission s = FormWalkerRepairSupport.run(form, "\"repeats\":{\"min\":2,\"max\":2}",
                fields("\"fruit\":{\"expr\":\"if(${area} = 'nord','a','b')\"}",
                        "\"drink\":{\"value\":\"café\"}", "\"outside\":{\"value\":\"a\"}", CLOSE));
        List<LostAnswer> losses = s.lostAnswers();
        assertEquals(List.of("fruit", "drink", "fruit", "drink", "outside"),
                losses.stream().map(LostAnswer::field).toList());
        assertEquals(List.of("a", "café", "b", "café", "a"),
                losses.stream().map(LostAnswer::answer).toList());
        for (LostAnswer loss : losses) {
            assertEquals(ERASED, loss.cause());
            assertEquals(s.number(), loss.submission());
            assertEquals(List.of(loss.answer()), loss.lost());
        }
        for (int i = 0; i < 4; i++) {
            LostAnswer loss = losses.get(i);
            String step = "row[" + (1 + i / 2) + "]/" + loss.field();
            assertTrue(loss.path().endsWith(step) || loss.path().endsWith(step + "[1]"), loss::path);
        }
        assertEquals(Map.of("area", "nord", "phase", "close"), losses.get(0).references());
        assertEquals(Map.of("area", "sud", "phase", "close"), losses.get(2).references());
        assertEquals(Map.of("area", "nord sud", "phase", "close"), losses.get(4).references());
    }

    @Test void temporarilyHiddenButOfferedAgainAtTheEndIsNotALoss() throws Exception {
        LoadedForm form = survey("<pick/><phase/><restore/>",
                bind("pick", "string", "") + bind("phase", "string", "") + bind("restore", "string", ""),
                one("pick", PHASE + " or /data/restore = 'yes'") + input("phase") + input("restore"));
        Submission s = interview(form, PICK_A, CLOSE, "\"restore\":{\"value\":\"yes\"}");
        assertEquals("a", value(s, "pick"));
        assertEquals(List.of(), s.lostAnswers());
    }

    @Test void aQuestionThatBecomesIrrelevantIsExcludedFromTheFinalScan() throws Exception {
        LoadedForm form = survey("<pick/><phase/>",
                bind("pick", "string", "relevant=\"string(/data/phase) != 'close'\"")
                + bind("phase", "string", ""), one("pick", PHASE) + input("phase"));
        Submission s = interview(form, PICK_A, CLOSE);
        assertEquals(0, count(s, "pick"));
        assertEquals(List.of(), s.lostAnswers());
    }
}
