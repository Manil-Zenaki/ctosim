package ctosim;

import java.util.List;

import static ctosim.FormWalkerTestSupport.*;
import static ctosim.FormWalkerAmendment3SearchSupport.items;
import static ctosim.FormWalkerAmendment3SearchSupport.selectControl;
import static org.junit.jupiter.api.Assertions.*;

final class FormWalkerRepairSupport {
    private FormWalkerRepairSupport() {}

    static final String ANY = rule("*");

    static String rule(String blocker, String... fix) {
        String targets = fix.length == 0 ? "" : ",\"fix\":[\"" + String.join("\",\"", fix) + "\"]";
        return "{\"blocker\":\"" + blocker + "\"" + targets + "}";
    }

    static String rules(String... entries) {
        return "\"repairs\":[" + String.join(",", entries) + "]";
    }

    static SimulationConfig settings(String... members) throws Exception {
        return config("\"seed\":731991,\"missingRate\":0,\"specialRate\":0"
                + (members.length == 0 ? "" : "," + String.join(",", members)));
    }

    static Submission run(LoadedForm form, String... members) throws Exception {
        return new FormWalker(form, settings(members)).walk(17);
    }

    static String choice(String path, String... codes) {
        return selectControl("select1", path, "", items(codes));
    }

    // One offered answer keeps exhaustive searches of an impossible constraint small.
    static String gate(String path, String when) {
        return bind(path, "string", "required=\"true()\" constraint=\"1=0\" relevant=\"" + when + "\"");
    }

    static String check(String path) {
        return choice(path, "ok");
    }

    static LoadedForm simpleGate(String when) throws Exception {
        return form("<a>1</a><b>1</b><stop/>",
                bind("a", "int", "") + bind("b", "int", "") + gate("stop", when),
                input("a") + input("b") + check("stop"));
    }

    static void clean(Submission s) {
        assertEquals(List.of(), s.unsatisfiedConstraints());
        assertEquals(List.of(), s.warnings());
    }

    static Repair onlyChange(Submission s) {
        assertEquals(1, s.repairs().size(), s.repairs().toString());
        return s.repairs().get(0);
    }

    private static void assertQuestionStep(String path, String name) {
        String step = path.substring(path.lastIndexOf('/') + 1);
        assertTrue(step.equals(name) || step.equals(name + "[1]"),
                () -> "Expected final question step " + name + " or " + name + "[1] in " + path);
    }

    static void change(Submission s, String blocker, String field, String before, String after)
            throws Exception {
        Repair r = onlyChange(s);
        assertEquals(s.number(), r.submission());
        assertEquals(blocker, r.blocker());
        assertQuestionStep(r.blockerPath(), blocker);
        assertEquals(field, r.field());
        assertQuestionStep(r.path(), field);
        assertEquals(before, r.before());
        assertEquals(after, r.after());
        assertEquals(after, value(s, field));
        clean(s);
    }

    static void failed(Submission s, String blocker, boolean atEnd) throws Exception {
        assertEquals(List.of(), s.repairs());
        assertEquals("", value(s, blocker));
        UnsatisfiedConstraint u = FormWalkerAmendment8Support.onlyRecord(s);
        assertEquals(blocker, u.field());
        assertEquals(atEnd, u.atEndOfForm());
        assertWarning(s, blocker, atEnd ? "does not hold at the end" : "could not be satisfied");
        assertWarning(s, blocker, "required");
    }
}
