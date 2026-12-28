package ctosim;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.CliTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class CliAmendment9Test extends CliBackCheckSupport {
    private static final String ENUM = "enumeratorQuestion";
    private static final String CHECKER = "backchecker";
    private static final String FOLLOW_WIDE = "Visite été_WIDE.csv";
    private static final String LONG_NAME = "b12345678901234567890123456789";

    // Only the temporary copies made by CliBackCheckSupport are edited.
    private void omitColumn(Input input, String name) throws Exception {
        var catalog = JSON.readTree(Files.readString(input.catalog()));
        var fields = (ArrayNode) catalog.get("fields");
        for (int i = 0; i < fields.size(); i++) {
            if (name.equals(fields.get(i).get("name").asText())) {
                fields.remove(i);
                break;
            }
        }
        write(input.catalog(), catalog.toString());
    }

    private void withoutUsername(Input input) throws Exception {
        String field = input == main ? "Agent" : "Reviewer";
        omitColumn(input, field);
        String xml = Files.readString(input.form()).replace("<" + field + "/>", "")
                .replaceAll("<bind nodeset=\"/data/" + field + "\"[^>]*>", "");
        write(input.form(), xml);
    }

    private CliAmendment9Script script() throws Exception {
        checkedRun();
        var files = reportFiles(output);
        assertTrue(files.contains("backcheck/" + DO), report(output));
        assertEquals(files.indexOf("backcheck/" + DIFF) + 1, files.indexOf("backcheck/" + DO));
        String checkTitle = JSON.readTree(Files.readString(follow.catalog())).get("title").asText();
        return CliAmendment9Script.read(bc.resolve(DO), MAIN + "_WIDE.csv", checkTitle + "_WIDE.csv");
    }

    private void omittedWithAdvice(String setting) throws Exception {
        checkedRun();
        noScript(Pattern.quote(setting));
        var messages = warnings(output);
        assertTrue(messages.stream().anyMatch(w -> w.contains(setting)
                && w.matches("(?i).*(username|user name|ipabcstats|do[ -]?file|script).*")),
                messages.toString());
    }

    @Test void surveyUsesItsOwnQuestionWhileBackCheckKeepsUsernameDespiteCheckerSetting()
            throws Exception {
        withoutUsername(main);
        settings.put(ENUM, "local").put("submissions", 1);

        var script = script();
        script.surveyLabelsFrom("local");
        script.backCheckLabelsFrom("reviewer");
        assertEquals(List.of("1"), column(output.resolve(MAIN + "_WIDE.csv"), "local"));
    }

    @Test void backCheckUsesGroupedSelectCodesWhileSurveyKeepsUsernameDespiteEnumeratorSetting()
            throws Exception {
        follow = fixture(dir.resolve("select"), "backcheck/checker-select", "check.xml");
        plan.removeAll();
        plan.put("share", 1).put(CHECKER, "CheckCode");
        plan.putObject("match").put("CaseID", "quantity");
        settings.put(ENUM, "Late");

        var script = script();
        script.surveyLabelsFrom("agent");
        script.backCheckLabelsFrom("checkcode");
        var codes = column(bc.resolve("Checker selection_WIDE.csv"), "CheckCode");
        assertEquals(Set.of("north", "south"), Set.copyOf(codes));
        assertEquals(codes.subList(0, 2), codes.subList(2, 4));
    }

    @Test void twoFallbacksStillAllowTheSurveySourceToBeComparedUnderItsOwnName() throws Exception {
        withoutUsername(main);
        withoutUsername(follow);
        settings.put(ENUM, "Late");

        var script = script();
        script.surveyLabelsFrom("late");
        script.backCheckLabelsFrom("checker");
        assertTrue(script.compared(3).contains("late"));
        assertFalse(script.allCompared().contains("checker"));
        assertTrue(section().contains("type 3 (1): Late"));
        assertEquals(column(output.resolve(MAIN + "_WIDE.csv"), "Late"),
                column(bc.resolve(FOLLOW_WIDE), "Late"));
    }

    @Test void bothFallbacksProduceTheSameScriptOnASecondRunWithTheSameSeed() throws Exception {
        withoutUsername(main);
        withoutUsername(follow);
        settings.put(ENUM, "Late");
        checkedRun();
        byte[] first = Files.readAllBytes(bc.resolve(DO));

        output = dir.resolve("second");
        bc = output.resolve("backcheck");
        checkedRun();
        assertArrayEquals(first, Files.readAllBytes(bc.resolve(DO)));
    }

    @Test void matchedEnumeratorQuestionCanBeTheOnlyComparison() throws Exception {
        withoutUsername(main);
        settings.put(ENUM, "BaseCost");
        plan.remove(List.of("same", "type2", "type3"));
        ((ObjectNode) plan.get("match")).remove("fee");
        plan.putArray("type1").add("Price");
        plan.putArray("own").add("retained").add("stable").add("answer").add("Late")
                .add("bad-name").add("a1234567890123456789012345678").add(LONG_NAME)
                .add("local").add("fee");

        var script = script();
        script.surveyLabelsFromRenamedQuestion("basecost", "price");
        assertEquals(List.of("price"), script.compared(1));
        assertEquals(List.of("price"), script.allCompared());
    }

    @Test void thirtyCharacterSourceCanSupplyLabelsThoughTooLongForComparison() throws Exception {
        withoutUsername(main);
        settings.put(ENUM, LONG_NAME);

        var script = script();
        script.surveyLabelsFrom(LONG_NAME);
        assertFalse(script.allCompared().contains(LONG_NAME));
    }

    @Test void usernamesStillWorkWhenBothConfiguredQuestionsAreMissing() throws Exception {
        settings.put(ENUM, "absentSurveyField");
        plan.put(CHECKER, "absentCheckField");

        var script = script();
        script.surveyLabelsFrom("agent");
        script.backCheckLabelsFrom("reviewer");
    }

    @Test void backCheckerSettingCannotSupplyAMissingSurveySettingEvenForASurveyColumn()
            throws Exception {
        withoutUsername(main);
        plan.remove("own");
        plan.put(CHECKER, "local");
        omittedWithAdvice(ENUM);
    }

    @Test void surveySettingCannotSupplyAMissingBackCheckerSettingEvenForABackCheckColumn()
            throws Exception {
        withoutUsername(follow);
        settings.put(ENUM, "local");
        plan.remove(CHECKER);
        omittedWithAdvice("backcheck.backchecker");
    }

    @ParameterizedTest
    @ValueSource(strings = {"absent", "cost", "bad-name", "cost_1"})
    void absentRepeatedInvalidOrGeneratedSurveyNameCannotSupplyLabels(String field) throws Exception {
        withoutUsername(main);
        settings.put(ENUM, field);
        omittedWithAdvice(ENUM);
    }

    @ParameterizedTest
    @ValueSource(strings = {"absent", "fee", "bad-name", "fee_1"})
    void absentRepeatedInvalidOrGeneratedCheckerNameCannotSupplyLabels(String field) throws Exception {
        withoutUsername(follow);
        plan.remove("type2");
        ((ObjectNode) plan.get("match")).remove("fee");
        plan.put(CHECKER, field);
        omittedWithAdvice("backcheck.backchecker");
    }

    @Test void surveyQuestionLeftOutOfTheWideCatalogCannotSupplyLabels() throws Exception {
        withoutUsername(main);
        omitColumn(main, "local");
        settings.put(ENUM, "local");
        omittedWithAdvice(ENUM);
    }

    @Test void backCheckerQuestionLeftOutOfTheWideCatalogCannotSupplyLabels() throws Exception {
        withoutUsername(follow);
        omitColumn(follow, "checker");
        omittedWithAdvice("backcheck.backchecker");
    }

    @Test void surveyEnumeratorDoesNotOverrideTheBackChecksOwnAnswerOfTheSameName() throws Exception {
        withoutUsername(main);
        settings.put(ENUM, "local");
        settings.putObject("fields").putObject("local").put("value", "équipe nord");
        checkedRun();

        assertEquals(List.of("1", "1", "1", "1"), column(output.resolve(MAIN + "_WIDE.csv"), "local"));
        assertEquals(List.of("équipe nord", "équipe nord", "équipe nord", "équipe nord"),
                column(bc.resolve(FOLLOW_WIDE), "local"));
    }

    @Test void addingSurveySettingLeavesOrdinaryBackCheckDrawsUnchanged() throws Exception {
        checkedRun();
        var sameName = column(bc.resolve(FOLLOW_WIDE), "local");
        var other = column(bc.resolve(FOLLOW_WIDE), "extra");

        settings.put(ENUM, "local");
        output = dir.resolve("with-setting");
        bc = output.resolve("backcheck");
        checkedRun();
        assertEquals(sameName, column(bc.resolve(FOLLOW_WIDE), "local"));
        assertEquals(other, column(bc.resolve(FOLLOW_WIDE), "extra"));
    }

    @Test void sameNamedRoleQuestionsUseIndependentNumbersInTheirRespectiveExports() throws Exception {
        withoutUsername(main);
        withoutUsername(follow);
        settings.put(ENUM, "local");
        plan.remove("own");
        plan.put(CHECKER, "local");

        var script = script();
        script.surveyLabelsFrom("local");
        script.backCheckLabelsFrom("local");
        assertFalse(script.allCompared().contains("local"));
        assertEquals(List.of("1", "1", "1", "1"), column(output.resolve(MAIN + "_WIDE.csv"), "local"));
        assertEquals(List.of("1", "2", "1", "2"), column(bc.resolve(FOLLOW_WIDE), "local"));
    }
}
