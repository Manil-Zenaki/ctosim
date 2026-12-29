package ctosim;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerAmendment16Support.*;
import static ctosim.FormWalkerEnumeratorListSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** The same enumerator can be offered different rosters by a higher-priority rule. */
class FormWalkerEnumeratorSharedFilterTest {
    private record Key(int enumerator, String team) { }

    private static void checkRoster(Map<Key, String> seen, int enumerator, String expectedTeam,
                                    Submission row) throws Exception {
        Assignment pair = assignment(row);
        assertEquals(expectedTeam, pair.team(), "submission " + row.number());
        Key key = new Key(enumerator, expectedTeam);
        seen.putIfAbsent(key, pair.person());
        assertEquals(seen.get(key), pair.person(), key.toString());
    }

    private static void assertDistinctWithinEachTeam(Map<Key, String> seen) {
        for (String team : PEOPLE.keySet()) {
            var names = new HashSet<String>();
            for (int e = 1; e <= 3; e++) {
                names.add(seen.get(new Key(e, team)));
            }
            assertEquals(PEOPLE.get(team), names, team);
        }
    }

    @Test
    void theConsentDrawStillDeterminesTheListForEveryEnumerator() throws Exception {
        String settings = """
                "missingRate":0, "consent":{"fields":["team"],"yes":"N","no":"S","rate":0.5}
                """;
        var walker = assigned(teams("N", "S"), 3, settings);
        // Consent is a function of seed and submission number alone (Amendment 11).
        var baseline = new FormWalker(teams("N", "S"),
                config("\"seed\":79231,\"enumerators\":3," + settings));
        Map<Key, String> seen = new HashMap<>();
        for (int n = 1; n <= 32; n++) {
            String consent = value(baseline.walk(n, visit(1)), "team");
            for (int e = 1; e <= 3; e++) {
                checkRoster(seen, e, consent, walker.walk(n, visit(e)));
            }
        }
        assertDistinctWithinEachTeam(seen);
    }

    @Test
    void availabilitySwitchesListsAtARevisitAndReturningToAListRestoresItsAssignment() throws Exception {
        var walker = assigned(teams("N", "S"), 3, """
                "missingRate":1, "visits":{"field":"team","available":"N"}
                """);
        Map<Key, String> seen = new HashMap<>();
        for (int e = 1; e <= 3; e++) {
            Visit v = visit(e);
            for (int n = 1; n <= 6; n++) {
                boolean found = n % 2 == 0;
                Visit attempt = new Visit(e, v.start().plusDays(n), v.latitude(), v.longitude(),
                        null, found ? 2 : 1, found);
                checkRoster(seen, e, found ? "N" : "S", walker.walk(n, attempt));
            }
        }
        assertDistinctWithinEachTeam(seen);
    }

    @Test
    void whenTheSurveyIdItselfFiltersTheListTheVisitsIdWins() throws Exception {
        var walker = assigned(teams("N", "S"), 1, """
                "id":"team", "missingRate":0
                """);
        Map<Key, String> seen = new HashMap<>();
        Visit v = visit(1);
        for (int n = 1; n <= 8; n++) {
            String id = n % 2 == 0 ? "S" : "N";
            Visit atId = new Visit(1, v.start(), v.latitude(), v.longitude(), id);
            checkRoster(seen, 1, id, walker.walk(n, atId));
        }
    }

    @Test
    void aSharedVillageMovesWithTheSurveyIdCascadeWhenHouseholdsRunOut() throws Exception {
        Path media = Path.of("src/test/resources/ctosim/form-walker/amendment16");
        LoadedForm form = FormLoader.load(media.resolve("shared-village.xml"), media);
        var fieldwork = new Fieldwork(form, config("""
                "seed":1847, "submissions":4, "enumerators":1, "interviewsPerDay":4,
                "enumeratorQuestion":"answer", "id":"household", "missingRate":0
                """));
        var households = new HashSet<String>();
        Map<Key, String> seen = new HashMap<>();
        for (Submission row : fieldwork.walkAll()) {
            String household = value(row, "household");
            households.add(household);
            assertTrue(Set.of("n1", "n2", "s1", "s2").contains(value(row, "answer")));
            checkRoster(seen, 1, household.startsWith("north") ? "N" : "S", row);
        }
        assertEquals(Set.of("north1", "north2", "south1", "south2"), households);
    }
}
