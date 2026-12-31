package ctosim;

import java.util.stream.Stream;
import org.javarosa.core.model.data.StringData;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.SurveyCtoTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.params.provider.Arguments.arguments;

class SurveyCtoAmendment6CalculationTest {
    // The fixture adds brackets so a blank result is distinct from a missing calculation.
    private static void expect(String expected, String expression) throws Exception {
        var session = expressionForm(expression).newEntryController();
        assertEquals("[" + expected + "]", value(child(root(session), "result")), expression);
    }

    static Stream<Arguments> selections() {
        return Stream.of(
                arguments("coalesce('first', 'last')", "first"),
                arguments("coalesce(/data/blank, 'second')", "second"),
                arguments("coalesce('', /data/blank)", ""),
                arguments("coalesce('first', 'second', 'third')", "first"),
                arguments("coalesce('', 'second', 'third')", "second"),
                arguments("coalesce(/data/blank, '', 'third')", "third"),
                arguments("coalesce('', /data/blank, '')", ""),
                arguments("coalesce('', '', '', '', 'fifth', 'sixth', 'last')", "fifth"),
                arguments("coalesce('', /data/blank, concat('', ''), string(/data/blank))", ""),
                arguments("coalesce('', /data/text, 'later')", "AbC café 東京"),
                arguments("coalesce('', /data/choice, /data/text)", "a"),
                arguments("coalesce(/data/blank, '', /data/many, 'later')", "a b"),
                arguments("coalesce('', /data/zero, 12)", "0"),
                arguments("coalesce(4 - 4, '', 12)", "0"),
                arguments("coalesce('', '0007', 9)", "0007"),
                arguments("coalesce('', /data/number, 42)", "1234.5"),
                arguments("coalesce('', if(1 = 2, 'x', ''), 2 + 3 * 4, 'ignored')", "14"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("selections")
    void returnsTheLeftmostNonblankValueOrBlank(String expression, String expected) throws Exception {
        expect(expected, expression);
    }

    @Test
    void reachesTheLastArgumentOfALongCall() throws Exception {
        expect("末尾", "coalesce(" + "'', ".repeat(63) + "'末尾')");
    }

    @Test
    void falseIsAValueEvenWhenFollowedByTrue() throws Exception {
        expect("no", "if(coalesce('', false(), true()), 'yes', 'no')");
    }

    @ParameterizedTest
    @ValueSource(strings = {"'   '", "number('not a number')"})
    void borderlineValuesFollowTheNativeBinaryBlankRule(String candidate) throws Exception {
        var form = expressionForm("coalesce('', " + candidate + ", 'fallback')");
        var session = form.newEntryController();
        Object binary = evaluate(session, "concat('[', coalesce(" + candidate + ", 'fallback'), ']')");
        assertEquals(binary, value(child(root(session), "result")));
    }

    @Test
    void aNumericResultRetainsItsTypeWhenStoredByTheCalculation() throws Exception {
        var form = SurveyCtoAmendment4Support.calculation("coalesce('', '', 17, 'later')");
        assertEquals(17, value(child(root(form.newEntryController()), "result")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"coalesce()", "coalesce('only')"})
    void fewerThanTwoArgumentsCannotBeEvaluated(String expression) throws Exception {
        LoadedForm form;
        try {
            form = expressionForm(expression);
        } catch (FormLoadException rejectedDuringLoad) {
            // The loader can already encounter the invalid calculation during initialization.
            return;
        }
        assertThrows(Exception.class, form::newEntryController);
    }

    @Test
    void nestedBlankResultsLetTheOuterCallContinue() throws Exception {
        expect("middle", "coalesce(coalesce('', /data/blank, ''),"
                + " coalesce('', coalesce('', 'middle'), 'inner last'), 'outer last')");
    }

    @Test
    void aVariadicCallCanSupplyTheFallbackOfABinaryCall() throws Exception {
        expect("found", "coalesce('', coalesce('', '', coalesce('', '', 'found')))");
    }

    @Test
    void siblingCallsAndCommasInNestedArgumentsKeepTheirOwnBoundaries() throws Exception {
        expect("a,b|42", "concat(coalesce('', concat('a', ',', 'b'), 'wrong'), '|',"
                + " coalesce('', if(false(), 'ignored', ''), 6 * 7))");
    }

    @Test
    void otherFormFunctionsCanConsumeAndSupplyArguments() throws Exception {
        expect("match", "if(selected(/data/many, coalesce('', '', selected-at(/data/many, 1))),"
                + " coalesce('', 'match', 'wrong'), 'miss')");
    }

    @Test
    void whitespaceBetweenTokensDoesNotChangeTheCall() throws Exception {
        expect("spaced", "coalesce  (  '' ,  /data/blank , 'spaced'  , 'later' )");
    }

    @Test
    void callLikeTextInEitherQuoteStyleIsLiteralEvenNextToARealCall() throws Exception {
        expect("coalesce(\"a\",\"b\",\"c\")|ok|coalesce('', 'x', 'y')",
                "concat('coalesce(\"a\",\"b\",\"c\")', '|', coalesce('', '', 'ok'),"
                + " '|', \"coalesce('', 'x', 'y')\")");
    }

    @Test
    void quotedDelimitersAndAnUnfinishedCallAreDataInsideArguments() throws Exception {
        expect("O'Brien), (coalesce(, 東京", "coalesce('', \"O'Brien), (coalesce(, 東京\", 'later')");
    }

    @Test
    void neitherCoalesceNorNamesInsideQuotedTextAreStubbed() throws Exception {
        var form = expressionForm("coalesce('', 'coalesce(a, phantom(), c)', 'last')");
        assertTrue(form.stubbedFunctions().isEmpty(), form.stubbedFunctions().toString());
    }

    @Test
    void changingAndClearingEarlierAnswersRevealsTheCurrentFallback() throws Exception {
        var form = expressionForm("coalesce(/data/blank, /data/text, 'default')");
        var session = form.newEntryController();
        var first = child(root(session), "blank");
        var second = child(root(session), "text");
        var result = child(root(session), "result");
        assertEquals("[AbC café 東京]", value(result));
        answer(session, first, new StringData("preferred"));
        assertEquals("[preferred]", value(result));
        answer(session, second, new StringData("updated"));
        assertEquals("[preferred]", value(result));
        answer(session, first, null);
        assertEquals("[updated]", value(result));
        answer(session, second, null);
        assertEquals("[default]", value(result));
        assertEquals("[AbC café 東京]", value(child(root(form.newEntryController()), "result")));
    }
}
