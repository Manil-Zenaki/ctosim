package ctosim;

import java.util.ArrayList;
import java.util.List;
import org.javarosa.form.api.FormEntryController;
import org.javarosa.form.api.FormEntryPrompt;

import static ctosim.SimulatedSessionTestSupport.*;
import static org.javarosa.form.api.FormEntryController.*;
import static org.junit.jupiter.api.Assertions.*;

final class SimulatedChoiceSupport {
    static final String FORM = "randomized-itemsets.xml";
    static final List<String> ALL = List.of("a", "b", "c", "d", "e", "f", "g", "h");
    static final List<String> SIX = List.of("a", "c", "d", "e", "g", "h");

    private SimulatedChoiceSupport() {}

    static LoadedForm choiceForm() throws Exception {
        return loadXml(fixture(FORM));
    }

    static FormEntryController simulated(LoadedForm form, long seed) {
        return form.newSimulatedSession(new SimulatedClock(START), seed);
    }

    static FormEntryPrompt prompt(FormEntryController session, String path) {
        question(session, path);
        return session.getModel().getQuestionPrompt();
    }

    static List<String> order(FormEntryController session, String path) {
        return values(prompt(session, path));
    }

    private static List<String> values(FormEntryPrompt prompt) {
        // Snapshot the values before another prompt can repopulate the dynamic itemset.
        var choices = prompt.getSelectChoices();
        return choices == null ? List.of() : choices.stream().map(choice -> choice.getValue()).toList();
    }

    record Row(List<String> pick, List<String> picks) {}

    static List<Row> rows(FormEntryController session) {
        question(session, "plain"); // Last control before the three prefilled repeats.
        List<Row> rows = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            rows.add(new Row(nextChoices(session), nextChoices(session)));
        }
        return rows;
    }

    private static List<String> nextChoices(FormEntryController session) {
        for (int i = 0; i < 10; i++) {
            int event = session.stepToNextEvent();
            if (event == EVENT_QUESTION) return values(session.getModel().getQuestionPrompt());
            if (event == EVENT_END_OF_FORM || event == EVENT_PROMPT_NEW_REPEAT) break;
        }
        throw new AssertionError("Expected another select in the prefilled repeats");
    }
}
