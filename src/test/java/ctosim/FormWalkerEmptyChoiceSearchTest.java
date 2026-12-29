package ctosim;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerEmptyChoiceListTest.onlyEmpty;
import static ctosim.FormWalkerLostAnswerSupport.selectFrom;
import static ctosim.FormWalkerRepairSupport.choice;
import static ctosim.FormWalkerRepairSupport.run;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** Spec 07, Amendment 18. Count the choices left after placeholder replacement. */
class FormWalkerEmptyChoiceSearchTest extends FormWalkerAmendment3SearchSupport {
    private static final String NO_MATCH = "search('search', 'matches', 'name', 'absent')";

    @Test void noMatchRecordsOnlyTheCallAndPreservesQuotedLiteralsAndSpacing() throws Exception {
        String call = "search('search',  'matches', 'name,alias', '/data/decoy')";
        LoadedForm form = attached("<decoy>Alpha</decoy><pick/>", bind("pick", "string", ""),
                selectControl("select", "pick", "minimal " + call + " quick", items("code")), "");
        Submission s = run(form);
        EmptyChoiceList record = onlyEmpty(s, "pick");
        assertEquals(call, record.search());
        assertEquals("", record.choiceFilter());
        assertEquals(Map.of(), record.references());
        assertFalse(record.required());
        assertEquals("", value(s, "pick"));
        assertEquals(0, s.answered());
        assertEquals(List.of(), s.warnings());
    }

    @Test void headerOnlyFileOffersNothingAndGivesNoWarning() throws Exception {
        String call = "search('header-only.csv')";
        Submission s = run(search("select1", call, "code"));
        assertEquals(call, onlyEmpty(s, "answer").search());
        assertEquals(List.of(), s.warnings());
    }

    @Test void aMatchingRowWithAnEmptyValueOffersNothing() throws Exception {
        String call = "search('search', 'matches', 'alias', 'empty')";
        Submission s = run(search("select1", call, "code"));
        assertEquals(call, onlyEmpty(s, "answer").search());
        assertEquals(List.of(), s.warnings());
    }

    @Test void searchSnapshotsTheStillBlankFieldEvenWhenItsLaterValueMatches() throws Exception {
        String call = "search('search','matches','name', /data/term )";
        LoadedForm form = attached("<pick/><term/>",
                bind("pick", "string", "required=\"true()\"") + bind("term", "string", ""),
                selectControl("select1", "pick", call, items("code")) + choice("term", "Alpha"), "");
        Submission s = run(form);
        assertEquals("Alpha", value(s, "term"));
        EmptyChoiceList record = onlyEmpty(s, "pick");
        assertTrue(record.required());
        assertEquals("search('search','matches','name',${term})", record.search());
        assertEquals(Map.of("term", ""), record.references());
    }

    @Test void sixArgumentSearchMergesFilterReferencesFirstWithoutMovingSharedKeys() throws Exception {
        // The placeholder passes the filter. Alpha occurs only in region 1.
        String filter = "tag =  current()/../term  and zone =  /data/district ";
        String call = "search( /data/source , 'matches', 'name',  ../term ,  /data/column ,  /data/region )";
        LoadedForm form = attached("""
                <region>2</region><source>search</source><column>region</column>
                <district>1</district><term>Alpha</term><pick/>
                """, bind("pick", "string", ""),
                selectFrom("select1", "pick", filter, "minimal " + call),
                resource("amendment18/placeholder.xml"));
        Submission s = run(form);
        EmptyChoiceList record = onlyEmpty(s, "pick");
        assertEquals("tag = ${term} and zone = ${district}", record.choiceFilter());
        assertEquals("search(${source}, 'matches', 'name', ${term}, ${column}, ${region})",
                record.search());
        assertEquals(List.of("term", "district", "source", "column", "region"),
                List.copyOf(record.references().keySet()));
        assertEquals(Map.of("term", "Alpha", "district", "1", "source", "search",
                "column", "region", "region", "2"), record.references());
        assertThrows(UnsupportedOperationException.class, () -> record.references().remove("source"));
        assertEquals(List.of(), s.warnings());
    }

    @Test void matchingSearchSuppliesAChoiceEvenWhenTheFilterRejectsThePlaceholder() throws Exception {
        String call = "search('search', 'matches', 'name', 'beta')";
        LoadedForm form = attached("<pick/>", bind("pick", "string", ""),
                selectFrom("select1", "pick", "zone = 'absent'", call),
                resource("amendment18/placeholder.xml"));
        Submission s = run(form);
        assertEquals("V02", value(s, "pick"));
        assertEquals(List.of(), s.emptyChoiceLists());
    }

    @Test void staticChoiceSurvivesAnEmptySearch() throws Exception {
        Submission s = run(search("select1", NO_MATCH, "code", "42"));
        assertEquals("42", value(s, "answer"));
        assertEquals(List.of(), s.emptyChoiceLists());
        assertEquals(List.of(), s.warnings());
    }

    @Test void numericOnlyListHasNoPlaceholderAndRemainsAnOrdinarySelect() throws Exception {
        Submission s = run(search("select1", NO_MATCH, "7"));
        assertEquals("7", value(s, "answer"));
        assertEquals(List.of(), s.emptyChoiceLists());
        EmptyChoiceList extra = new EmptyChoiceList(17, "answer", "/data/answer", false, "", "", Map.of());
        assertThrows(UnsupportedOperationException.class, () -> s.emptyChoiceLists().add(extra));
    }

    @Test void searchesAndFilteredSelectsShareOneEncounterOrder() throws Exception {
        String last = "search('search', 'matches', 'name', 'a)b')";
        String filter = "zone = 'west'";
        LoadedForm form = attached("<zulu/><middle/><alpha/>",
                bind("alpha", "string", "") + bind("middle", "string", "") + bind("zulu", "string", ""),
                selectControl("select1", "zulu", NO_MATCH, items("code"))
                        + selectFrom("select", "middle", filter, "minimal")
                        + selectControl("select", "alpha", last + " minimal", items("code")),
                resource("amendment17/options.xml"));
        Submission s = run(form);
        List<EmptyChoiceList> records = s.emptyChoiceLists();
        assertEquals(List.of("zulu", "middle", "alpha"), records.stream().map(EmptyChoiceList::field).toList());
        assertEquals(List.of(NO_MATCH, "", last), records.stream().map(EmptyChoiceList::search).toList());
        assertEquals(List.of("", filter, ""), records.stream().map(EmptyChoiceList::choiceFilter).toList());
        assertEquals(List.of(), s.warnings());
    }

    @Test void missingFilePreservesItsWarningAndOnlyListsWithoutFallbackAreRecorded() throws Exception {
        String call = "search('absent')";
        LoadedForm form = attached("<plain/><fallback/>",
                bind("plain", "string", "") + bind("fallback", "string", ""),
                selectControl("select1", "plain", call, items("code"))
                        + selectControl("select", "fallback", call, items("43", "code")), "");
        Submission s = run(form);
        assertEquals(call, onlyEmpty(s, "plain").search());
        assertEquals("43", value(s, "fallback"));
        assertEquals(2, s.warnings().size(), s.warnings()::toString);
        assertWarning(s, "submission 17:", "plain", "absent.csv");
        assertWarning(s, "submission 17:", "fallback", "absent.csv");
    }

    @Test void missingValueColumnKeepsTheExistingSearchWarning() throws Exception {
        String call = "search('search')";
        Submission s = run(search("select", call, "unknown_column"));
        assertEquals(call, onlyEmpty(s, "answer").search());
        assertEquals(1, s.warnings().size(), s.warnings()::toString);
        assertWarning(s, "submission 17:", "answer");
    }

    @Test void unsupportedSearchTypeLeavesNoChoicesAndPreservesTheCall() throws Exception {
        String call = "search('search', 'unknown', 'name', 'Alpha')";
        Submission s = run(search("select1", call, "code"));
        assertEquals(call, onlyEmpty(s, "answer").search());
        assertEquals(1, s.warnings().size(), s.warnings()::toString);
        assertWarning(s, "submission 17:", "answer");
    }
}
