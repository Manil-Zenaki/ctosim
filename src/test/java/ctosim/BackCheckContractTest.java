package ctosim;

import java.util.List;
import org.junit.jupiter.api.Test;

import static ctosim.BackCheckSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class BackCheckContractTest {
    @Test void eachRequiredArgumentRejectsNull() throws Exception {
        var form = survey(binary("answer"));
        var cfg = settings(1, 1, "", "");
        BackCheck checker = new BackCheck(form, form, cfg);
        assertAll(
                () -> assertThrows(NullPointerException.class, () -> new BackCheck(null, form, cfg)),
                () -> assertThrows(NullPointerException.class, () -> new BackCheck(form, null, cfg)),
                () -> assertThrows(NullPointerException.class, () -> new BackCheck(form, form, null)),
                () -> assertThrows(NullPointerException.class, () -> checker.run(null, List.of(), List.of())),
                () -> assertThrows(NullPointerException.class, () -> checker.run(List.of(), null, List.of())),
                () -> assertThrows(NullPointerException.class, () -> checker.run(List.of(), List.of(), null)),
                () -> assertThrows(NullPointerException.class, () -> BackCheck.csv(null)));
    }

    @Test void mismatchedInterviewAndVisitCountsAreRejectedInBothDirections() throws Exception {
        var form = survey(binary("answer"));
        var cfg = settings(1, 1, "", "");
        var data = fieldwork(form, cfg);
        var checker = new BackCheck(form, form, cfg);
        assertThrows(IllegalArgumentException.class, () -> checker.run(data.rows(), List.of(), List.of()));
        assertThrows(IllegalArgumentException.class, () -> checker.run(List.of(), data.visits(), List.of()));
    }

    @Test void noInterviewsGiveNoResultsEvenWithConfigurationWarnings() throws Exception {
        var form = survey(binary("answer"));
        var checker = new BackCheck(form, form, settings(1, 1, "\"same\":[\"unknown\"]", ""));
        var result = checker.run(List.of(), List.of(), List.of());
        assertTrue(result.submissions().isEmpty());
        assertTrue(result.visits().isEmpty());
        assertTrue(result.interviews().isEmpty());
        assertTrue(result.differences().isEmpty());
        assertTrue(result.warnings().isEmpty());
    }

    @Test void allExposedListsAreUnmodifiable() throws Exception {
        var form = survey(binary("answer"));
        var cfg = settings(1, 1, ALWAYS + ",\"type1\":[\"missing\"]", "");
        var checker = new BackCheck(form, form, cfg);
        var result = fieldwork(form, cfg).check(checker);
        for (List<?> list : List.of(checker.sharedQuestions(), checker.configWarnings(), result.visits(),
                result.submissions(), result.interviews(), result.differences(), result.warnings())) {
            assertThrows(UnsupportedOperationException.class, () -> list.add(null));
            if (!list.isEmpty()) assertThrows(UnsupportedOperationException.class, () -> list.remove(0));
        }
    }

    @Test void repeatedCallsAndIndependentCheckersReplayAllObservableResults() throws Exception {
        var form = withDevice(field("id", "int"), binary("pick"), textField("notes"));
        var cfg = settings(35, 3, "\"share\":0.6,\"rates\":{\"type3\":0.55}", "\"id\":\"id\"");
        var data = fieldwork(form, cfg);
        var checker = new BackCheck(form, form, cfg);
        var first = data.check(checker);
        var second = data.check(checker);
        var fresh = data.check(new BackCheck(form, form, cfg));
        sameResult(fresh, first);
        sameResult(fresh, second);
    }

    @Test void omittingPlanMatchesEmptyPlanIncludingDefaultShareAndTeam() throws Exception {
        var form = withDevice(binary("answer"));
        var absent = settings(30, 1, null, "");
        var empty = settings(30, 1, "", "");
        var result = check(form, form, absent);
        sameResult(result, check(form, form, empty));
        assertEquals(5, result.interviews().size());
        assertEquals(List.of(1, 2, 1, 2, 1), result.visits().stream().map(Visit::enumerator).toList());
    }

    private static final String HEADER =
            "KEY,main_KEY,id,enumerator,backchecker,variable,main_variable,type,value,backcheck_value,reason";

    @Test void csvOfEmptyListIsOnlyTheHeader() {
        assertEquals(HEADER, BackCheck.csv(List.of()));
    }

    @Test void csvPreservesRowOrderAndRawUnicodeAndQuotesOnlyWhenNecessary() {
        var first = new BackCheck.Difference(7, "b,7", "m\"9", "", "enumerator03", "backchecker01",
                "a_2", "z_2_1", 2, "Île\rSud", "he said \"oui\",\n北", "rate");
        var second = new BackCheck.Difference(1, "b1", "m1", "007", "enumerator01", "backchecker02",
                "q", "q", 3, "  café  ", "", "blank");
        assertEquals(HEADER
                + "\n\"b,7\",\"m\"\"9\",,enumerator03,backchecker01,a_2,z_2_1,2,\"Île\rSud\",\"he said \"\"oui\"\",\n北\",rate"
                + "\nb1,m1,007,enumerator01,backchecker02,q,q,3,  café  ,,blank",
                BackCheck.csv(List.of(first, second)));
    }
}
