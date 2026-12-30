package ctosim;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerAmendment19Support.AUDIT;
import static ctosim.FormWalkerAmendment21Support.*;
import static ctosim.FormWalkerLostAnswerSupport.calc;
import static ctosim.FormWalkerLostAnswerSupport.only;
import static ctosim.FormWalkerRepairSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerBlockingNoteSearchTest extends FormWalkerBlockingSearchSupport {
    @Test void finalisationRevisitsTheNoteThenTheStaleSearchWithoutARepairRule() throws Exception {
        var form = withRoutes("<stage/><pick/><stop/><phase/>",
                stage("new") + bind("pick", "string", MUST) + alert("stop", "/data/pick = 'a'") + PHASE,
                lookup("pick") + input("stop") + input("phase"));
        var row = run(form, CLOSE_PHASE, AUDIT);
        assertEquals(List.of("pick", "stop", "phase", "stop", "pick"), TextAuditSupport.fields(row));
        assertEquals("b", value(row, "pick"));
        resolved(row);
    }

    @Test void aMultipleSelectAlsoLosesAnAnswerThatIsNoLongerOffered() throws Exception {
        var form = withRoutes("<stage/><pick/><phase/><stop/>",
                stage("new") + bind("pick", "string", MUST) + PHASE + alert("stop", "selected(/data/pick, 'a')"),
                selectControl("select", "pick", ROUTE, "<item><label>label</label><value>code</value></item>")
                + input("phase") + input("stop"));
        var row = run(form, CLOSE_PHASE);
        assertEquals("b", value(row, "pick"));
        resolved(row);
    }

    @Test void aPreviouslyBlankSearchIsNotRetriedJustBecauseItNowHasChoices() throws Exception {
        var form = withRoutes("<stage/><pick/><phase/><stop/>",
                calc("stage", "if(/data/phase = 'close', 'new', 'none')") + bind("pick", "string", "")
                + PHASE + alert("stop", "string-length( /data/pick ) = 0"),
                lookup("pick") + input("phase") + input("stop"));
        var row = run(form, CLOSE_PHASE);
        assertEquals("", value(row, "pick"));
        assertEquals(Map.of("pick", ""), singleBlock(row, "stop").references());
        assertEquals(List.of(), row.lostAnswers());
        noIntervention(row);
    }

    @Test void aReadOnlySearchWithAnExistingAnswerIsNeverChanged() throws Exception {
        var form = withRoutes("<stage/><pick>a</pick><phase/><stop/>",
                stage("new") + bind("pick", "string", READ_ONLY + MUST) + PHASE + alert("stop", STALE),
                lookup("pick") + input("phase") + input("stop"));
        var row = run(form, CLOSE_PHASE);
        assertEquals("a", value(row, "pick"));
        singleBlock(row, "stop");
        noIntervention(row);
    }

    @Test void nonBlockingNotesDoNotSendTheEnumeratorBack() throws Exception {
        var form = withRoutes("<stage/><pick/><phase/><optional/><hidden/><filled>ok</filled>",
                stage("new") + bind("pick", "string", MUST) + PHASE
                + bind("optional", "string", READ_ONLY + "relevant=\"/data/pick = 'a'\"")
                + alert("hidden", "/data/pick = 'b'") + alert("filled", "/data/pick = 'a'"),
                lookup("pick") + input("phase") + input("optional") + input("hidden") + input("filled"));
        var row = run(form, CLOSE_PHASE);
        assertEquals("a", value(row, "pick"));
        only(row, "pick", LostAnswer.Cause.RETURN);
        clearOfBlocks(row);
        noIntervention(row);
    }

    @Test void onlyStaleSearchesInRelevanceAreReanswered() throws Exception {
        var form = withRoutes("<stage/><pick/><other/><valid/><phase/><stop/>",
                stage("new") + bind("pick", "string", MUST) + bind("other", "string", MUST)
                + bind("valid", "string", MUST) + PHASE
                + bind("stop", "string", READ_ONLY + "required=\"/data/other = 'a'\" "
                        + "relevant=\"/data/valid = 'a' and /data/pick = 'a'\""),
                lookup("pick") + lookup("other") + lookup("valid", "search('routes','matches','phase','old')")
                + input("phase") + input("stop"));
        var row = run(form, CLOSE_PHASE, AUDIT);
        assertEquals("b", value(row, "pick"));
        assertEquals("a", value(row, "other"));
        assertEquals("a", value(row, "valid"));
        only(row, "other", LostAnswer.Cause.RETURN);
        assertEquals(List.of("pick", "other", "valid", "phase", "stop", "stop", "pick"),
                TextAuditSupport.fields(row));
        clearOfBlocks(row);
        noIntervention(row);
    }

    @Test void notesAreProcessedInBodyOrderAndDirectReferencesBeforeCalculatedOnes() throws Exception {
        var form = withRoutes("<stage/><via/><direct/><last/><copy/><proxy/><phase/><second/><first/>",
                stage("new") + bind("via", "string", MUST) + bind("direct", "string", MUST)
                + bind("last", "string", MUST) + calc("copy", "/data/via") + calc("proxy", "/data/copy")
                + PHASE + alert("first", "/data/proxy = 'a' or /data/direct = 'a'")
                + alert("second", "/data/last = 'a'"),
                lookup("via") + lookup("direct") + lookup("last") + input("phase")
                + input("first") + input("second"));
        var row = run(form, CLOSE_PHASE, AUDIT);
        assertEquals(List.of("via", "direct", "last", "phase", "first", "second",
                "first", "direct", "via", "second", "last"), TextAuditSupport.fields(row));
        for (String field : List.of("via", "direct", "proxy", "last")) assertEquals("b", value(row, field));
        resolved(row);
    }

    @Test void aStillBlockingNoteReportsTheNewValueAndNoReturn() throws Exception {
        var form = switchAtEnd("new", MUST, "string-length( /data/pick ) > 0");
        var row = run(form, CLOSE_PHASE);
        assertEquals("b", value(row, "pick"));
        assertEquals(Map.of("pick", "b"), singleBlock(row, "stop").references());
        assertEquals(List.of(), row.lostAnswers());
        noIntervention(row);
    }

    @Test void anOptionalSearchWithoutChoicesCanStayBlankWithoutAnEmptyListRecord() throws Exception {
        var row = run(switchAtEnd("none", "", STALE), CLOSE_PHASE);
        assertEquals("", value(row, "pick"));
        resolved(row);
    }

    @Test void aRequiredSearchWithNoRemainingChoicesHasOneFinalisationRecord() throws Exception {
        var row = run(switchAtEnd("none", MUST, STALE), CLOSE_PHASE);
        assertEquals("", value(row, "pick"));
        assertEquals(1, row.emptyChoiceLists().size());
        var empty = row.emptyChoiceLists().get(0);
        assertEquals(17, empty.submission());
        assertEquals("pick", empty.field());
        path("pick", empty.path());
        assertTrue(empty.required());
        assertEquals("", empty.choiceFilter());
        assertEquals("search('routes','matches','phase',${stage})", empty.search());
        assertEquals(Map.of("stage", "none"), empty.references());
        assertEquals(List.of(), row.lostAnswers());
        clearOfBlocks(row);
        noIntervention(row);
    }

    @Test void fixedAndExpressionOverridesKeepTheirUnavailableAnswers() throws Exception {
        var form = withRoutes("<stage/><fixed/><derived/><phase/><stop/>",
                stage("new") + bind("fixed", "string", MUST) + bind("derived", "string", MUST)
                + PHASE + alert("stop", "/data/fixed = 'a' or /data/derived = 'a'"),
                lookup("fixed") + lookup("derived") + input("phase") + input("stop"));
        var row = run(form, "\"fields\":{\"phase\":{\"value\":\"close\"},"
                + "\"fixed\":{\"value\":\"a\"},\"derived\":{\"expr\":\"'a'\"}}");
        assertEquals(Map.of("fixed", "a", "derived", "a"), singleBlock(row, "stop").references());
        assertEquals(List.of("fixed", "derived"), row.lostAnswers().stream().map(LostAnswer::field).toList());
        for (var loss : row.lostAnswers()) assertEquals(LostAnswer.Cause.RETURN, loss.cause());
        noIntervention(row);
    }

    @Test void finalisationTriesSearchBeforeTheConfiguredRepairEvenWithAnUnrelatedFix() throws Exception {
        var form = withRoutes("<flag>bad</flag><stage/><pick/><stop/><phase/>",
                bind("flag", "string", MUST) + stage("new") + bind("pick", "string", MUST)
                + alert("stop", STALE + " and /data/flag = 'bad'") + PHASE,
                choice("flag", "bad", "ok") + lookup("pick") + input("stop") + input("phase"));
        var row = run(form, CLOSE_PHASE, rules(rule("stop", "flag")));
        assertEquals("b", value(row, "pick"));
        assertEquals("bad", value(row, "flag"));
        resolved(row);
    }

    @Test void ifSearchDoesNotUnblockTheNoteItsRuleStillAppliesAtFinalisation() throws Exception {
        var form = withRoutes("<flag>bad</flag><stage/><pick/><stop/><phase/>",
                bind("flag", "string", MUST) + stage("new") + bind("pick", "string", MUST)
                + alert("stop", "/data/phase = 'close' and string-length(/data/pick) > 0 and /data/flag = 'bad'")
                + PHASE, choice("flag", "bad", "ok") + lookup("pick") + input("stop") + input("phase"));
        var row = run(form, CLOSE_PHASE, rules(rule("stop", "flag")), AUDIT);
        change(row, "stop", "flag", "bad", "ok");
        assertEquals("b", value(row, "pick"));
        var visits = TextAuditSupport.fields(row);
        assertTrue(visits.lastIndexOf("pick") > visits.indexOf("phase"), visits::toString);
        assertTrue(visits.lastIndexOf("flag") > visits.lastIndexOf("pick"), visits::toString);
        clearOfBlocks(row);
    }

    @Test void aNewSearchAnswerCannotLeaveAnEarlierConstraintOrChoiceFilterBroken() throws Exception {
        var form = attached("<stage/><pick/><dependent>a</dependent><filtered/><phase/><stop/>",
                stage("new") + bind("pick", "string", MUST)
                + bind("dependent", "string", MUST + "constraint=\". = /data/pick\"")
                + bind("filtered", "string", MUST) + PHASE + alert("stop", STALE),
                lookup("pick") + choice("dependent", "a", "b")
                + FormWalkerLostAnswerSupport.one("filtered", "name =  /data/pick ")
                + input("phase") + input("stop"), FormWalkerLostAnswerSupport.options());
        var row = run(form, CLOSE_PHASE);
        assertEquals("b", value(row, "pick"));
        assertEquals("b", value(row, "dependent"));
        assertEquals("b", value(row, "filtered"));
        only(row, "filtered", LostAnswer.Cause.ERASED);
        clearOfBlocks(row);
        noIntervention(row);
    }

    @Test void revisitingSearchIsReproducibleBetweenWalkersAndAcrossInterveningWalks() throws Exception {
        var form = switchAtEnd("new", MUST, STALE);
        var walker = new FormWalker(form, settings(CLOSE_PHASE, AUDIT));
        var first = walker.walk(17);
        walker.walk(4);
        var second = new FormWalker(form, settings(CLOSE_PHASE, AUDIT)).walk(17);
        for (Submission row : List.of(walker.walk(17), second)) {
            assertSameSubmission(first, row);
            assertEquals(first.audit(), row.audit());
            assertEquals(first.blockingNotes(), row.blockingNotes());
            assertEquals("b", value(row, "pick"));
            resolved(row);
        }
    }
}
