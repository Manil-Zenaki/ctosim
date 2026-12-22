package ctosim;

import java.util.List;
import java.util.regex.Pattern;

import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

final class FormWalkerAmendment15Support {
    private FormWalkerAmendment15Support() {}

    static LoadedForm notesForm(String name) throws Exception {
        return loadXml(resource("amendment15/" + name + ".xml"));
    }

    static String note(String path, String relevance) {
        return bind(path, "string", "readonly=\"true()\" relevant=\"" + relevance + "\"");
    }

    static String note(String path) {
        return note(path, "true()");
    }

    static Submission recordNotes(LoadedForm form, String... config) throws Exception {
        return new FormWalker(form, FormWalkerRepairSupport.settings(config).withExportNotes(true)).walk(1);
    }

    static NoteDisplay display(String path, boolean shown, boolean atEnd) {
        return new NoteDisplay(path.substring(path.lastIndexOf('/') + 1), path, shown, atEnd);
    }

    static NoteDisplay visible(String path) {
        return display(path, true, true);
    }

    // Relative expectations have mandatory one-based repeat indices. Allow singleton [1]s.
    static void assertNotes(Submission result, NoteDisplay... expected) {
        List<NoteDisplay> actual = result.notes();
        assertEquals(expected.length, actual.size(), actual::toString);
        for (int i = 0; i < expected.length; i++) {
            NoteDisplay want = expected[i];
            NoteDisplay got = actual.get(i);
            assertEquals(want.field(), got.field(), "field at index " + i);
            assertEquals(want.shown(), got.shown(), want.path() + " shown");
            assertEquals(want.atEnd(), got.atEnd(), want.path() + " atEnd");
            StringBuilder path = new StringBuilder("(?:/data(?:\\[1\\])?)?");
            for (String step : want.path().split("/")) {
                path.append('/').append(Pattern.quote(step));
                if (!step.contains("[")) path.append("(?:\\[1\\])?");
            }
            String absolute = got.path().startsWith("/") ? got.path() : "/" + got.path();
            assertTrue(absolute.matches(path.toString()), () -> "Expected path to " + want.path() + ", got " + got.path());
        }
    }

    static void assertUnchanged(Submission before, Submission after) {
        assertSameSubmission(before, after);
        assertEquals(before.submitted(), after.submitted());
        assertEquals(before.unsatisfiedConstraints(), after.unsatisfiedConstraints());
        assertEquals(before.formErrors(), after.formErrors());
        assertEquals(before.repairs(), after.repairs());
    }

    static void assertOriginalTimeline(Submission s) {
        assertNotes(s, display("early", true, false), display("late", false, true),
                display("never", false, false), display("outer/leaving/seen", true, false),
                visible("oldOnly"), display("newOnly", false, false), visible("always"));
    }
}
