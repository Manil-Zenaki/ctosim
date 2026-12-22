package ctosim;

import org.junit.jupiter.api.Test;

import static ctosim.FieldworkAmendment8Support.*;
import static ctosim.FormWalkerRankingSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static ctosim.InjectedAmendment8Support.fixed;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerRankingCorrectionTest {
    private static Pair editOrder(String next) throws Exception {
        return oneRow(fixture13("ordered"), fixed("ranking", "10 2 3"), change("ranking", next));
    }

    @Test void swappingOnlyLowerRanksIsACorrection() throws Exception {
        var pair = editOrder("10 3 2");
        assertOrder(pair.original(), "10 2 3");
        assertOrder(pair.result(), "10 3 2");
        assertTrue(pair.result().end().isAfter(pair.original().end()));
        assertTrue(pair.plan().problems().isEmpty());
    }

    @Test void changingTheWinnerUpdatesTheCalculatedLabel() throws Exception {
        var pair = editOrder("2 3 10");
        assertOrder(pair.original(), "10 2 3");
        assertOrder(pair.result(), "2 3 10");
        assertTrue(pair.result().warnings().isEmpty(), pair.result().warnings()::toString);
    }

    @Test void identicalOrderDoesNotReopenOrWarn() throws Exception {
        var pair = editOrder("10 2 3");
        assertOrder(pair.original(), "10 2 3");
        unchangedExceptWarnings(pair.original(), pair.result());
        assertEquals(pair.original().warnings(), pair.result().warnings());
    }

    private static void assertRejected(Pair pair, String proposed) {
        unchangedExceptWarnings(pair.original(), pair.result());
        assertWarning(pair.result(), "ranking", proposed);
    }

    @Test void missingChoiceIsRejectedEvenThoughItCouldBeAFixedInterviewAnswer() throws Exception {
        assertRejected(editOrder("2 10"), "2 10");
    }

    @Test void rightLengthWithOneDuplicateAndOneOmissionIsRejected() throws Exception {
        assertRejected(editOrder("3 10 3"), "3 10 3");
    }

    @Test void repeatingAChoiceAfterCoveringTheEntireSetIsRejected() throws Exception {
        assertRejected(editOrder("2 10 3 2"), "2 10 3 2");
    }

    @Test void addingAnUnofferedChoiceIsRejected() throws Exception {
        assertRejected(editOrder("2 10 3 7"), "2 10 3 7");
    }

    @Test void aFullPermutationMustStillPassTheConstraint() throws Exception {
        var form = constrained("selected-at(., 0) = 'b'", "a", "b");
        var pair = oneRow(form, fixed("ranking", "b a"), change("ranking", "a b"));
        assertEquals("b a", value(pair.original(), "ranking"));
        assertRejected(pair, "a b");
    }

    @Test void drawnCorrectionOfTwoChoicesMustSwapThemEvenWhenBothAreSpecial() throws Exception {
        var form = form("<ranking/>", bind("ranking", "select", ""), ranking("ranking", "D", "R"));
        var pair = oneRow(form, CODES, change("ranking", null));
        String previous = assertRanking(pair.original(), "D", "R");
        assertEquals(previous.equals("D R") ? "R D" : "D R", value(pair.result(), "ranking"));
    }

    @Test void drawnCorrectionKeepsEveryKindOfSpecialChoiceAndIsReproducible() throws Exception {
        var form = form("<ranking/>", bind("ranking", "select", ""),
                ranking("ranking", "S", "x", "D", "R", "O"));
        var pair = oneRow(form, CODES, change("ranking", null));
        String before = assertRanking(pair.original(), "S", "x", "D", "R", "O");
        String after = assertRanking(pair.result(), "S", "x", "D", "R", "O");
        assertNotEquals(before, after);
        var replay = new Fieldwork(form, config8(1, 1, CODES, change("ranking", null))).walkAll();
        assertSameSubmission(pair.result(), replay.get(0));
    }

    @Test void singleChoiceHasNoAlternativeAndCannotReopen() throws Exception {
        var form = form("<ranking/>", bind("ranking", "select", ""), ranking("ranking", "only"));
        var pair = oneRow(form, "", change("ranking", null));
        assertEquals("only", value(pair.original(), "ranking"));
        unchangedExceptWarnings(pair.original(), pair.result());
        assertWarning(pair.result(), "ranking");
    }

    @Test void emptyFilteredListHasNoFirstAnswerToCorrect() throws Exception {
        var pair = oneRow(fixture13("filtered"), fixed("pool", "none"), change("ranking", null));
        assertEquals("", value(pair.original(), "ranking"));
        unchangedExceptWarnings(pair.original(), pair.result());
        assertEquals(pair.original().warnings(), pair.result().warnings());
    }

    @Test void drawnCorrectionCannotEscapeTheOnlyOrderMeetingTheConstraint() throws Exception {
        var form = constrained("selected-at(., 0) = 'a'", "a", "b");
        var pair = oneRow(form, "", change("ranking", null));
        assertEquals("a b", value(pair.original(), "ranking"));
        unchangedExceptWarnings(pair.original(), pair.result());
        assertWarning(pair.result(), "ranking");
    }

    @Test void correctionChecksTheFilteredListEvenIfAllProposedCodesExistInTheForm() throws Exception {
        var pair = oneRow(fixture13("filtered"), fixed("pool", "small"), change("ranking", "a c z"));
        assertRanking(pair.original(), "a", "z");
        assertRejected(pair, "a c z");
    }

    @Test void drawnCorrectionPermutesOnlyTheCurrentSearchResultsAndStaticValues() throws Exception {
        var pair = oneRow(fixture13("search"), fixed("region", "west"), change("ranking", null));
        String first = assertRanking(pair.original(), "W01", "W02", "W03", "1", "99");
        String last = assertRanking(pair.result(), "W01", "W02", "W03", "1", "99");
        assertNotEquals(first, last);
    }

    private static Pair changePool(String before, String after) throws Exception {
        var pair = oneRow(fixture13("filtered"), fixed("pool", before), change("pool", after));
        assertEquals(before, value(pair.original(), "pool"));
        assertEquals(after, value(pair.result(), "pool"));
        return pair;
    }

    @Test void addingAChoiceInvalidatesEvenAnOrderWhoseOldValuesAreAllStillOffered() throws Exception {
        var pair = oneRow(fixture13("filtered"), """
                "fields":{"pool":{"value":"small"},"ranking":{"weights":{"c":1}}}
                """, change("pool", "large"));
        assertRanking(pair.original(), "z", "a");
        String order = assertRanking(pair.result(), "z", "a", "c");
        assertTrue(order.startsWith("c "), "The new draw should use the ordinary weights");
        assertEquals("c", value(pair.result(), "first"));
    }

    @Test void changedFilterInputWithTheSameChoicesPreservesTheOriginalOrder() throws Exception {
        // Both input values offer only the common options. A redraw would put a first.
        var pair = oneRow(fixture13("filtered"), """
                "fields":{"pool":{"value":"small"},"ranking":{"weights":{"z":1},
                    "when":[{"if":"/data/pool = 'tiny'","weights":{"a":1}}]}}
                """, change("pool", "tiny"));
        assertEquals("tiny", value(pair.result(), "pool"));
        assertEquals("z a", value(pair.original(), "ranking"));
        assertEquals("z a", value(pair.result(), "ranking"));
    }

    @Test void shrinkingTheFilterRemovesTheLostChoice() throws Exception {
        var pair = changePool("large", "small");
        assertRanking(pair.original(), "z", "a", "c");
        assertRanking(pair.result(), "z", "a");
    }

    @Test void changingMembershipAtConstantSizeRequiresANewAnswer() throws Exception {
        var pair = changePool("large", "alternate");
        assertRanking(pair.original(), "z", "a", "c");
        assertRanking(pair.result(), "z", "a", "t");
    }

    @Test void losingEveryChoiceClearsTheRanking() throws Exception {
        var pair = changePool("large", "none");
        assertRanking(pair.original(), "z", "a", "c");
        assertEquals("", value(pair.result(), "ranking"));
    }

    @Test void changingTheSearchArgumentReplacesLoadedChoices() throws Exception {
        var pair = oneRow(fixture13("search"), fixed("region", "east"), change("region", "west"));
        assertRanking(pair.original(), "E01", "1", "99");
        assertRanking(pair.result(), "W01", "W02", "W03", "1", "99");
    }
}
