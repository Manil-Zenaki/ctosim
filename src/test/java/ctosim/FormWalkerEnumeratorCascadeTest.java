package ctosim;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerAmendment16Support.*;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerEnumeratorCascadeTest {
    private static final Map<String, String> REGION = Map.of(
            "A", "east", "B", "west", "C", "east", "D", "west");

    private static LoadedForm branches() throws Exception {
        return loadXml(resource("amendment16/branches.xml"));
    }

    private record Posting(String region, String team, String person) { }

    private static Posting posting(Submission row) throws Exception {
        String region = value(row, "office/region");
        String team = value(row, "office/team");
        String person = value(row, "answer");
        assertEquals(REGION.get(team), region, row.instanceXml());
        assertTrue(Set.of(team + "1", team + "2").contains(person), row.instanceXml());
        return new Posting(region, team, person);
    }

    @Test
    void eachLevelSpreadsEnumeratorsEvenWhenOverridesWouldConcentrateThem() throws Exception {
        var walker = assigned(branches(), 8, """
                "missingRate":0, "fields":{"region":{"value":"east"},"team":{"value":"A"},
                "team_backup":{"value":"open"}}
                """);
        var people = new HashSet<String>();
        for (int e = 1; e <= 8; e++) {
            Posting first = posting(walker.walk(1, visit(e)));
            assertTrue(people.add(first.person()), "Reused " + first.person());
            assertEquals(first, posting(walker.walk(90 - e, visit(e))));
        }
        assertEquals(Set.of("A1", "A2", "B1", "B2", "C1", "C2", "D1", "D2"), people);
    }

    @Test
    void indirectParentIgnoresItsMissingRateAndSpreadsAcrossRegions() throws Exception {
        var walker = assigned(branches(), 2, """
                "missingRate":1, "fields":{"team_backup":{"missingRate":0,"value":"open"}}
                """);
        Posting one = posting(walker.walk(10, visit(1)));
        Posting two = posting(walker.walk(10, visit(2)));
        assertNotEquals(one.region(), two.region());
    }

    @Test
    void aSelectMentionedOnlyInRelevanceKeepsItsOwnOverride() throws Exception {
        var walker = assigned(branches(), 3, """
                "missingRate":0, "fields":{"team_backup":{"value":"standby"}}
                """);
        for (int e = 1; e <= 3; e++) {
            assertEquals("standby", value(walker.walk(e, visit(e)), "team_backup"));
        }
    }

    @Test
    void aSharedConsentAncestorChangesTheAvailableTeamsForTheSameEnumerator() throws Exception {
        var walker = assigned(branches(), 1, """
                "missingRate":0, "fields":{"team_backup":{"value":"open"}},
                "consent":{"fields":["region"],"yes":"east","no":"west","rate":0.5}
                """);
        Map<String, Posting> byRegion = new HashMap<>();
        for (int n = 1; n <= 40; n++) {
            Posting current = posting(walker.walk(n, visit(1)));
            byRegion.putIfAbsent(current.region(), current);
            assertEquals(byRegion.get(current.region()), current);
        }
        assertEquals(Set.of("east", "west"), byRegion.keySet());
    }
}
