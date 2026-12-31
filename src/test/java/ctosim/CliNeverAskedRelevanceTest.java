package ctosim;

import com.fasterxml.jackson.databind.node.ArrayNode;
import java.nio.file.Files;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.CliTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class CliNeverAskedRelevanceTest extends CliNeverAskedSupport {
    private static final String COUNT = " jr:count=\"/data/visits_count\"";

    private Input visits(String expression) throws Exception {
        String xml = expression.replace("$limit", " /data/limit ")
                .replace("$marker", " /data/visits/marker ")
                .replace("<", "&lt;").replace("\n", "&#10;");
        return variant(VISITS, s -> s.replace(RELEVANCE, " relevant=\"" + xml + "\""));
    }

    private void unreported(Input input) throws Exception {
        var run = survey(input);
        run.problems().expect("Files:");
        assertFalse(run.report().stream().anyMatch(line -> line.startsWith(NEVER)));
    }

    @ParameterizedTest(name = "Safe upper bound or instance-independent relevance [{index}] {0}")
    @ValueSource(strings = {
            "index() <= $limit", "index() < 3", "$limit >= index()", "3 > index()",
            "position() <= 2", "4 > position(..)",
            "((index() < ($limit + 1)))",
            "($limit > 0) and (index() <= $limit) and (3 > position())",
            "((position(..) < 4) and ($limit >= index())) and $limit != 0",
            "index() <= if($limit > 0, $limit, 1)",
            "$limit = 2", "true()", "contains('index() and position(.)', 'index')"
    })
    void leavesOutConditionsThatCannotHideAMiddleInstance(String expression) throws Exception {
        unreported(visits(expression));
    }

    @ParameterizedTest(name = "Instance-dependent relevance [{index}] {0}")
    @ValueSource(strings = {
            "index() >= 2", "index() > 1", "2 <= index()", "1 < index()",
            "index() = 2", "index() != 2", "position() != 1", "position(..) > 1",
            "not(index() = 2)", "index() mod 2 = 1",
            "index() <= 1 or index() >= 3",
            "(index() <= 3) and ($limit > 0) and (position() != 2)",
            "(index() > 1) and (index() < 4)",
            "index() <= position(..) + 1", "index() <= if(position() = 1, 3, 0)"
    })
    void reportsTheWholeUnsafeConditionOncePerRepeat(String expression) throws Exception {
        var lines = survey(visits(expression)).problems();
        lines.expect(NEVER + "1");
        risk(lines, "visits, row 17", expression.replace("$limit", "${limit}"));
        lines.expect("Files:");
    }

    @ParameterizedTest(name = "Cyclic repeat relevance [{index}] {0}")
    @ValueSource(strings = {
            "4 > position(.)", "index() <= position(.) + 1",
            "index() <= $marker", "$marker > index()", "$marker != 2",
            "($marker = 1) and (index() < 3)", "index() <= if($marker = 1, 3, 0)"
    })
    void referencesToTheRepeatOrItsOwnFieldPreventLoading(String expression) throws Exception {
        var input = visits(expression);
        var result = simulate(input, output(), "-n", "1", "-s", "4711");
        failureAt(result, input.form().getFileName().toString(), "load", "form", "parse", "cycle");
        assertFalse(Files.exists(output().resolve("run-report.txt")));
    }

    @Test
    void restoresFieldNamesAndFlattensLineBreaksWithoutRewritingQuotedUnicode() throws Exception {
        var run = survey(visits("($limit = 2) and\n(string(index()) != 'café 東京')"));
        var lines = run.problems();
        lines.expect(NEVER + "1");
        risk(lines, "visits, row 17", "(${limit} = 2) and (string(index()) != 'café 東京')");
        lines.expect("Files:");
        noNotice(run, false);
    }

    @Test
    void omitsOnlyTheRowWhenTheRepeatHasNoCatalogEntry() throws Exception {
        var input = form(VISITS);
        var catalog = JSON.readTree(Files.readString(input.catalog()));
        ((ArrayNode) catalog.get("fields")).remove(1);
        write(input.catalog(), catalog.toString());
        var lines = survey(input).problems();
        lines.expect(NEVER + "1");
        risk(lines, "visits", "index() != 2");
        lines.expect("Files:");
    }

    @Test
    void reportsAZeroCountEvenWhenNoInstanceIsCreatedInTheRun() throws Exception {
        var input = variant(VISITS, s -> s.replace("calculate=\"3\"", "calculate=\"0\""));
        var lines = survey(input).problems();
        lines.expect(NEVER + "1");
        risk(lines, "visits, row 17", "index() != 2");
        lines.expect("Files:");
    }

    @Test
    void excludesAnEnumeratorSizedRepeat() throws Exception {
        unreported(variant(VISITS, s -> s.replace(COUNT, "")));
    }

    @Test
    void excludesARepeatWithReadOnlyQuestionsOnly() throws Exception {
        unreported(variant(VISITS, s -> s.replace("answer\" type=\"string\"",
                "answer\" type=\"string\" readonly=\"true()\"")));
    }

    @Test
    void aConditionallyReadOnlyQuestionCanStillBeAnswered() throws Exception {
        var input = variant(VISITS, s -> s.replace("answer\" type=\"string\"",
                "answer\" type=\"string\" readonly=\" /data/limit  = 2\""));
        var lines = survey(input).problems();
        lines.expect(NEVER + "1");
        risk(lines, "visits, row 17", "index() != 2");
        lines.expect("Files:");
    }

    @ParameterizedTest
    @ValueSource(strings = {"details", "details/answer"})
    void movingTheConditionInsideTheRepeatRemovesTheRisk(String path) throws Exception {
        String node = "nodeset=\"/data/visits/" + path + "\"";
        unreported(variant(VISITS, s -> s.replace(RELEVANCE, "").replace(node, node + RELEVANCE)));
    }

    @Test
    void theCountAloneDoesNotMakeTheRelevanceDependOnTheInstance() throws Exception {
        unreported(variant(VISITS, s -> s.replace(RELEVANCE, "")));
    }
}
