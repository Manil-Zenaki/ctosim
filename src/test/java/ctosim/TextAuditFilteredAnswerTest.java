package ctosim;

import java.nio.file.Files;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.FieldworkAmendment8Support.change;
import static ctosim.FieldworkAmendment8Support.config8;
import static ctosim.FormWalkerAmendment3SearchSupport.selectControl;
import static ctosim.FormWalkerRepairSupport.check;
import static ctosim.FormWalkerRepairSupport.choice;
import static ctosim.FormWalkerRepairSupport.gate;
import static ctosim.FormWalkerRepairSupport.onlyChange;
import static ctosim.FormWalkerRepairSupport.rule;
import static ctosim.FormWalkerRepairSupport.rules;
import static ctosim.FormWalkerRepairSupport.settings;
import static ctosim.FormWalkerTestSupport.*;
import static ctosim.TextAuditSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** Spec 16, clarification 8. The unaudited walk decides how to handle a stale answer. */
class TextAuditFilteredAnswerTest {
    private enum FilterChange {
        ONE("select1", "region = /data/region"),
        MANY("select", "region = /data/region"),
        PART_OF_MANY("select", "region = /data/region or region = 'both'"),
        NONE_LEFT_ONE("select1", "region = /data/region and region = 'west'"),
        NONE_LEFT_MANY("select", "region = /data/region and region = 'west'");

        final String control;
        final String filter;

        FilterChange(String control, String filter) {
            this.control = control;
            this.filter = filter;
        }
    }

    private static Stream<Arguments> scenarios() {
        return Arrays.stream(FilterChange.values())
                .flatMap(change -> Stream.of(Arguments.of(change, 0), Arguments.of(change, 1)));
    }

    private static String pick(String control, String filter) {
        String itemset = """
                <itemset nodeset="instance('options')/root/item[%s]">
                  <label ref="label"/><value ref="code"/>
                </itemset>
                """.formatted(filter);
        return selectControl(control, "pick", "randomized", itemset);
    }

    private static final String SUMMARY = bind("summary", "string",
            "calculate=\"concat('picked[', /data/pick, ']')\"");

    private static LoadedForm survey(FilterChange scenario, boolean blocked) throws Exception {
        // Force both initial selections, without constraining the replacement in the east.
        String constraint = scenario == FilterChange.PART_OF_MANY
                ? "constraint=\"/data/region != 'west' or count-selected(.) = 2\"" : "";
        return form("<region>west</region><pick/><summary/><stop/><tail/>" + METADATA,
                bind("region", "string", "")
                + bind("pick", scenario.control, "required=\"true()\" " + constraint)
                + SUMMARY
                + gate("stop", blocked ? "/data/region = 'west'" : "false()")
                + bind("tail", "int", "required=\"true()\"") + METADATA_BINDS,
                choice("region", "west", "east")
                + pick(scenario.control, scenario.filter) + check("stop") + input("tail"),
                "", Files.readString(resourcePath("filtered-options.xml")));
    }

    private static void initialAnswer(FilterChange scenario, Submission original) throws Exception {
        assertEquals("west", value(original, "region"));
        String initial = value(original, "pick");
        var codes = Arrays.asList(initial.split(" "));
        assertTrue(codes.contains("old"), initial);
        if (scenario == FilterChange.PART_OF_MANY) {
            assertTrue(codes.contains("shared"), initial);
        }
        assertEquals("picked[" + initial + "]", value(original, "summary"));
    }

    private static void assertParity(Submission plain, Submission audited) throws Exception {
        assertTrue(plain.audit().isEmpty());
        var picks = visits(audited).stream().filter(e -> e.field().equals("pick")).toList();
        assertFalse(picks.isEmpty(), "Expected a visit to pick");
        var last = picks.get(picks.size() - 1);
        for (var visit : picks) {
            assertEquals(last.choiceValues(), visit.choiceValues(), "last displayed values");
            assertEquals(last.choiceLabels(), visit.choiceLabels(), "last displayed labels");
        }
        assertAll(
                () -> assertEquals(value(plain, "pick"), value(audited, "pick"), "filtered answer"),
                () -> assertEquals(value(plain, "summary"), value(audited, "summary"), "calculation"),
                () -> sameInterview(plain, audited));
    }

    @ParameterizedTest
    @MethodSource("scenarios")
    void repairThatRemovesAnOfferedAnswerIsIndependentOfAuditing(FilterChange scenario, int rate)
            throws Exception {
        var config = settings(rules(rule("stop", "region")), "\"goBackRate\":" + rate);
        initialAnswer(scenario, new FormWalker(survey(scenario, false), config).walk(17));

        var plain = new FormWalker(survey(scenario, true), config).walk(17);
        var repair = onlyChange(plain);
        assertEquals("region", repair.field());
        assertEquals("west", repair.before());
        assertEquals("east", value(plain, "region"));
        var audited = new FormWalker(survey(scenario, true), config.withTextAudits(true)).walk(17);
        assertParity(plain, audited);
    }

    @ParameterizedTest
    @MethodSource("scenarios")
    void correctionThatRemovesAnOfferedAnswerIsIndependentOfAuditing(FilterChange scenario, int rate)
            throws Exception {
        String navigation = "\"goBackRate\":" + rate;
        var original = new Fieldwork(survey(scenario, false), config8(1, 1, navigation));
        initialAnswer(scenario, original.walkAll().get(0));

        var config = config8(1, 1, navigation, change("region", "east"));
        var baseline = new Fieldwork(survey(scenario, false), config);
        var plain = baseline.walkAll().get(0);
        assertEquals("east", value(plain, "region"));
        var plan = new Fieldwork(survey(scenario, false), config.withTextAudits(true));
        assertParity(plain, plan.walkAll().get(0));
        assertEquals(baseline.warnings(), plan.warnings());
        assertEquals(baseline.visits(), plan.visits());
    }

    private static LoadedForm laterFilter(String control) throws Exception {
        // The next screen takes at least 2 x 5 seconds, so a rate of 1 forces a return to pick.
        String filter = "(region = 'west' and /data/details/region = '') or region = /data/details/region";
        return form("<pick/><summary/><details><region/><size/></details>",
                bind("pick", control, "required=\"true()\"") + SUMMARY
                + bind("details/region", "string", "required=\"true()\"")
                + bind("details/size", "int", "required=\"true()\""),
                pick(control, filter) + "<group ref=\"/data/details\" appearance=\"field-list\">"
                + choice("details/region", "east") + input("details/size") + "</group>",
                "", Files.readString(resourcePath("filtered-options.xml")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"select1", "select"})
    void revisitingAfterALaterAnswerFiltersOutTheOnlyOriginalChoiceChangesNothing(String control)
            throws Exception {
        var config = settings("\"goBackRate\":1");
        var plain = new FormWalker(laterFilter(control), config).walk(17);
        assertEquals("east", value(plain, "details/region"));
        var audited = new FormWalker(laterFilter(control), config.withTextAudits(true)).walk(17);
        assertParity(plain, audited);
        var picks = visits(audited).stream().filter(e -> e.field().equals("pick")).toList();
        assertTrue(picks.size() >= 2, "Expected a return to pick after old disappeared");
        var last = picks.get(picks.size() - 1);
        assertEquals(Set.of("new", "other"), Set.copyOf(last.choiceValues()));
        assertEquals(last.choiceValues().stream().map(code -> code.equals("new") ? "New" : "Other").toList(),
                last.choiceLabels());
    }
}
