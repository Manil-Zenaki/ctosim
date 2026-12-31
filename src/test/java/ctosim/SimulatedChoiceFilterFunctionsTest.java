package ctosim;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.FormWalkerLostAnswerSupport.*;
import static ctosim.FormWalkerTestSupport.bind;
import static ctosim.SimulatedChoiceSupport.order;
import static ctosim.SimulatedChoiceSupport.simulated;
import static ctosim.SimulatedSessionTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class SimulatedChoiceFilterFunctionsTest {
    private static LoadedForm comparison(String condition) throws Exception {
        String expression = "if(" + condition + ", 'a', 'd')";
        return loadXml(fixture("filter-functions.xml")
                .replace("__OPTIONS__", options()).replace("__EXPRESSION__", attribute(expression)));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {
        "index() = 1",
        "choice-label(/data/source, 'p') = 'Pêche'",
        "empty(/data/blank) and not(empty(0))",
        "rank-value(3, '4 1 5 3') = 3",
        "rank-index(1, /data/row/score) = 3",
        "count-items('|', 'a||c') = 3",
        "item-at('|', 'a||c', 2) = 'c'",
        "item-index('|', 'a|b|b', 'b') = 1",
        "item-present('|', 'x|y', 'y') and not(item-present('|', 'xy', 'y'))",
        "de-duplicate('|', 'y|x|y') = 'y|x'",
        "string-length(linebreak()) = 1",
        "lower('ÉCOLE') = 'école'",
        "upper('été') = 'ÉTÉ'",
        "format-number(1234.5) = '1,234.5'",
        "hash('a', 'bc') = '900150983cd24fb0d6963f7d28e17f72'",
        "distance-between('0 0', '0 1') > 111000",
        "short-geopoint('1 2 3 4') = '1 2'",
        "geo-scatter('1 2', 50) = '1 2'",
        "enumerator-name() = 'simulated'",
        "enumerator-id() = 'simulated'",
        "device-info() = /data/info and string-length(device-info()) > 0",
        "not(collect-is-phone-app())",
        "selected(/data/tick, 3) and not(selected('13', /data/tick))",
        "selected-at(/data/tick, 0) = '3'",
        "count-selected(/data/tick) = 1",
        "count-if(/data/row, /data/row/kind = 'odd') = 2",
        "sum-if(/data/row/score, /data/row/kind = 'odd') = 40",
        "min-if(/data/row/score, /data/row/kind = 'even') = 20",
        "max-if(/data/row/score, /data/row/kind = 'even') = 20",
        "join-if('|', /data/row/score, /data/row/kind = 'odd') = '10|30'",
        "rank-index-if(1, /data/row/score, /data/row/kind = 'odd') = 2",
        "format-date-time(date('2026-01-05'), '%a %b') = 'Mon Jan'",
        "decimal-time('2013-01-31T18:00:00') = 0.75",
        "coalesce(/data/blank, '', lower('AB'), 'cd') = 'ab'"
    })
    void filterEvaluatesTheSameSurveyCtoExpressionAsACalculation(String condition) throws Exception {
        var form = comparison(condition);
        var session = form.newSimulatedSession(new SimulatedClock(START), SEED, Map.of("deviceid", "dev42"));
        assertEquals("a", value(session, "expected"), condition);
        assertEquals(List.of("a"), order(session, "pick"), condition);
    }

    @Test
    void relevanceAtFirstRequestDeterminesTheListWhileTheSourceAnswerStaysBlank() throws Exception {
        var form = comparison("relevant(/data/source)");
        var session = simulated(form, SEED);
        assertTrue(node(session, "source").isRelevant());
        assertEquals(List.of("a"), order(session, "pick"));
        tick(session, 0);
        assertFalse(node(session, "source").isRelevant());
        assertEquals(List.of("a"), order(session, "pick"));

        var initiallyHidden = simulated(form, SEED);
        tick(initiallyHidden, 0);
        assertEquals(List.of("d"), order(initiallyHidden, "pick"));
        tick(initiallyHidden, 1);
        assertTrue(node(initiallyHidden, "source").isRelevant());
        assertEquals(List.of("d"), order(initiallyHidden, "pick"));
    }

    @Test
    void nestedFunctionsUseTheCurrentCandidateAndTheSimulatedDateTogether() throws Exception {
        var form = survey("<pick/>", bind("pick", "select", ""), many("pick",
                "item-present('|', coalesce('', '', 'APPLE|COFFEE'), upper(label))"
                        + " and format-date-time(today(), '%Y') = '2040'"));
        assertEquals(List.of("a", "café"), order(simulated(form, SEED), "pick"));
        assertTrue(form.stubbedFunctions().isEmpty());
    }

    @Test
    void pulldataLooksUpEachCandidateInTheAttachedFile() throws Exception {
        var resource = getClass().getResource("/ctosim/simulated-sessions/filter-lookup.xml");
        assertNotNull(resource);
        var form = FormLoader.load(Path.of(resource.toURI()));
        assertEquals(List.of("b"), order(simulated(form, SEED), "pick"));
        assertTrue(form.missingAttachments().isEmpty());
    }

    @Test
    void missingFilterAttachmentGivesBlankLookups() throws Exception {
        var form = loadXml(fixture("filter-lookup.xml"));
        assertEquals(List.of(), order(simulated(form, SEED), "pick"));
        assertEquals(Set.of("filter_map"), form.missingAttachments());
    }

    @ParameterizedTest
    @ValueSource(strings = {"lower('a', 'b')", "count-items('a')", "pulldata('filter_map', 'allow', 'code')"})
    void wrongArityFailsWhenEvaluatingThePredicate(String call) throws Exception {
        var form = survey("<pick/>", bind("pick", "select1", ""), one("pick", call + " = 'a'"));
        var session = simulated(form, SEED);
        assertThrows(Exception.class, () -> order(session, "pick"));
    }
}
