package ctosim;

import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerTestSupport.*;
import static ctosim.FormWalkerRepairSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerRepairRepeatTest {
    private static final String THREE = "\"repeats\":{\"min\":3,\"max\":3}";
    private static final String ONES = "\"fields\":{\"amount\":{\"value\":1}}";
    private static final String START = "<repeat nodeset=\"/data/row\">";
    private static final String ROW = "<row jr:template=\"\"><amount/></row>";

    @Test void withinARepeatOnlyTheCurrentInstanceIsChangedAndBothPathsMatchWarnings() throws Exception {
        LoadedForm f = form("<row jr:template=\"\"><amount/><stop/></row>",
                bind("row/amount", "int", "") + gate("row/stop", "../amount != 7"),
                START + input("row/amount") + check("row/stop") + "</repeat>");
        Submission original = run(f, THREE, ONES);
        assertEquals(3, original.unsatisfiedConstraints().size());
        Submission s = run(f, THREE, ONES, rules(rule("stop", "amount")));
        clean(s);
        assertEquals(3, count(s, "row"));
        assertEquals(3, s.repairs().size());
        for (int i = 1; i <= 3; i++) {
            String path = original.unsatisfiedConstraints().get(i - 1).path();
            assertTrue(path.contains("row[" + i + "]"), path);
            assertEquals(new Repair(17, "stop", path, "amount", path.replace("stop", "amount"), "1", "7"),
                    s.repairs().get(i - 1));
            assertEquals("7", value(s, "row[" + i + "]/amount"));
        }
    }

    @Test void outsideARepeatFirstSuccessfulInstanceAloneChanges() throws Exception {
        LoadedForm f = form(ROW + "<stop/>", bind("row/amount", "int", "")
                + gate("stop", "sum(/data/row/amount) != 9"),
                START + input("row/amount") + "</repeat>" + check("stop"));
        Submission s = run(f, THREE, ONES, rules(rule("stop", "amount")));
        clean(s);
        Repair r = onlyChange(s);
        assertEquals("amount", r.field());
        assertTrue(r.path().contains("row[1]"), r.toString());
        assertEquals("1", r.before());
        assertEquals("7", r.after());
        assertEquals("7", value(s, "row[1]/amount"));
        assertEquals("1", value(s, "row[2]/amount"));
        assertEquals("1", value(s, "row[3]/amount"));
    }

    @Test void outsideARepeatSearchContinuesAfterUnhelpfulInstances() throws Exception {
        LoadedForm f = form(ROW + "<stop/>", bind("row/amount", "int", "")
                + gate("stop", "/data/row[position()=3]/amount != 6"),
                START + input("row/amount") + "</repeat>" + check("stop"));
        Submission s = run(f, THREE, ONES, rules(rule("stop", "amount")));
        clean(s);
        Repair r = onlyChange(s);
        assertTrue(r.path().contains("row[3]"), r.toString());
        assertEquals("1", value(s, "row[1]/amount"));
        assertEquals("1", value(s, "row[2]/amount"));
        assertEquals("6", value(s, "row[3]/amount"));
    }

    @Test void repeatRelevanceCanSupplyTheOnlyCandidate() throws Exception {
        LoadedForm f = form("<a>1</a><row jr:template=\"\"><stop/></row><tail/>",
                bind("a", "int", "") + "<bind nodeset=\"/data/row\" relevant=\"/data/a != 2\"/>"
                + gate("row/stop", "true()") + bind("tail", "string", ""),
                input("a") + START + check("row/stop") + "</repeat>" + input("tail"));
        Submission s = run(f, THREE, rules(ANY));
        change(s, "stop", "a", "1", "2");
        assertTrue(onlyChange(s).blockerPath().contains("row[1]"));
        assertFalse(value(s, "tail").isBlank());
    }

    @Test void aRepairedCountCreatesAndAnswersNewRepeatInstances() throws Exception {
        LoadedForm f = form("<size/>" + ROW + "<stop/>",
                bind("size", "int", "") + bind("row/amount", "int", "") + gate("stop", "/data/size != 3"),
                input("size") + "<repeat nodeset=\"/data/row\" jr:count=\"/data/size\">"
                        + input("row/amount") + "</repeat>" + check("stop"));
        String fields = "\"fields\":{\"size\":{\"value\":1}}";
        Submission original = run(f, fields);
        Submission s = run(f, fields, rules(rule("stop", "size")));
        change(s, "stop", "size", "1", "3");
        assertEquals(3, count(s, "row"));
        assertEquals(value(original, "row[1]/amount"), value(s, "row[1]/amount"));
        assertFalse(value(s, "row[2]/amount").isBlank());
        assertFalse(value(s, "row[3]/amount").isBlank());
    }
}
