package ctosim;

import java.util.List;
import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerTestSupport.*;
import static ctosim.FormWalkerRepairSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerRepairTest {
    @Test void bothRulesReconcileFiftyTotalsWithoutRedrawingTheParts() throws Exception {
        LoadedForm form = loadXml(resource("amendment14/totals.xml"));
        String range = "\"integerRange\":{\"min\":1,\"max\":30}";
        FormWalker baseline = new FormWalker(form, settings(range));
        var walkers = List.of(
                new FormWalker(form, settings(range, rules(rule("check_total", "n_total")))),
                new FormWalker(form, settings(range, rules(ANY))));
        int mismatches = 0;
        for (int n = 1; n <= 50; n++) {
            Submission original = baseline.walk(n);
            String before = value(original, "n_total");
            String wage = value(original, "n_wage");
            String own = value(original, "n_own");
            String sum = Integer.toString(Integer.parseInt(wage) + Integer.parseInt(own));
            assertTrue(original.repairs().isEmpty());
            if (!before.equals(sum)) mismatches++;
            for (FormWalker walker : walkers) {
                Submission s = walker.walk(n);
                assertEquals(n, s.number());
                assertEquals(wage, value(s, "n_wage"));
                assertEquals(own, value(s, "n_own"));
                assertEquals(sum, value(s, "n_sum"));
                assertEquals(sum, value(s, "n_total"));
                assertEquals("", value(s, "check_total"));
                assertFalse(value(s, "last").isBlank());
                clean(s);
                if (before.equals(sum)) {
                    assertTrue(s.repairs().isEmpty());
                } else {
                    change(s, "check_total", "n_total", before, sum);
                    String path = original.unsatisfiedConstraints().get(0).path();
                    assertEquals(path, onlyChange(s).blockerPath());
                    assertEquals(path.replace("check_total", "n_total"), onlyChange(s).path());
                }
            }
        }
        assertTrue(mismatches > 0);
    }

    @Test void anUnrelatedRuleLeavesEvenTheFailureAndRandomSequenceUnchanged() throws Exception {
        LoadedForm f = simpleGate("/data/a != 7");
        Submission plain = run(f);
        failed(plain, "stop", false);
        for (Submission other : List.of(run(f, rules()), run(f, rules(rule("b", "a"))))) {
            assertSameSubmission(plain, other);
            assertEquals(plain.submitted(), other.submitted());
            assertEquals(plain.unsatisfiedConstraints(), other.unsatisfiedConstraints());
            assertTrue(other.repairs().isEmpty());
        }
    }

    @Test void namedRuleWinsInEitherPositionAndItsFixOrderBeatsReferenceOrder() throws Exception {
        LoadedForm f = simpleGate("/data/a != 2 and /data/b != 3");
        String named = rule("stop", "b", "a");
        for (String repairs : List.of(rules(ANY, named), rules(named, ANY))) {
            Submission s = run(f, repairs);
            change(s, "stop", "b", "1", "3");
            assertEquals("1", value(s, "a"));
        }
    }

    @Test void failedNamedRuleCannotFallBackToWildcardOrLeakTrialAnswers() throws Exception {
        LoadedForm f = simpleGate("/data/a != 7");
        Submission s = run(f, rules(ANY, rule("stop", "b")));
        failed(s, "stop", false);
        assertEquals("1", value(s, "a"));
        assertEquals("1", value(s, "b"));
        assertEquals(run(f).unsatisfiedConstraints(), s.unsatisfiedConstraints());
    }

    @Test void successfulOrdinaryConstraintSearchPrecedesAnyRepair() throws Exception {
        LoadedForm f = form("<a>1</a><stop/>",
                bind("a", "int", "") + bind("stop", "string",
                        "constraint=\". = 'ok' or /data/a = 2\" required=\"true()\""),
                input("a") + choice("stop", "bad", "ok"));
        Submission s = run(f, "\"fields\":{\"stop\":{\"value\":\"bad\"}}", rules(ANY));
        clean(s);
        assertEquals("ok", value(s, "stop"));
        assertEquals("1", value(s, "a"));
        assertTrue(s.repairs().isEmpty());
    }

    @Test void anOrdinaryMissingAnswerIsNotBlockedEvenWithAnImpossibleConstraint() throws Exception {
        LoadedForm f = form("<a>1</a><stop/>",
                bind("a", "int", "") + bind("stop", "string", "constraint=\"/data/a = 2\""),
                input("a") + check("stop"));
        Submission s = run(f, "\"fields\":{\"stop\":{\"missingRate\":1}}", rules(ANY));
        clean(s);
        assertEquals("", value(s, "stop"));
        assertEquals("1", value(s, "a"));
        assertTrue(s.repairs().isEmpty());
    }

    @Test void anUnofferedFixedAnswerIsAConversionFailureAndNeverTriggersRepair() throws Exception {
        LoadedForm f = form("<a>1</a><stop/>", bind("a", "int", "")
                + bind("stop", "string", "required=\"true()\" constraint=\"/data/a = 2\""),
                input("a") + check("stop"));
        String fields = "\"fields\":{\"stop\":{\"value\":\"unlisted\"}}";
        Submission s = run(f, fields, rules(ANY));
        assertEquals(run(f, fields).warnings(), s.warnings());
        assertWarning(s, "stop", "unlisted");
        assertEquals("1", value(s, "a"));
        assertEquals("", value(s, "stop"));
        assertTrue(s.repairs().isEmpty());
        assertTrue(s.unsatisfiedConstraints().isEmpty());
    }

    @Test void emptyChoiceListDoesNotTriggerARepairOfItsFilter() throws Exception {
        LoadedForm f = form("<a>1</a><stop/>",
                bind("a", "int", "") + bind("stop", "string", "constraint=\"/data/a = 2\""),
                input("a") + """
                <select1 ref="/data/stop"><label>Filtered</label>
                  <itemset nodeset="instance('choices')/root/item[code = /data/a]">
                    <label ref="code"/><value ref="code"/>
                  </itemset>
                </select1>
                """, "", """
                <instance id="choices"><root><item><code>2</code></item></root></instance>
                """);
        Submission s = run(f, rules(ANY));
        assertEquals(run(f).warnings(), s.warnings());
        assertEquals("1", value(s, "a"));
        assertEquals("", value(s, "stop"));
        assertTrue(s.repairs().isEmpty());
        assertTrue(s.unsatisfiedConstraints().isEmpty());
    }

    @Test void optionalJointRepairMustEitherCompleteOrLeaveBothAnswersIntact() throws Exception {
        LoadedForm f = simpleGate("/data/a != 2 or /data/b != 2");
        Submission s = run(f, "\"integerRange\":{\"min\":1,\"max\":2}", rules(ANY));
        if (s.repairs().isEmpty()) {
            failed(s, "stop", false);
            assertEquals("1", value(s, "a"));
            assertEquals("1", value(s, "b"));
        } else {
            clean(s);
            assertEquals(List.of("a", "b"), s.repairs().stream().map(Repair::field).sorted().toList());
            for (Repair r : s.repairs()) {
                assertEquals(s.number(), r.submission());
                assertEquals("stop", r.blocker());
                assertEquals("1", r.before());
                assertEquals("2", r.after());
                assertEquals(r.after(), value(s, r.field()));
            }
        }
    }

    @Test void replayIsRepeatableAcrossWalkOrderAndIndependentWalkers() throws Exception {
        LoadedForm f = form("<a>1</a><stop/><last/>",
                bind("a", "int", "") + gate("stop", "/data/a = 1") + bind("last", "string", ""),
                input("a") + check("stop") + input("last"));
        SimulationConfig cfg = settings(rules(ANY));
        FormWalker walker = new FormWalker(f, cfg);
        Submission first = walker.walk(12);
        Repair r = onlyChange(first);
        walker.walk(8);
        for (Submission again : List.of(walker.walk(12), new FormWalker(f, cfg).walk(12))) {
            assertSameSubmission(first, again);
            assertEquals(first.submitted(), again.submitted());
            assertEquals(List.of(r), again.repairs());
            clean(again);
        }
    }

    @Test void repairHistoriesIncludingBothFactoryOverloadsAreUnmodifiable() throws Exception {
        LoadedForm f = simpleGate("/data/a != 2");
        Submission s = run(f, rules(ANY));
        Repair r = onlyChange(s);
        assertThrows(UnsupportedOperationException.class, () -> s.repairs().remove(0));
        for (Submission empty : List.of(run(f),
                Submission.of(1, s.instanceXml(), s.start(), s.end()),
                Submission.of(1, s.instanceXml(), s.start(), s.end(), s.submitted()))) {
            assertTrue(empty.repairs().isEmpty());
            assertThrows(UnsupportedOperationException.class, () -> empty.repairs().add(r));
        }
    }
}
