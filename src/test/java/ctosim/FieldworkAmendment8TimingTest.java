package ctosim;

import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;

import static ctosim.FieldworkAmendment8Support.*;
import static ctosim.FieldworkTestSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

@Isolated
class FieldworkAmendment8TimingTest {
    @Test void metadataUploadAndDurationFollowTheSecondFinalisationButStartAndOnceAreFrozen() throws Exception {
        var form = clockForm(0);
        var p = compare(form, config8(32, 2, ORIGINAL), config8(32, 2, ORIGINAL, change("answer", "new")));
        for (int i = 0; i < p.first().size(); i++) {
            var first = p.first().get(i);
            var last = p.last().get(i);
            assertEquals(first.start(), last.start());
            assertEquals(value(first, "started"), value(last, "started"));
            assertEquals(value(first, "meta/instanceID"), value(last, "meta/instanceID"));
            assertEquals(value(first, "frozen"), value(last, "frozen"));
            FormWalkerAmendment12Support.metadata(last);
            checkUpload(first, last);
            long edit = editingSeconds(first, last);
            between(30 + 5, 180 + 60, edit, "second session seconds");
            FormWalkerAmendment12Support.totals(last, seconds(first) + edit);
            var reopened = last.end().minusSeconds(edit);
            assertFalse(reopened.isBefore(first.end().plusMinutes(1)),
                    "Reopening must be at least one minute after the form's first finalisation");
            assertEquals(first.end().toLocalDate(), last.end().toLocalDate());
        }
    }

    @Test void manyCorrectionsShareOneOpeningAndEachAnswerTakesItsUsualMinimumTime() throws Exception {
        var nodes = new StringBuilder();
        var binds = new StringBuilder();
        var controls = new StringBuilder();
        var entries = new String[7];
        for (int i = 0; i < entries.length; i++) {
            String name = "item" + i;
            nodes.append("<").append(name).append("/>");
            binds.append(bind(name, "int", "ct:minimum-seconds=\"120\""));
            controls.append(input(name));
            entries[i] = change(name, "200");
        }
        var p = oneRow(clockForm(nodes.toString(), binds.toString(), controls.toString()), "", entries);
        for (int i = 0; i < entries.length; i++) assertEquals("200", value(p.result(), "item" + i));
        long edit = editingSeconds(p.original(), p.result());
        between(30, 180, edit - 120L * entries.length, "one opening");
        between(1, 60, wholeMinutes(p.original().end(), p.result().end().minusSeconds(edit)), "one wait");
    }

    @Test void feasibleImmediateAndEveningSessionsAreEquallyLikelyAndEveningsAreQueuedPerEnumerator() throws Exception {
        // Four one-minute interviews fit every day. Even the longest immediate edit fits a ten-minute gap.
        int days = 64, enumerators = 2, quota = 4, n = days * enumerators * quota;
        var form = clockForm(60);
        String extra = ORIGINAL + ",\"interviewsPerDay\":4,\"fieldworkDays\":64";
        var p = compare(form, config8(n, enumerators, extra),
                config8(n, enumerators, extra, change("answer", "new")));
        assertEquals(p.baseline().visits(), p.plan().visits());
        int immediate = 0, queued = 0;
        for (int day = 0; day < days; day++) {
            for (int e = 0; e < enumerators; e++) {
                int start = day * quota * enumerators + e;
                int end = start + (quota - 1) * enumerators;
                var latest = p.first().get(end).end();
                LocalDateTime previousEveningEnd = null;
                for (int i = start; i <= end; i += enumerators) {
                    var first = p.first().get(i);
                    var last = p.last().get(i);
                    long edit = editingSeconds(first, last);
                    between(90, 240, edit, "screen seconds");
                    var opened = last.end().minusSeconds(edit);
                    assertEquals(first.end().toLocalDate(), last.end().toLocalDate());
                    if (!opened.isAfter(first.end().plusMinutes(5))) {
                        between(1, 5, wholeMinutes(first.end(), opened), "immediate delay");
                        if (i < end) {
                            assertFalse(last.end().isAfter(p.first().get(i + enumerators).start()));
                            immediate++;
                        }
                    } else if (previousEveningEnd == null) {
                        between(5, 60, wholeMinutes(latest, opened), "first evening delay");
                        previousEveningEnd = last.end();
                    } else {
                        between(1, 5, wholeMinutes(previousEveningEnd, opened), "evening queue gap");
                        previousEveningEnd = last.end();
                        queued++;
                    }
                }
            }
        }
        // Only non-last interviews have disjoint immediate and evening windows.
        int draws = days * enumerators * (quota - 1);
        assertEquals(draws / 2.0, immediate, 6 * Math.sqrt(draws / 4.0));
        assertTrue(queued > 0, "exercise multiple evening corrections for one enumerator");
    }

    @Test void anEditThatCannotFitBeforeTheNextInterviewMustWaitUntilEvening() throws Exception {
        // The next interview begins at most 40 minutes later. Editing alone takes over 40 minutes.
        var form = clockForm(2400);
        String extra = ORIGINAL + ",\"interviewsPerDay\":2";
        var p = compare(form, config8(16, 1, extra), config8(16, 1, extra, change("answer", "new")));
        assertEquals(p.baseline().visits(), p.plan().visits());
        for (int i = 0; i < p.first().size(); i += 2) {
            var row = p.last().get(i);
            long edit = editingSeconds(p.first().get(i), row);
            between(2430, 2580, edit, "editing time");
            between(5, 60, wholeMinutes(p.first().get(i + 1).end(), row.end().minusSeconds(edit)),
                    "evening after the second interview");
        }
    }

    @Test void theCalendarDateIsThatOfFirstFinalisationEvenIfTheInterviewCrossesMidnight() throws Exception {
        var form = clockForm(4000);
        String base = "\"seed\":512,\"start\":\"2026-12-31T23:00:00\",\"submissions\":1,"
                + "\"enumerators\":1,\"missingRate\":0," + ORIGINAL;
        var p = compare(form, config(base), config(base + "," + corrections(change("answer", "new"))));
        assertNotEquals(p.original().start().toLocalDate(), p.original().end().toLocalDate());
        assertEquals("new", value(p.result(), "answer"));
        assertEquals(p.original().end().toLocalDate(), p.result().end().toLocalDate());
        between(4030, 4180, editingSeconds(p.original(), p.result()), "editing time");
        assertTrue(p.plan().warnings().isEmpty());
    }

    @Test void impossibleReopeningsLeaveOriginalsIntactAndProduceOneTrailingCountPerSubmission() throws Exception {
        // End at 22:59:30..23:59:30. Even 1 minute + 30 seconds + two half-hour answers crosses midnight.
        var form = clockForm("<a/><b/><id/>", bind("a", "int", "ct:minimum-seconds=\"1800\"")
                + bind("b", "int", "ct:minimum-seconds=\"1800\"") + bind("id", "string", "ct:minimum-seconds=\"60\""),
                input("a") + input("b") + input("id"));
        String base = "\"start\":\"2026-04-01T21:58:30\",\"submissions\":7,\"enumerators\":7,"
                + "\"missingRate\":0,\"id\":\"id\",\"fields\":{\"id\":{\"texts\":[\"x\",\"y\"]}}";
        var p = compare(form, config(base), config(base + "," + corrections(change("a", "201"), change("b", "202"))));
        for (var row : p.first()) assertEquals(row.start().toLocalDate(), row.end().toLocalDate());
        sameRun(p.first(), p.last());
        assertEquals(p.baseline().visits(), p.plan().visits());
        assertEquals(1, p.baseline().warnings().size());
        assertEquals(2, p.plan().warnings().size());
        assertEquals(p.baseline().warnings().get(0), p.plan().warnings().get(0));
        warning(List.of(p.plan().warnings().get(1)), null, 7);
        var warnings = List.copyOf(p.plan().warnings());
        sameRun(p.first(), p.plan().walkAll());
        assertEquals(warnings, p.plan().warnings());
    }
}
