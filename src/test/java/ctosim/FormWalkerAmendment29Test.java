package ctosim;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.w3c.dom.Element;

import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** Spec 07, Amendment 29. Observe counts during navigation as well as in the final XML. */
class FormWalkerAmendment29Test {
    private static LoadedForm fixture(String name) throws Exception {
        return loadXml(resource("amendment29/" + name + ".xml"));
    }

    private static SimulationConfig targets(int min, int max, String fields) throws ConfigException {
        return config("""
                "seed":72931, "missingRate":0, "specialRate":0, "speedViolationRate":0,
                "exportNotes":true, "repeats":{"min":%d,"max":%d}, "fields":{%s}
                """.formatted(min, max, fields));
    }

    private static Submission rows(int target) throws Exception {
        return new FormWalker(fixture("rows"), targets(target, target, """
                "entry":{"value":"typed"}
                """)).walk(1);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 3})
    void noRowExistsBeforeTheFirstOfferEvenWhenTheTargetIsPositive(int target) throws Exception {
        assertEquals("0", value(rows(target), "before"));
    }

    @Test
    void decliningTheFirstOfferOmitsEvenAPrefilledInitialRow() throws Exception {
        assertEquals(0, count(rows(0), "row"));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 3})
    void bothTheNextScreenAndTheFinalCalculationSeeTheChosenCount(int target) throws Exception {
        Submission result = rows(target);
        assertEquals(Integer.toString(target), value(result, "after"));
        assertEquals(Integer.toString(target), value(result, "total"));
    }

    @Test
    void decliningTheFirstOfferSkipsTheRequiredQuestionAndTheNote() throws Exception {
        Submission result = rows(0);
        assertEquals(0, result.answered());
        assertTrue(result.notes().isEmpty(), () -> result.notes().toString());
        assertTrue(result.warnings().isEmpty(), () -> result.warnings().toString());
    }

    @Test
    void decliningTheFirstOfferCostsNeitherClockNorScreenTime() throws Exception {
        Submission result = rows(0);
        assertEquals(result.start(), result.end());
        assertEquals("0", value(result, "elapsed"));
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 4})
    void everyAddedRowIncludingTheFirstStartsWithTheTemplateDefaults(int target) throws Exception {
        // Leave both fields unoverridden. An initial answer kept from the XML would skip entry.
        Submission result = new FormWalker(fixture("rows"), targets(target, target, "")).walk(1);
        assertEquals(target, count(result, "row"));
        for (int i = 1; i <= target; i++) {
            String row = "row[" + i + "]";
            assertEquals("Été 東京", value(result, row + "/origin"), row);
            assertFalse(value(result, row + "/entry").isBlank(), row);
        }
        assertEquals(target, result.answered());
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 3})
    void onlyTheRequestedRowsAreVisitedAndTimed(int target) throws Exception {
        Submission result = rows(target);
        assertEquals(target, count(result, "row"));
        assertEquals(target, result.answered());
        assertEquals(target, result.notes().size());
        for (int i = 1; i <= target; i++) {
            assertEquals("typed", value(result, "row[" + i + "]/entry"));
            assertTrue(result.notes().get(i - 1).shown(), "reminder in row " + i);
        }
        assertEquals(90L * target, seconds(result));
        assertEquals(Integer.toString(90 * target), value(result, "elapsed"));
    }

    @Test
    void decliningAnOuterRepeatSkipsEvenAPositiveChildTargetAndContinues() throws Exception {
        Submission result = new FormWalker(fixture("nested"), targets(2, 2, """
                "home":{"min":0,"max":0}, "done":{"value":"finished"}
                """)).walk(1);
        assertEquals(0, count(result, "home"));
        assertEquals("finished", value(result, "done"));
        assertEquals(1, result.answered());
        assertEquals(70L, seconds(result));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2})
    void theChildOverrideAppliesFromAnEmptyStartInEveryAddedHome(int children) throws Exception {
        SimulationConfig config = targets(3, 3, """
                "child":{"min":%d,"max":%d}, "name":{"value":"Ana"}, "done":{"value":"finished"}
                """.formatted(children, children));
        Submission result = new FormWalker(fixture("nested"), config).walk(1);
        assertEquals(3, count(result, "home"));
        for (int i = 1; i <= 3; i++) {
            String home = "home[" + i + "]";
            assertEquals("North", value(result, home + "/area"), home);
            assertEquals("0", value(result, home + "/before"), home);
            assertEquals(children, count(result, home + "/child"), home);
            assertEquals(Integer.toString(children), value(result, home + "/after"), home);
            for (int j = 1; j <= children; j++) {
                String child = home + "/child[" + j + "]";
                assertEquals("Français", value(result, child + "/language"), child);
                assertEquals("Ana", value(result, child + "/name"), child);
            }
        }
        assertEquals("finished", value(result, "done"));
        assertEquals(1 + 3 * children, result.answered());
        assertEquals(70L + 3 * children * 90L, seconds(result));
    }

    private static SimulationConfig varyingChildren() throws ConfigException {
        return targets(0, 1, """
                "home":{"min":2,"max":2}, "name":{"value":"Ana"}, "done":{"value":"finished"}
                """);
    }

    @Test
    void eitherHomeCanHaveNoChildrenWhileTheOtherHasOne() throws Exception {
        FormWalker walker = new FormWalker(fixture("nested"), varyingChildren());
        int draws = 256;
        int[][] pairs = new int[2][2];
        for (int number = 1; number <= draws; number++) {
            Submission result = walker.walk(number);
            var homes = xml(result).getElementsByTagNameNS("*", "home");
            String label = "submission " + number;
            assertEquals(2, homes.getLength(), label);
            int first = childCount((Element) homes.item(0), label + ", home 1");
            int second = childCount((Element) homes.item(1), label + ", home 2");
            pairs[first][second]++;
            assertEquals(1 + first + second, result.answered(), label);
            assertEquals(70L + 90L * (first + second), seconds(result), label);
        }
        for (int first = 0; first <= 1; first++) {
            for (int second = 0; second <= 1; second++) {
                assertUniformBin(pairs[first][second], draws, 0.25,
                        "child counts " + first + " then " + second);
            }
        }
    }

    private static int childCount(Element home, String label) {
        int children = home.getElementsByTagNameNS("*", "child").getLength();
        assertTrue(children <= 1, label);
        var counts = home.getElementsByTagNameNS("*", "after");
        assertEquals(1, counts.getLength(), label);
        assertEquals(Integer.toString(children), counts.item(0).getTextContent(), label);
        return children;
    }

    @Test
    void earlierWalksDoNotChangeTheChildTargetsOrLeaveRowsBehind() throws Exception {
        LoadedForm form = fixture("nested");
        FormWalker walker = new FormWalker(form, varyingChildren());
        Submission original = walker.walk(7);
        new FormWalker(form, targets(0, 0, "")).walk(1);
        new FormWalker(form, targets(2, 2, "")).walk(2);
        walker.walk(8);
        assertSameSubmission(original, walker.walk(7));
        assertSameSubmission(original, new FormWalker(fixture("nested"), varyingChildren()).walk(7));
    }

    private static Submission mixedRepeats(int fresh) throws Exception {
        SimulationConfig config = targets(0, 0, """
                "fresh":{"min":%d,"max":%d}, "response":{"value":"yes"}, "leader":{"value":"Ada"}
                """.formatted(fresh, fresh));
        return new FormWalker(fixture("scope"), config).walk(1);
    }

    @Test
    void decliningABlankInitialRowStillAllowsTheNextRepeatToBeAdded() throws Exception {
        Submission result = mixedRepeats(1);
        assertEquals(0, count(result, "blank"));
        assertEquals(1, count(result, "fresh"));
        assertEquals("New", value(result, "fresh/kind"));
    }

    @Test
    void withoutAnExplicitTemplateTheExistingRowIsStillAskedAtZero() throws Exception {
        Submission result = mixedRepeats(0);
        assertEquals(1, count(result, "legacy"));
        assertEquals("Original", value(result, "legacy/source"));
        assertEquals("yes", value(result, "legacy/response"));
    }

    @Test
    void countedParentsKeepTheirCountButEachCanHaveZeroUncountedChildren() throws Exception {
        Submission result = mixedRepeats(0);
        assertEquals(2, count(result, "team"));
        for (int i = 1; i <= 2; i++) {
            String team = "team[" + i + "]";
            assertEquals("Ada", value(result, team + "/leader"), team);
            assertEquals(0, count(result, team + "/member"), team);
            assertEquals("0", value(result, team + "/members"), team);
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 3, 1000})
    void aTemplateWithoutAnInitialRowAlsoYieldsExactlyTheTarget(int target) throws Exception {
        Submission result = mixedRepeats(target);
        assertEquals(target, count(result, "fresh"));
        if (target > 0) {
            assertEquals("New", value(result, "fresh[1]/kind"));
            assertEquals("New", value(result, "fresh[" + target + "]/kind"));
        }
    }
}
