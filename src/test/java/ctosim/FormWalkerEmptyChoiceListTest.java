package ctosim;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerLostAnswerSupport.*;
import static ctosim.FormWalkerRepairSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** Spec 07, Amendment 18. Observe choices at the time of navigation. */
class FormWalkerEmptyChoiceListTest {
    private static final String NONE = "zone = 'west'";

    private static LoadedForm emptySelect() throws Exception {
        return survey(METADATA + "<pick/>", METADATA_BINDS + bind("pick", "string", ""),
                one("pick", NONE));
    }

    static EmptyChoiceList onlyEmpty(Submission s, String field) {
        List<EmptyChoiceList> records = s.emptyChoiceLists();
        assertEquals(1, records.size(), records::toString);
        EmptyChoiceList record = records.get(0);
        assertEquals(s.number(), record.submission());
        assertEquals(field, record.field());
        assertTrue(record.path().matches("(?:.*/)?" + field + "(?:\\[1\\])?"), record::path);
        return record;
    }

    @Test void optionalEmptySelectIsSilentAndDoesNotCountAsAnAnswer() throws Exception {
        Submission s = run(emptySelect());
        EmptyChoiceList record = onlyEmpty(s, "pick");
        assertEquals(17, record.submission());
        assertFalse(record.required());
        assertEquals(NONE, record.choiceFilter());
        assertEquals("", record.search());
        assertEquals(Map.of(), record.references());
        assertEquals("", value(s, "pick"));
        assertEquals(0, s.answered());
        assertEquals(List.of(), s.warnings());
        assertEquals(List.of(), s.unsatisfiedConstraints());
        assertEquals(List.of(), s.lostAnswers());
    }

    @Test void requiredMultipleWithFixedOverrideStaysBlankAndWalkContinues() throws Exception {
        LoadedForm form = survey("<pick/><next/>",
                bind("pick", "string", "required=\"true()\"") + bind("next", "string", ""),
                many("pick", NONE) + check("next"));
        Submission s = interview(form, PICK_A);
        assertTrue(onlyEmpty(s, "pick").required());
        assertEquals("", value(s, "pick"));
        assertEquals("ok", value(s, "next"));
        assertEquals(1, s.answered());
        assertEquals(List.of(), s.unsatisfiedConstraints());
        assertEquals(1, s.warnings().size(), s.warnings()::toString);
        assertWarning(s, "submission 17:", "pick", "required");
    }

    @Test void filterRestoresFieldNamesAndKeepsDistinctPrimaryReferencesInTextOrder() throws Exception {
        String filter = "zone =  /data/place  and (tag =  current()/../colour  or stop =  /data/place )"
                + " and label != '/data/decoy'";
        LoadedForm form = survey("<decoy>ignore</decoy><colour>bleu</colour><place>Orán 北</place><pick/>",
                bind("pick", "string", ""), one("pick", filter));
        EmptyChoiceList record = onlyEmpty(run(form), "pick");
        assertEquals("zone = ${place} and (tag = ${colour} or stop = ${place})"
                + " and label != '/data/decoy'", record.choiceFilter());
        assertEquals(Map.of("place", "Orán 北", "colour", "bleu"), record.references());
        assertEquals(List.of("place", "colour"), List.copyOf(record.references().keySet()));
        assertThrows(UnsupportedOperationException.class, () -> record.references().put("place", "sud"));
        assertThrows(UnsupportedOperationException.class,
                () -> record.references().entrySet().iterator().next().setValue("changed"));
    }

    @Test void selfReferenceIsRewrittenButExcludedFromTheAmendmentEightMap() throws Exception {
        LoadedForm form = survey("<pick/>", bind("pick", "string", ""),
                one("pick", "zone =  current()/../pick "));
        EmptyChoiceList record = onlyEmpty(run(form), "pick");
        assertEquals("zone = ${pick}", record.choiceFilter());
        assertEquals(Map.of(), record.references());
    }

    @Test void laterAnswerOpensTheListAndTurnsOffRequiredWithoutChangingTheRecord() throws Exception {
        LoadedForm form = survey("<pick/><later/>",
                bind("pick", "string", "required=\"string-length(/data/later) = 0\"")
                        + bind("later", "string", ""),
                one("pick", "zone =  /data/later ") + choice("later", "sud"));
        Submission s = run(form);
        assertEquals("sud", value(s, "later"));
        EmptyChoiceList record = onlyEmpty(s, "pick");
        assertTrue(record.required());
        assertEquals(Map.of("later", ""), record.references());
        assertEquals("", value(s, "pick"));
    }

    @Test void listThatEmptiesOnlyAfterTheAnswerIsNotRecorded() throws Exception {
        LoadedForm form = survey("<pick/><phase/>",
                bind("pick", "string", "") + bind("phase", "string", ""),
                one("pick", "zone = 'sud' and " + PHASE) + choice("phase", "later"));
        Submission s = run(form);
        assertEquals("later", value(s, "phase"));
        assertEquals(List.of(), s.emptyChoiceLists());
    }

    @Test void skippedAndReadOnlySelectsAreExcludedEvenIfTheConditionsLaterChange() throws Exception {
        LoadedForm form = survey("<hidden/><locked/><phase/>",
                bind("hidden", "string", "relevant=\"/data/phase = 'open'\"")
                        + bind("locked", "string", "readonly=\"not(/data/phase = 'open')\"")
                        + bind("phase", "string", ""),
                one("hidden", NONE) + many("locked", NONE) + choice("phase", "open"));
        Submission s = run(form);
        assertEquals("open", value(s, "phase"));
        assertEquals(List.of(), s.emptyChoiceLists());
    }

    @Test void nonReadOnlySelectWithAnExistingDefaultIsStillReached() throws Exception {
        LoadedForm form = survey("<pick>a</pick>", bind("pick", "string", ""), one("pick", NONE));
        assertEquals(NONE, onlyEmpty(run(form), "pick").choiceFilter());
    }

    @Test void missingRateOneDoesNotTurnAnOfferedChoiceOrAnOrdinaryInputIntoAnEmptyList() throws Exception {
        LoadedForm form = survey("<text/><available/><empty/>",
                bind("text", "string", "") + bind("available", "string", "") + bind("empty", "string", ""),
                input("text") + many("available", "zone = 'sud'") + one("empty", NONE));
        Submission s = walk(form, "\"seed\":731991,\"missingRate\":1");
        assertEquals("", value(s, "available"));
        onlyEmpty(s, "empty");
    }

    @Test void failedConversionAndImpossibleConstraintWithChoicesAreNotEmptyLists() throws Exception {
        LoadedForm form = survey("<pick/><stop/>",
                bind("pick", "string", "") + gate("stop", "true()"),
                one("pick", "zone = 'sud'") + check("stop"));
        Submission s = interview(form, PICK_A);
        assertEquals("", value(s, "pick"));
        assertEquals("", value(s, "stop"));
        assertEquals(List.of(), s.emptyChoiceLists());
    }

    @Test void rankingIsAlsoASelectMultiple() throws Exception {
        LoadedForm form = survey("<order/>", bind("order", "string", ""),
                selectFrom("select", "order", NONE, "custom-rankingchoices"));
        assertEquals(NONE, onlyEmpty(run(form), "order").choiceFilter());
    }

    @Test void repeatedWalksKeepSeparateImmutableRecordsForEachSubmission() throws Exception {
        FormWalker walker = new FormWalker(emptySelect(), completeConfig());
        Submission first = walker.walk(1);
        Submission other = walker.walk(31);
        Submission again = walker.walk(1);
        assertEquals(31, onlyEmpty(other, "pick").submission());
        EmptyChoiceList record = onlyEmpty(first, "pick");
        assertEquals(1, record.submission());
        assertEquals(first.emptyChoiceLists(), again.emptyChoiceLists());
        assertThrows(UnsupportedOperationException.class, () -> first.emptyChoiceLists().add(record));
        assertThrows(UnsupportedOperationException.class, () -> first.emptyChoiceLists().remove(0));
        assertThrows(UnsupportedOperationException.class, () -> record.references().put("new", "value"));
    }

    @Test void neitherSubmissionFactoryInfersRecordsFromTheInstance() throws Exception {
        Submission s = run(emptySelect());
        EmptyChoiceList record = onlyEmpty(s, "pick");
        for (Submission copy : List.of(
                Submission.of(17, s.instanceXml(), s.start(), s.end()),
                Submission.of(17, s.instanceXml(), s.start(), s.end(), s.submitted()))) {
            assertEquals(List.of(), copy.emptyChoiceLists());
            assertThrows(UnsupportedOperationException.class, () -> copy.emptyChoiceLists().add(record));
        }
    }

    @Test void onlyTheOriginalOfAResentInterviewHasRecords() throws Exception {
        SimulationConfig cfg = InjectedProblemsTestSupport.config(2, 1, "")
                .withProblems(InjectedProblemsTestSupport.only("resent", 0.5));
        var pair = InjectedProblemsTestSupport.run(emptySelect(), cfg);
        assertEquals(1, InjectedProblemsTestSupport.records(pair, "resent").size());
        assertEquals(1, onlyEmpty(pair.submissions().get(0), "pick").submission());
        assertEquals(List.of(), pair.submissions().get(1).emptyChoiceLists());
    }
}
