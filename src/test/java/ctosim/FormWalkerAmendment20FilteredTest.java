package ctosim;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerAmendment19Support.*;
import static ctosim.FormWalkerLostAnswerSupport.*;
import static ctosim.FormWalkerRepairSupport.settings;
import static ctosim.FormWalkerTestSupport.*;
import static ctosim.LostAnswer.Cause.ERASED;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerAmendment20FilteredTest {
    private static final String ONLY_A = "name = 'a' and " + PHASE;
    private static final String ON_CLOSE = "required=\"/data/phase = 'close'\"";

    private static LoadedForm closing(String attributes) throws Exception {
        return filtered("<pick/><phase/>", bind("pick", "string", attributes) + PHASE_BIND,
                one("pick", ONLY_A) + input("phase"));
    }

    @Test void becomingRequiredBeforeErasureAddsAnEmptyListAlongsideTheLoss() throws Exception {
        var form = filtered("<area>nord</area><pick/><phase/>",
                bind("area", "string", "") + bind("pick", "string", ON_CLOSE) + PHASE_BIND,
                input("area") + one("pick", "zone =  /data/area  and " + PHASE + " and name = 'café'")
                        + input("phase"));
        var row = interview(form, CLOSE);

        assertEquals("", value(row, "pick"));
        var erased = only(row, "pick", ERASED);
        lost(erased, "café", "café");
        var expected = new EmptyChoiceList(17, "pick", erased.path(), true,
                "zone = ${area} and not(stop = ${phase}) and name = 'café'", "",
                Map.of("area", "nord", "phase", "close"));
        assertEquals(List.of(expected), row.emptyChoiceLists());
        var references = row.emptyChoiceLists().get(0).references();
        assertEquals(List.of("area", "phase"), List.copyOf(references.keySet()));
        assertThrows(UnsupportedOperationException.class, references::clear);
        assertThrows(UnsupportedOperationException.class, row.emptyChoiceLists()::clear);
        assertTrue(row.unsatisfiedConstraints().isEmpty());
        assertTrue(row.formErrors().isEmpty());
    }

    @Test void becomingOptionalBeforeErasureLeavesOnlyTheLoss() throws Exception {
        var row = interview(closing("required=\"not(/data/phase = 'close')\""), CLOSE);
        assertEquals("", value(row, "pick"));
        lost(only(row, "pick", ERASED), "a", "a");
        assertEquals(List.of(), row.emptyChoiceLists());
        silent(row);
    }

    @Test void aSkippedAnswerCannotBeLostEvenIfTheQuestionIsNowRequiredAndEmpty() throws Exception {
        var row = interview(closing(ON_CLOSE), CLOSE, "\"pick\":{\"missingRate\":1}");
        assertEquals("close", value(row, "phase"));
        assertEquals("", value(row, "pick"));
        assertTrue(row.lostAnswers().isEmpty());
        assertTrue(row.emptyChoiceLists().isEmpty());
    }

    @Test void losingEverySelectionProducesOneRecordForTheWholeQuestion() throws Exception {
        var form = filtered("<pick>a café</pick><phase/>", bind("pick", "string", REQUIRED) + PHASE_BIND,
                many("pick", PHASE + " and zone = 'nord'") + input("phase"));
        var row = interview(form, CLOSE);
        assertEquals("", value(row, "pick"));
        var erased = only(row, "pick", ERASED);
        lost(erased, "a café", "a", "café");
        assertEquals(List.of(new EmptyChoiceList(row.number(), "pick", erased.path(), true,
                "not(stop = ${phase}) and zone = 'nord'", "", Map.of("phase", "close"))),
                row.emptyChoiceLists());
    }

    @Test void aSurvivingSelectionPreventsAnEmptyListRecord() throws Exception {
        var form = filtered("<pick>a b</pick><phase/>", bind("pick", "string", REQUIRED) + PHASE_BIND,
                many("pick", PHASE) + input("phase"));
        var row = interview(form, CLOSE);
        assertEquals("b", value(row, "pick"));
        lost(only(row, "pick", ERASED), "a b", "a");
        assertTrue(row.emptyChoiceLists().isEmpty());
        silent(row);
    }

    @Test void aRequiredQuestionWithOneReplacementIsAnsweredAgainWithoutAnEmptyList() throws Exception {
        var row = interview(switching(REQUIRED), CLOSE);
        assertEquals("b", value(row, "pick"));
        lost(only(row, "pick", ERASED), "a", "a");
        assertTrue(row.emptyChoiceLists().isEmpty());
        silent(row);
    }

    @Test void repeatedErasureIsNotAnEmptyListWhenClearingTheAnswerRestoresTheChoice() throws Exception {
        var form = filtered("<pick/>", bind("pick", "string", REQUIRED),
                one("pick", "name = 'a' and not( /data/pick  = 'a')"));
        var row = interview(form);
        assertEquals("", value(row, "pick"));
        lost(only(row, "pick", ERASED), "a", "a");
        assertWarning(row, "pick", "required");
        assertTrue(row.emptyChoiceLists().isEmpty());
    }

    @Test void aLaterErasureCanEmptyAnEarlierListOnAnotherPassButBodyOrderWins() throws Exception {
        String dependsOnLast = "name = 'a' and (not( /data/phase  = 'close') or  /data/last  = 'a')";
        var form = filtered("<first/><last/><phase/>",
                bind("first", "string", REQUIRED) + bind("last", "string", REQUIRED) + PHASE_BIND,
                one("first", dependsOnLast) + one("last", ONLY_A) + input("phase"));
        var row = interview(form, CLOSE);
        assertEquals("", value(row, "first"));
        assertEquals("", value(row, "last"));
        assertEquals(List.of("first", "last"), row.lostAnswers().stream().map(LostAnswer::field).toList());
        var records = row.emptyChoiceLists();
        assertEquals(List.of("first", "last"), records.stream().map(EmptyChoiceList::field).toList());
        assertEquals(Map.of("phase", "close", "last", ""), records.get(0).references());
        assertEquals(Map.of("phase", "close"), records.get(1).references());
    }

    @Test void repeatInstancesHaveSeparatePathsAndDeduplicationStartsOverForEachSubmission() throws Exception {
        var form = filtered("<row jr:template=\"\"><area/><pick/></row><phase/>",
                bind("row/area", "string", "") + bind("row/pick", "string", REQUIRED) + PHASE_BIND,
                "<repeat nodeset=\"/data/row\">" + input("row/area")
                        + one("row/pick", "zone =  current()/../area  and " + ONLY_A)
                        + "</repeat>" + input("phase"));
        var walker = new FormWalker(form, settings("\"repeats\":{\"min\":2,\"max\":2}",
                fields(CLOSE, "\"area\":{\"value\":\"nord\"}")));
        var initial = walker.walk(1);
        for (var row : List.of(initial, walker.walk(2))) {
            assertEquals(2, count(row, "row"));
            assertEquals(2, row.lostAnswers().size());
            assertEquals(2, row.emptyChoiceLists().size());
            for (int i = 1; i <= 2; i++) {
                String path = "row[" + i + "]/pick";
                assertEquals("", value(row, path));
                var record = row.emptyChoiceLists().get(i - 1);
                assertTrue(record.path().endsWith(path) || record.path().endsWith(path + "[1]"), record::path);
                assertEquals(new EmptyChoiceList(row.number(), "pick", row.lostAnswers().get(i - 1).path(),
                        true, "zone = ${area} and name = 'a' and not(stop = ${phase})", "",
                        Map.of("area", "nord", "phase", "close")), record);
            }
        }
        assertEquals(initial.emptyChoiceLists(), walker.walk(1).emptyChoiceLists());
    }
}
