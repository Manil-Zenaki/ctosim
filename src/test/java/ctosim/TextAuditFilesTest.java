package ctosim;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.FormWalkerTestSupport.value;
import static ctosim.SurveyCtoExporterTestSupport.*;
import static ctosim.TextAuditSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class TextAuditFilesTest {
    @TempDir(factory = CliTestSupport.WorkspaceTempFactory.class) Path dir;

    @Test void appearanceIsOptionalAndLegacyConstructorStillGivesAnEmptyString() throws Exception {
        var fields = FieldCatalog.load(resourcePath("survey.fields.json")).fields();
        assertEquals("",fields.get(0).appearance());
        assertEquals(new FieldInfo("age","integer","/data/age",2), fields.get(0));
        assertEquals(new FieldInfo("log","text audit","/data/log",4,"eventlog; choices"),fields.get(2));
    }

    @Test void bothSettingAndActualAuditTypeAreRequired() throws Exception {
        var cfg = enabled(0);
        var other = catalog(dir,"Other","1",field("a","audio audit","a",2),field("b","text","b",3));
        assertTrue(TextAudit.of(other,cfg).isEmpty());
        assertTrue(TextAudit.of(FieldCatalog.load(resourcePath("survey.fields.json")),cfg.withTextAudits(false)).isEmpty());
    }

    @Test void firstAuditControlsOptionsButEitherRelevantFieldCanGiveTheFile() throws Exception {
        var fields = catalog(dir,"Other","1",field("q","text","q",2),
                new FieldInfo("first","text audit","/data/group/first",3," EvEntLOG ; P = 100 ; unrecognized "),
                new FieldInfo("next","text audit","/data/next",4,"choices;p=0"));
        var audit = TextAudit.of(fields,enabled(0)).orElseThrow();
        assertTrue(audit.eventLog());
        assertFalse(audit.choices());
        assertEquals(1d,audit.share());
        var nested = submission(1,"uuid:ab","<group><first/></group>");
        var next = submission(2,"uuid:cd","<next/>");
        var both = submission(3,"uuid:ef","<group><first/></group><next/>");
        var neither = submission(4,"uuid:gh","<q>first</q><group/>");
        assertEquals("TA_ab.csv",audit.fileName(nested));
        var files = audit.files(List.of(next,both,neither,nested));
        assertEquals(List.of("TA_ab.csv","TA_cd.csv","TA_ef.csv"), List.copyOf(files.keySet()));
        assertTrue(audit.files(List.of()).isEmpty());
    }

    @Test void appearanceRecognizesOnlyCompleteOptionsAndFractionalPercentages() throws Exception {
        var parsed = audit(dir,enabled(0)," ; CHOICES ; xeventlog; P = 12.5 ; ignored;;");
        assertTrue(parsed.choices());
        assertFalse(parsed.eventLog());
        assertEquals(.125,parsed.share());
        var other = audit(dir,enabled(0),"eventLOG;choice;choicesExtra;p=0");
        assertTrue(other.eventLog());
        assertFalse(other.choices());
        assertEquals(0,other.share());
        assertTrue(other.files(List.of(submission(1,"uuid:a","<log/>"))).isEmpty());
    }

    @ParameterizedTest @ValueSource(strings = {"", "other", "p", "p=", "p=bad", "p=4%", "p=-1", "p=100.01", "p=NaN"})
    void missingOrUnreadablePercentageAuditsEveryone(String options) throws Exception {
        var audit = audit(dir, enabled(0), options);
        assertFalse(audit.eventLog());
        assertFalse(audit.choices());
        assertEquals(1d, audit.share());
        assertEquals(1, audit.files(List.of(submission(1,"uuid:a","<log/>"))).size());
    }

    @Test void samplingUsesSeedAndSubmissionNumberAloneAndHasTheRequestedFrequency() throws Exception {
        var cfg = enabled(0);
        var audit = audit(dir,cfg,"p=30");
        var other = audit(dir,enabled(1).withSubmissions(900),"p=30;eventlog;choices");
        var rows = new ArrayList<Submission>();
        for (int n = 1; n <= 900; n++) rows.add(submission(n,"uuid:a" + n,"<log/>"));
        var files = audit.files(rows);
        bounded(190,files.size(),350,"30% of 900, within six standard deviations");
        Collections.reverse(rows);
        assertEquals(files,audit.files(rows));
        assertEquals(files,audit(dir,cfg,"p=30").files(rows));
        assertNotEquals(files.keySet(),audit(dir,cfg.withSeed(1234),"p=30").files(rows).keySet());
        for (int n = 1; n <= 900; n++) {
            var changed = submission(n,"uuid:new" + (901 - n),"<q>é</q><log/>");
            assertEquals(files.containsKey("TA_a" + n + ".csv"), !other.files(List.of(changed)).isEmpty(), "row " + n);
        }
    }

    @Test void mapMatchesEachIndividualCsvAndUsesNaturalFileOrder() throws Exception {
        var cfg = enabled(1);
        var audit = TextAudit.of(FieldCatalog.load(resourcePath("survey.fields.json")),cfg).orElseThrow();
        var walker = new FormWalker(survey(),cfg);
        var rows = List.of(walker.walk(9),walker.walk(2),walker.walk(12));
        var expected = new TreeMap<String,String>();
        for (var s : rows) {
            var name = "TA_" + value(s,"meta/instanceID").replaceFirst("^uuid:","") + ".csv";
            assertEquals(name,audit.fileName(s));
            expected.put(name,audit.csv(s));
        }
        var files = audit.files(rows);
        assertEquals(expected,files);
        assertEquals(List.copyOf(expected.keySet()),List.copyOf(files.keySet()));
        assertEquals(files,audit.files(rows));
    }

    @Test void wideAndLongReplaceOnlyAuditCellsAndLeaveOriginalExporterIntact() throws Exception {
        var fields = catalog(dir,"Audit","1", field("age","integer","age",2),field("audio","audio audit","audio",3),
                new FieldInfo("log","text audit","/data/log",4,"p=50"),field("notice","note","notice",5));
        var form = SurveyCtoExporterTestSupport.form("<age/><audio/><log/><notice/>",
                FormWalkerTestSupport.bind("age","int","") + FormWalkerTestSupport.bind("audio","string","")
                + FormWalkerTestSupport.bind("log","string","")
                + FormWalkerTestSupport.bind("notice","string","readonly=\"true()\""),
                FormWalkerTestSupport.input("age") + FormWalkerTestSupport.input("notice"),"");
        var original = new SurveyCtoExporter(fields,form,"custom",true);
        var audit = TextAudit.of(fields,enabled(0)).orElseThrow();
        var rows = new ArrayList<Submission>();
        for (int n = 1; n <= 40; n++) rows.add(submission(n,"uuid:id" + n,
                "<age>" + n + "</age><audio/>" + (n % 4 == 0 ? "" : "<log/>")));
        var files = audit.files(rows);
        bounded(1,files.size(),29,"sampled relevant forms");
        var wide = original.wide(rows);
        var longs = original.longFiles(rows);
        var local = original.withTextAudit(audit);
        assertNotSame(original,local);
        assertEquals(longs.keySet(),local.longFiles(rows).keySet());
        for (boolean isWide : List.of(true,false)) {
            var before = csv(isWide ? wide : longs.get("Audit.csv"));
            var after = csv(isWide ? local.wide(rows) : local.longFiles(rows).get("Audit.csv"));
            int index = before.get(0).indexOf("log");
            assertTrue(index >= 0);
            for (int i = 1; i <= rows.size(); i++) {
                var name = "TA_id" + i + ".csv";
                var url = "https://custom.surveycto.com/view/submission-attachment/?uuid=uuid%3Aid" + i + "&file=" + name;
                assertEquals(i % 4 == 0 ? "" : url,before.get(i).get(index));
                if (i % 4 == 0) assertFalse(files.containsKey(name));
                before.get(i).set(index,files.containsKey(name) ? "media\\" + name : "");
            }
            assertEquals(before,after);
        }
        assertEquals(wide,original.wide(rows));
        assertEquals(longs,original.longFiles(rows));
    }

    @Test void nullArgumentsFailExplicitly() throws Exception {
        var cfg = enabled(0);
        var catalog = FieldCatalog.load(resourcePath("survey.fields.json"));
        var audit = TextAudit.of(catalog,cfg).orElseThrow();
        var exporter = new SurveyCtoExporter(catalog,survey(),"example");
        assertAll(
                () -> assertThrows(NullPointerException.class, () -> TextAudit.of(null,cfg)),
                () -> assertThrows(NullPointerException.class, () -> TextAudit.of(catalog,null)),
                () -> assertThrows(NullPointerException.class, () -> audit.fileName(null)),
                () -> assertThrows(NullPointerException.class, () -> audit.csv(null)),
                () -> assertThrows(NullPointerException.class, () -> audit.files(null)),
                () -> assertThrows(NullPointerException.class, () -> audit.files(Collections.singletonList(null))),
                () -> assertThrows(NullPointerException.class, () -> exporter.withTextAudit(null)));
    }
}
