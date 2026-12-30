package ctosim;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerAmendment21Support.*;
import static ctosim.FormWalkerRepairSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerAmendment22RepeatTest {
    private static LoadedForm roster(String relevance) throws Exception {
        return loadXml(resource("amendment22/roster.xml")
                .replace("__NOTE_BIND__", alert("section/row/stop", relevance)));
    }

    private static void bothRowsRemain(Submission row) throws Exception {
        assertEquals("yes", value(row, "enabled"));
        assertEquals("yes", value(row, "visible"));
        assertEquals("yes", value(row, "include"));
        assertEquals(2, count(row, "section/row"));
    }

    @Test void eachNoteCanChangeOnlyTheAnswerInItsOwnRow() throws Exception {
        Submission row = run(roster("/data/section/row/code = 'a'"), rules(ANY));
        bothRowsRemain(row);
        clean(row);
        clearOfBlocks(row);
        assertEquals(2, row.repairs().size());
        for (int i = 1; i <= 2; i++) {
            String prefix = "section/row[" + i + "]/";
            Repair repair = row.repairs().get(i - 1);
            assertEquals(row.number(), repair.submission());
            assertEquals("stop", repair.blocker());
            path(prefix + "stop", repair.blockerPath());
            assertEquals("code", repair.field());
            path(prefix + "code", repair.path());
            assertEquals("a", repair.before());
            assertEquals("b", repair.after());
            assertEquals("b", value(row, prefix + "code"));
        }
    }

    @Test void exhaustedChoicesLeaveBothNotesAndTheirFullOrderedReferences() throws Exception {
        // Neither offered code clears the note. Both ancestors could hide it.
        Submission row = run(roster("/data/section/row/code!='c'"), rules(rule("stop")));
        bothRowsRemain(row);
        noIntervention(row);
        assertEquals(2, row.blockingNotes().size());
        for (int i = 1; i <= 2; i++) {
            String prefix = "section/row[" + i + "]/";
            assertEquals("a", value(row, prefix + "code"));
            BlockingNote block = row.blockingNotes().get(i - 1);
            assertEquals(row.number(), block.submission());
            assertEquals("stop", block.field());
            path(prefix + "stop", block.path());
            assertEquals("${code}!='c'", block.relevance());
            assertEquals(List.of(Map.entry("code", "a"), Map.entry("include", "yes"),
                            Map.entry("visible", "yes")), List.copyOf(block.references().entrySet()));
        }
    }

    @Test void withoutOwnRelevanceTheRepeatCanSupplyTheOnlyEditableAnswer() throws Exception {
        Submission row = run(roster(""), rules(ANY), "\"fields\":{\"enabled\":{\"value\":\"yes\"}}");
        change(row, "stop", "include", "yes", "no");
        path("section/row[1]/stop", onlyChange(row).blockerPath());
        assertEquals("yes", value(row, "enabled"));
        assertEquals(0, count(row, "section/row"));
        clearOfBlocks(row);
    }

    @Test void withoutOwnRelevanceTheWalkerCanReachTheOuterGroupsCalculation() throws Exception {
        Submission row = run(roster(""), rules(rule("stop")), "\"fields\":{\"include\":{\"value\":\"yes\"}}");
        change(row, "stop", "enabled", "yes", "no");
        path("section/row[1]/stop", onlyChange(row).blockerPath());
        assertEquals("yes", value(row, "include"));
        assertEquals("no", value(row, "visible"));
        assertEquals(0, count(row, "section"));
        clearOfBlocks(row);
    }
}
