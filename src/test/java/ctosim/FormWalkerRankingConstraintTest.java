package ctosim;

import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerRankingSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerRankingConstraintTest {
    private static final String FIRST_A = "\"weights\":{\"a\":1}";

    @Test void freshDrawsPrecedeUniformSearch() throws Exception {
        var form = constrained("selected-at(., 0) = 'b'", "a", "b", "c");
        var walker = new FormWalker(form, config("\"seed\":49211,\"missingRate\":0,"
                + fields("\"weights\":{\"a\":49,\"b\":1}")));
        // A successful draw always ranks "a" second. Only if all 50 draws fail can
        // uniform search return "b c a", one of the two accepted permutations.
        int draws = 400;
        int searchOnly = 0;
        for (int n = 1; n <= draws; n++) {
            var row = walker.walk(n);
            String result = assertRanking(row, "a", "b", "c");
            assertTrue(result.startsWith("b "), result);
            if (result.equals("b c a")) searchOnly++;
        }
        assertUniformBin(searchOnly, draws, 0.5 * Math.pow(0.98, 50), "search-only order");
    }

    @Test void searchFindsTheReverseOfFiveChoicesAndCountsOneAnswer() throws Exception {
        var form = constrained("selected-at(., 0) = 'e' and selected-at(., 1) = 'd'"
                + " and selected-at(., 2) = 'c' and selected-at(., 3) = 'b'", "a", "b", "c", "d", "e");
        var row = answer(form, FIRST_A);
        assertEquals("e d c b a", value(row, "ranking"));
        assertEquals(1, row.answered());
        assertElapsed(row, 1);
        assertTrue(row.warnings().isEmpty(), row.warnings()::toString);
        assertTrue(row.unsatisfiedConstraints().isEmpty());
    }

    private static Submission atSearchLimit(String target) throws Exception {
        return answer(constrained("string(.) = '" + target + "'", "a", "b", "c", "d", "e", "f", "g", "h"),
                FIRST_A);
    }

    @Test void searchIncludesPermutationTwentyThousand() throws Exception {
        // Zero-based index 3*7! + 6*6! + 4*5! + 3*4! + 1*3! + 1 = 19,999.
        String last = "d h f e b a g c";
        assertEquals(last, value(atSearchLimit(last), "ranking"));
    }

    @Test void searchStopsBeforeTheNextPermutation() throws Exception {
        assertFailedRanking(atSearchLimit("d h f e b c a g"), false, 0);
    }

    @Test void neitherCountHintsNorOrdinarySubsetSearchMayDropAChoice() throws Exception {
        var form = constrained("count-selected(.) = 2", "a", "b", "c");
        var row = new FormWalker(form, completeConfig()).walk(1);
        assertFailedRanking(row, false, 0);
    }

    @Test void aConstraintLiteralIsNotPermissionToTryAnIncompleteCandidate() throws Exception {
        var form = constrained(". = 99", "1", "2", "99");
        var row = new FormWalker(form, completeConfig()).walk(1);
        assertFailedRanking(row, false, 0);
    }

    @Test void requiredRankingWithOnlySubsetSolutionsAlsoWarnsThatItIsRequired() throws Exception {
        var form = form("<ranking/>", bind("ranking", "select",
                "required=\"true()\" constraint=\"not(selected(., 'b'))\""), ranking("ranking", "a", "b"));
        var row = new FormWalker(form, completeConfig()).walk(1);
        assertFailedRanking(row, false, 0);
        assertWarning(row, "ranking", "required");
    }

    private static void assertFailedRanking(Submission row, boolean atEnd, int answered) throws Exception {
        assertEquals("", value(row, "ranking"));
        assertEquals(answered, row.answered());
        assertWarning(row, "ranking", "constraint");
        assertEquals(1, row.unsatisfiedConstraints().size());
        var failure = row.unsatisfiedConstraints().get(0);
        assertEquals("ranking", failure.field());
        assertEquals(atEnd, failure.atEndOfForm());
        assertTrue(row.formErrors().isEmpty());
    }

    private static void acceptsPartial(String settings) throws Exception {
        var row = answer(constrained("count-selected(.) = 2", "a", "b", "c"), settings);
        assertEquals("c a", value(row, "ranking"));
        assertEquals(1, row.answered());
        assertTrue(row.warnings().isEmpty(), row.warnings()::toString);
    }

    @Test void fixedValueMaySupplyAnIncompleteOrder() throws Exception {
        acceptsPartial("\"value\":\"c a\"");
    }

    @Test void matchingRuleMaySupplyAnIncompleteOrder() throws Exception {
        acceptsPartial("\"when\":[{\"if\":\"true()\",\"value\":\"c a\"}]");
    }

    @Test void expressionMaySupplyAnIncompleteOrder() throws Exception {
        acceptsPartial("\"expr\":\"concat('c', ' ', 'a')\"");
    }

    @Test void rejectedOverrideDoesNotAuthorizeOtherPartialAnswers() throws Exception {
        var form = constrained("count-selected(.) = 1", "a", "b", "c");
        assertFailedRanking(answer(form, "\"value\":\"c a\""), false, 0);
    }

    @Test void searchCanReplaceARejectedPartialOverrideWithACompleteOrder() throws Exception {
        var form = constrained("count-selected(.) = 3 and selected-at(., 0) = 'b'", "a", "b", "c");
        var row = answer(form, "\"value\":\"c a\"");
        assertTrue(assertRanking(row, "a", "b", "c").startsWith("b "));
        assertTrue(row.warnings().isEmpty(), row.warnings()::toString);
    }

    @Test void anUnknownCodeIsAConversionFailureEvenInAnOverride() throws Exception {
        var row = answer(constrained("true()", "a", "b"), "\"value\":\"a unknown\"");
        assertEquals("", value(row, "ranking"));
        assertWarning(row, "ranking", "a unknown");
        assertTrue(row.unsatisfiedConstraints().isEmpty());
        assertEquals(0, row.answered());
    }

    private static Submission lateConstraint(String condition) throws Exception {
        var form = form("<ranking/><later/>",
                bind("ranking", "select", "constraint=\"/data/later = '' or (" + condition + ")\"")
                + bind("later", "string", ""), ranking("ranking", "a", "b", "c") + input("later"));
        return walk(form, "\"missingRate\":0,\"fields\":{\"ranking\":{" + FIRST_A
                + "},\"later\":{\"value\":\"done\"}}");
    }

    @Test void finalCheckSearchesAgainWhenALaterAnswerInvalidatesTheFirstOrder() throws Exception {
        var row = lateConstraint("selected-at(., 0) = 'c' and selected-at(., 1) = 'b'");
        assertEquals("c b a", value(row, "ranking"));
        assertEquals(2, row.answered());
        assertTrue(row.unsatisfiedConstraints().isEmpty());
    }

    @Test void finalCheckClearsRatherThanShortensAnInvalidatedRanking() throws Exception {
        assertFailedRanking(lateConstraint("count-selected(.) = 1"), true, 2);
    }
}
