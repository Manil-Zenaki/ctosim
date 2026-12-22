package ctosim;

import java.util.List;

import org.junit.jupiter.api.Test;

import static ctosim.FieldworkAmendment8Support.*;
import static ctosim.FieldworkAmendment9Support.*;
import static ctosim.FieldworkTestSupport.*;
import static ctosim.FormWalkerTestSupport.repeat;
import static ctosim.FormWalkerTestSupport.value;
import static org.junit.jupiter.api.Assertions.*;

class FieldworkAmendment9InstanceTest {
    private static final String NESTED = """
            "repeats":{"min":3,"max":3},
            "fields":{"size":{"value":2},"answer":{"value":"row"},
                      "leaf":{"value":"old"},"after":{"value":"end"}}
            """;

    @Test
    void anOrdinaryGroupDoesNotAddDepthAndPositionsCountEarlierBlanks() throws Exception {
        var run = jobsWith(at("job_code", "2"), at("marker", "[1]"));
        assertEquals(List.of("", "c2", "c3", "c4"), answers(run.original(), "job_code"));
        assertEquals(List.of("", "fixed", "c3", "c4"), answers(run.result(), "job_code"));
        assertEquals(List.of("fixed", "m2", "m3", "m4"), answers(run.result(), "marker"));
        assertTrue(run.result().end().isAfter(run.original().end()));
        noMisses(run.plan());
    }

    @Test
    void scalarAndSingletonArraySelectTheSameLastInstance() throws Exception {
        var scalar = jobsWith(at("job_code", "4"));
        var array = jobsWith(at("job_code", "[4]"));
        assertEquals(List.of("", "c2", "c3", "fixed"), answers(scalar.result(), "job_code"));
        same(scalar.result(), array.result());
        noMisses(scalar.plan());
        noMisses(array.plan());
    }

    @Test
    void selectingABlankDoesNotFillItOrFallThroughToTheNextAnswer() throws Exception {
        var run = jobsWith(at("job_code", "1"));
        same(run.original(), run.result());
        assertEquals(List.of(), run.plan().configWarnings());
        oneMissReport(run.plan(), "job_code", 1);
    }

    @Test
    void aTrueConditionStillDrawsOnlyFromAnsweredInstances() throws Exception {
        var run = jobsWith(when("job_code", "${marker} = 'm1'"));
        same(run.original(), run.result());
        oneMissReport(run.plan(), "job_code", 1);
    }

    @Test
    void nestedCoordinatesPickOneLeafWithinTheNamedParent() throws Exception {
        var run = oneRow(repeat(true, true), NESTED, at("leaf", "[1,2]"), at("answer", "2"));
        assertEquals(List.of("old", "fixed", "old", "old", "old", "old"),
                answers(run.result(), "leaf"));
        assertEquals(List.of("row", "fixed"), answers(run.result(), "answer"));
        noMisses(run.plan());
    }

    @Test
    void nestedConditionSeesTheOriginalParentOfTheSelectedLastLeaf() throws Exception {
        String parents = """
                "repeats":{"min":3,"max":3},
                "fields":{"size":{"value":2},"answer":{"expr":"concat('parent', position(..))"},
                          "leaf":{"value":"old"}}
                """;
        var run = oneRow(repeat(true, true), parents, at("answer", "2"),
                rule("leaf", "new", 1, "[2,3]", "${answer} = 'parent2' and . = 'old'"));
        assertEquals(List.of("parent1", "fixed"), answers(run.result(), "answer"));
        assertEquals(List.of("old", "old", "old", "old", "old", "new"),
                answers(run.result(), "leaf"));
        noMisses(run.plan());
    }

    @Test
    void eitherCoordinateCanBeOutOfBoundsWithoutBeingAConfigurationError() throws Exception {
        for (String path : List.of("[3,1]", "[1,4]", "[2,2147483647]")) {
            var run = oneRow(repeat(true, true), NESTED, at("leaf", path));
            assertEquals(List.of(), run.plan().configWarnings(), path);
            same(run.original(), run.result());
            oneMissReport(run.plan(), "leaf", 1);
        }
    }

    @Test
    void anInstanceCreatedByAnotherCorrectionWasNotAnAnswerAtFirstFinalisation() throws Exception {
        var run = jobsWith(change("size", "5"), at("job_code", "5"));
        assertEquals("5", value(run.result(), "size"));
        assertEquals(List.of("", "c2", "c3", "c4", "c5"), answers(run.result(), "job_code"));
        assertEquals(List.of(), run.plan().configWarnings());
        oneMissReport(run.plan(), "job_code", 1);
    }

    @Test
    void depthErrorsAreIgnoredAndInterleavedWithOtherInvalidTargetsInConfigOrder() throws Exception {
        var form = repeat(true, true);
        var config = config8(3, 1, NESTED,
                at("leaf", "2"), change("absent", "x"), at("after", "[1]"),
                change("row", "x"), at("answer", "[1,1]"));
        var plan = new Fieldwork(form, config);
        var warnings = plan.configWarnings();
        var names = List.of("leaf", "absent", "after", "row", "answer");
        assertEquals(names.size(), warnings.size(), warnings.toString());
        for (int i = 0; i < names.size(); i++) {
            warning(List.of(warnings.get(i)), names.get(i));
        }
        assertThrows(UnsupportedOperationException.class, () -> warnings.add("x"));
        sameRun(new Fieldwork(form, config8(3, 1, NESTED)).walkAll(), plan.walkAll());
        assertEquals(List.of(), plan.warnings());
    }

    @Test
    void wrongDepthDoesNotDiscardAnotherValidConditionalCorrection() throws Exception {
        var run = oneRow(repeat(true, true), NESTED,
                rule("leaf", "bad", 1, "[1,2,3]", "true()"), when("after", ". = 'end'"));
        assertEquals(1, run.plan().configWarnings().size());
        warning(run.plan().configWarnings(), "leaf");
        assertEquals(answers(run.original(), "leaf"), answers(run.result(), "leaf"));
        assertEquals("fixed", value(run.result(), "after"));
        assertEquals(List.of(), run.plan().warnings());
    }
}
