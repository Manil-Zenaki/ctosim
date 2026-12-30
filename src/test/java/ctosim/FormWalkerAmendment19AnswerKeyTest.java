package ctosim;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerAmendment19Support.*;
import static ctosim.FormWalkerLostAnswerSupport.*;
import static ctosim.FormWalkerRepairSupport.choice;
import static ctosim.FormWalkerTestSupport.*;
import static ctosim.LostAnswer.Cause.*;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerAmendment19AnswerKeyTest {
    @Test void erasedInjectedValuesDisappearFromTheKeyWhileRetainedFaultsStay() throws Exception {
        // Only a fault can give "a". The last question can only give "close".
        LoadedForm form = filtered("<pick/><control/><phase/>",
                bind("pick", "string", "") + bind("control", "string", "") + PHASE_BIND,
                one("pick", PHASE) + choice("control", "a", "b") + choice("phase", "close"));
        var config = SimulationConfig.parse(resource("amendment19/faults.json"), "faults.json");
        Fieldwork plan = new Fieldwork(form, config);
        Set<Integer> erased = new HashSet<>();
        Set<Integer> retained = new HashSet<>();
        for (Submission row : plan.walkAll()) {
            assertEquals("close", value(row, "phase"));
            if (value(row, "pick").isEmpty()) {
                lost(only(row, "pick", ERASED), "a", "a");
                erased.add(row.number());
            } else {
                assertEquals("b", value(row, "pick"));
            }
            if (value(row, "control").equals("a")) retained.add(row.number());
        }
        assertFalse(erased.isEmpty(), "Expected erased injections across 80 faulty interviews");
        assertFalse(retained.isEmpty(), "Expected retained injections in the control question");
        Set<Integer> recorded = new HashSet<>();
        for (InjectedProblem problem : plan.problems()) {
            assertEquals("control", problem.field(), problem::toString);
            assertEquals("dontKnow", problem.problem());
            assertEquals("a", problem.value());
            assertEquals("b", problem.cleanValue());
            assertTrue(recorded.add(problem.submission()), "Duplicate key record");
        }
        assertEquals(retained, recorded);
    }
}
