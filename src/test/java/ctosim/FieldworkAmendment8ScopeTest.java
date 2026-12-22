package ctosim;

import java.nio.file.Files;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;

import static ctosim.FieldworkAmendment5Support.choices;
import static ctosim.FieldworkAmendment5Support.visitSettings;
import static ctosim.FieldworkAmendment7Support.config7;
import static ctosim.FieldworkAmendment7Support.textForm;
import static ctosim.FieldworkAmendment8Support.*;
import static ctosim.FieldworkTestSupport.*;
import static ctosim.FormWalkerAmendment3SearchSupport.items;
import static ctosim.FormWalkerAmendment3SearchSupport.selectControl;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

@Isolated
class FieldworkAmendment8ScopeTest extends FieldworkAmendment1SearchSupport {
    private static void orderedWarnings(Fieldwork plan, List<String> names) {
        var warnings = plan.configWarnings();
        assertEquals(names.size(), warnings.size(), warnings.toString());
        for (int i = 0; i < names.size(); i++)
            assertTrue(warnings.get(i).contains(names.get(i)), names.get(i) + " in " + warnings.get(i));
    }

    @Test void ignoredCorrectionsFollowEarlierWarningsInConfigurationOrderAndDoNotReopen() throws Exception {
        String nodes = "<computed/><note/><locked>initial</locked><photo/><sound/><movie/><attachment/>";
        String binds = bind("computed", "int", "calculate=\"12\"")
                + bind("note", "string", "readonly=\"true()\"") + bind("locked", "string", "readonly=\"true()\"");
        String body = input("note") + input("locked");
        String[] names = {"photo", "sound", "movie", "attachment"};
        String[] mediaTypes = {"image/*", "audio/*", "video/*", "application/pdf"};
        for (int i = 0; i < names.length; i++) {
            binds += bind(names[i], "binary", "");
            body += "<upload ref=\"/data/" + names[i] + "\" mediatype=\"" + mediaTypes[i]
                    + "\"><label>Media</label></upload>";
        }
        var form = fixture(nodes, binds, body);
        var ignored = List.of("movie", "unknownField", "computed", "sound", "note", "photo", "attachment", "locked");
        String extra = "\"fields\":{\"earlierWarning\":{\"value\":\"x\"}}";
        String[] entries = ignored.stream().map(name -> change(name, "changed")).toArray(String[]::new);
        var cfg = config8(1, 1, extra, entries);
        var plan = new Fieldwork(form, cfg);
        var expected = Stream.concat(Stream.of("earlierWarning"), ignored.stream()).toList();
        orderedWarnings(plan, expected);
        sameRun(new Fieldwork(form, config8(1, 1, extra)).walkAll(), plan.walkAll());
        orderedWarnings(plan, expected);
        assertTrue(plan.warnings().isEmpty());
    }

    @Test void surveyIdConsentChainAvailabilityAndAttemptAreProtectedButOrdinaryQuestionsAreNot() throws Exception {
        var form = fixture("<id/><status/><attempt/><understood/><consented/><answer/>",
                bind("id", "int", "") + bind("status", "string", "") + bind("attempt", "int", "")
                + bind("understood", "string", "") + bind("consented", "string", "") + bind("answer", "string", ""),
                input("id") + choices("status", "yes", "absent") + input("attempt")
                + choices("understood", "1", "0") + choices("consented", "1", "0") + input("answer"));
        String extra = ORIGINAL + ",\"id\":\"id\"," + visitSettings(0, 0, 2)
                + ",\"consent\":{\"fields\":[\"understood\",\"consented\"],\"rate\":1}";
        var p = oneRow(form, extra, change("status", "absent"), change("understood", "0"),
                change("answer", "new"), change("attempt", "2"), change("id", "400"), change("consented", "0"));
        var names = List.of("status", "understood", "attempt", "id", "consented");
        orderedWarnings(p.plan(), names);
        for (String name : names) {
            assertFalse(value(p.original(), name).isBlank());
            assertEquals(value(p.original(), name), value(p.result(), name), name);
        }
        assertEquals("new", value(p.result(), "answer"));
    }

    @Test void protectionCoversEveryUpperQuestionOfASearchIdCascade() throws Exception {
        for (String table : List.of("districts", "villages", "households")) {
            try (var in = getClass().getResourceAsStream("/ctosim/fieldwork-plan/amendment5/" + table + ".csv")) {
                assertNotNull(in);
                Files.copy(in, media.resolve("edit-" + table + ".csv"));
            }
        }
        var form = attached("<district/><village/><household/>", bind("district", "string", "")
                + bind("village", "string", "") + bind("household", "string", ""),
                selectControl("select1", "district", "search('edit-districts')", items("code"))
                + selectControl("select1", "village", "search('edit-villages','matches','district',/data/district)", items("code"))
                + selectControl("select1", "household", "search('edit-households','matches','village',/data/village)", items("code")));
        String extra = "\"id\":\"household\"";
        var p = compare(form, config8(2, 1, extra), config8(2, 1, extra,
                change("village", "A"), change("household", "0007"), change("district", "D1")));
        orderedWarnings(p.plan(), List.of("village", "household", "district"));
        for (String path : List.of("district", "village", "household"))
            assertNotEquals(value(p.first().get(0), path), value(p.first().get(1), path));
        sameRun(p.first(), p.last());
        assertEquals(p.baseline().visits(), p.plan().visits());
    }

    @Test void bothFailedFirstVisitsAndSuccessfulRevisitsCanBeReopened() throws Exception {
        String extra = "\"fields\":{\"identity\":{\"value\":\"old\"}}";
        var p = compare(textForm(), config7(4, 1, 2, 2, true, extra),
                config7(4, 1, 2, 2, true, extra + "," + corrections(change("identity", "new"))));
        assertEquals(List.of(1, 1, 2, 2), p.plan().visits().stream().map(Visit::attempt).toList());
        assertEquals(List.of(false, false, true, true), p.plan().visits().stream().map(Visit::found).toList());
        assertEquals(p.baseline().visits(), p.plan().visits());
        for (int i = 0; i < 4; i++) {
            assertEquals("new", value(p.last().get(i), "identity"));
            assertTrue(p.last().get(i).end().isAfter(p.first().get(i).end()));
            for (String path : List.of("status", "attempt", "answer"))
                assertEquals(value(p.first().get(i), path), value(p.last().get(i), path));
        }
    }

    @Test void aRevisitReplaysIdentificationFromBeforeTheFirstVisitsEdit() throws Exception {
        String extra = "\"fields\":{\"identity\":{\"value\":\"initial\",\"when\":["
                + "{\"if\":\"/data/attempt > 1\",\"value\":\"redrawn\"}]}}";
        var p = compare(textForm(), config7(100, 1, 1, 2, true, extra),
                config7(100, 1, 1, 2, true, extra + "," + corrections(edit("identity", "corrected", .5))));
        assertEquals(p.baseline().visits(), p.plan().visits());
        int witnesses = 0;
        for (int i = 0; i < 100; i += 2) {
            assertEquals(2, p.plan().visits().get(i + 1).attempt());
            if (value(p.last().get(i), "identity").equals("corrected")
                    && p.first().get(i + 1).end().equals(p.last().get(i + 1).end())) {
                witnesses++;
                assertEquals("initial", value(p.last().get(i + 1), "identity"));
                same(p.first().get(i + 1), p.last().get(i + 1));
            }
        }
        assertTrue(witnesses > 0, "a corrected first visit followed by an unedited revisit");
    }
}
