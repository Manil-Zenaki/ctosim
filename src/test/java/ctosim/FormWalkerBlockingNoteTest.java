package ctosim;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerAmendment21Support.*;
import static ctosim.FormWalkerRepairSupport.run;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerBlockingNoteTest {
    @Test void onlyRelevantRequiredUnansweredReadOnlyControlsBlock() throws Exception {
        var form = form("<plain/><optional/><hidden/><held>0</held><computed/><here/><off><nested/></off><stop/>",
                bind("plain", "string", MUST)
                + bind("optional", "string", READ_ONLY + "required=\"false()\"")
                + alert("hidden", "false()") + bind("held", "int", READ_ONLY + MUST)
                + alert("computed", "")
                + bind("here", "string", READ_ONLY + MUST
                        + "xmlns:ct=\"urn:ctosim:xforms\" ct:calculate-here=\"''\"")
                + "<bind nodeset=\"/data/off\" relevant=\"false()\"/>" + alert("off/nested", "")
                + alert("stop", ""),
                input("plain") + input("optional") + input("hidden") + input("held") + input("here")
                + "<group ref=\"/data/off\">" + input("off/nested") + "</group>" + input("stop"));
        Submission row = run(form);
        BlockingNote block = singleBlock(row, "stop");
        assertEquals("", block.relevance());
        assertEquals(Map.of(), block.references());
        assertEquals("", value(row, "stop"));
        assertEquals("0", value(row, "held"));
        assertEquals("", value(row, "here"));
        assertEquals(1, row.answered());
        noIntervention(row);
        assertThrows(UnsupportedOperationException.class, () -> row.blockingNotes().remove(0));
    }

    @Test void finalStateCanHideAShownNoteAndActivateTwoEarlierChecks() throws Exception {
        var form = form("<late/><early/><conditional/><phase/>",
                alert("early", "not(/data/phase = 'close')")
                + alert("late", "/data/phase = 'close'")
                + bind("conditional", "string", READ_ONLY + "required=\"/data/phase = 'close'\"")
                + bind("phase", "string", ""),
                input("early") + input("conditional") + input("late") + input("phase"));
        Submission row = run(form, CLOSE_PHASE);
        assertEquals(List.of("conditional", "late"), row.blockingNotes().stream().map(BlockingNote::field).toList());
        assertEquals(Map.of(), row.blockingNotes().get(0).references(), "required is not relevance");
        assertEquals(Map.of("phase", "close"), row.blockingNotes().get(1).references());
        noIntervention(row);
    }

    private static Submission nested() throws Exception {
        return run(loadXml(resource("amendment21/references.xml")));
    }

    @Test void recordsFollowBodyOrderInstanceByInstanceEvenWhenDataOrderIsReversed() throws Exception {
        Submission row = nested();
        assertEquals(List.of("first", "second", "first", "second", "tail"),
                row.blockingNotes().stream().map(BlockingNote::field).toList());
        for (int i = 0; i < 4; i++) {
            BlockingNote block = row.blockingNotes().get(i);
            assertEquals(17, block.submission());
            path("panel/row[" + (1 + i / 2) + "]/inside/" + block.field(), block.path());
        }
        path("tail", row.blockingNotes().get(4).path());
        noIntervention(row);
    }

    @Test void ownRelevanceIsRestoredAndReferencesIncludeAncestorsFromInsideOut() throws Exception {
        var blocks = nested().blockingNotes();
        for (int i = 0; i < 2; i++) {
            BlockingNote first = blocks.get(2 * i);
            assertEquals("(${ordinal} > 0) and string(${blank}) = '' and (${ordinal} < 3)", first.relevance());
            assertEquals(List.of("ordinal", "blank", "ready", "size", "outside"),
                    List.copyOf(first.references().keySet()));
            assertEquals(Map.of("ordinal", Integer.toString(i + 1), "blank", "", "ready", "yes",
                    "size", "2", "outside", "été"), first.references());
            BlockingNote second = blocks.get(2 * i + 1);
            assertEquals("", second.relevance());
            assertEquals(List.of("ready", "size", "outside"), List.copyOf(second.references().keySet()));
            assertEquals(List.of("yes", "2", "été"), List.copyOf(second.references().values()));
        }
    }

    @Test void recordNamesTheCalculationItselfAndIgnoresPathTextInsideALiteral() throws Exception {
        var form = form("<source>été</source><copy/><stop/>",
                FormWalkerLostAnswerSupport.calc("copy", "/data/source")
                + alert("stop", "concat( /data/copy , '/data/source') = 'été/data/source'"), input("stop"));
        var block = singleBlock(run(form), "stop");
        assertEquals("concat(${copy}, '/data/source') = 'été/data/source'", block.relevance());
        assertEquals(Map.of("copy", "été"), block.references());
    }

    @Test void reopeningReplacesTheFirstSnapshotEvenForANoteThatRemainsBlocked() throws Exception {
        var form = form(METADATA + "<phase>old</phase><before/><after/><either/>",
                METADATA_BINDS + bind("phase", "string", "")
                + alert("before", "/data/phase = 'old'") + alert("after", "/data/phase = 'new'")
                + alert("either", "string-length( /data/phase ) > 0"),
                input("phase") + input("before") + input("after") + input("either"));
        var pair = FieldworkAmendment8Support.oneRow(form, "", FieldworkAmendment8Support.change("phase", "new"));
        assertEquals(List.of("before", "either"),
                pair.original().blockingNotes().stream().map(BlockingNote::field).toList());
        var finalBlocks = pair.result().blockingNotes();
        assertEquals(List.of("after", "either"), finalBlocks.stream().map(BlockingNote::field).toList());
        for (BlockingNote note : finalBlocks) assertEquals(Map.of("phase", "new"), note.references());
        noIntervention(pair.result());
    }

    @Test void onlyTheOriginalHasRecordsWhenAnInterviewIsSentTwice() throws Exception {
        var form = form(METADATA + "<answer/><stop/>", METADATA_BINDS + bind("answer", "string", MUST)
                + alert("stop", ""), input("answer") + input("stop"));
        var cfg = InjectedProblemsTestSupport.config(2, 1, "")
                .withProblems(InjectedProblemsTestSupport.only("resent", 0.5));
        var rows = new Fieldwork(form, cfg).walkAll();
        singleBlock(rows.get(0), "stop");
        clearOfBlocks(rows.get(1));
    }

    @Test void submissionOfHasAnEmptyUnmodifiableList() {
        var start = LocalDateTime.of(2026, 3, 1, 12, 0);
        Submission row = Submission.of(3, "<data><stop/></data>", start, start.plusMinutes(1));
        clearOfBlocks(row);
        assertThrows(UnsupportedOperationException.class, () -> row.blockingNotes().add(
                new BlockingNote(3, "stop", "/data/stop", "", Map.of())));
    }
}
