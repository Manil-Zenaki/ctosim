package ctosim;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.AuditEvent.Type.*;
import static ctosim.FormWalkerAmendment12Support.*;
import static ctosim.FormWalkerTestSupport.*;
import static ctosim.TextAuditSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class TextAuditWalkTest {
    @Test void disabledAndManuallyBuiltSubmissionsHaveNoEvents() throws Exception {
        var form = survey();
        var plain = new FormWalker(form, SimulationConfig.defaults()).walk(1);
        var disabled = new FormWalker(form, config("\"goBackRate\":1")).walk(1);
        assertTrue(plain.audit().isEmpty());
        assertTrue(disabled.audit().isEmpty());
        sameInterview(plain, disabled);
        assertTrue(Submission.of(1, plain.instanceXml(), plain.start(), plain.end()).audit().isEmpty());
        assertTrue(Submission.of(1, plain.instanceXml(), plain.start(), plain.end(), plain.submitted()).audit().isEmpty());
        var event = new AuditEvent(START, plain.start(), 0, "", 0, List.of(), List.of());
        assertThrows(UnsupportedOperationException.class, () -> plain.audit().add(event));
    }

    @Test void oneQuestionHasExactlyFourImmutableOrderedEvents() throws Exception {
        var s = new FormWalker(single("int", ""), enabled(1)).walk(4);
        assertEquals(List.of(START, VISIT, EXIT, FINALIZE), s.audit().stream().map(AuditEvent::type).toList());
        assertEquals(List.of("answer"), fields(s));
        clocks(s, 0);
        continuous(visits(s), s.audit().get(0), s.audit().get(2));
        assertThrows(UnsupportedOperationException.class, () -> s.audit().remove(1));
        assertThrows(UnsupportedOperationException.class, () -> s.audit().set(0, s.audit().get(1)));
    }

    @Test void laterRelevanceDoesNotInventAVisitAndOrdinaryGroupsHaveSeparateScreens() throws Exception {
        var form = fixture("<g><late/><early/><switcher/><other/></g>",
                bind("g/late","string","relevant=\"/data/g/switcher = 1\"")
                + bind("g/early","int","relevant=\"not(/data/g/switcher = 1)\"")
                + bind("g/switcher","int","") + bind("g/other","int",""),
                "<group ref=\"/data/g\">" + input("g/late") + input("g/early") + input("g/switcher")
                + input("g/other") + "</group>");
        var s = walk(form, "\"textAudits\":true,\"goBackRate\":0,\"missingRate\":0,"
                + "\"fields\":{\"switcher\":{\"value\":\"1\"}}");
        assertEquals("1", value(s, "g/switcher"));
        assertEquals(List.of("g[1]/early", "g[1]/switcher", "g[1]/other"), fields(s));
        clocks(s, 0);
        continuous(visits(s), s.audit().get(0), s.audit().get(4));
    }

    @Test void notesShareTimeWithTheNextQuestionOrWithThePreviousAtTheEnd() throws Exception {
        var form = fixture("<a/><split/><intro/><locked>ok</locked><blank/><tail/><hidden/><skip/><later/>",
                bind("a","int","") + screenBind("split") + bind("intro","string","readonly=\"true()\"")
                + bind("locked","string","readonly=\"true()\"") + bind("blank","string","")
                + bind("tail","string","readonly=\"true()\"") + bind("hidden","int","calculate=\"3\"")
                + bind("skip","string","relevant=\"false()\"")
                + bind("later","string","readonly=\"true()\" relevant=\"false()\""),
                input("a") + input("split") + input("intro") + input("locked") + input("skip")
                + input("blank") + input("later") + input("tail"));
        var cfg = settings("\"goBackRate\":0,\"exportNotes\":true,\"fields\":{\"blank\":{\"missingRate\":1}}");
        var s = new FormWalker(form, cfg.withTextAudits(true)).walk(1);
        sameInterview(new FormWalker(form, cfg).walk(1), s);
        assertEquals("", value(s, "blank"));
        assertEquals(List.of("a", "intro", "locked", "blank", "tail"), fields(s));
        clocks(s, 0);
        continuous(visits(s), s.audit().get(0), s.audit().get(6));
        assertSecond(s, "split", visits(s).get(1).formTime());
        for (var v : visits(s)) {
            assertEquals(List.of(), v.choiceValues());
            assertEquals(List.of(), v.choiceLabels());
        }
    }

    @ParameterizedTest @ValueSource(strings = {"field-list", "table-list"})
    void outermostScreenGroupsAllDisplayedChildrenSeparatelyPerRepeat(String appearance) throws Exception {
        var form = fixture("<before/><n>2</n><row jr:template=\"\"><g><x/><inner><y/><z/></inner><off/></g></row><after/>",
                bind("before","int","") + bind("n","int","readonly=\"true()\"")
                + bind("row/g/x","int","") + bind("row/g/inner/y","int","")
                + bind("row/g/inner/z","int","") + bind("row/g/off","int","relevant=\"false()\"")
                + bind("after","int",""),
                input("before") + "<repeat nodeset=\"/data/row\" jr:count=\"/data/n\">"
                + "<group ref=\"/data/row/g\" appearance=\"" + appearance + "\">" + input("row/g/x")
                + "<group ref=\"/data/row/g/inner\" appearance=\"field-list\">"
                + input("row/g/inner/y") + input("row/g/inner/z") + "</group>"
                + input("row/g/off") + "</group></repeat>" + input("after"));
        var s = new FormWalker(form, enabled(0)).walk(2);
        assertEquals(List.of("before", "row[1]/g[1]/x", "row[1]/g[1]/inner[1]/y", "row[1]/g[1]/inner[1]/z",
                "row[2]/g[1]/x", "row[2]/g[1]/inner[1]/y", "row[2]/g[1]/inner[1]/z", "after"), fields(s));
        var v = visits(s);
        clocks(s, 0);
        for (int first : List.of(1, 4)) {
            sameScreen(v.get(first), v.get(first + 1));
            sameScreen(v.get(first), v.get(first + 2));
        }
        continuous(List.of(v.get(0), v.get(1), v.get(4), v.get(7)), s.audit().get(0), s.audit().get(9));
    }

    private static void sameScreen(AuditEvent a, AuditEvent b) {
        assertEquals(a.at(), b.at());
        assertEquals(a.formTime(), b.formTime());
        assertEquals(a.duration(), b.duration());
    }

    @Test void sharedScreenUsesTheSumAndIsRevisitedAsAUnit() throws Exception {
        var form = fixture("<first/><t1/><panel><x/><y/></panel><t2/><last/>",
                bind("first","int","") + screenBind("t1") + bind("panel/x","int","")
                + bind("panel/y","int","") + screenBind("t2") + bind("last","int",""),
                input("first") + input("t1") + "<group ref=\"/data/panel\" appearance=\"field-list\">"
                + input("panel/x") + input("panel/y") + "</group>" + input("t2") + input("last"));
        for (double rate : List.of(0d, 1d)) {
            var s = new FormWalker(form, enabled(rate)).walk(1);
            var screens = new ArrayList<AuditEvent>();
            var v = visits(s);
            for (int i = 0; i < v.size(); i++) {
                var e = v.get(i);
                screens.add(e);
                if (e.field().equals("panel[1]/x")) {
                    var next = v.get(++i);
                    assertEquals("panel[1]/y", next.field());
                    sameScreen(e, next);
                } else assertTrue(List.of("first", "last").contains(e.field()));
            }
            var names = screens.stream().map(AuditEvent::field).toList();
            int last = names.indexOf("last");
            assertEquals(rate == 0 ? List.of("first","panel[1]/x")
                    : List.of("first","panel[1]/x","first","panel[1]/x"), names.subList(0, last));
            assertSecond(s, "t1", screens.get(1).formTime());
            assertSecond(s, "t2", screens.get(last).formTime());
            continuous(screens, s.audit().get(0), s.audit().get(v.size() + 1));
        }
    }

    private static void assertSecond(Submission s, String marker, long millis) throws Exception {
        assertEquals(Long.parseLong(value(s, marker)), millis / 1000, marker);
    }

    @ParameterizedTest @ValueSource(doubles = {0, 0.05, 0.4, 1})
    void excursionsRetraceOneToThreeScreensUsingOnlyTheOriginBudget(double rate) throws Exception {
        int count = 12;
        var cfg = rate == .05 ? settings("\"textAudits\":true") : enabled(rate);
        var walker = new FormWalker(timeline(count, "0"), cfg);
        int eligible = 0, excursions = 0, five = 0, six = 0;
        for (int n = 1; n <= 100; n++) {
            var s = walker.walk(n);
            var v = visits(s);
            clocks(s, 0);
            assertEquals(v.size() + 3, s.audit().size());
            continuous(v, s.audit().get(0), s.audit().get(v.size() + 1));
            assertSecond(s, "elapsed", s.audit().get(v.size() + 2).formTime());
            var doc = xml(s);
            long prior = 0;
            int cursor = 0;
            for (int i = 1; i <= count; i++) {
                long end = Long.parseLong(doc.getElementsByTagNameNS("*", "s" + i).item(0).getTextContent());
                long budget = end - prior;
                var arrival = v.get(cursor++);
                assertEquals("q" + i, arrival.field());
                if (i > 1) assertEquals(prior, arrival.formTime() / 1000, "cost charged to the wrong screen");
                prior = end;
                boolean back = cursor < v.size() && !v.get(cursor).field().equals("q" + (i + 1));
                if (i == 1 || budget < 6) {
                    assertFalse(back, "first screen or under six seconds");
                    if (i > 1) five++;
                    continue;
                }
                eligible++;
                if (budget == 6) six++;
                if (rate == 0 || rate == 1) assertEquals(rate == 1, back, "budget " + budget);
                if (!back) continue;
                excursions++;
                int depth = 0;
                while (cursor < v.size() && v.get(cursor).field().equals("q" + (i - depth - 1))) {
                    depth++;
                    cursor++;
                }
                bounded(1, depth, Math.min(3, i - 1), "backward steps");
                for (int j = i - depth + 1; j <= i; j++) assertEquals("q" + j, v.get(cursor++).field());
            }
            assertEquals(v.size(), cursor, "unexpected trailing visits");
        }
        assertTrue(five > 0 && six > 0, "exercise both sides of the six-second cutoff");
        double sigma = Math.sqrt(eligible * rate * (1 - rate));
        assertEquals(eligible * rate, excursions, 6 * sigma, "rate per eligible screen");
    }

    @Test void exactMinimumLeavesNoBudgetForGoingBack() throws Exception {
        var s = new FormWalker(timeline(4, "75"), enabled(1)).walk(1);
        assertEquals(List.of("q1","q2","q3","q4"), fields(s));
        for (var v : visits(s)) assertTrue(v.duration() >= 75_000);
        clocks(s, 0);
        continuous(visits(s), s.audit().get(0), s.audit().get(5));
    }

    @Test void violationListDeterminesWhichCumulativeVisitTimesMustFallShort() throws Exception {
        var form = fixture("<q1/><q2/><q3/><speed/>",
                IntStream.rangeClosed(1, 3).mapToObj(i -> bind("q" + i, "int", "ct:minimum-seconds=\"60.5\""))
                        .reduce("", String::concat) + bind("speed", "string", "ct:speed-violations=\"list\""),
                input("q1") + input("q2") + input("q3"));
        var cfg = config("\"seed\":468,\"speedViolationRate\":0.5,\"textAudits\":true,\"goBackRate\":1");
        var walker = new FormWalker(form, cfg);
        int violations = 0;
        for (int n = 1; n <= 40; n++) {
            var s = walker.walk(n);
            var recorded = List.of(value(s, "speed").split(","));
            for (String name : List.of("q1","q2","q3")) {
                long total = visits(s).stream().filter(v -> v.field().equals(name)).mapToLong(AuditEvent::duration).sum();
                assertTrue(total > 0);
                assertEquals(recorded.contains(name), total < 60_500, name + " total ms " + total);
                if (recorded.contains(name)) violations++;
            }
        }
        assertTrue(violations > 0 && violations < 120);
    }

    @Test void recordingNeverPerturbsAWalkAndReplayingOutOfOrderIsStable() throws Exception {
        var form = timeline(9, "0");
        var cfg = enabled(.6);
        var walker = new FormWalker(form, cfg);
        var plain = new FormWalker(form, cfg.withTextAudits(false));
        var forward = new FormWalker(form, enabled(0));
        assertEquals(plain.configWarnings(), walker.configWarnings());
        var first = walker.walk(12);
        walker.walk(15);
        assertEquals(first.audit(), walker.walk(12).audit());
        assertEquals(first.audit(), new FormWalker(timeline(9, "0"), cfg).walk(12).audit());
        assertNotEquals(first.audit(), new FormWalker(form, cfg.withSeed(104)).walk(12).audit());
        sameInterview(plain.walk(12), first);
        sameInterview(forward.walk(12), first);
    }
}
