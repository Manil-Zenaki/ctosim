package ctosim;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.SurveyCtoAudioAmendment5Support.*;
import static ctosim.SurveyCtoExporterTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class SurveyCtoExporterAudioAmendment5Test {
    @TempDir Path dir;
    private static final String URL = BASE + "uuid%3Aabc&file=AA_abc";

    @Test
    void missingAppearanceStartsAtZeroEvenInAnInstantaneousInterviewAndRequiresAnElement() throws Exception {
        var exporter = audits(dir, new Audit("mic", null));
        var batch = List.of(interview("<mic/>", 0), interview(2, "uuid:def", "", START, Duration.ofHours(1)));
        for (String file : audioFiles(exporter, batch)) {
            assertEquals(URL + "_AFTER_0S.m4a", row(file, 1).get("mic"));
            assertEquals("", row(file, 2).get("mic"));
        }
    }

    @Test
    void fixedStartIsInclusiveToTheSecondAndUsesEndEvenIfSubmittedMuchLater() throws Exception {
        var exporter = audits(dir, new Audit("mic", " d = 50 ; p = 100 ;  s = 0007 "));
        var midnight = START.toLocalDate().atStartOfDay();
        var batch = List.of(
                interview(1, "uuid:abc", "<mic>ignored.mp3</mic>", midnight.minusSeconds(7), Duration.ofSeconds(7)),
                interview(2, "uuid:def", "<mic/>", midnight, Duration.ofMillis(6999)),
                interview(3, "uuid:ghi", "<mic/>", midnight, Duration.ofSeconds(8)));
        for (String file : audioFiles(exporter, batch)) {
            assertEquals(URL + "_AFTER_7S.m4a", row(file, 1).get("mic"));
            assertEquals("", row(file, 2).get("mic"));
            assertEquals(BASE + "uuid%3Aghi&file=AA_ghi_AFTER_7S.m4a", row(file, 3).get("mic"));
        }
    }

    @Test
    void equalRangeEndpointsGiveThatSecondWithoutLeadingZeros() throws Exception {
        var exporter = audits(dir, new Audit("mic", "s=003-003"));
        for (String file : audioFiles(exporter, List.of(interview("<mic/>", 3)))) {
            assertEquals(URL + "_AFTER_3S.m4a", row(file, 1).get("mic"));
        }
    }

    @Test
    void singleQuestionAuditUsesTheExactStartFieldAndEncodesBothUrlParameters() throws Exception {
        var exporter = audits(dir, new Audit("mic", " d = Stop ; s = Visit "));
        var batch = List.of(interview(1, "é +&/42", "<questions><Visit/></questions><mic/>", START, Duration.ZERO));
        for (String file : audioFiles(exporter, batch)) {
            assertEquals(BASE + "%C3%A9+%2B%26%2F42&file=AA_%C3%A9+%2B%26%2F42_Visit.m4a",
                    row(file, 1).get("mic"));
        }
    }

    @Test
    void fieldStartNeedsAnExactCaseMatchAnywhereInTheXmlAndBothElementsMustExist() throws Exception {
        var exporter = audits(dir, new Audit("exact", "s=Visit;d=10"), new Audit("wrongCase", "s=visit"));
        var batch = List.of(
                interview("<questions><Visit/></questions><exact/><wrongCase/>", 0),
                interview(2, "uuid:b", "<questions><Stop>Visit</Stop></questions><exact/><wrongCase/>", START, Duration.ofHours(1)),
                interview(3, "uuid:c", "<questions><Visit>yes</Visit></questions>", START, Duration.ofHours(1)));
        for (String file : audioFiles(exporter, batch)) {
            assertEquals(URL + "-exact_Visit.m4a", row(file, 1).get("exact"));
            assertEquals("", row(file, 1).get("wrongCase"));
            assertEquals("", row(file, 2).get("exact"));
            assertEquals("", row(file, 3).get("exact"));
        }
    }

    @Test
    void aStopFieldMakesATimedStartIndependentWithoutRequiringTheStopToBeReached() throws Exception {
        var exporter = audits(dir, new Audit("first", "s=1;d=60"), new Audit("later", "d=Stop;s=2"),
                new Audit("fromOpen", "d=Stop"), new Audit("onVisit", "s=Visit"),
                new Audit("blocked", "s=0;d=5"));
        var batch = List.of(interview("<questions><Visit/></questions><first/><later/><fromOpen/><onVisit/><blocked/>", 2),
                interview(2, "uuid:b", "<questions><Stop/></questions><later/>", START, Duration.ofSeconds(1)));
        for (String file : audioFiles(exporter, batch)) {
            var cells = row(file, 1);
            assertEquals(URL + "-first_AFTER_1S.m4a", cells.get("first"));
            assertEquals(URL + "-later_AFTER_2S.m4a", cells.get("later"));
            assertEquals(URL + "-fromOpen_AFTER_0S.m4a", cells.get("fromOpen"));
            assertEquals(URL + "-onVisit_Visit.m4a", cells.get("onVisit"));
            assertEquals("", cells.get("blocked"));
            assertEquals("", row(file, 2).get("later"));
        }
    }

    @Test
    void evenTheOnlyRelevantAuditKeepsItsNameWhenOthersAreInTheCatalog() throws Exception {
        var exporter = audits(dir, new Audit("missing", "s=Visit"), new Audit("only", "s=1"));
        for (String file : audioFiles(exporter, List.of(interview("<only/>", 1)))) {
            assertEquals(URL + "-only_AFTER_1S.m4a", row(file, 1).get("only"));
        }
    }

    @Test
    void zeroProbabilityNeverRecordsOrConsumesAnInterval() throws Exception {
        var exporter = audits(dir, new Audit("off", " s = 0 ; p = 0 "), new Audit("skip", "p=0;s=Visit"),
                new Audit("on", null));
        var batch = List.of(interview("<questions><Visit/></questions><off/><skip/><on/>", 4));
        for (String file : audioFiles(exporter, batch)) {
            var cells = row(file, 1);
            assertEquals("", cells.get("off"));
            assertEquals("", cells.get("skip"));
            assertEquals(URL + "-on_AFTER_0S.m4a", cells.get("on"));
        }
    }

    @Test
    void anAbsentOrTooLateTimeAuditStillOwnsItsCatalogInterval() throws Exception {
        var exporter = audits(dir, new Audit("z", "p=100;s=5"), new Audit("a", "p=100;s=0"));
        var batch = List.of(interview("<a/>", 7),
                interview(2, "uuid:b", "<a/><z/>", START, Duration.ofSeconds(4)));
        for (String file : audioFiles(exporter, batch)) {
            for (int i = 1; i <= 2; i++) {
                assertEquals("", row(file, i).get("z"));
                assertEquals("", row(file, i).get("a"));
            }
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"p=-1", "p=101", "p=never", "p=NaN", "s=8-3", "s=1.5", "s=-1",
            "s=;p=;d=", "unknown=12;broken;;s=2-4-8"})
    void unreadableSettingsLeaveDefaultsInForce(String appearance) throws Exception {
        var exporter = audits(dir, new Audit("mic", appearance));
        for (String file : audioFiles(exporter, List.of(interview("<mic/>", 0)))) {
            assertEquals(URL + "_AFTER_0S.m4a", row(file, 1).get("mic"), appearance);
        }
    }

    @Test
    void badSettingsAreIgnoredIndividuallyAndAnInvalidStopDoesNotCreateAQuestionAudit() throws Exception {
        var exporter = audits(dir, new Audit("chosen", "unknown; p=oops ; s = 4 ;other=1"),
                new Audit("blocked", "d=3-7;s=0"));
        for (String file : audioFiles(exporter, List.of(interview("<chosen/><blocked/>", 4)))) {
            assertEquals(URL + "-chosen_AFTER_4S.m4a", row(file, 1).get("chosen"));
            assertEquals("", row(file, 1).get("blocked"));
        }
    }
}
