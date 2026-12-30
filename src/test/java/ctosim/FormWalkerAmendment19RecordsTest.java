package ctosim;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerAmendment19Support.*;
import static ctosim.FormWalkerLostAnswerSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static ctosim.LostAnswer.Cause.*;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerAmendment19RecordsTest {
    @Test void tenArgumentConstructorDefaultsToAnEmptySearchCall() {
        var legacy = new LostAnswer(3, "pick", "pick", ERASED, "a b", List.of("a"),
                "zone = ${place}", Map.of("place", "sud"), Map.of("zone", "nord"), List.of("title"));
        var current = new LostAnswer(3, "pick", "pick", ERASED, "a b", List.of("a"),
                "zone = ${place}", Map.of("place", "sud"), Map.of("zone", "nord"), List.of("title"), "");
        assertEquals(current, legacy);
        assertEquals("", legacy.search());
    }

    // With pick set and echo still empty, the item is briefly unavailable.
    // The reader is deliberately before echo in the primary instance.
    private static final String TRANSIENT =
            "name = 'a' and ( /data/pick = '' or  /data/echo =  /data/pick )";

    private static LoadedForm transientFilter(String initial) throws Exception {
        return filtered("<pick>" + initial + "</pick><title/><echo/><phase/>",
                bind("pick", "string", REQUIRED) + calc("title", LABEL)
                        + calc("echo", "string(/data/pick)") + PHASE_BIND,
                one("pick", TRANSIENT) + input("phase"));
    }

    @Test void theRiskFromCalculationOrderIsRecordedEvenWhenTheReaderRanFirst() throws Exception {
        Submission row = interview(transientFilter(""), CLOSE);
        assertEquals("a", value(row, "pick"));
        assertEquals("Apple", value(row, "title"));
        LostAnswer r = only(row, "pick", ORDER);
        lost(r, "a", "a");
        assertEquals(Map.of("pick", "a", "echo", ""), r.references());
        assertEquals(List.of("pick", "echo"), List.copyOf(r.references().keySet()));
        assertEquals(List.of("title"), r.readers());
        assertEquals(Map.of("name", "a"), r.choice());
        assertEquals("", r.search());
        silent(row);
    }

    @Test void removalOfAPrefillTakesPriorityOverTheReplacementAnswersOrderRisk() throws Exception {
        Submission row = interview(transientFilter("b"), CLOSE);
        assertEquals("a", value(row, "pick"));
        LostAnswer r = only(row, "pick", PREFILLED);
        lost(r, "b", "b");
        assertEquals(Map.of("pick", "b", "echo", "b"), r.references());
        assertEquals(List.of("title"), r.readers());
        silent(row);
    }

    @Test void finalErasureOutranksOrderAndUsesTheHeldValueAndFinalComputedFields() throws Exception {
        String filter = TRANSIENT + " and " + PHASE;
        LoadedForm form = filtered("<pick/><title/><echo/><phase/>",
                bind("pick", "string", "") + calc("title", LABEL)
                        + calc("echo", "string(/data/pick)") + PHASE_BIND,
                one("pick", filter) + input("phase"));
        Submission row = interview(form, CLOSE);
        assertEquals("", value(row, "pick"));
        LostAnswer r = only(row, "pick", ERASED);
        lost(r, "a", "a");
        assertEquals(Map.of("pick", "a", "echo", "a", "phase", "close"), r.references());
        assertEquals(List.of("pick", "echo", "phase"), List.copyOf(r.references().keySet()));
        assertEquals(Map.of("name", "a", "stop", "close"), r.choice());
        assertEquals(List.of("title"), r.readers());
        silent(row);
    }

    @Test void finalErasureSupersedesAPrefillRemovalWithADifferentAnswerAndSnapshot() throws Exception {
        LoadedForm form = filtered("<pick>d</pick><phase/>",
                bind("pick", "string", REQUIRED) + PHASE_BIND,
                one("pick", SWITCH) + input("phase"));
        Submission row = interview(form, CLOSE);
        assertEquals("b", value(row, "pick"));
        LostAnswer r = only(row, "pick", ERASED);
        lost(r, "a", "a");
        assertEquals(Map.of("phase", "close"), r.references());
        assertEquals(Map.of("name", "a"), r.choice());
        silent(row);
    }
}
