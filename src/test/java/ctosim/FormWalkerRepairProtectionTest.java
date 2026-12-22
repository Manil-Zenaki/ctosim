package ctosim;

import java.util.List;
import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerTestSupport.*;
import static ctosim.FormWalkerRepairSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerRepairProtectionTest {
    private static final String ROLES = """
            "id":"surveyid","consent":{"fields":["permission"],"rate":1},
            "visits":{"field":"available","number":"attempt"}
            """;

    private static LoadedForm protectedForm() throws Exception {
        return form("""
                <surveyid/><permission/><available/><attempt/><locked>1</locked><memo/><derived/>
                <picture/><sound/><movie/><document/><editable>1</editable><stop/>
                """, bind("surveyid", "int", "") + bind("permission", "string", "")
                + bind("available", "string", "") + bind("attempt", "int", "")
                + bind("locked", "int", "readonly=\"true()\"")
                + bind("memo", "string", "readonly=\"true()\"")
                + bind("derived", "int", "calculate=\"1 + 0\"")
                + bind("picture", "binary", "") + bind("sound", "binary", "")
                + bind("movie", "binary", "") + bind("document", "binary", "")
                + bind("editable", "int", "")
                + gate("stop", "/data/surveyid = 1 and /data/permission = '1' and /data/available = '1' "
                        + "and /data/attempt = 1 and /data/locked = 1 and string(/data/memo) = '' "
                        + "and /data/derived = 1 and /data/editable != 2"),
                input("surveyid") + choice("permission", "1", "0") + choice("available", "1", "0")
                + input("attempt") + input("locked") + input("memo") + """
                <upload ref="/data/picture" mediatype="image/*"><label>Picture</label></upload>
                <upload ref="/data/sound" mediatype="audio/*"><label>Sound</label></upload>
                <upload ref="/data/movie" mediatype="video/*"><label>Movie</label></upload>
                <upload ref="/data/document" mediatype="application/*"><label>Document</label></upload>
                """ + input("editable") + check("stop"));
    }

    private static String invalidTargets(boolean includeEditable) {
        String[] targets = {"locked", "memo", "derived", "picture", "sound", "movie", "document",
                "surveyid", "permission", "available", "attempt", "absentFix"};
        if (!includeEditable) return rule("stop", targets);
        String[] mixed = java.util.Arrays.copyOf(targets, targets.length + 1);
        mixed[targets.length] = "editable";
        return rule("stop", mixed);
    }

    private static Submission visit(FormWalker walker) {
        return walker.walk(1, new Visit(1, java.time.LocalDateTime.of(2026, 3, 5, 9, 0), 1, 2, "1", 1, true));
    }

    @Test void warningsComeAfterExistingWarningsAndFollowRuleOrderWithoutAStarWarning() throws Exception {
        FormWalker walker = new FormWalker(protectedForm(), settings(ROLES,
                "\"fields\":{\"earlierWarning\":{\"value\":1}}",
                rules(rule("zUnknown"), ANY, invalidTargets(true), rule("aUnknown"))));
        List<String> warnings = walker.configWarnings();
        List<String> expected = List.of("locked", "memo", "derived", "picture", "sound", "movie",
                "document", "surveyid", "permission", "available", "attempt", "absentFix");
        assertEquals(expected.size() + 3, warnings.size(), warnings.toString());
        assertTrue(warnings.get(0).contains("earlierWarning"));
        assertTrue(warnings.get(1).contains("zUnknown"));
        assertTrue(warnings.get(warnings.size() - 1).contains("aUnknown"));
        List<String> fixes = warnings.subList(2, warnings.size() - 1);
        for (String name : expected) {
            assertEquals(1, fixes.stream().filter(w -> w.contains(name)).count(), name + " in " + fixes);
        }
        assertThrows(UnsupportedOperationException.class, warnings::clear);
        change(visit(walker), "stop", "editable", "1", "2");
    }

    @Test void emptyAfterFilteringIsDifferentFromOmittedFixEvenWithWildcard() throws Exception {
        FormWalker walker = new FormWalker(protectedForm(), settings(ROLES, rules(ANY, invalidTargets(false))));
        Submission s = visit(walker);
        failed(s, "stop", false);
        assertEquals("1", value(s, "editable"));
    }

    @Test void implicitSearchSkipsProtectedRolesEvenWhenEachCouldUnblock() throws Exception {
        FormWalker walker = new FormWalker(protectedForm(), settings(ROLES, rules(ANY)));
        assertEquals(List.of(), walker.configWarnings());
        Submission s = visit(walker);
        change(s, "stop", "editable", "1", "2");
        for (String field : List.of("surveyid", "permission", "available", "attempt", "locked", "derived")) {
            assertEquals("1", value(s, field), field);
        }
        assertEquals("", value(s, "memo"));
    }

    @Test void calculationAndGroupNamesAreNotBlockerQuestions() throws Exception {
        LoadedForm f = form("<section><a/></section><total/>",
                bind("section/a", "int", "") + bind("total", "int", "calculate=\"/data/section/a + 1\""),
                "<group ref=\"/data/section\">" + input("section/a") + "</group>");
        List<String> warnings = new FormWalker(f, settings(rules(rule("total"), rule("section"), ANY)))
                .configWarnings();
        assertEquals(2, warnings.size());
        assertTrue(warnings.get(0).contains("total"));
        assertTrue(warnings.get(1).contains("section"));
    }
}
