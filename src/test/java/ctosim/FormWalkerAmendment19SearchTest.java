package ctosim;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static ctosim.FieldworkAmendment8Support.change;
import static ctosim.FieldworkAmendment8Support.oneRow;
import static ctosim.FormWalkerAmendment19Support.*;
import static ctosim.FormWalkerLostAnswerSupport.*;
import static ctosim.FormWalkerRepairSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static ctosim.LostAnswer.Cause.*;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerAmendment19SearchTest extends FormWalkerAmendment3SearchSupport {
    private static final String CALL = "search('search', 'matches', 'name',  /data/key )";
    private static final String DISPLAY = "search('search', 'matches', 'name', ${key})";
    private static final String EDIT_KEY = change("key", "beta");
    private static final String KEY = bind("key", "string", "");
    private static final String KEY_CONTROL = choice("key", "Alpha", "beta");

    private static String lookup(String field) {
        return selectControl("select1", field, "minimal " + CALL, items("code"));
    }

    private LoadedForm lookupForm(String initial, String attrs) throws Exception {
        return attached(METADATA + "<key>Alpha</key><pick>" + initial + "</pick>",
                METADATA_BINDS + KEY + bind("pick", "string", attrs),
                KEY_CONTROL + lookup("pick"), "");
    }

    private static void searchDetails(LostAnswer r, String key) {
        assertEquals(DISPLAY, r.search());
        assertEquals(Map.of("key", key), r.references());
        assertEquals("", r.choiceFilter());
        assertEquals(Map.of(), r.choice());
        assertEquals(List.of(), r.readers());
    }

    @Test void aLoadedValueAndAStaticChoiceBothSurviveAnEntirelyValidPrefill() throws Exception {
        LoadedForm form = attached("<key>Alpha</key><pick>V03 7</pick>",
                KEY + bind("pick", "select", REQUIRED),
                KEY_CONTROL + selectControl("select", "pick", CALL, items("code", "7")), "");
        Submission row = interview(form);
        assertEquals("V03 7", value(row, "pick"));
        assertEquals(0, row.answered());
        assertEquals(List.of(), row.lostAnswers());
        silent(row);
    }

    @Test void mixedPrefillLosesOnlyMissingValuesAndNeverTreatsThePlaceholderAsOffered() throws Exception {
        LoadedForm form = attached("<key>Alpha</key><pick>V02 V03 code 7</pick>",
                KEY + bind("pick", "select", REQUIRED),
                KEY_CONTROL + selectControl("select", "pick", "minimal " + CALL, items("code", "7")), "");
        Submission row = interview(form);
        assertEquals("V03 7", value(row, "pick"));
        assertEquals(0, row.answered());
        LostAnswer r = only(row, "pick", PREFILLED);
        lost(r, "V02 V03 code 7", "V02", "code");
        searchDetails(r, "Alpha");
        silent(row);
    }

    @Test void optionalInvalidSearchPrefillStaysBlankUntilOverridden() throws Exception {
        LoadedForm form = lookupForm("V02", "");
        Submission untouched = interview(form);
        assertEquals("", value(untouched, "pick"));
        LostAnswer r = only(untouched, "pick", PREFILLED);
        lost(r, "V02", "V02");
        searchDetails(r, "Alpha");
        silent(untouched);

        Submission overridden = interview(form, "\"pick\":{\"value\":\"V03\"}");
        assertEquals("V03", value(overridden, "pick"));
        assertEquals(untouched.lostAnswers(), overridden.lostAnswers());
        silent(overridden);
    }

    @Test void requiredSearchPrefillIsReplacedAndItsRecordWinsOverReturnAfterCorrection() throws Exception {
        var pair = oneRow(lookupForm("V02", REQUIRED), "", EDIT_KEY);
        assertEquals("V03", value(pair.original(), "pick"));
        assertEquals("beta", value(pair.result(), "key"));
        assertEquals("V03", value(pair.result(), "pick"));
        LostAnswer r = only(pair.result(), "pick", PREFILLED);
        lost(r, "V02", "V02");
        searchDetails(r, "Alpha");
        silent(pair.result());
    }

    @Test void aCorrectionLeavesAnUnavailableRequiredSearchAnswerInPlaceWithoutARevisit() throws Exception {
        var pair = oneRow(lookupForm("", REQUIRED), AUDIT, EDIT_KEY);
        assertEquals("V03", value(pair.original(), "pick"));
        assertEquals(List.of(), pair.original().lostAnswers());
        Submission row = pair.result();
        assertEquals("beta", value(row, "key"));
        assertEquals("V03", value(row, "pick"));
        LostAnswer r = only(row, "pick", RETURN);
        lost(r, "V03", "V03");
        searchDetails(r, "beta");
        assertEquals(1L, TextAuditSupport.fields(row).stream().filter("pick"::equals).count());
        silent(row);
    }

    @Test void searchMultipleKeepsEvenItsMissingTokensAndReportsOnlyThoseAtLastFinalisation() throws Exception {
        String call = "search('search', 'startswith', 'name',  /data/prefix , 'region',  /data/area )";
        LoadedForm form = attached(METADATA + "<prefix>A</prefix><area>1</area><pick>V03 V01 7</pick>",
                METADATA_BINDS + bind("prefix", "string", "") + bind("area", "string", "")
                        + bind("pick", "select", ""),
                input("prefix") + input("area") + selectControl("select", "pick", "minimal " + call,
                        items("code", "7")), "");
        var pair = oneRow(form, "", change("area", "2"));
        assertEquals(List.of(), pair.original().lostAnswers());
        Submission row = pair.result();
        assertEquals("V03 V01 7", value(row, "pick"));
        LostAnswer r = only(row, "pick", RETURN);
        lost(r, "V03 V01 7", "V03", "V01");
        assertEquals("search('search', 'startswith', 'name', ${prefix}, 'region', ${area})", r.search());
        assertEquals(Map.of("prefix", "A", "area", "2"), r.references());
        assertEquals(List.of("prefix", "area"), List.copyOf(r.references().keySet()));
        assertEquals("", r.choiceFilter());
        assertEquals(Map.of(), r.choice());
        assertEquals(List.of(), r.readers());
        silent(row);
    }

    @Test void aSearchAnswerWhoseConstraintAlsoFailsIsGivenAgain() throws Exception {
        LoadedForm form = lookupForm("", REQUIRED + " constraint=\"/data/key = 'Alpha' or . = 'V02'\"");
        var pair = oneRow(form, "", EDIT_KEY);
        assertEquals("V03", value(pair.original(), "pick"));
        assertEquals("beta", value(pair.result(), "key"));
        assertEquals("V02", value(pair.result(), "pick"));
        assertEquals(List.of(), pair.result().lostAnswers());
        silent(pair.result());
    }

    @Test void directlyCorrectingTheSearchQuestionReplacesItsUnavailableAnswer() throws Exception {
        LoadedForm form = attached(METADATA + "<key>Alpha</key><pick>V03</pick>",
                METADATA_BINDS + KEY + bind("pick", "string", ""),
                KEY_CONTROL + selectControl("select1", "pick", CALL, items("code", "7")), "");
        var pair = oneRow(form, "", EDIT_KEY, change("pick", "7"));
        assertEquals("V03", value(pair.original(), "pick"));
        assertEquals("beta", value(pair.result(), "key"));
        assertEquals("7", value(pair.result(), "pick"));
        assertEquals(List.of(), pair.result().lostAnswers());
        silent(pair.result());
    }

    @Test void anIrrelevantSearchQuestionHasNoReturnRecord() throws Exception {
        var pair = oneRow(lookupForm("V03", "relevant=\"/data/key = 'Alpha'\""), "", EDIT_KEY);
        assertEquals("V03", value(pair.original(), "pick"));
        assertEquals("beta", value(pair.result(), "key"));
        assertEquals("", value(pair.result(), "pick"));
        assertEquals(List.of(), pair.result().lostAnswers());
    }

    @Test void onlyTheLastFinalisationDeterminesReturnEvenWhenAFirstFinalisationHadALoss() throws Exception {
        String starts = "search('search', 'startswith', 'name',  /data/prefix )";
        LoadedForm form = attached(METADATA + "<pick>V03</pick><prefix/>",
                METADATA_BINDS + bind("pick", "string", "") + bind("prefix", "string", ""),
                selectControl("select1", "pick", starts, items("code")) + input("prefix"), "");
        var pair = oneRow(form, fields("\"prefix\":{\"value\":\"beta\"}"), change("prefix", "Alpha"));
        Submission first = pair.original();
        assertEquals("V03", value(first, "pick"));
        LostAnswer r = only(first, "pick", RETURN);
        lost(r, "V03", "V03");
        assertEquals(Map.of("prefix", "beta"), r.references());
        assertEquals("Alpha", value(pair.result(), "prefix"));
        assertEquals("V03", value(pair.result(), "pick"));
        assertEquals(List.of(), pair.result().lostAnswers());
        silent(pair.result());
    }

    @Test void repairingAKeyReanswersSearchAndSuppressesUnrelatedFinalLossesButKeepsPrefill() throws Exception {
        String starts = "search('search', 'startswith', 'name',  /data/prefix )";
        LoadedForm form = attached(METADATA
                        + "<key>Alpha</key><pick/><stop/><defaulted>a</defaulted><later>V03</later><prefix/>"
                        + "<ordinary/><phase/>",
                METADATA_BINDS + KEY + bind("pick", "string", REQUIRED) + gate("stop", "/data/key = 'Alpha'")
                        + bind("defaulted", "string", "") + bind("later", "string", "")
                        + bind("prefix", "string", "") + bind("ordinary", "string", "") + PHASE_BIND,
                KEY_CONTROL + lookup("pick") + check("stop") + one("defaulted", "name = 'b'")
                        + selectControl("select1", "later", starts, items("code")) + input("prefix")
                        + one("ordinary", SWITCH) + input("phase"), options());
        Submission row = run(form, rules(rule("stop", "key")), fields(CLOSE, "\"prefix\":{\"value\":\"beta\"}"));
        FormWalkerRepairSupport.change(row, "stop", "key", "Alpha", "beta");
        assertEquals("V02", value(row, "pick"));
        assertEquals("V03", value(row, "later"));
        assertEquals("", value(row, "ordinary"));
        lost(only(row, "defaulted", PREFILLED), "a", "a");
        silent(row);
    }

    @Test void searchIgnoresEvenARandomItemsetFilterAndRecordsOnlyTheSearchArguments() throws Exception {
        String control = """
                <select1 ref="/data/pick" appearance="minimal %s">
                  <label>Pick</label>
                  <itemset nodeset="instance('lookup')/root/item[random() >= 0 and /data/extra = 'yes']">
                    <label ref="label"/><value ref="name"/>
                  </itemset>
                </select1>
                """.formatted(CALL);
        LoadedForm form = attached("<key>Alpha</key><extra>yes</extra><pick>V02</pick>",
                KEY + bind("extra", "string", "") + bind("pick", "string", REQUIRED),
                KEY_CONTROL + input("extra") + control, resource("amendment19/lookup.xml"));
        FormWalker walker = new FormWalker(form, settings(fields("\"pick\":{\"value\":\"V03\"}")));
        assertEquals(List.of(), walker.configWarnings());
        Submission row = walker.walk(17);
        assertEquals("V03", value(row, "pick"));
        LostAnswer r = only(row, "pick", PREFILLED);
        lost(r, "V02", "V02");
        searchDetails(r, "Alpha");
        silent(row);
    }
}
