package ctosim;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.AnswerGeneratorRankingSupport.*;
import static ctosim.AnswerGeneratorTestSupport.*;
import static ctosim.QuestionKind.SELECT_MULTIPLE;
import static org.junit.jupiter.api.Assertions.*;

class AnswerGeneratorRankingDrawTest {
    private static final String CODES = "\"specialValues\":[\"10\"],\"otherCodes\":[\"a\"]";

    @Test
    void oneDistinctChoiceIsAlwaysTheWholeAnswer() throws ConfigException {
        AnswerGenerator g = generator("");
        Random random = new Random(SEED);
        assertEquals("東京", g.generate(ranking(List.of("東京")), TODAY, random));
        assertEquals("東京", g.generate(ranking(List.of("東京", "東京")), TODAY, random));
    }

    @Test
    void ranksEveryDistinctValueOncePreservingSpellingAndSingleSpaces() throws ConfigException {
        List<String> offered = List.of("02", "é", "2", "東京", "02", "É", "e\u0301", "東京", "-99");
        Set<String> expected = Set.copyOf(offered);
        for (String answer : draws(generator(""), ranking(offered), 100)) {
            assertNotNull(answer);
            String[] ranks = answer.split(" ", -1);
            assertEquals(expected.size(), ranks.length, answer);
            assertEquals(expected, new HashSet<>(List.of(ranks)), answer);
        }
    }

    @Test
    void eightChoiceDrawsAreUniformAtTheFirstRankBeyondTheSearchCutoff() throws ConfigException {
        List<String> choices = List.of("z", "2", "10", "東京", "a", "-99", "é", "B");
        // The first 20,000 permutations start with only four of the eight values.
        List<String> firstRanks = draws(generator(""), ranking(choices), DRAWS).stream()
                .map(answer -> answer.split(" ", 2)[0]).toList();
        assertUniform(firstRanks, choices);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1})
    void specialAndOtherChoicesParticipateEquallyAndDuplicatesGiveNoExtraChance(int rate)
            throws ConfigException {
        AnswerGenerator g = generator(CODES + ",\"specialRate\":" + rate + ",\"otherRate\":" + rate);
        assertUniform(draws(g, ranking(List.of("z", "10", "a", "10", "z", "10")), DRAWS), ORDERS);
    }

    @Test
    void allSpecialOrOtherChoicesStillFormFullRankings() throws ConfigException {
        AnswerGenerator g = generator("""
                "specialValues":["z","10"],"otherCodes":["a"],"specialRate":1,"otherRate":0
                """);
        assertUniform(draws(g, ranking(THREE), DRAWS), ORDERS);
    }

    @Test
    void inclusionExclusionAndCountHintsCannotNarrowOrBiasRanks() throws ConfigException {
        Question q = new Question("answer", SELECT_MULTIPLE, THREE, PLUGIN, true, onlyTen());
        assertUniform(draws(generator(""), q, DRAWS), ORDERS);
    }

    @Test
    void alternativesThatWouldEachForceASubsetAreAlsoIgnored() throws ConfigException {
        ConstraintHints onlyZ = new ConstraintHints(null, null, null, null, null, null, null, null,
                Set.of(), Set.of("z"), 1, 1, List.of(), List.of());
        ConstraintHints hints = new ConstraintHints(null, null, null, null, null, null, null, null,
                Set.of(), Set.of(), null, null, List.of(onlyTen(), onlyZ), List.of());
        Question q = new Question("answer", SELECT_MULTIPLE, THREE, PLUGIN, true, hints);
        assertUniform(draws(generator(""), q, DRAWS), ORDERS);
    }

    @Test
    void weightedOrdersUseRemainingWeightAtEachRankIncludingSpecialAndOtherCodes()
            throws ConfigException {
        AnswerGenerator g = generator(CODES + """
                ,"specialRate":1,"otherRate":0,
                "fields":{"answer":{"weights":{"a":1.25,"filtered":100,"z":0.25,"10":0.5}}}
                """);
        Question q = ranking(List.of("z", "10", "a", "10"));
        Map<String, Integer> observed = counts(draws(g, q, DRAWS));
        assertEquals(Set.copyOf(ORDERS), observed.keySet());

        // Relative weights z:10:a = 1:2:5. P(first, second) fixes the full order.
        assertRate(observed.get("z 10 a"), DRAWS, 1.0/8 * 2/7, "z 10 a");
        assertRate(observed.get("z a 10"), DRAWS, 1.0/8 * 5/7, "z a 10");
        assertRate(observed.get("10 z a"), DRAWS, 2.0/8 * 1/6, "10 z a");
        assertRate(observed.get("10 a z"), DRAWS, 2.0/8 * 5/6, "10 a z");
        assertRate(observed.get("a z 10"), DRAWS, 5.0/8 * 1/3, "a z 10");
        assertRate(observed.get("a 10 z"), DRAWS, 5.0/8 * 2/3, "a 10 z");
    }

    @Test
    void weightsStillDetermineTheThirdRankWhenTwoPositiveChoicesRemain() throws ConfigException {
        AnswerGenerator g = override("\"weights\":{\"a\":8,\"b\":4,\"c\":2,\"d\":1}");
        Question q = ranking(List.of("d", "c", "b", "a"));
        Map<String, Integer> observed = counts(draws(g, q, DRAWS));
        double prefix = 8.0 / 15 * 4 / 7;
        assertRate(observed.getOrDefault("a b c d", 0), DRAWS, prefix * 2 / 3, "a b c d");
        assertRate(observed.getOrDefault("a b d c", 0), DRAWS, prefix / 3, "a b d c");
    }

    @Test
    void missingAndExplicitZeroWeightsShareAUniformTailOnlyAfterBothPositiveRanks()
            throws ConfigException {
        AnswerGenerator g = override("\"weights\":{\"x\":3,\"y\":1,\"z\":0}");
        Question q = ranking(List.of("z", "x", "10", "y", "a"));
        Map<String, Integer> observed = counts(draws(g, q, DRAWS));
        assertEquals(12, observed.size());
        for (String tail : ORDERS) {
            assertRate(observed.getOrDefault("x y " + tail, 0), DRAWS, 0.75/6, "x y " + tail);
            assertRate(observed.getOrDefault("y x " + tail, 0), DRAWS, 0.25/6, "y x " + tail);
        }
    }

    @Test
    void positiveWeightOnlyOnFilteredOutChoiceMakesEveryOrderUniform() throws ConfigException {
        AnswerGenerator g = override("\"weights\":{\"filtered\":7,\"10\":0,\"a\":0}");
        assertUniform(draws(g, ranking(THREE), DRAWS), ORDERS);
    }

    @Test
    void explicitOverrideReplacesConfiguredValueAndNullRemovesIt() throws ConfigException {
        AnswerGenerator g = override("\"value\":\"fixed\"");
        FieldOverride weights = config("\"fields\":{\"answer\":{\"weights\":{\"a\":1}}}")
                .field("answer").orElseThrow();
        Question q = ranking(THREE);
        Random random = new Random(SEED);
        List<String> weighted = new ArrayList<>();
        List<String> unweighted = new ArrayList<>();
        for (int i = 0; i < DRAWS; i++) {
            weighted.add(g.generate(q, TODAY, random, weights));
            unweighted.add(g.generate(q, TODAY, random, null));
        }
        assertUniform(weighted, List.of("a z 10", "a 10 z"));
        assertUniform(unweighted, ORDERS);
        assertEquals("fixed", g.generate(q, TODAY, random));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "\"fields\":{\"answer\":{\"weights\":{\"z\":1,\"a\":2}}}"})
    void seededSequencesReplayButRetriesAndDifferentSeedsVary(String members) throws ConfigException {
        Question q = ranking(THREE);
        List<String> sequence = draws(generator(members), q, 100);
        assertEquals(sequence, draws(generator(members), q, 100));
        assertTrue(new HashSet<>(sequence).size() > 1);
        assertNotEquals(sequence, draws(generator(members), q, TODAY, new Random(SEED + 1), 100));
    }
}
