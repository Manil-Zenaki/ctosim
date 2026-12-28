package ctosim;

import ctosim.BackCheck.SharedQuestion;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static ctosim.BackCheckSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class BackCheckQuestionsTest {
    private static SharedQuestion ordinary(String name) {
        return new SharedQuestion(name, name, 3, false, false);
    }

    @Test void sharedQuestionsFollowCheckFormOrderAndUseCheckNamesForClassification() throws Exception {
        var main = survey(textField("house"), textField("name"), field("age", "int"), field("price", "decimal"),
                field("birthday", "date"), field("clock", "time"), field("stamp", "dateTime"),
                binary("status"), choices("foods", "select", "", "a", "b"), textField("alias"));
        var follow = survey(choices("foods", "select", "", "a", "b"), textField("alias"),
                field("clock", "time"), field("years", "int"), field("birthday", "date"),
                field("stamp", "dateTime"), binary("status"), field("price", "decimal"), textField("code"));
        var cfg = settings(1, 1, """
                "match":{"alias":"name","years":"age","code":"house"},
                "type1":["code","years"],"type2":["status"],"type3":["foods"],"same":["alias","clock"]
                """, "\"id\":\"house\"");
        var checker = new BackCheck(main, follow, cfg);
        assertEquals(List.of(
                new SharedQuestion("foods", "foods", 3, true, false),
                new SharedQuestion("alias", "name", 3, false, true),
                new SharedQuestion("clock", "clock", 3, false, true),
                new SharedQuestion("years", "age", 1, true, false),
                ordinary("birthday"), ordinary("stamp"),
                new SharedQuestion("status", "status", 2, true, false), ordinary("price"),
                new SharedQuestion("code", "house", 1, true, true)), checker.sharedQuestions());
        assertEquals(List.of(), checker.configWarnings());
    }

    @Test void onlyEditableSupportedQuestionsOfTheSameKindOnBothSidesAreShared() throws Exception {
        var readOnly = field("locked", "string", "readonly=\"true()\"");
        var computed = field("derived", "string", "ct:calculate-here=\"'fixed'\"");
        var left = survey(readOnly, computed, textField("note"), textField("here"), field("gps", "geopoint"),
                field("code", "barcode"), field("n", "decimal"), binary("choice"), binary("plain"),
                textField("ownField"), binary("who"), textField("common"));
        var right = survey(textField("locked"), textField("derived"), field("note", "string", "readonly=\"true()\""),
                field("here", "string", "ct:calculate-here=\"'fixed'\""), field("gps", "geopoint"),
                field("code", "barcode"), field("n", "int"), choices("choice", "select", "", "yes", "no"),
                textField("plain"), textField("ownField"), binary("who"), textField("newField"), textField("common"));
        var cfg = settings(1, 1, "\"own\":[\"ownField\"],\"backchecker\":\"who\"", "");
        var checker = new BackCheck(left, right, cfg);
        assertEquals(List.of(ordinary("common")), checker.sharedQuestions());
        assertTrue(checker.configWarnings().isEmpty());
    }

    private static Part group(String group, String answer) {
        String path = group + "/name";
        return new Part("<" + group + "><name>" + answer + "</name></" + group + ">",
                bind(path, "string", ""),
                "<group ref=\"/data/" + group + "\"><label>Group</label>" + input(path) + "</group>");
    }

    @Test void duplicateMainNamesPreferMatchingPathThenFirstInFormOrder() throws Exception {
        var main = survey(group("zulu", "first"), group("alpha", "second"));
        var cfg = settings(1, 1, NEVER, "");
        for (String path : List.of("alpha", "other")) {
            var result = check(main, survey(group(path, "")), cfg);
            assertEquals(path.equals("alpha") ? "second" : "first",
                    value(result.submissions().get(0), path + "/name"));
            assertTrue(result.differences().isEmpty());
        }
    }

    @Test void searchOnCheckSideForcesExactCopyAcrossDifferentRoots() throws Exception {
        Path xmlFile = Path.of(getClass().getResource("/ctosim/back-check/places.xml").toURI());
        var dynamic = FormLoader.load(xmlFile, xmlFile.getParent());
        var simple = survey(one("place", "alpha", "beta", "gamma"));
        var cfg = settings(5, 1, ALL + "," + ALWAYS, "");
        var checker = new BackCheck(simple, dynamic, cfg);
        assertEquals(List.of(new SharedQuestion("place", "place", 3, false, true)), checker.sharedQuestions());
        assertEquals(List.of(ordinary("place")), new BackCheck(dynamic, simple, cfg).sharedQuestions());
        var data = fieldwork(simple, cfg);
        var result = data.check(checker);
        for (int i = 0; i < 5; i++) {
            var doc = xml(result.submissions().get(i));
            assertEquals(value(data.rows().get(i), "place"), doc.getElementsByTagNameNS("*", "place").item(0).getTextContent());
        }
        assertTrue(result.differences().isEmpty());
    }

    private static void assertWarnings(List<String> warnings, Map<String, String> invalid) {
        assertEquals(invalid.size(), warnings.size(), warnings.toString());
        invalid.forEach((name, key) -> assertEquals(1, warnings.stream()
                .filter(w -> w.contains(name) && w.contains(key)).count(), name + " in " + warnings));
    }

    @Test void missingNamesWarnOncePerSettingAndSurveyIdComesLast() throws Exception {
        var main = survey(textField("house"), textField("valid"));
        var follow = survey(textField("valid"));
        var cfg = settings(1, 1, """
                "type1":["missA"],"type2":["missB"],"type3":["missC"],"same":["missD"],
                "own":["missE"],"backchecker":"missF","match":{"missG":"valid"}
                """, "\"id\":\"house\",\"fields\":{\"irrelevant\":{\"value\":1}}");
        var warnings = new BackCheck(main, follow, cfg).configWarnings();
        assertEquals(8, warnings.size(), warnings.toString());
        assertWarnings(warnings.subList(0, 7), Map.of("missA", "type1", "missB", "type2", "missC", "type3",
                "missD", "same", "missE", "own", "missF", "backchecker", "missG", "match"));
        assertTrue(warnings.get(7).contains("house"));
    }

    @Test void existingButUnsharedNamesWarnIncludingBothSidesOfBrokenMatch() throws Exception {
        var main = survey(field("wrongKind", "int"), textField("locked"), textField("old"),
                textField("badTarget"), textField("ok"));
        var follow = survey(textField("wrongKind"), textField("locked"), textField("newOnly"), textField("another"),
                field("badKind", "int"), textField("badTarget"), textField("ok"));
        var cfg = settings(1, 1, """
                "type1":["wrongKind"],"type2":["newOnly"],"type3":["another"],"same":["wrongKind"],
                "match":{"badKind":"old","badTarget":"absentSource"},"own":["locked"]
                """, "\"id\":\"nonexistent\",\"fields\":{\"unknown\":{\"value\":1}}");
        var checker = new BackCheck(main, follow, cfg);
        assertEquals(List.of(ordinary("ok")), checker.sharedQuestions());
        var warnings = checker.configWarnings();
        assertEquals(7, warnings.size(), warnings.toString());
        for (String[] pair : List.of(new String[]{"wrongKind","type1"}, new String[]{"wrongKind","same"},
                new String[]{"newOnly","type2"}, new String[]{"another","type3"}, new String[]{"badKind","match"},
                new String[]{"badTarget","match"}, new String[]{"absentSource","match"})) {
            assertTrue(warnings.stream().anyMatch(w -> w.contains(pair[0]) && w.contains(pair[1])), warnings.toString());
        }
    }

    @Test void unusedOverridesAndNonexistentIdAreSilentEvenWithNoSharedQuestions() throws Exception {
        var main = survey(textField("a"));
        var follow = survey(textField("b"));
        var cfg = settings(1, 1, "", "\"id\":\"missingId\",\"fields\":{\"notHere\":{\"value\":1}}");
        var checker = new BackCheck(main, follow, cfg);
        assertTrue(checker.sharedQuestions().isEmpty());
        assertTrue(checker.configWarnings().isEmpty());
        var result = fieldwork(main, cfg).check(checker);
        assertEquals(List.of(1), result.interviews());
        assertFalse(value(result.submissions().get(0), "b").isBlank());
        assertTrue(result.differences().isEmpty());
        assertTrue(result.warnings().isEmpty());
    }
}
