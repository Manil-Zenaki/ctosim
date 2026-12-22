package ctosim;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.FieldworkAmendment5Support.choices;
import static ctosim.FieldworkAmendment8Support.*;
import static ctosim.FieldworkTestSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

@Isolated
class FieldworkAmendment8AnswerTest {
    @Test void anExplicitUnicodeValueReplacesTheOverrideAndPreservesTheInstanceId() throws Exception {
        String replacement = "Zoë & 李 <é> \"ق\"";
        var p = oneRow(clockForm(0), ORIGINAL, change("answer", replacement));
        assertEquals("old", value(p.original(), "answer"));
        assertEquals(replacement, value(p.result(), "answer"));
        String key = value(p.original(), "meta/instanceID");
        assertFalse(key.isBlank());
        assertEquals(key, value(p.result(), "meta/instanceID"));
        assertTrue(p.result().warnings().isEmpty());
        assertTrue(p.plan().problems().isEmpty());
    }

    @Test void standaloneVisitNeverAppliesCorrectionsEvenAfterThePlanHasRun() throws Exception {
        var form = clockForm(0);
        var cfg = config8(1, 1, ORIGINAL, change("answer", "new"));
        var plan = new Fieldwork(form, cfg);
        var result = plan.walkAll().get(0);
        var visit = plan.visits().get(0);
        var standalone = new FormWalker(form, cfg).walk(1, visit);
        same(new FormWalker(form, config8(1, 1, ORIGINAL)).walk(1, visit), standalone);
        assertEquals("old", value(standalone, "answer"));
        assertEquals("new", value(result, "answer"));
        assertTrue(result.end().isAfter(standalone.end()));
    }

    @ParameterizedTest @ValueSource(strings = {"empty", "zero", "same", "blank", "skipped"})
    void noActualChangeLeavesTheEntirePlanAlone(String mode) throws Exception {
        var form = question("string", mode.equals("skipped") ? "relevant=\"false()\"" : "");
        String extra = mode.equals("blank") ? "\"fields\":{\"answer\":{\"missingRate\":1}}" : ORIGINAL;
        String entry = edit("answer", mode.equals("same") ? "old" : "new", mode.equals("zero") ? 0 : 1);
        var p = compare(form, config8(4, 1, extra), config8(4, 1, extra + ","
                + (mode.equals("empty") ? corrections() : corrections(entry))));
        assertEquals(Set.of("blank", "skipped").contains(mode) ? "" : "old", value(p.original(), "answer"));
        sameRun(p.first(), p.last());
        assertEquals(p.baseline().visits(), p.plan().visits());
        assertEquals(p.baseline().warnings(), p.plan().warnings());
        assertTrue(p.plan().configWarnings().isEmpty());
    }

    @ParameterizedTest @ValueSource(strings = {"conversion", "constraint", "unoffered"})
    void anEngineRefusalNamesTheFieldAndRejectedValueAndLeavesNoSecondSession(String kind) throws Exception {
        String rejected = switch (kind) {
            case "constraint" -> "12345";
            case "unoffered" -> "unlisted";
            default -> "abcXYZ";
        };
        var form = kind.equals("unoffered") ? select("select1", "string", "")
                : question("int", "constraint=\". &lt; 50\"");
        var p = oneRow(form, "\"fields\":{\"answer\":{\"value\":\"10\"}}", change("answer", rejected));
        assertEquals("10", value(p.original(), "answer"));
        unchangedExceptWarnings(p.original(), p.result());
        assertWarning(p.result(), "answer", rejected);
        assertTrue(p.plan().warnings().isEmpty());
        assertTrue(p.plan().configWarnings().isEmpty());
    }

    @ParameterizedTest @ValueSource(strings = {"fixed", "singleton", "onlySpecial"})
    void noAlternativeKeepsTheAnswerAndWarnsOnTheSubmission(String kind) throws Exception {
        var form = switch (kind) {
            case "fixed" -> clockForm(0);
            case "singleton" -> fixture("<answer/>", bind("answer", "string", ""), choices("answer", "old"));
            default -> fixture("<answer>old</answer>", bind("answer", "string", ""),
                    choices("answer", "old", "99", "DK", "RF"));
        };
        String extra = kind.equals("fixed") ? ORIGINAL : "\"dontKnowCodes\":[\"DK\"],\"refuseCodes\":[\"RF\"]";
        var p = oneRow(form, extra, change("answer", null));
        assertEquals("old", value(p.original(), "answer"));
        unchangedExceptWarnings(p.original(), p.result());
        assertWarning(p.result(), "answer");
        assertTrue(p.plan().warnings().isEmpty());
    }

    @Test void aRejectedCorrectionDoesNotUndoASuccessfulOne() throws Exception {
        var form = clockForm("<bad/><answer/>", bind("bad", "int", "") + bind("answer", "string", ""),
                input("bad") + input("answer"));
        var p = oneRow(form, ORIGINAL, change("bad", "invalid"), change("answer", "new"));
        assertWarning(p.result(), "bad", "invalid");
        assertEquals(value(p.original(), "bad"), value(p.result(), "bad"));
        assertEquals("new", value(p.result(), "answer"));
        assertTrue(p.result().end().isAfter(p.original().end()));
    }

    @Test void implicitReplacementsRespectTextPoolsAndIntegerRangesAndAlwaysDiffer() throws Exception {
        var form = fixture("<word/><amount/>", bind("word", "string", "") + bind("amount", "int", ""),
                input("word") + input("amount"));
        String extra = "\"fields\":{\"word\":{\"texts\":[\"été\",\"冬\"]},\"amount\":{\"min\":42,\"max\":43}}";
        var p = compare(form, config8(24, 2, extra), config8(24, 2, extra,
                change("word", null), change("amount", null)));
        for (int i = 0; i < p.first().size(); i++) {
            for (String field : List.of("word", "amount")) {
                String old = value(p.first().get(i), field);
                String replacement = value(p.last().get(i), field);
                assertNotEquals(old, replacement);
                assertEquals(field.equals("word") ? Set.of("été", "冬") : Set.of("42", "43"), Set.of(old, replacement));
            }
        }
    }

    @Test void anImplicitChoiceMustBeOfferedAndExcludeEachNamedClassOfSpecialCode() throws Exception {
        var form = fixture("<answer>old</answer>", bind("answer", "string", ""),
                choices("answer", "old", "SPECIAL", "DK", "RF", "valid"));
        var cfg = config8(24, 2, "\"specialValues\":[\"SPECIAL\"],\"dontKnowCodes\":[\"DK\"],\"refuseCodes\":[\"RF\"]",
                change("answer", null));
        for (var row : new Fieldwork(form, cfg).walkAll()) assertEquals("valid", value(row, "answer"));
    }

    @Test void anExplicitOfferedSpecialCodeIsAllowed() throws Exception {
        var form = fixture("<answer/>", bind("answer", "string", ""), choices("answer", "old", "99"));
        var p = oneRow(form, ORIGINAL, change("answer", "99"));
        assertEquals("99", value(p.result(), "answer"));
    }

    @Test void aMultipleChoiceCorrectionReplacesTheEntireSelection() throws Exception {
        var p = oneRow(select("select", "string", ""), "\"fields\":{\"answer\":{\"value\":\"10 20\"}}",
                change("answer", "20 30"));
        assertEquals(Set.of("10", "20"), Set.of(value(p.original(), "answer").split(" ")));
        assertEquals(Set.of("20", "30"), Set.of(value(p.result(), "answer").split(" ")));
    }

    @Test void aGeneratedChoiceCanUseOnlyTheCurrentlyOfferedSubset() throws Exception {
        var form = form("<route>east</route><answer/>",
                bind("route", "string", "") + bind("answer", "string", ""), """
                <select1 ref="/data/answer"><label>Stop</label>
                  <itemset nodeset="instance('stops')/root/item[route = /data/route]">
                    <value ref="code"/><label ref="code"/>
                  </itemset>
                </select1>
                """, "", """
                <instance id="stops"><root>
                  <item><code>a</code><route>east</route></item>
                  <item><code>b</code><route>west</route></item>
                  <item><code>c</code><route>east</route></item>
                </root></instance>
                """);
        var p = compare(form, config8(16, 1, ""), config8(16, 1, "", change("answer", null)));
        for (int i = 0; i < p.first().size(); i++) {
            String before = value(p.first().get(i), "answer");
            assertTrue(Set.of("a", "c").contains(before));
            assertEquals(before.equals("a") ? "c" : "a", value(p.last().get(i), "answer"));
        }
    }
}
