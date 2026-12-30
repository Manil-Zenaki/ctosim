package ctosim;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerAmendment3SearchSupport.attribute;
import static ctosim.FormWalkerAmendment21Support.*;
import static ctosim.FormWalkerRepairSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerConstrainedNoteRepeatTest {
    private static LoadedForm lines(String constraint) throws Exception {
        return loadXml(resource("amendment24/lines.xml").replace("__CONSTRAINT__", attribute(constraint)));
    }

    private static void bothLinesVisible(Submission row) throws Exception {
        assertEquals("yes", value(row, "showSection"));
        assertEquals("yes", value(row, "showLines"));
        assertEquals(2, count(row, "section/line"));
    }

    @Test void relativeConstraintRepairsEachFlagInTheNotesOwnInstance() throws Exception {
        Submission row = run(lines("../flag = 'no'"), rules(ANY));
        bothLinesVisible(row);
        clean(row);
        clearOfBlocks(row);
        assertEquals(2, row.repairs().size());
        for (int i = 1; i <= 2; i++) {
            String prefix = "section/line[" + i + "]/";
            Repair repair = row.repairs().get(i - 1);
            assertEquals(row.number(), repair.submission());
            assertEquals("stop", repair.blocker());
            path(prefix + "stop", repair.blockerPath());
            assertEquals("flag", repair.field());
            path(prefix + "flag", repair.path());
            assertEquals("yes", repair.before());
            assertEquals("no", repair.after());
            assertEquals("no", value(row, prefix + "flag"));
            assertEquals("", value(row, prefix + "stop"));
        }
    }

    @Test void selfReferenceExcludesBothGatesFromRepairButKeepsThemInEachRecord() throws Exception {
        Submission row = run(lines("string-length(.) > 0"), rules(rule("stop")));
        bothLinesVisible(row);
        noIntervention(row);
        assertEquals(2, row.blockingNotes().size());
        for (int i = 1; i <= 2; i++) {
            String prefix = "section/line[" + i + "]/";
            assertEquals("yes", value(row, prefix + "flag"));
            BlockingNote note = row.blockingNotes().get(i - 1);
            assertEquals(row.number(), note.submission());
            assertEquals("stop", note.field());
            path(prefix + "stop", note.path());
            assertEquals("", note.relevance());
            assertEquals(List.of("showLines", "showSection"), List.copyOf(note.references().keySet()));
            assertEquals(Map.of("showLines", "yes", "showSection", "yes"), note.references());
        }
    }
}
