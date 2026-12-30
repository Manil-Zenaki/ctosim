package ctosim;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerAmendment19Support.*;
import static ctosim.FormWalkerLostAnswerSupport.*;
import static ctosim.FormWalkerRepairSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static ctosim.LostAnswer.Cause.*;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerAmendment19FinalisationTest {
    @Test void aCalculationCanReadTheLabelWhileTheAnswerIsUnavailable() throws Exception {
        // The input copies the calculated label before finalisation can clear pick.
        String read = "jr:choice-name(if(/data/phase = 'close', /data/pick, ''), '/data/pick')";
        LoadedForm form = filtered("<pick/><phase/><title/><snapshot/><second/>",
                bind("pick", "string", "") + PHASE_BIND + calc("title", read)
                        + bind("snapshot", "string", "") + calc("second", LABEL),
                one("pick", PHASE) + input("phase") + input("snapshot"));
        Submission row = interview(form, PICK_A, CLOSE,
                "\"snapshot\":{\"expr\":\"concat(${pick}, ':', ${title})\"}");

        assertEquals("a:Apple", value(row, "snapshot"));
        assertEquals("", value(row, "pick"));
        LostAnswer record = only(row, "pick", ERASED);
        lost(record, "a", "a");
        assertEquals(List.of("title", "second"), record.readers());
        assertEquals(Map.of("phase", "close"), record.references());
        silent(row);
    }

    @Test void aTemporaryLossDoesNotEraseAnAnswerOrLeaveAnErasureRecord() throws Exception {
        LoadedForm form = filtered("<pick/><phase/><title/><restore/>",
                bind("pick", "string", "") + PHASE_BIND
                        + calc("title", "jr:choice-name(if(/data/phase = 'close', /data/pick, ''), '/data/pick')")
                        + bind("restore", "string", ""),
                one("pick", PHASE + " or  /data/restore = 'yes'") + input("phase") + input("restore"));
        Submission row = interview(form, PICK_A, CLOSE, "\"restore\":{\"value\":\"yes\"}");

        assertEquals("a", value(row, "pick"));
        assertEquals("Apple", value(row, "title"));
        assertEquals(List.of(), row.lostAnswers());
        silent(row);
    }

    @Test void withoutAnyReaderAnOptionalAnswerIsStillErasedAndNeverRedrawn() throws Exception {
        Submission row = interview(switching(""), CLOSE);
        assertEquals("", value(row, "pick"));
        LostAnswer r = only(row, "pick", ERASED);
        lost(r, "a", "a");
        assertEquals("name = if(${phase} = 'close', 'b', 'a')", r.choiceFilter());
        assertEquals(Map.of("phase", "close"), r.references());
        assertEquals(Map.of("name", "a"), r.choice());
        assertEquals(List.of(), r.readers());
        assertEquals("", r.search());
        silent(row);
    }

    @Test void aRequiredMultipleKeepsItsSurvivorsAndReportsAllLossesInAnswerOrder() throws Exception {
        LoadedForm form = filtered("<pick/><phase/>", bind("pick", "select", REQUIRED) + PHASE_BIND,
                many("pick", PHASE + " and not(tag = 'black')") + input("phase"));
        Submission row = interview(form, "\"pick\":{\"value\":\"a b café d\"}", CLOSE);

        assertEquals("b d", value(row, "pick"));
        LostAnswer r = only(row, "pick", ERASED);
        lost(r, "a b café d", "a", "café");
        assertEquals(Map.of("stop", "close", "tag", "red"), r.choice());
        assertEquals(Map.of("phase", "close"), r.references());
        silent(row);
    }

    @Test void aRequiredAnswerIsGivenAgainAndTheAuditRevisitsTheQuestion() throws Exception {
        Submission row = run(switching(REQUIRED), fields(CLOSE), AUDIT);
        assertEquals("b", value(row, "pick"));
        lost(only(row, "pick", ERASED), "a", "a");
        assertEquals(List.of("pick", "phase", "pick"), TextAuditSupport.fields(row));
        for (AuditEvent visit : TextAuditSupport.visits(row)) {
            if (visit.field().equals("pick")) {
                assertEquals(List.of("b"), visit.choiceValues());
                assertEquals(List.of("Banana"), visit.choiceLabels());
            }
        }
        silent(row);
    }

    @Test void requirednessAndOverrideAreReevaluatedAtFinalisation() throws Exception {
        LoadedForm form = filtered("<pick/><phase/>",
                bind("pick", "string", "required=\"/data/phase = 'close'\"") + PHASE_BIND,
                one("pick", PHASE) + input("phase"));
        Submission row = interview(form, CLOSE,
                "\"pick\":{\"expr\":\"if(${phase} = 'close', 'd', 'a')\"}");
        assertEquals("d", value(row, "pick"));
        lost(only(row, "pick", ERASED), "a", "a");
        silent(row);
    }

    @Test void aLaterReplacementCanInvalidateAnEarlierQuestionOnTheNextPass() throws Exception {
        LoadedForm form = filtered("<early/><late/><phase/>",
                bind("early", "string", REQUIRED) + bind("late", "string", REQUIRED) + PHASE_BIND,
                one("early", "name = if( /data/late = 'b', 'd', 'a')")
                        + one("late", SWITCH) + input("phase"));
        Submission row = interview(form, CLOSE);

        assertEquals("b", value(row, "late"));
        assertEquals("d", value(row, "early"));
        var losses = row.lostAnswers();
        assertEquals(List.of("early", "late"), losses.stream().map(LostAnswer::field).toList());
        assertEquals(Map.of("late", "b"), losses.get(0).references());
        assertEquals(Map.of("phase", "close"), losses.get(1).references());
        for (LostAnswer r : losses) {
            assertEquals(ERASED, r.cause());
            lost(r, "a", "a");
        }
        assertThrows(UnsupportedOperationException.class, losses::clear);
        silent(row);
    }

    @Test void erasureCannotLeaveAnEarlierAnswerInViolationOfItsConstraint() throws Exception {
        LoadedForm form = filtered("<dependent>old</dependent><pick/><phase/>",
                bind("dependent", "string", REQUIRED + " constraint=\". = if(/data/pick = 'b', 'new', 'old')\"")
                        + bind("pick", "string", REQUIRED) + PHASE_BIND,
                choice("dependent", "old", "new") + one("pick", SWITCH) + input("phase"));
        Submission row = interview(form, CLOSE);

        assertEquals("b", value(row, "pick"));
        assertEquals("new", value(row, "dependent"));
        lost(only(row, "pick", ERASED), "a", "a");
        silent(row);
    }

    @Test void aPartialLossThatBreaksTheSelectsOwnConstraintMustBeResolved() throws Exception {
        LoadedForm form = filtered("<pick>a b</pick><phase/>",
                bind("pick", "select", REQUIRED + " constraint=\"count-selected(.) = 2\"") + PHASE_BIND,
                many("pick", PHASE) + input("phase"));
        Submission row = interview(form, CLOSE);
        assertEquals("b d", value(row, "pick"));
        lost(only(row, "pick", ERASED), "a b", "a");
        silent(row);
    }

    @Test void repeatedSelfExclusionStopsWithARequiredWarningAndOnlyTheFirstLoss() throws Exception {
        // First a is erased. No subsequent offer contains a, and neither b nor d
        // can survive being selected, even if the question is cleared between attempts.
        String filter = "name = if( /data/phase = 'close', if( /data/pick = 'b', 'd', 'b'), 'a')";
        LoadedForm form = filtered("<pick/><phase/>", bind("pick", "string", REQUIRED) + PHASE_BIND,
                one("pick", filter) + input("phase"));
        Submission row = assertTimeoutPreemptively(Duration.ofSeconds(30),
                () -> run(form, fields(CLOSE), AUDIT));

        assertEquals("", value(row, "pick"));
        assertTrue(TextAuditSupport.fields(row).stream().filter("pick"::equals).count() > 1);
        assertWarning(row, "pick", "required");
        assertEquals(1, row.warnings().size());
        LostAnswer r = only(row, "pick", ERASED);
        lost(r, "a", "a");
        assertEquals(Map.of("phase", "close", "pick", "a"), r.references());
        assertEquals(Map.of("name", "a"), r.choice());
    }

    @Test void replacementsAreSeededOrdinaryDrawsAmongTheNewOffers() throws Exception {
        LoadedForm form = filtered("<pick>a</pick><phase/>", bind("pick", "string", REQUIRED) + PHASE_BIND,
                one("pick", PHASE) + input("phase"));
        String members = "\"missingRate\":0,\"specialRate\":0," + fields(CLOSE);
        var first = new FormWalker(form, config("\"seed\":731991," + members));
        var replay = new FormWalker(form, config("\"seed\":731991," + members));
        var other = new FormWalker(form, config("\"seed\":817," + members));
        replay.walk(99);
        boolean differs = false;
        int bananas = 0;
        for (int n = 1; n <= 64; ++n) {
            Submission row = first.walk(n);
            Submission repeated = replay.walk(n);
            assertSameSubmission(row, repeated);
            assertEquals(row.lostAnswers(), repeated.lostAnswers());
            lost(only(row, "pick", ERASED), "a", "a");
            String pick = value(row, "pick");
            assertTrue(List.of("b", "d").contains(pick), pick);
            if (pick.equals("b")) ++bananas;
            if (!pick.equals(value(other.walk(n), "pick"))) differs = true;
        }
        assertTrue(differs, "Changing the seed should change some replacement answers");
        assertTrue(bananas > 0 && bananas < 64, "Both remaining choices should be reachable");
    }

    @Test void anEmptyFinalOfferCannotLeaveTheOldValueEvenWhenRequired() throws Exception {
        LoadedForm form = filtered("<pick/><phase/>", bind("pick", "string", REQUIRED) + PHASE_BIND,
                one("pick", "name = 'a' and " + PHASE) + input("phase"));
        Submission row = interview(form, CLOSE);
        assertEquals("", value(row, "pick"));
        lost(only(row, "pick", ERASED), "a", "a");
        assertEquals(List.of(), row.unsatisfiedConstraints());
    }

    @Test void aQuestionNoLongerRelevantAtFinalisationHasNoErasure() throws Exception {
        Submission row = interview(switching("relevant=\"not(/data/phase = 'close')\""), CLOSE);
        assertEquals(List.of(), row.lostAnswers());
        silent(row);
    }

    @Test void repeatInstancesHaveSeparateOrderedRecordsAndOnlyLoseTheirOwnValues() throws Exception {
        LoadedForm form = filtered("<size>2</size><row jr:template=\"\"><pick/></row><phase/>",
                bind("size", "int", "") + bind("row/pick", "string", "") + PHASE_BIND,
                "<repeat nodeset=\"/data/row\" jr:count=\"/data/size\">"
                        + one("row/pick", PHASE) + "</repeat>" + input("phase"));
        Submission row = interview(form, CLOSE, PICK_A);
        assertEquals(2, count(row, "row"));
        assertEquals(2, row.lostAnswers().size());
        for (int i = 1; i <= 2; ++i) {
            String path = "row[" + i + "]/pick";
            assertEquals("", value(row, path));
            LostAnswer r = row.lostAnswers().get(i - 1);
            assertTrue(r.path().matches("(?:.*/)?row\\[" + i + "\\]/pick(?:\\[1\\])?"), r::path);
            assertEquals(row.number(), r.submission());
            assertEquals("pick", r.field());
            assertEquals(ERASED, r.cause());
            lost(r, "a", "a");
        }
        silent(row);
    }
}
