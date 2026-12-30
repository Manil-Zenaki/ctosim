package ctosim;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerAmendment19Support.AUDIT;
import static ctosim.FormWalkerAmendment21Support.*;
import static ctosim.FormWalkerLostAnswerSupport.calc;
import static ctosim.FormWalkerRepairSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerBlockingNoteRepairTest {
    private static String toggle(String name) {
        return choice(name, "bad", "ok");
    }

    private static LoadedForm twoCandidates(String condition) throws Exception {
        return form("<left>bad</left><right>bad</right><stop/><later/>",
                bind("left", "string", MUST) + bind("right", "string", MUST)
                + alert("stop", condition) + bind("later", "string", MUST),
                toggle("left") + toggle("right") + input("stop") + input("later"));
    }

    @Test void requiredAndConditionallyRequiredBlockerNamesAreValidEvenWhenTheConditionStartsFalse()
            throws Exception {
        var form = form("<flag/><always/><sometimes/>",
                bind("flag", "string", "") + alert("always", "")
                + bind("sometimes", "int", READ_ONLY + "required=\"/data/flag = 'yes'\""),
                input("flag") + input("always") + input("sometimes"));
        var walker = new FormWalker(form, settings(rules(rule("always"), rule("sometimes"), rule("unknown"))));
        assertEquals(1, walker.configWarnings().size(), walker.configWarnings()::toString);
        assertTrue(walker.configWarnings().get(0).contains("unknown"));
    }

    @Test void noRuleLeavesTheEarlierAnswerAloneAndContinuesPastTheNote() throws Exception {
        var row = run(twoCandidates("/data/left = 'bad'"));
        singleBlock(row, "stop");
        assertEquals("bad", value(row, "left"));
        assertFalse(value(row, "later").isEmpty());
        noIntervention(row);
    }

    @Test void namedRuleOverridesAnEarlierWildcardAndUsesFixOrderAtTheEncounter() throws Exception {
        var form = twoCandidates("/data/left = 'bad' and /data/right = 'bad'");
        var row = run(form, rules(ANY, rule("stop", "right", "left")), AUDIT);
        change(row, "stop", "right", "bad", "ok");
        assertEquals("bad", value(row, "left"));
        assertEquals(List.of("left", "right", "stop", "right", "later"), TextAuditSupport.fields(row));
        clearOfBlocks(row);
    }

    @Test void wildcardUsesReferenceOrderInsteadOfQuestionOrder() throws Exception {
        var row = run(twoCandidates("/data/right = 'bad' and /data/left = 'bad'"), rules(ANY));
        change(row, "stop", "right", "bad", "ok");
        assertEquals("bad", value(row, "left"));
        clearOfBlocks(row);
    }

    @Test void aFailedNamedRuleDoesNotFallBackToWildcardOrLeaveTrialValuesBehind() throws Exception {
        var form = twoCandidates("/data/left = 'bad'");
        var plain = run(form);
        var failed = run(form, rules(rule("stop", "right"), ANY));
        assertEquals("bad", value(failed, "right"));
        assertEquals("bad", value(failed, "left"));
        assertFalse(value(failed, "later").isEmpty());
        singleBlock(failed, "stop");
        assertEquals(plain.blockingNotes(), failed.blockingNotes());
        noIntervention(failed);
    }

    @Test void aCandidateCannotBeChangedInViolationOfItsOwnConstraint() throws Exception {
        var form = form("<answer>bad</answer><stop/>",
                bind("answer", "string", MUST + "constraint=\". = 'bad'\"")
                + alert("stop", "/data/answer = 'bad'"), toggle("answer") + input("stop"));
        var row = run(form, rules(ANY));
        assertEquals("bad", value(row, "answer"));
        singleBlock(row, "stop");
        noIntervention(row);
    }

    @Test void aFixedValueIsProtectedDuringInferenceButCanBeNamedInFix() throws Exception {
        var form = twoCandidates("/data/left = 'bad'");
        String fixed = "\"fields\":{\"left\":{\"value\":\"bad\"}}";
        var retained = run(form, fixed, rules(ANY));
        singleBlock(retained, "stop");
        assertEquals("bad", value(retained, "left"));
        noIntervention(retained);
        var changed = run(form, fixed, rules(rule("stop", "left")));
        change(changed, "stop", "left", "bad", "ok");
        clearOfBlocks(changed);
    }

    @Test void requiredAloneDoesNotSupplyCandidatesButAnExplicitFixCanMakeTheNoteOptional() throws Exception {
        var form = form("<flag>bad</flag><stop/>", bind("flag", "string", MUST)
                + bind("stop", "string", READ_ONLY + "required=\"/data/flag = 'bad'\""),
                toggle("flag") + input("stop"));
        var inferred = run(form, rules(ANY));
        singleBlock(inferred, "stop");
        noIntervention(inferred);
        var row = run(form, rules(rule("stop", "flag")), "\"exportNotes\":true");
        change(row, "stop", "flag", "bad", "ok");
        assertTrue(row.notes().get(0).atEnd(), "still relevant");
        clearOfBlocks(row);
    }

    @Test void aRepairCanFollowAnEnclosingGroupThroughTwoCalculations() throws Exception {
        var form = form("<flag>bad</flag><copy/><mirror/><section><stop/></section>",
                bind("flag", "string", MUST) + calc("copy", "/data/flag") + calc("mirror", "/data/copy")
                + "<bind nodeset=\"/data/section\" relevant=\"/data/mirror = 'bad'\"/>"
                + alert("section/stop", ""), toggle("flag")
                + "<group ref=\"/data/section\">" + input("section/stop") + "</group>");
        var row = run(form, rules(ANY));
        change(row, "stop", "flag", "bad", "ok");
        path("section/stop", onlyChange(row).blockerPath());
        assertEquals("ok", value(row, "mirror"));
        clearOfBlocks(row);
    }

    @Test void aLateBlockRepairsAtFinalisationAndReplaysEvenQuestionsBeyondTheNote() throws Exception {
        var form = form("<flag>bad</flag><stop/><discard/><supply/><phase/>",
                bind("flag", "string", MUST) + alert("stop", "/data/flag = 'bad' and /data/phase = 'close'")
                + bind("discard", "string", MUST + "relevant=\"/data/flag = 'bad'\"")
                + bind("supply", "string", MUST + "relevant=\"/data/flag = 'ok'\"")
                + bind("phase", "string", MUST),
                toggle("flag") + input("stop") + input("discard") + choice("supply", "fresh") + input("phase"));
        var row = run(form, CLOSE_PHASE, rules(ANY));
        change(row, "stop", "flag", "bad", "ok");
        assertEquals("", value(row, "discard"));
        assertEquals("fresh", value(row, "supply"));
        assertEquals("close", value(row, "phase"));
        clearOfBlocks(row);
    }

    @Test void eachInstanceHasItsOwnRepairWithBothPathsAndOneBasedIndices() throws Exception {
        var form = form("<size>2</size><row jr:template=\"\"><flag>bad</flag><stop/></row>",
                bind("size", "int", "") + bind("row/flag", "string", MUST)
                + alert("row/stop", "../flag = 'bad'"),
                "<repeat nodeset=\"/data/row\" jr:count=\"/data/size\">"
                + toggle("row/flag") + input("row/stop") + "</repeat>");
        var row = run(form, rules(rule("stop")));
        assertEquals(2, row.repairs().size());
        for (int i = 1; i <= 2; i++) {
            Repair repair = row.repairs().get(i - 1);
            String prefix = "row[" + i + "]/";
            assertEquals(17, repair.submission());
            assertEquals("stop", repair.blocker());
            path(prefix + "stop", repair.blockerPath());
            assertEquals("flag", repair.field());
            path(prefix + "flag", repair.path());
            assertEquals("bad", repair.before());
            assertEquals("ok", repair.after());
            assertEquals("ok", value(row, prefix + "flag"));
        }
        clearOfBlocks(row);
        clean(row);
    }

    @Test void aCorrectedAnswerCannotBeRepairedAwayWhenItActivatesANote() throws Exception {
        var form = form(METADATA + "<flag>ok</flag><stop/>",
                METADATA_BINDS + bind("flag", "string", MUST) + alert("stop", "/data/flag = 'bad'"),
                toggle("flag") + input("stop"));
        var pair = FieldworkAmendment8Support.oneRow(form, rules(rule("stop", "flag")),
                FieldworkAmendment8Support.change("flag", "bad"));
        clearOfBlocks(pair.original());
        var row = pair.result();
        assertEquals("bad", value(row, "flag"));
        assertEquals(Map.of("flag", "bad"), singleBlock(row, "stop").references());
        noIntervention(row);
    }
}
