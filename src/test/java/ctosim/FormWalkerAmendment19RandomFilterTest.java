package ctosim;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerAmendment19Support.*;
import static ctosim.FormWalkerAmendment28Support.assertErasureWarning;
import static ctosim.FormWalkerLostAnswerSupport.*;
import static ctosim.FormWalkerRepairSupport.settings;
import static ctosim.FormWalkerTestSupport.*;
import static ctosim.LostAnswer.Cause.*;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerAmendment19RandomFilterTest {
    // The random predicates are tautologies for all draws. Only phase changes the offer.
    private static final String RANDOM = PHASE + " and random() >= 0";

    @Test void configWarningsComeLastInBodyOrderOncePerQuestionEvenIfNeverVisited() throws Exception {
        LoadedForm form = filtered("<alpha/><zulu/><phase/>",
                bind("alpha", "string", "relevant=\"false()\"") + bind("zulu", "select", "") + PHASE_BIND,
                many("zulu", RANDOM + " and random() >= 0") + input("phase") + one("alpha", RANDOM));
        FormWalker walker = new FormWalker(form, settings(fields("\"absent\":{\"value\":\"x\"}", CLOSE)));
        List<String> warnings = walker.configWarnings();
        assertEquals(3, warnings.size(), warnings::toString);
        assertTrue(warnings.get(0).contains("absent"));
        assertErasureWarning(warnings.get(1), "zulu");
        assertErasureWarning(warnings.get(2), "alpha");
        assertThrows(UnsupportedOperationException.class, warnings::clear);
        silent(walker.walk(1));
        silent(walker.walk(2));
        assertEquals(3, walker.configWarnings().size());
    }

    @Test void finalisationReasksTheRequiredSelectAndKeepsOnlyOfferedMultipleValues() throws Exception {
        LoadedForm form = filtered("<pick/><bag/><phase/>",
                bind("pick", "string", REQUIRED) + bind("bag", "select", "") + PHASE_BIND,
                one("pick", SWITCH + " and random() >= 0") + many("bag", RANDOM) + input("phase"));
        var config = settings(fields("\"bag\":{\"value\":\"a b café\"}", CLOSE));
        var walker = new FormWalker(form, config);
        Submission row = walker.walk(17);
        assertEquals("b", value(row, "pick"));
        assertEquals("b", value(row, "bag"));
        var records = row.lostAnswers();
        assertEquals(List.of("pick", "bag"), records.stream().map(LostAnswer::field).toList());
        for (var record : records) {
            assertEquals(ERASED, record.cause());
            assertEquals(Map.of("phase", "close"), record.references());
        }
        lost(records.get(0), "a", "a");
        lost(records.get(1), "a b café", "a", "café");
        silent(row);
        walker.walk(3);
        assertSameSubmission(row, new FormWalker(form, config).walk(17));
        assertSameSubmission(row, walker.walk(17));
    }

    @Test void randomTextInAStringLiteralDoesNotExemptARealFilter() throws Exception {
        LoadedForm form = filtered("<pick/><phase/>", bind("pick", "string", "") + PHASE_BIND,
                one("pick", PHASE + " and not(tag = 'random()')") + input("phase"));
        FormWalker walker = new FormWalker(form, settings(fields(PICK_A, CLOSE)));
        assertEquals(List.of(), walker.configWarnings());
        Submission row = walker.walk(17);
        assertEquals("", value(row, "pick"));
        LostAnswer r = only(row, "pick", ERASED);
        lost(r, "a", "a");
        assertEquals(Map.of("phase", "close"), r.references());
        silent(row);
    }

    @Test void aRandomFilterRemovesAnUnavailableDefaultAndRecordsThePrefillLoss() throws Exception {
        LoadedForm form = filtered("<pick>a</pick>",
                bind("pick", "string", ""), one("pick", "name = 'b' and random() >= 0"));
        Submission row = interview(form);
        assertEquals("", value(row, "pick"));
        lost(only(row, "pick", PREFILLED), "a", "a");
        silent(row);
    }
}
