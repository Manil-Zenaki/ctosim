package ctosim;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import static ctosim.AnswerGeneratorRankingSupport.*;
import static ctosim.AnswerGeneratorTestSupport.*;
import static ctosim.QuestionKind.SELECT_MULTIPLE;
import static org.junit.jupiter.api.Assertions.*;

class AnswerGeneratorRankingSearchTest {
    private static final List<String> EIGHT = List.of("z", "2", "10", "東京", "a", "-99", "é", "B");

    @Test
    void singletonHasExactlyOneAnswerEvenWhenOfferedRepeatedly() throws ConfigException {
        AnswerGenerator g = generator("");
        assertEquals(List.of(List.of("é")), g.searchValues(ranking(List.of("é")), TODAY));
        assertEquals(List.of(List.of("é")), g.searchValues(ranking(List.of("é", "é")), TODAY));
    }

    @Test
    void distinctValuesKeepFirstOfferedPositionsBeforePermutation() throws ConfigException {
        Question q = ranking(List.of("z", "10", "z", "a", "10"));
        assertEquals(List.of(ORDERS), generator("").searchValues(q, TODAY));
    }

    @Test
    void fixedTextAndCertainMissingDoNotReplaceTheSearchLevel() throws ConfigException {
        AnswerGenerator g = override("\"missingRate\":1,\"value\":\"fixed\"");
        assertEquals(List.of(ORDERS), g.searchValues(optional(PLUGIN), TODAY));
    }

    @Test
    void weightsSpecialAndOtherCodesAndHintsDoNotFilterOrReorderSearch() throws ConfigException {
        AnswerGenerator g = generator("""
                "specialValues":["10"],"specialRate":1,"otherCodes":["a"],"otherRate":0,
                "fields":{"answer":{"weights":{"a":2,"z":0}}}
                """);
        Question q = new Question("answer", SELECT_MULTIPLE, THREE,
                "randomized custom-rankingchoices(allowdef=1)", true, onlyTen());
        assertEquals(List.of(ORDERS), g.searchValues(q, TODAY));
    }

    @Test
    void onlyLevelIsUnmodifiableAndRepeatableAcrossDraws() throws ConfigException {
        Question q = ranking(THREE);
        AnswerGenerator g = generator("");
        List<List<String>> before = g.searchValues(q, TODAY);
        assertEquals(List.of(ORDERS), before);
        List<String> level = before.get(0);
        assertThrows(UnsupportedOperationException.class, () -> level.add("extra"));
        assertThrows(UnsupportedOperationException.class, () -> level.set(0, "changed"));
        draws(g, q, 12);
        assertEquals(List.of(ORDERS), before);
        assertEquals(before, g.searchValues(q, TODAY));
    }

    @Test
    void sevenChoicesGiveAll5040OrdersFromDisplayOrderToReverse() throws ConfigException {
        assertPermutationPrefix(EIGHT.subList(0, 7), 5_040);
    }

    @Test
    void eightChoicesStopAfterExactlyTheFirst20000Of40320Orders() throws ConfigException {
        assertPermutationPrefix(EIGHT, 20_000);
    }

    private static void assertPermutationPrefix(List<String> offered, int expectedSize)
            throws ConfigException {
        List<List<String>> levels = generator("").searchValues(ranking(offered), TODAY);
        assertEquals(1, levels.size());
        List<String> level = levels.get(0);
        assertEquals(expectedSize, level.size());
        for (int i = 0; i < expectedSize; i++) {
            String answer = level.get(i);
            assertEquals(i, position(offered, answer), answer);
        }
    }

    // Count preceding permutations directly, without generating any expected list.
    // Each earlier available choice skips a block of (remaining - 1)! suffixes.
    private static int position(List<String> offered, String answer) {
        int[] factorial = {1, 1, 2, 6, 24, 120, 720, 5_040};
        List<String> remaining = new ArrayList<>(offered);
        String[] ranks = answer.split(" ", -1);
        assertEquals(offered.size(), ranks.length, answer);
        int position = 0;
        for (String value : ranks) {
            int index = remaining.indexOf(value);
            assertTrue(index >= 0, () -> "Repeated or unoffered value in " + answer);
            remaining.remove(index);
            position += index * factorial[remaining.size()];
        }
        return position;
    }
}
