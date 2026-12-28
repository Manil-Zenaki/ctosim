package ctosim;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.BackCheckSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static ctosim.InjectedProblemsTestSupport.key;
import static org.junit.jupiter.api.Assertions.*;

class BackCheckCellsTest {
    private static String repeatStart(String path, String count) {
        return "<repeat nodeset=\"/data/" + path + "\""
                + (count == null ? "" : " jr:count=\"/data/" + count + "\"") + ">";
    }

    private static Part sizes(int outer, int inner) {
        return new Part("<outerN>" + outer + "</outerN><innerN>" + inner + "</innerN>",
                bind("outerN", "int", "") + bind("innerN", "int", ""), "");
    }

    private static Part binaryAt(String path) {
        Part part = binary("q");
        return new Part("", bind(path, "string", ""), part.body().replace("/data/q", "/data/" + path));
    }

    // The main has deep[person,asset] and flat[person]. The check reverses those depths.
    private static LoadedForm roster(boolean main, int outer, int inner) throws Exception {
        String top = main ? "flat" : "fromDeep";
        String low = main ? "deep" : "fromFlat";
        var upper = binaryAt("person/" + top);
        var lower = binaryAt("person/asset/" + low);
        var last = binaryAt("person/asset/last");
        return survey(sizes(outer, inner), new Part(
                "<person jr:template=\"\"><" + top + "/><asset jr:template=\"\"><" + low
                        + "/><last/></asset></person>",
                upper.binds() + lower.binds() + last.binds(),
                repeatStart("person", main ? "outerN" : null) + upper.body()
                + repeatStart("person/asset", main ? "innerN" : null) + lower.body() + last.body()
                + "</repeat></repeat>"));
    }

    private static final String MATCH = """
            "match":{"fromDeep":"deep","fromFlat":"flat"},"type1":["fromDeep"],"type2":["fromFlat"]
            """;
    private static final String ONE_BY_DEFAULT = "\"repeats\":{\"min\":1,\"max\":1}";

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void manualCountsMirrorMatchingRepeatsEvenWhenDefaultCountDiffers(int outer) throws Exception {
        var main = roster(true, outer, 3);
        var follow = roster(false, 1, 1);
        var cfg = settings(1, 1, NEVER + "," + MATCH, ONE_BY_DEFAULT);
        var data = fieldwork(main, cfg);
        var result = data.check(new BackCheck(main, follow, cfg));
        var checked = result.submissions().get(0);
        assertEquals(outer, count(checked, "person"));
        for (int p = 1; p <= outer; p++) {
            String parent = "person[" + p + "]/";
            assertEquals(3, count(checked, parent + "asset"));
            var source = data.rows().get(0);
            assertEquals(value(source, parent + "asset[1]/deep"), value(checked, parent + "fromDeep"));
            for (int a = 1; a <= 3; a++) {
                String child = parent + "asset[" + a + "]/";
                assertEquals(value(source, parent + "flat"), value(checked, child + "fromFlat"));
                assertEquals(value(source, child + "last"), value(checked, child + "last"));
            }
        }
        assertTrue(result.differences().isEmpty());
    }

    @Test void differenceColumnsUseEachFormsOwnPositionsOrderedByCheckThenQuestionThenInstance() throws Exception {
        var main = roster(true, 2, 3);
        var follow = roster(false, 1, 1);
        var cfg = settings(2, 1, ALL + "," + ALWAYS + "," + MATCH, ONE_BY_DEFAULT);
        var data = fieldwork(main, cfg);
        var result = data.check(new BackCheck(main, follow, cfg));
        var expected = new ArrayList<BackCheck.Difference>();
        for (int j = 1; j <= 2; j++) {
            var original = data.rows().get(j - 1);
            var checked = result.submissions().get(j - 1);
            String before = key(original), after = key(checked);
            for (int type = 1; type <= 3; type++) {
                for (int p = 1; p <= 2; p++) {
                    String parent = "person[" + p + "]/";
                    for (int a = 1; a <= (type == 1 ? 1 : 3); a++) {
                        String child = parent + "asset[" + a + "]/";
                        String column = switch (type) {
                            case 1 -> "fromDeep_" + p;
                            case 2 -> "fromFlat_" + p + "_" + a;
                            default -> "last_" + p + "_" + a;
                        };
                        String source = switch (type) {
                            case 1 -> "deep_" + p + "_1";
                            case 2 -> "flat_" + p;
                            default -> column;
                        };
                        String old = value(original, switch (type) {
                            case 1 -> child + "deep";
                            case 2 -> parent + "flat";
                            default -> child + "last";
                        });
                        String next = old.equals("yes") ? "no" : "yes";
                        assertEquals(next, value(checked, switch (type) {
                            case 1 -> parent + "fromDeep";
                            case 2 -> child + "fromFlat";
                            default -> child + "last";
                        }));
                        expected.add(new BackCheck.Difference(j, after, before, "", "enumerator01",
                                "backchecker0" + j, column, source, type, old, next, "rate"));
                    }
                }
            }
        }
        assertEquals(expected, result.differences());
    }

    @Test void checksKeepTheirOwnCountedSizeAndUnmatchedManualRepeatUsesConfiguration() throws Exception {
        var main = roster(true, 3, 2);
        var follow = survey(sizes(2, 1), new Part(
                "<person jr:template=\"\"><flat/></person><newRow jr:template=\"\"><extra/></newRow>",
                bind("person/flat", "string", "") + bind("newRow/extra", "string", ""),
                repeatStart("person", "outerN") + binaryAt("person/flat").body() + "</repeat>"
                + repeatStart("newRow", null) + input("newRow/extra") + "</repeat>"));
        var cfg = settings(1, 1, NEVER, ONE_BY_DEFAULT);
        var checked = check(main, follow, cfg).submissions().get(0);
        assertEquals(2, count(checked, "person"));
        assertEquals(1, count(checked, "newRow"));
        assertFalse(value(checked, "newRow/extra").isEmpty());
    }

    @Test void nestedManualCountsFollowEachParentOfTheSelectedInterview() throws Exception {
        var main = roster(false, 1, 1);
        var cfg = settings(16, 1, "\"share\":0.5," + NEVER, "\"repeats\":{\"min\":1,\"max\":4}");
        var data = fieldwork(main, cfg);
        var result = data.check(new BackCheck(main, main, cfg));
        for (int i = 0; i < 8; i++) {
            var source = data.rows().get(result.interviews().get(i) - 1);
            var checked = result.submissions().get(i);
            int people = count(source, "person");
            assertEquals(people, count(checked, "person"));
            for (int p = 1; p <= people; p++) {
                String path = "person[" + p + "]/asset";
                assertEquals(count(source, path), count(checked, path), path);
            }
        }
        assertTrue(result.differences().isEmpty());
    }

    @Test void aProblemChangesOnlyRepeatCellsHoldingItsRecordedValue() throws Exception {
        var form = survey(sizes(12, 1), new Part("<row jr:template=\"\"><pick/></row>",
                bind("row/pick", "string", ""), repeatStart("row", "outerN") + binaryAt("row/pick").body() + "</repeat>"));
        var cfg = settings(1, 1, NEVER, "");
        var data = fieldwork(form, cfg);
        var result = new BackCheck(form, form, cfg).run(data.rows(), data.visits(),
                List.of(data.problem(1, "skipModules", "pick", "yes")));
        var columns = new ArrayList<String>();
        for (int i = 1; i <= 12; i++) {
            String path = "row[" + i + "]/pick";
            if ("yes".equals(value(data.rows().get(0), path))) columns.add("pick_" + i);
            assertEquals("no", value(result.submissions().get(0), path));
        }
        assertEquals(columns, result.differences().stream().map(BackCheck.Difference::variable).toList());
        result.differences().forEach(d -> assertEquals("skipModules", d.reason()));
    }

    @Test void irrelevantOrMissingAnswersOnEitherSideAreBlankEvenForExactAndProblemCells() throws Exception {
        String hidden = "relevant=\"false()\"";
        var main = survey(textField("lost"), field("newly", "string", hidden), textField("empty"),
                field("never", "string", hidden), textField("both"));
        var follow = survey(field("lost", "string", hidden), textField("newly"), textField("filled"),
                field("never", "string", hidden), textField("both"));
        var cfg = settings(1, 1, ALWAYS + """
                ,"match":{"filled":"empty"},"same":["newly"],"type2":["lost"]
                """, """
                "fields":{"lost":{"value":"old"},"newly":{"value":"now"},"empty":{"missingRate":1},
                "filled":{"value":"usual"},"both":{"missingRate":1}}
                """);
        var data = fieldwork(main, cfg);
        var result = new BackCheck(main, follow, cfg).run(data.rows(), data.visits(),
                List.of(data.problem(1, "other", "lost", "old")));
        var checked = result.submissions().get(0);
        String b = key(checked), m = key(data.rows().get(0));
        assertEquals("usual", value(checked, "filled"));
        assertEquals(List.of(
                new BackCheck.Difference(1,b,m,"","enumerator01","backchecker01","lost","lost",2,"old","","blank"),
                new BackCheck.Difference(1,b,m,"","enumerator01","backchecker01","newly","newly",3,"","now","blank"),
                new BackCheck.Difference(1,b,m,"","enumerator01","backchecker01","filled","empty",3,"","usual","blank")),
                result.differences());
    }

    @Test void rejectedCopiesFallBackToUsualAnswersAndReportUnplannedEvenForExactQuestions() throws Exception {
        var main = survey(one("old", "retired"), new Part("<n>8</n>", bind("n", "int", ""), input("n")));
        var follow = survey(one("current", "live"), field("num", "int", "constraint=\". &gt;= 100\""));
        var cfg = settings(1, 1, NEVER + """
                ,"match":{"current":"old","num":"n"},"same":["current"]
                """, "\"fields\":{\"num\":{\"value\":123}}");
        var data = fieldwork(main, cfg);
        var result = data.check(new BackCheck(main, follow, cfg));
        var row = result.submissions().get(0);
        assertEquals("live", value(row, "current"));
        assertEquals("123", value(row, "num"));
        String b = key(row), m = key(data.rows().get(0));
        assertEquals(List.of(
                new BackCheck.Difference(1,b,m,"","enumerator01","backchecker01","current","old",3,"retired","live","unplanned"),
                new BackCheck.Difference(1,b,m,"","enumerator01","backchecker01","num","n",3,"8","123","unplanned")),
                result.differences());
    }

    @Test void reorderedMultipleChoicesAreEqualButNumericLookingTextIsComparedLiterally() throws Exception {
        var main = survey(choices("many", "select", "", "a", "b"), one("code", "01"));
        var follow = survey(choices("setQ", "select", "constraint=\". = 'b a'\"", "b", "a"), one("code", "1"));
        var cfg = settings(1, 1, NEVER + ",\"match\":{\"setQ\":\"many\"}", """
                "fields":{"many":{"value":"a b"},"setQ":{"value":"b a"}}
                """);
        var result = check(main, follow, cfg);
        assertEquals("b a", value(result.submissions().get(0), "setQ"));
        assertEquals(List.of("code"), result.differences().stream().map(BackCheck.Difference::variable).toList());
        assertEquals("01", result.differences().get(0).value());
        assertEquals("1", result.differences().get(0).backCheckValue());
    }

    @Test void changedFilterControlsWhichCellsArePresentInTheFinishedCheck() throws Exception {
        var detail = field("detail", "string", "relevant=\"/data/gate = 'yes'\"");
        var alternate = field("alternate", "string", "relevant=\"/data/gate = 'no'\"");
        var main = survey(one("gate", "yes"), detail, alternate);
        var follow = survey(binary("gate"), detail, alternate);
        var cfg = settings(1, 1, ALWAYS, """
                "fields":{"detail":{"value":"before"},"alternate":{"value":"after"}}
                """);
        var data = fieldwork(main, cfg);
        var result = data.check(new BackCheck(main, follow, cfg));
        var row = result.submissions().get(0);
        assertEquals("no", value(row, "gate"));
        assertEquals("", value(row, "detail"));
        assertEquals("after", value(row, "alternate"));
        String b = key(row), m = key(data.rows().get(0));
        assertEquals(List.of(
                new BackCheck.Difference(1,b,m,"","enumerator01","backchecker01","gate","gate",3,"yes","no","rate"),
                new BackCheck.Difference(1,b,m,"","enumerator01","backchecker01","detail","detail",3,"before","","blank"),
                new BackCheck.Difference(1,b,m,"","enumerator01","backchecker01","alternate","alternate",3,"","after","blank")),
                result.differences());
    }
}
