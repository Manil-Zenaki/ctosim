package ctosim;

import java.util.Arrays;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import static ctosim.AnswerGeneratorRankingSupport.*;
import static ctosim.AnswerGeneratorTestSupport.*;
import static ctosim.QuestionKind.SELECT_MULTIPLE;
import static ctosim.QuestionKind.SELECT_ONE;
import static org.junit.jupiter.api.Assertions.*;

class AnswerGeneratorRankingAppearanceTest {
    private static final List<String> FOUR = List.of("d", "b", "c", "a");

    static List<String> rankingAppearances() {
        return List.of(PLUGIN, "randomized " + PLUGIN, PLUGIN + " minimal",
                "randomized\t" + PLUGIN + "\nminimal", PLUGIN + "(numbers=0)",
                "randomized " + PLUGIN + "(allowdef=1, numbers=0) compact",
                "list-nolabel " + PLUGIN, "custom-rankingchoices-extra " + PLUGIN);
    }

    static List<String> ordinaryAppearances() {
        return List.of("xcustom-rankingchoices", "x-custom-rankingchoices",
                "randomized,custom-rankingchoices", "custom-rankingchoices2",
                "custom-rankingchoices-extra", "custom-rankingchoices_other",
                "custom-rankingchoices)", "custom-rankingchoices=1",
                "custom-rankingchoices,randomized", "custom-rankingchoicesX(allowdef=1)");
    }

    @ParameterizedTest
    @MethodSource("rankingAppearances")
    void wholePluginWordRanksAllFourEvenPastTheOrdinarySizeLimit(String appearance)
            throws ConfigException {
        Question q = new Question("answer", SELECT_MULTIPLE, FOUR, appearance, true);
        String answer = generator("").generate(q, TODAY, new Random(SEED));
        assertNotNull(answer);
        assertEquals(List.of("a", "b", "c", "d"), Arrays.stream(answer.split(" ", -1)).sorted().toList());
    }

    @ParameterizedTest
    @MethodSource("rankingAppearances")
    void searchRecognizesTheSameWordBoundaries(String appearance) throws ConfigException {
        assertEquals(List.of(ORDERS), generator("").searchValues(optional(appearance), TODAY));
    }

    @ParameterizedTest
    @MethodSource("ordinaryAppearances")
    void pluginSubstringLeavesOrdinarySelectMultipleDrawsAlone(String appearance)
            throws ConfigException {
        Question q = new Question("answer", SELECT_MULTIPLE, FOUR, appearance, true);
        AnswerGenerator g = generator("\"specialValues\":[\"c\"],\"specialRate\":1");
        assertEquals("c", g.generate(q, TODAY, new Random(SEED)));
    }

    @ParameterizedTest
    @MethodSource("ordinaryAppearances")
    void pluginSubstringStillSearchesCombinations(String appearance) throws ConfigException {
        assertEquals(List.of(List.of("z", "10", "a", "z 10", "z a", "10 a", "z 10 a")),
                generator("").searchValues(optional(appearance), TODAY));
    }

    @Test
    void selectOneKeepsItsSingleChoiceDrawAndSearchEvenWithThePlugin() throws ConfigException {
        Question q = new Question("answer", SELECT_ONE, THREE, PLUGIN + "(allowdef=1)", true);
        AnswerGenerator g = override("\"weights\":{\"10\":1}");
        assertEquals("10", g.generate(q, TODAY, new Random(SEED)));
        assertEquals(List.of(THREE), g.searchValues(q, TODAY));
    }

    @Test
    void allowdefCannotPreventMissingAnswersOnSelectOne() throws ConfigException {
        Question q = new Question("answer", SELECT_ONE, THREE, PLUGIN + "(allowdef=1)", false);
        assertNull(generator("\"missingRate\":1").generate(q, TODAY, new Random(SEED)));
    }
}
