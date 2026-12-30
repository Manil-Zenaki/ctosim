package ctosim;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerAmendment19Support.*;
import static ctosim.FormWalkerLostAnswerSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static ctosim.LostAnswer.Cause.*;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerAmendment19PrefilledTest {
    private static final String SOUTH = "zone = 'sud'";

    private static LoadedForm preset(String answer, String attrs, String filter) throws Exception {
        return filtered("<pick>" + answer + "</pick>", bind("pick", "string", attrs),
                one("pick", filter));
    }

    @Test void anUnavailableOptionalDefaultStaysBlankEvenWithZeroMissingRate() throws Exception {
        Submission row = interview(preset("a", "", SOUTH));
        assertEquals("", value(row, "pick"));
        assertEquals(0, row.answered());
        LostAnswer r = only(row, "pick", PREFILLED);
        lost(r, "a", "a");
        assertEquals(SOUTH, r.choiceFilter());
        assertEquals("", r.search());
        assertEquals(Map.of("zone", "nord"), r.choice());
        assertEquals(Map.of(), r.references());
        assertEquals(List.of(), r.readers());
        silent(row);
    }

    @Test void anUnknownValueHasNoChoiceRowAndARequiredQuestionGetsAnOrdinaryAnswer() throws Exception {
        Submission row = interview(preset("unknown", REQUIRED, SOUTH));
        assertEquals("b", value(row, "pick"));
        assertEquals(1, row.answered());
        LostAnswer r = only(row, "pick", PREFILLED);
        lost(r, "unknown", "unknown");
        assertEquals(Map.of(), r.choice());
        silent(row);
    }

    @Test void offeredValuesOfAMultipleAreKeptEvenWhenAnotherIsRemoved() throws Exception {
        LoadedForm form = filtered("<pick>a b café d</pick>", bind("pick", "select", REQUIRED),
                many("pick", "not(zone = 'nord')"));
        Submission row = interview(form);
        assertEquals("b d", value(row, "pick"));
        assertEquals(0, row.answered());
        LostAnswer r = only(row, "pick", PREFILLED);
        lost(r, "a b café d", "a", "café");
        assertEquals(Map.of("zone", "nord"), r.choice());
        silent(row);
    }

    @Test void anEntirelyOfferedMultipleIsNotRegeneratedOrCounted() throws Exception {
        LoadedForm form = filtered("<pick>a café</pick>", bind("pick", "select", REQUIRED),
                many("pick", "zone = 'nord'"));
        Submission row = interview(form);
        assertEquals("a café", value(row, "pick"));
        assertEquals(0, row.answered());
        assertEquals(List.of(), row.lostAnswers());
        silent(row);
    }

    @Test void anOverrideStillReplacesTheSurvivorsOfAPartialPrefill() throws Exception {
        LoadedForm form = filtered("<pick>a b</pick>", bind("pick", "select", ""),
                many("pick", "not(zone = 'nord')"));
        Submission row = interview(form, "\"pick\":{\"value\":\"d\"}");
        assertEquals("d", value(row, "pick"));
        lost(only(row, "pick", PREFILLED), "a b", "a");
        silent(row);
    }

    @Test void allLostMultipleDefaultsUseTheOrdinaryRequiredRuleAndAnOptionalStaysEmpty() throws Exception {
        LoadedForm form = filtered("<optional>a café</optional><needed>a café</needed>",
                bind("optional", "select", "") + bind("needed", "select", REQUIRED),
                many("optional", SOUTH) + many("needed", SOUTH));
        Submission row = interview(form);
        assertEquals("", value(row, "optional"));
        assertEquals("b", value(row, "needed"));
        assertEquals(1, row.answered());
        assertEquals(List.of("optional", "needed"), row.lostAnswers().stream().map(LostAnswer::field).toList());
        for (LostAnswer r : row.lostAnswers()) {
            assertEquals(PREFILLED, r.cause());
            lost(r, "a café", "a", "café");
        }
        silent(row);
    }

    @Test void aFixedOverrideAppliesAfterAllPreselectedValuesDisappearWhetherRequiredOrNot() throws Exception {
        for (String attrs : List.of("", REQUIRED)) {
            Submission row = interview(preset("a", attrs, "not(zone = 'nord')"),
                    "\"pick\":{\"value\":\"d\"}");
            assertEquals("d", value(row, "pick"));
            lost(only(row, "pick", PREFILLED), "a", "a");
            silent(row);
        }
    }

    @Test void aCalculatedValueIsCheckedAgainstTheListAtTheTimeOfTheVisit() throws Exception {
        LoadedForm form = filtered("<phase/><pick/>", PHASE_BIND + calc("pick", "'café'"),
                input("phase") + one("pick", PHASE + " and not(tag = 'blue')"));
        Submission row = interview(form, CLOSE);
        assertEquals("", value(row, "pick"));
        LostAnswer r = only(row, "pick", PREFILLED);
        lost(r, "café", "café");
        assertEquals(Map.of("phase", "close"), r.references());
        assertEquals(Map.of("stop", "close", "tag", ""), r.choice());
        silent(row);
    }

    @Test void aSetvalueActionIsCheckedLikeADefault() throws Exception {
        String trigger = """
                <input ref="/data/phase"><label>Stage</label>
                  <setvalue event="xforms-value-changed" ref="/data/pick" value="'a'"/>
                </input>
                """;
        LoadedForm form = filtered("<phase/><pick/>", PHASE_BIND + bind("pick", "string", REQUIRED),
                trigger + one("pick", SWITCH));
        Submission row = interview(form, CLOSE);
        assertEquals("b", value(row, "pick"));
        LostAnswer r = only(row, "pick", PREFILLED);
        lost(r, "a", "a");
        assertEquals(Map.of("phase", "close"), r.references());
        silent(row);
    }

    @Test void aPrefillRecordUsesVisitTimeEvenWhenTheFilterLaterOffersTheRemovedChoice() throws Exception {
        LoadedForm form = filtered("<pick>b</pick><phase/>",
                bind("pick", "string", "") + PHASE_BIND, one("pick", SWITCH) + input("phase"));
        Submission row = interview(form, CLOSE);
        assertEquals("", value(row, "pick"));
        LostAnswer r = only(row, "pick", PREFILLED);
        lost(r, "b", "b");
        assertEquals(Map.of("phase", ""), r.references());
        silent(row);
    }

    @Test void anEmptyListDoesNotHideTheRemovalOfAnOptionalDefault() throws Exception {
        Submission row = interview(preset("a", "", "zone = 'absent'"));
        assertEquals("", value(row, "pick"));
        lost(only(row, "pick", PREFILLED), "a", "a");
        assertEquals(List.of("pick"), row.emptyChoiceLists().stream().map(EmptyChoiceList::field).toList());
        silent(row);
    }

    @Test void ordinarySelectsWithoutAFilterAreOutsideThePrefillRule() throws Exception {
        Submission row = interview(preset("unknown", "", ""));
        assertEquals("unknown", value(row, "pick"));
        assertEquals(List.of(), row.lostAnswers());
        silent(row);
    }
}
