package ctosim;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerTestSupport.*;
import static ctosim.FormWalkerRepairSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerRepairReplayTest {
    private static final String FIELDS = """
            "fields":{"driver":{"value":1},"dependent":{"expr":"/data/driver"},
                      "empty":{"missingRate":1}}
            """;
    private static final String FIX = rules(rule("stop", "driver"));

    @Test void replayDropsOldBranchFillsNewBranchAndRedrawsOnlyInvalidAnswers() throws Exception {
        LoadedForm f = loadXml(resource("amendment14/replay.xml"));
        Submission original = run(f, FIELDS);
        Submission s = run(f, FIELDS, FIX);
        change(s, "stop", "driver", "1", "2");
        assertFalse(value(original, "old").isBlank());
        assertEquals("", value(s, "old"));
        assertFalse(value(s, "fresh").isBlank());
        assertEquals("1", value(original, "dependent"));
        assertEquals("2", value(s, "dependent"));
        assertFalse(value(s, "stable").isBlank());
        assertEquals(value(original, "stable"), value(s, "stable"));
        assertEquals("", value(s, "empty"));
        assertFalse(value(s, "tail").isBlank());
    }

    @Test void onlyTheChangeNewBranchAndInvalidatedAnswerAddQuestionTime() throws Exception {
        Submission s = run(loadXml(resource("amendment14/replay.xml")), FIELDS, FIX);
        // Driver, old, dependent, empty, tail cost 100 each, stable 500.
        // Driver again, fresh and dependent again cost 100 each. Allow up to
        // one ordinary interval for the unsuccessful visit to the blocker.
        long wall = seconds(s);
        assertTrue(wall >= 1300 && wall <= 1360, "elapsed seconds " + wall);
        assertEquals(Long.toString(wall), value(s, "elapsed"));
    }

    @Test void aFilteredOutChoiceIsGivenAgainWithoutASecondRepairRecord() throws Exception {
        LoadedForm f = form("<driver>1</driver><answer/><stop/>",
                bind("driver", "int", "") + bind("answer", "string", "")
                + gate("stop", "/data/driver != 2"),
                input("driver") + """
                <select1 ref="/data/answer"><label>Code</label>
                  <itemset nodeset="instance('codes')/root/item[parent = /data/driver]">
                    <label ref="name"/><value ref="name"/>
                  </itemset>
                </select1>
                """ + check("stop"), "", """
                <instance id="codes"><root>
                  <item><parent>1</parent><name>before</name></item>
                  <item><parent>2</parent><name>after</name></item>
                </root></instance>
                """);
        assertEquals("before", value(run(f), "answer"));
        Submission s = run(f, rules(ANY));
        change(s, "stop", "driver", "1", "2");
        assertEquals("after", value(s, "answer"));
    }

    private static LoadedForm lateBlock() throws Exception {
        return form("<early/><driver/><old/><fresh/><tail/>",
                bind("early", "string", "required=\"true()\" "
                        + "constraint=\"string(/data/driver) = '' or /data/driver = 7\"")
                + bind("driver", "int", "")
                + bind("old", "string", "relevant=\"/data/driver = 1\"")
                + bind("fresh", "string", "relevant=\"/data/driver = 7\"")
                + bind("tail", "string", ""),
                check("early") + input("driver") + input("old") + input("fresh") + input("tail"));
    }

    @Test void aFinalCheckCanChangeALaterAnswerAndReplayTheEntireForm() throws Exception {
        LoadedForm f = lateBlock();
        String field = "\"fields\":{\"driver\":{\"value\":1}}";
        Submission original = run(f, field);
        failed(original, "early", true);
        Submission s = run(f, field, rules(rule("early", "driver")));
        change(s, "early", "driver", "1", "7");
        assertEquals("ok", value(s, "early"));
        assertEquals("", value(s, "old"));
        assertFalse(value(s, "fresh").isBlank());
        assertEquals(value(original, "tail"), value(s, "tail"));
    }

    @Test void failedEndRepairClearsTheQuestionAndKeepsOriginalReferenceSnapshot() throws Exception {
        LoadedForm f = lateBlock();
        String field = "\"fields\":{\"driver\":{\"value\":1}}";
        Submission s = run(f, field, rules(rule("early", "tail")));
        failed(s, "early", true);
        assertEquals("1", value(s, "driver"));
        Submission original = run(f, field);
        assertEquals(value(original, "tail"), value(s, "tail"));
        assertEquals(original.unsatisfiedConstraints(), s.unsatisfiedConstraints());
        assertEquals("1", s.unsatisfiedConstraints().get(0).references().get("driver"));
    }

    @Test void newBlockerEncounteredOnTheWayBackIsRepairedInChronologicalOrder() throws Exception {
        LoadedForm f = form("<a>1</a><b>1</b><earlier/><later/><last/>",
                bind("a", "int", "") + bind("b", "int", "")
                + gate("earlier", "/data/a = 2 and /data/b != 3")
                + gate("later", "/data/a != 2") + bind("last", "string", ""),
                input("a") + input("b") + check("earlier") + check("later") + input("last"));
        Submission s = run(f, rules(rule("earlier", "b"), rule("later", "a")));
        clean(s);
        assertEquals(List.of("later", "earlier"), s.repairs().stream().map(Repair::blocker).toList());
        assertEquals(List.of("a", "b"), s.repairs().stream().map(Repair::field).toList());
        assertEquals(List.of("2", "3"), s.repairs().stream().map(Repair::after).toList());
        assertEquals("2", value(s, "a"));
        assertEquals("3", value(s, "b"));
        assertFalse(value(s, "last").isBlank());
    }

    @Test void atLeastTenIndependentRepairsAreAllowedOnEverySubmission() throws Exception {
        StringBuilder nodes = new StringBuilder(), binds = new StringBuilder(), body = new StringBuilder();
        for (int i = 1; i <= 10; i++) {
            String field = "a" + i, stop = "stop" + i;
            nodes.append("<").append(field).append(">1</").append(field).append("><").append(stop).append("/>");
            binds.append(bind(field, "int", "")).append(gate(stop, "/data/" + field + " != 2"));
            body.append(input(field)).append(check(stop));
        }
        FormWalker walker = new FormWalker(form(nodes.toString(), binds.toString(), body.toString()),
                settings(rules(ANY)));
        for (int n : List.of(1, 2)) {
            Submission s = walker.walk(n);
            clean(s);
            assertEquals(10, s.repairs().size());
            for (int i = 1; i <= 10; i++) {
                Repair r = s.repairs().get(i - 1);
                assertEquals(n, r.submission());
                assertEquals("stop" + i, r.blocker());
                assertEquals("a" + i, r.field());
                assertEquals("2", value(s, r.field()));
            }
        }
    }

    @Test void contradictoryChecksEventuallyLeaveAReportedBlockAndContinue() throws Exception {
        LoadedForm f = form("<a>1</a><one/><two/><tail/>",
                bind("a", "int", "") + gate("one", "/data/a != 1") + gate("two", "/data/a != 2")
                + bind("tail", "string", ""), input("a") + check("one") + check("two") + input("tail"));
        Submission s = assertTimeoutPreemptively(Duration.ofSeconds(30), () -> run(f,
                "\"integerRange\":{\"min\":1,\"max\":2}", rules(ANY)));
        assertTrue(s.repairs().size() >= 10);
        String blocked = value(s, "a").equals("1") ? "two" : "one";
        assertTrue(s.unsatisfiedConstraints().stream().anyMatch(u -> u.field().equals(blocked)));
        assertWarning(s, blocked, "could not be satisfied");
        assertWarning(s, blocked, "required");
        assertEquals("", value(s, blocked));
        assertFalse(value(s, "tail").isBlank());
    }
}
