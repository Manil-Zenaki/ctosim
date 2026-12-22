package ctosim;

import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.AnswerGeneratorRankingSupport.*;
import static ctosim.AnswerGeneratorTestSupport.*;
import static ctosim.QuestionKind.SELECT_MULTIPLE;
import static org.junit.jupiter.api.Assertions.*;

class AnswerGeneratorRankingBlankTest {
    private static final String DEFAULTED = PLUGIN + "(allowdef=1)";
    private static final String FIXED = "\"value\":\"a  z a\"";

    @ParameterizedTest
    @ValueSource(strings = {
            "custom-rankingchoices(allowdef=1)",
            "randomized custom-rankingchoices(allowdef=1, numbers=0)",
            "custom-rankingchoices(numbers=0, allowdef = '1' )",
            "custom-rankingchoices(  allowdef  =  \"1\"  , numbers=0) minimal",
            "custom-rankingchoices(numbers=1,\tallowdef\t=\t1\t, colors=0)"
    })
    void literalOneSuppressesGlobalMissingRate(String appearance) throws ConfigException {
        AnswerGenerator g = generator("\"missingRate\":1");
        for (String answer : draws(g, optional(appearance), 20)) {
            assertNotNull(answer);
            assertTrue(ORDERS.contains(answer), answer);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "custom-rankingchoices", "custom-rankingchoices(numbers=1)",
            "custom-rankingchoices(allowdef=0)", "custom-rankingchoices(allowdef=10)",
            "custom-rankingchoices(allowdef=01)", "custom-rankingchoices(allowdef=1.0)",
            "custom-rankingchoices(allowdef='10')", "custom-rankingchoices(allowdef=\"true\")",
            "custom-rankingchoices(allowdef=1 + 0)", "custom-rankingchoices(allowdef=1=1)",
            "custom-rankingchoices(allowdef=if(1, 1, 0))", "custom-rankingchoices(allowdef=${flag})",
            "custom-rankingchoices(noallowdef=1)", "custom-rankingchoices(allowdefault=1)",
            "allowdef=1 custom-rankingchoices", "custom-rankingchoices(numbers=0) allowdef=1",
            "custom-other(allowdef=1) custom-rankingchoices(numbers=0)",
            "custom-rankingchoices(numbers=0) custom-other(allowdef=1)",
            "xcustom-rankingchoices(allowdef=1)", "custom-rankingchoices-extra(allowdef=1)"
    })
    void otherValuesExpressionsAndUnrelatedParametersLeaveMissingRateInForce(String appearance)
            throws ConfigException {
        assertNull(generator("\"missingRate\":1").generate(optional(appearance), TODAY, new Random(SEED)));
    }

    @Test
    void allowdefOverridesFieldMissingRateButStillDrawsRandomOrders() throws ConfigException {
        AnswerGenerator g = override("\"missingRate\":1");
        assertUniform(draws(g, optional(DEFAULTED), DRAWS), ORDERS);
    }

    @Test
    void requiredRankingIgnoresMissingRateEvenWithAllowdefOff() throws ConfigException {
        Question q = new Question("answer", SELECT_MULTIPLE, THREE, PLUGIN + "(allowdef=0)", true);
        assertUniform(draws(override("\"missingRate\":1"), q, DRAWS), ORDERS);
    }

    @Test
    void optionalRankingUsesFieldRateInsteadOfGlobalRate() throws ConfigException {
        AnswerGenerator g = generator("""
                "missingRate":1,"fields":{"answer":{"missingRate":0.37}}
                """);
        List<String> answers = draws(g, optional(PLUGIN), DRAWS);
        assertRate(counts(answers).getOrDefault(null, 0), DRAWS, 0.37, "blank rankings");
        assertUniform(answers.stream().filter(a -> a != null).toList(), ORDERS);
    }

    @Test
    void zeroMissingRateNeverBlanksAnOptionalRanking() throws ConfigException {
        assertUniform(draws(generator("\"missingRate\":0"), optional(PLUGIN), DRAWS), ORDERS);
    }

    @Test
    void fixedTextBypassesPermutationFormattingAndValidation() throws ConfigException {
        for (String answer : draws(override(FIXED), ranking(THREE), 10)) {
            assertEquals("a  z a", answer);
        }
    }

    @Test
    void missingRuleStillPrecedesFixedTextUnlessAllowdefApplies() throws ConfigException {
        AnswerGenerator g = override(FIXED + ",\"missingRate\":1");
        Random random = new Random(SEED);
        assertNull(g.generate(optional(PLUGIN), TODAY, random));
        assertEquals("a  z a", g.generate(optional(DEFAULTED), TODAY, random));
    }

    @Test
    void noChoicesStayBlankEvenWhenRequiredDefaultedAndFixed() throws ConfigException {
        Question empty = new Question("answer", SELECT_MULTIPLE, List.of(), DEFAULTED, true);
        assertNull(generator("").generate(ranking(List.of()), TODAY, new Random(SEED)));
        assertNull(generator("").generate(empty, TODAY, new Random(SEED)));
        assertNull(override(FIXED).generate(empty, TODAY, new Random(SEED)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"label custom-rankingchoices", "custom-rankingchoices(allowdef=1) label compact"})
    void labelAlwaysStaysBlankIncludingWithFixedText(String appearance) throws ConfigException {
        Question q = new Question("answer", SELECT_MULTIPLE, THREE, appearance, true);
        assertNull(generator("").generate(q, TODAY, new Random(SEED)));
        assertNull(override(FIXED).generate(q, TODAY, new Random(SEED)));
    }
}
