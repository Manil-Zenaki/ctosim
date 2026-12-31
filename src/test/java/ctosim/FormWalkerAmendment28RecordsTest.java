package ctosim;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerAmendment19Support.*;
import static ctosim.FormWalkerLostAnswerSupport.*;
import static ctosim.FormWalkerRepairSupport.run;
import static ctosim.FormWalkerRepairSupport.settings;
import static ctosim.FormWalkerTestSupport.*;
import static ctosim.LostAnswer.Cause.*;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerAmendment28RecordsTest {
    // A real call on every candidate, with predictable membership for record assertions.
    private static final String NORTH = "random() < 1 and zone = 'nord'";

    @Test void aPartialPrefillLosesOnlyUnavailableCodesInTheirOriginalOrder() throws Exception {
        var form = filtered("<pick>a b café d</pick><phase/>", bind("pick", "select", REQUIRED) + PHASE_BIND,
                many("pick", NORTH + " and not( /data/phase  = 'later')") + input("phase"));
        var row = interview(form, CLOSE);
        assertEquals("a café", value(row, "pick"));
        var record = only(row, "pick", PREFILLED);
        lost(record, "a b café d", "b", "d");
        assertEquals(NORTH + " and not(${phase} = 'later')", record.choiceFilter());
        assertEquals(Map.of("phase", ""), record.references());
        assertEquals(Map.of("zone", "sud"), record.choice());
        assertEquals(List.of(), record.readers());
        assertEquals("", record.search());
        assertTrue(row.emptyChoiceLists().isEmpty());
        silent(row);
    }

    private static LoadedForm defaultBanana(String attrs) throws Exception {
        return filtered("<pick>b</pick><phase/>", bind("pick", "string", attrs) + PHASE_BIND,
                one("pick", "random() >= 0 and name = 'café'") + input("phase"));
    }

    @Test void losingTheWholeOptionalPrefillDoesNotCauseAnOrdinaryDraw() throws Exception {
        var row = run(defaultBanana(""));
        assertEquals("", value(row, "pick"));
        lost(only(row, "pick", PREFILLED), "b", "b");
        assertTrue(row.emptyChoiceLists().isEmpty(), "Coffee was available");
        silent(row);
    }

    @Test void losingTheWholeRequiredPrefillCausesANewAnswerFromTheOfferedList() throws Exception {
        var row = run(defaultBanana(REQUIRED));
        assertEquals("café", value(row, "pick"));
        lost(only(row, "pick", PREFILLED), "b", "b");
        silent(row);
    }

    @Test void anOverrideStillAppliesAfterAnOptionalPrefillWasRemoved() throws Exception {
        var row = interview(defaultBanana(""), "\"pick\":{\"value\":\"café\"}");
        assertEquals("café", value(row, "pick"));
        lost(only(row, "pick", PREFILLED), "b", "b");
        silent(row);
    }

    @Test void anEntirelyOfferedPrefillIsKeptWithoutARecordOrAnExtraAnswer() throws Exception {
        var form = filtered("<pick>café</pick><phase/>", bind("pick", "string", "") + PHASE_BIND,
                one("pick", NORTH) + input("phase"));
        var row = run(form);
        assertEquals("café", value(row, "pick"));
        assertTrue(row.lostAnswers().isEmpty());
        assertEquals(1, row.answered());
        silent(row);
    }

    @Test void anEmptyFilterRecordsBothTheRejectedDefaultAndTheEmptyList() throws Exception {
        var form = filtered("<pick>a</pick><phase/>", bind("pick", "string", "") + PHASE_BIND,
                one("pick", "random() >= 1") + input("phase"));
        var row = run(form);
        assertEquals("", value(row, "pick"));
        lost(only(row, "pick", PREFILLED), "a", "a");
        assertEquals(List.of("pick"), row.emptyChoiceLists().stream().map(EmptyChoiceList::field).toList());
        silent(row);
    }

    @Test void finalErasureTakesPriorityOverPrefillLossAndKeepsTheRemainingSelection() throws Exception {
        var form = filtered("<pick>a b café d</pick><phase/>", bind("pick", "select", REQUIRED) + PHASE_BIND,
                many("pick", "random() < 1 and zone != 'est' and not(stop =  /data/phase )")
                        + input("phase"));
        var row = run(form, fields(CLOSE), AUDIT);
        assertEquals("b", value(row, "pick"));
        var record = only(row, "pick", ERASED);
        lost(record, "a b café", "a", "café");
        assertEquals("random() < 1 and zone != 'est' and not(stop = ${phase})", record.choiceFilter());
        assertEquals(Map.of("phase", "close"), record.references());
        assertEquals(Map.of("zone", "nord", "stop", "close"), record.choice());
        assertEquals("", record.search());
        assertEquals(1, FormWalkerAmendment28Support.displays(row, "pick").size());
        silent(row);
    }

    @Test void finalisationUsesTheHeldAnswerAndReportsTheReaderWithoutPrematureErasure() throws Exception {
        var form = filtered("<pick/><phase/><caption/><seen/>",
                bind("pick", "string", "") + PHASE_BIND + calc("caption", LABEL) + bind("seen", "string", ""),
                one("pick", "random() < 1 and name = 'a' and not(stop =  /data/phase )")
                        + input("phase") + input("seen"));
        var row = interview(form, CLOSE, "\"seen\":{\"expr\":\"${caption}\"}");
        assertEquals("Apple", value(row, "seen"));
        assertEquals("", value(row, "pick"));
        var record = only(row, "pick", ERASED);
        lost(record, "a", "a");
        assertEquals(Map.of("phase", "close"), record.references());
        assertEquals(List.of("caption"), record.readers());
        silent(row);
    }

    @Test void aRandomFilterNeverReportsOrderEvenWithAnActualChoiceNameReader() throws Exception {
        // Before mirror catches up, holding a would exclude a. At finalisation it is offered.
        var form = filtered("<pick/><mirror/><caption/>",
                bind("pick", "string", "") + calc("mirror", "/data/pick") + calc("caption", LABEL),
                one("pick", "random() < 1 and name = 'a' and "
                        + "(string( /data/pick ) = '' or  /data/mirror  = 'a')"));
        var row = run(form);
        assertEquals("a", value(row, "pick"));
        assertEquals("Apple", value(row, "caption"));
        assertEquals(List.of(), row.lostAnswers());
        silent(row);
    }

    @Test void onlyDirectRandomCallsWarnOncePerQuestionAfterOtherWarningsInBodyOrder() throws Exception {
        var form = filtered("<alpha/><zulu/><timed/><indirect/><literal/><coin/><identifier/>",
                bind("alpha", "select", "") + bind("zulu", "string", "") + bind("timed", "string", "")
                        + bind("indirect", "string", "") + bind("literal", "string", "")
                        + calc("coin", "once(random())") + bind("identifier", "string", ""),
                one("zulu", "random() < 1 and random() >= 0")
                        + one("timed", "duration() >= 0") + one("indirect", " /data/coin  < 1")
                        + one("literal", "name != 'random()'") + one("identifier", "string-length(uuid()) = 36")
                        + many("alpha", "name = if(random() < 0.5, 'a', 'b')"));
        var walker = new FormWalker(form, settings(fields("\"unknownField\":{\"value\":\"x\"}")));
        var warnings = walker.configWarnings();
        assertEquals(3, warnings.size(), warnings::toString);
        assertTrue(warnings.get(0).contains("unknownField"));
        erasureWarning(warnings.get(1), "zulu");
        erasureWarning(warnings.get(2), "alpha");
    }

    private static void erasureWarning(String warning, String field) {
        String text = warning.toLowerCase(Locale.ROOT);
        assertTrue(text.contains(field) && text.contains("random()"), warning);
        assertTrue(text.matches(".*(eras|remov|lost|lose|clear|drop|delet).*"), warning);
        assertTrue(text.matches(".*(finali[sz]|the end|end of|submit|submission).*"), warning);
        assertFalse(text.matches(".*(not checked|not be checked|unchecked|never checked).*"), warning);
    }
}
