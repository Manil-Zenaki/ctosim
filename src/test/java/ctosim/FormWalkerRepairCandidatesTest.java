package ctosim;

import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerTestSupport.*;
import static ctosim.FormWalkerRepairSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerRepairCandidatesTest {
    @Test void firstConstraintReferenceWinsEvenOverEarlierRelevanceAndFormFields() throws Exception {
        LoadedForm f = form("<hide>1</hide><a>1</a><z>1</z><stop/>",
                bind("hide", "int", "") + bind("a", "int", "") + bind("z", "int", "")
                + bind("stop", "string", "required=\"true()\" relevant=\"/data/hide != 4\" "
                        + "constraint=\"(/data/z = 6 or /data/a = 5) and . = 'ok'\""),
                input("hide") + input("a") + input("z") + choice("stop", "bad", "ok"));
        Submission s = run(f, rules(rule("stop")));
        change(s, "stop", "z", "1", "6");
        assertEquals("1", value(s, "a"));
        assertEquals("1", value(s, "hide"));
        assertEquals("ok", value(s, "stop"));
    }

    @Test void relevanceUsesAppearanceOrderBeforeExpandingEarlierCalculationReferences() throws Exception {
        LoadedForm f = form("<a>1</a><b>1</b><z>1</z><derived/><stop/>",
                bind("a", "int", "") + bind("b", "int", "") + bind("z", "int", "")
                + bind("derived", "int", "calculate=\"2 * /data/a\"")
                + bind("stop", "string", "required=\"true()\" constraint=\"/data/derived = 8\" "
                        + "relevant=\"/data/z != 5 and /data/b != 6\""),
                input("a") + input("b") + input("z") + check("stop"));
        Submission s = run(f, rules(ANY));
        change(s, "stop", "z", "1", "5");
        assertEquals("1", value(s, "a"));
        assertEquals("1", value(s, "b"));
        assertEquals("", value(s, "stop"));
    }

    @Test void nestedCalculationsLeadBackToAnEditableQuestionAndRecompute() throws Exception {
        LoadedForm f = form("<a>1</a><twice/><plus/><stop/>",
                bind("a", "int", "") + bind("twice", "int", "calculate=\"2 * /data/a\"")
                + bind("plus", "int", "calculate=\"/data/twice + 1\"")
                + gate("stop", "/data/plus != 15"), input("a") + check("stop"));
        Submission s = run(f, rules(ANY));
        change(s, "stop", "a", "1", "7");
        assertEquals("14", value(s, "twice"));
        assertEquals("15", value(s, "plus"));
    }

    @Test void enclosingGroupRelevanceAloneCanRemoveTheBlocker() throws Exception {
        LoadedForm f = form("<a>1</a><section><prior/><stop/></section>",
                bind("a", "int", "") + "<bind nodeset=\"/data/section\" relevant=\"/data/a != 7\"/>"
                + bind("section/prior", "string", "") + gate("section/stop", "true()"),
                input("a") + "<group ref=\"/data/section\">" + input("section/prior")
                + check("section/stop") + "</group>");
        Submission s = run(f, rules(ANY));
        change(s, "stop", "a", "1", "7");
        assertEquals("", value(s, "section/prior"));
        assertEquals("", value(s, "section/stop"));
    }

    @Test void onlyEffectiveFixedOverridesAreProtectedDuringInference() throws Exception {
        LoadedForm f = form("<fixed/><computed/><conditional/><free/><stop/>",
                bind("fixed", "int", "") + bind("computed", "int", "") + bind("conditional", "int", "")
                + bind("free", "string", "") + gate("stop", "/data/fixed != 6 and /data/computed != 6 "
                        + "and /data/conditional != 6 and /data/free != 'six'"),
                input("fixed") + input("computed") + input("conditional")
                        + choice("free", "one", "six") + check("stop"));
        String fields = """
                "fields":{"fixed":{"value":1},"computed":{"expr":"2 + 1"},
                  "conditional":{"when":[{"if":"true()","value":4}]},
                  "free":{"when":[{"if":"false()","value":"six"},{"if":"true()","weights":{"one":1}}]}}
                """;
        Submission s = run(f, fields, rules(ANY));
        assertEquals("1", value(s, "fixed"));
        assertEquals("3", value(s, "computed"));
        assertEquals("4", value(s, "conditional"));
        change(s, "stop", "free", "one", "six");
    }

    @Test void explicitFixMayReplaceEitherFixedValueOrExpression() throws Exception {
        LoadedForm f = simpleGate("/data/a != 7 and /data/b != 2");
        String fields = "\"fields\":{\"a\":{\"value\":1},\"b\":{\"expr\":\"3 + 1\"}}";
        failed(run(f, fields, rules(ANY)), "stop", false);
        change(run(f, fields, rules(rule("stop", "a"))), "stop", "a", "1", "7");
        change(run(f, fields, rules(rule("stop", "b"))), "stop", "b", "4", "2");
    }

    @Test void firstViableFieldWinsEvenIfItsOrdinaryDrawCannotWork() throws Exception {
        LoadedForm f = simpleGate("/data/a != 7 and /data/b != 3");
        String fields = "\"fields\":{\"a\":{\"value\":1}}";
        change(run(f, fields, rules(rule("stop", "a", "b"))), "stop", "a", "1", "7");
    }

    @Test void ordinaryDrawBeatsAnotherAcceptableValueHeldByAReferencedField() throws Exception {
        LoadedForm f = form("<a>1</a><other>8</other><stop/>",
                bind("a", "int", "") + bind("other", "int", "")
                + gate("stop", "/data/a != 5 and /data/a != /data/other"),
                input("a") + input("other") + check("stop"));
        change(run(f, "\"integerRange\":{\"min\":5,\"max\":5}", rules(ANY)), "stop", "a", "1", "5");
    }

    @Test void heldValueFromConstraintBeatsFirstSearchLevelAndUnblocksAnAnswer() throws Exception {
        LoadedForm f = form("<a/><target>8</target><stop/>",
                bind("a", "int", "") + bind("target", "int", "")
                + bind("stop", "string", "required=\"true()\" constraint=\"/data/a = 5 or /data/a = /data/target\""),
                input("a") + input("target") + check("stop"));
        Submission s = run(f, "\"fields\":{\"a\":{\"value\":1}}", rules(rule("stop", "a")));
        change(s, "stop", "a", "1", "8");
        assertEquals("ok", value(s, "stop"));
    }

    @Test void previouslyBlankTextCanBeFilledFromAReferencedUnicodeCalculation() throws Exception {
        LoadedForm f = form("<a/><target/><stop/>", bind("a", "string", "")
                + bind("target", "string", "calculate=\"'नदी &amp; été'\"")
                + gate("stop", "string(/data/a) != string(/data/target)"), input("a") + check("stop"));
        Submission s = run(f, "\"fields\":{\"a\":{\"missingRate\":1}}", rules(ANY));
        change(s, "stop", "a", "", "नदी & été");
    }

    @Test void firstSearchLevelIncludesEvenTheLastZeroWeightChoice() throws Exception {
        LoadedForm f = form("<a/><stop/>", bind("a", "string", "")
                + gate("stop", "/data/a != 'last'"), choice("a", "first", "middle", "last") + check("stop"));
        change(run(f, "\"fields\":{\"a\":{\"weights\":{\"first\":1}}}", rules(ANY)),
                "stop", "a", "first", "last");
    }

    @Test void noBlankOrSpecialCodeIsARepairEvenIfItWouldUnblock() throws Exception {
        LoadedForm f = form("<a/><stop/>", bind("a", "string", "")
                + gate("stop", "string(/data/a) = 'ordinary'"),
                choice("a", "ordinary", "S", "DK", "REF") + check("stop"));
        Submission s = run(f, """
                "specialValues":["S"],"dontKnowCodes":["DK"],"refuseCodes":["REF"],
                "fields":{"a":{"weights":{"ordinary":1}}}
                """, rules(ANY));
        failed(s, "stop", false);
        assertEquals("ordinary", value(s, "a"));
    }

    @Test void ownConstraintRulesOutTheFirstTargetAndItsTrialStateIsDiscarded() throws Exception {
        LoadedForm f = form("<a>1</a><b>1</b><stop/>",
                bind("a", "int", "constraint=\". != 7\"") + bind("b", "int", "")
                + gate("stop", "/data/a != 7 and /data/b != 8"), input("a") + input("b") + check("stop"));
        Submission s = run(f, rules(rule("stop", "a", "b")));
        change(s, "stop", "b", "1", "8");
        assertEquals("1", value(s, "a"));
    }

    @Test void neitherIrrelevantNorFutureFieldsCanBeFilledToEscape() throws Exception {
        LoadedForm f = form("<hidden/><stop/><later/>",
                bind("hidden", "int", "relevant=\"false()\"")
                + gate("stop", "string(/data/hidden) = '' and string(/data/later) != '7'")
                + bind("later", "int", ""), input("hidden") + check("stop") + input("later"));
        Submission s = run(f, "\"fields\":{\"later\":{\"value\":1}}", rules(rule("stop", "hidden", "later")));
        failed(s, "stop", false);
        assertEquals("", value(s, "hidden"));
        assertEquals("1", value(s, "later"));
    }
}
