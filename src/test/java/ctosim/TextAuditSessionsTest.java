package ctosim;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

import static ctosim.AuditEvent.Type.*;
import static ctosim.FieldworkAmendment8Support.*;
import static ctosim.FormWalkerAmendment12Support.*;
import static ctosim.FormWalkerRepairSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static ctosim.TextAuditSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class TextAuditSessionsTest {
    @Test void pauseAfterTheOnlyQuestionDoesNotCreateAnotherVisit() throws Exception {
        var cfg = pausedSettings("\"textAudits\":true,\"goBackRate\":1");
        var s = pause(timeline(1,"0"),cfg).submission();
        var events = s.audit();
        assertEquals(List.of(START,VISIT,EXIT,REOPEN,EXIT,FINALIZE),
                events.stream().map(AuditEvent::type).toList());
        long closed = 1000 * (seconds(s) - Long.parseLong(value(s,"elapsed")));
        assertTrue(closed > 0);
        clocks(s, closed);
        checkGap(events.get(2), events.get(3), closed);
        continuous(visits(s), events.get(0), events.get(2));
    }

    @Test void pauseInsideAFieldListWaitsForAllItsFieldsAndExcludesClosedTime() throws Exception {
        // Even 80% of (600 + 60 + 60) seconds is reached by the first question.
        var form = fixture("<panel><a/><b/></panel><c/>",
                bind("panel/a","int","ct:minimum-seconds=\"600\"") + bind("panel/b","int","") + bind("c","int",""),
                "<group ref=\"/data/panel\" appearance=\"field-list\">" + input("panel/a") + input("panel/b")
                + "</group>" + input("c"));
        var cfg = pausedSettings("\"textAudits\":true,\"goBackRate\":0");
        var run = pause(form, cfg);
        var s = run.submission();
        var e = s.audit();
        assertEquals(List.of(START,VISIT,VISIT,EXIT,REOPEN,VISIT,EXIT,FINALIZE),
                e.stream().map(AuditEvent::type).toList());
        assertEquals(List.of("panel[1]/a","panel[1]/b","c"), fields(s));
        assertEquals(e.get(1).formTime(), e.get(2).formTime());
        assertEquals(e.get(1).duration(), e.get(2).duration());
        long closed = (seconds(s) - seconds(run.withoutPause())) * 1000;
        assertTrue(closed > 0);
        assertEquals(seconds(run.withoutPause()), Long.parseLong(value(s, "elapsed")));
        clocks(s, closed);
        continuous(List.of(e.get(1)), e.get(0), e.get(3));
        continuous(List.of(e.get(5)), e.get(4), e.get(6));
        checkGap(e.get(3), e.get(4), closed);
        var plain = pause(form, cfg.withTextAudits(false));
        sameInterview(plain.submission(), s);
        assertEquals(plain.plan().problems(), run.plan().problems());
        assertEquals(plain.plan().visits(), run.plan().visits());
        assertEquals(plain.plan().warnings(), run.plan().warnings());
    }

    private static void checkGap(AuditEvent previous, AuditEvent reopen, long gap) {
        bounded(0, reopen.formTime() - previous.formTime(), 1000, "form time during closure");
        bounded(gap - 1000, Duration.between(previous.at(), reopen.at()).toMillis(), gap + 1000, "device gap");
    }

    @Test void correctionReopensOnceVisitsOnlyNewAnswersAndDoesNotGoBack() throws Exception {
        var form = clockForm("<kept/><answer/><extra/><more/><last/>",
                bind("kept","string","") + bind("answer","string","")
                + bind("extra","int","relevant=\"/data/answer = 'new'\"")
                + bind("more","int","relevant=\"/data/answer = 'new'\"") + bind("last","int",""),
                input("kept") + input("answer") + input("extra") + input("more") + input("last"));
        var pair = oneRow(form, ORIGINAL + ",\"textAudits\":true,\"goBackRate\":1", change("answer","new"));
        var s = pair.result();
        var events = s.audit();
        int first = events.stream().map(AuditEvent::type).toList().indexOf(FINALIZE);
        assertTrue(first > 0);
        assertEquals(pair.original().end(), events.get(first).at().withNano(0));
        assertEquals(seconds(pair.original()), events.get(first).formTime() / 1000);
        var tail = events.subList(first + 1, events.size());
        assertEquals(List.of(REOPEN,VISIT,VISIT,VISIT,EXIT,FINALIZE), tail.stream().map(AuditEvent::type).toList());
        assertEquals(List.of("answer","extra","more"), tail.subList(1,4).stream().map(AuditEvent::field).toList());
        assertEquals("new", value(s,"answer"));
        long closed = (seconds(s) - Long.parseLong(value(s,"elapsed"))) * 1000;
        assertTrue(closed > 0);
        clocks(s, closed);
        checkGap(events.get(first), tail.get(0), closed);
        bounded(30_000, tail.get(1).formTime() - tail.get(0).formTime(), 180_000, "finding the question");
        assertEquals(finish(tail.get(1)), tail.get(2).formTime());
        assertEquals(finish(tail.get(2)), tail.get(3).formTime());
        bounded(0, tail.get(4).formTime() - finish(tail.get(3)), 40_000, "second closing");
    }

    @Test void resentCopyKeepsOriginalEventsDespiteItsOwnInstanceId() throws Exception {
        var cfg = FormWalkerAmendment12Support.settings(2,1,"\"textAudits\":true,\"goBackRate\":1")
                .withProblems(InjectedProblemsTestSupport.only("resent", .5));
        var plan = new Fieldwork(timeline(4,"0"), cfg);
        var rows = plan.walkAll();
        assertTrue(plan.problems().stream().anyMatch(p -> p.problem().equals("resent")));
        assertNotEquals(value(rows.get(0),"meta/instanceID"), value(rows.get(1),"meta/instanceID"));
        assertFalse(rows.get(0).audit().isEmpty());
        assertEquals(rows.get(0).audit(), rows.get(1).audit());
    }

    @Test void stillRelevantBlockIsRetriedAfterTheFixAndDependentAnswer() throws Exception {
        var form = form("<a/><b/><keep/><stop/>",
                bind("a","string","") + bind("b","string","required=\"true()\" constraint=\". = /data/a\"")
                + bind("keep","int","") + bind("stop","string","required=\"true()\" constraint=\"/data/a = '2'\""),
                choice("a","1","2") + choice("b","1","2") + input("keep") + check("stop"));
        var cfg = FormWalkerRepairSupport.settings("\"goBackRate\":0", "\"fields\":{\"a\":{\"value\":\"1\"}}",
                rules(rule("stop","a")));
        var s = new FormWalker(form, cfg.withTextAudits(true)).walk(17);
        assertEquals(1, s.repairs().size());
        assertEquals(List.of("a","b","keep","stop","a","b","stop"), fields(s));
        sameInterview(new FormWalker(form,cfg).walk(17), s);
        clocks(s,0);
        continuous(visits(s), s.audit().get(0), s.audit().get(8));
    }

    @Test void repairHidesTheBlockAndRetiredQuestionsStayOutOfLaterExcursions() throws Exception {
        var form = form("<a/><old/><stop/><next/><end/>",
                bind("a","string","") + bind("old","int","relevant=\"/data/a = '1'\"")
                + gate("stop","/data/a = '1'") + bind("next","int","") + bind("end","int",""),
                choice("a","1","2") + input("old") + check("stop") + input("next") + input("end"));
        for (int rate : List.of(0,1)) {
            var s = FormWalkerRepairSupport.run(form, "\"textAudits\":true,\"goBackRate\":" + rate,
                    "\"fields\":{\"a\":{\"value\":\"1\"}}", rules(rule("stop","a")));
            assertEquals(1, s.repairs().size());
            var names = fields(s);
            if (rate == 0) assertEquals(List.of("a","old","stop","a","next","end"), names);
            int next = names.indexOf("next");
            assertTrue(next > 0);
            assertTrue(names.subList(next, names.size()).stream().noneMatch(List.of("old","stop")::contains));
        }
    }

    @Test void failedConstraintRecordsAndWarningsSurviveAuditing() throws Exception {
        var form = form("<q/><stop/>", bind("q","int","") + gate("stop","true()"), input("q") + check("stop"));
        var cfg = enabled(0);
        var s = new FormWalker(form,cfg).walk(1);
        assertEquals(List.of("q","stop"), fields(s));
        assertFalse(s.unsatisfiedConstraints().isEmpty());
        assertFalse(s.warnings().isEmpty());
        sameInterview(new FormWalker(form,cfg.withTextAudits(false)).walk(1), s);
    }
}
