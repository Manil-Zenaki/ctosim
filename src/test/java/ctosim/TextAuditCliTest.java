package ctosim;

import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.CliTestSupport.*;
import static ctosim.TextAuditSupport.resourcePath;
import static org.junit.jupiter.api.Assertions.*;

class TextAuditCliTest {
    @TempDir(factory = WorkspaceTempFactory.class) Path dir;
    private Input input;
    private Path output;

    @BeforeEach void prepare() throws Exception {
        input = new Input(Files.copy(resourcePath("survey.xml"),dir.resolve("survey.xml")),
                Files.copy(resourcePath("survey.fields.json"),dir.resolve("survey.fields.json")));
        output = dir.resolve("result");
    }

    @Test void usageNamesTheFlagAndRejectsRepeatedOrValuedFlags() {
        var help = run("--help");
        success(help);
        assertTrue(help.out().contains("--text-audits"));
        failure(simulate(input,output,"--text-audits","--text-audits"),2);
        failure(simulate(input,output,"--text-audits","true"),2);
        failure(simulate(input,output,"--text-audits=false"),2);
    }

    @Test void flagOverridesFalseReusesMediaAndRerunsByteForByte() throws Exception {
        var media = output.resolve("media");
        var keep = write(media.resolve("unrelated.csv"),"retain me\n");
        var settings = config(dir,"{\"seed\":765,\"textAudits\":false,\"goBackRate\":1,\"submissions\":4}");
        success(simulate(input,output,"--text-audits","-c",settings.toString()));
        assertEquals("retain me\n", Files.readString(keep));
        var before = snapshot(media);
        assertEquals(5,before.size());
        verifyMedia(output,"Audit","log",4,true);
        assertEquals(List.of("Audit_WIDE.csv","Audit.csv","media/TA_*.csv (4 files)","run-report.txt"),
                reportFiles(output));
        var cfg = SimulationConfig.load(settings).withTextAudits(true);
        var form = FormLoader.load(input.form(),dir);
        var audit = TextAudit.of(FieldCatalog.load(input.catalog()),cfg).orElseThrow();
        var rows = new Fieldwork(form,cfg).walkAll();
        for (var row : rows) assertArrayEquals(audit.csv(row).getBytes(StandardCharsets.UTF_8),
                before.get(audit.fileName(row)), "exact UTF-8 bytes");
        success(simulate(input,output,"-c",settings.toString(),"--text-audits"));
        identical(before,snapshot(media));
    }

    @Test void configurationAloneCreatesMediaAndReportsOnlySelectedSubmissions() throws Exception {
        appearance("choices;p=50");
        var settings = config(dir,"{\"textAudits\":true,\"submissions\":60,\"seed\":848}");
        success(simulate(input,output,"-c",settings.toString()));
        var paths = column(output.resolve("Audit_WIDE.csv"),"log");
        int count = (int)paths.stream().filter(p -> !p.isEmpty()).count();
        assertTrue(count > 0 && count < 60);
        verifyMedia(output,"Audit","log",count,false);
        var files = reportFiles(output);
        assertEquals("media/TA_*.csv (" + count + " files)", files.get(files.size()-2));
    }

    private void appearance(String options) throws Exception {
        var catalog = JSON.readTree(input.catalog().toFile());
        ((ObjectNode)catalog.get("fields").get(2)).put("appearance",options);
        write(input.catalog(),catalog.toString());
    }

    @Test void auditRelevanceIsEvaluatedForEachSubmissionAndTheReportCountsOnlyFiles() throws Exception {
        write(input.form(), Files.readString(input.form()).replace("calculate=\"''\"",
                "calculate=\"''\" relevant=\"/data/fruit = 'p'\""));
        success(simulate(input,output,"-s","273","-n","40","--text-audits"));
        var wide = output.resolve("Audit_WIDE.csv");
        var fruits = column(wide,"fruit");
        var paths = column(wide,"log");
        int relevant = 0;
        for (int i = 0; i < fruits.size(); i++) {
            boolean shown = fruits.get(i).equals("p");
            assertEquals(shown, !paths.get(i).isEmpty(), "submission " + (i+1));
            if (shown) relevant++;
        }
        assertTrue(relevant > 0 && relevant < 40);
        verifyMedia(output,"Audit","log",relevant,true);
        assertTrue(reportFiles(output).contains("media/TA_*.csv (" + relevant + " files)"));
    }

    static void verifyMedia(Path root, String title, String field, int count, boolean eventlog) throws Exception {
        Path wide = root.resolve(title + "_WIDE.csv");
        var paths = column(wide,field);
        assertEquals(paths,column(root.resolve(title + ".csv"),field));
        var keys = column(wide,"KEY");
        var names = new HashSet<String>();
        for (int i = 0; i < paths.size(); i++) {
            if (paths.get(i).isEmpty()) continue;
            String name = "TA_" + keys.get(i).replaceFirst("^uuid:","") + ".csv";
            assertEquals("media\\" + name, paths.get(i));
            assertTrue(names.add(name));
            String csv = Files.readString(root.resolve("media").resolve(name));
            assertTrue(csv.startsWith(eventlog ? "\"Device time\"," : "\"Field name\","),name);
            assertTrue(csv.endsWith("\n"));
            assertFalse(csv.contains("\r"));
            assertTrue(csv.lines().count() > 1);
        }
        assertEquals(count,names.size());
        assertEquals(names, snapshot(root.resolve("media")).keySet().stream()
                .filter(n -> n.startsWith("TA_") && n.endsWith(".csv")).collect(java.util.stream.Collectors.toSet()));
    }

    @ParameterizedTest @ValueSource(booleans = {true,false})
    void zeroShareLeavesEmptyCellsWhenEnabledAndOriginalUrlsWhenDisabled(boolean enabled) throws Exception {
        appearance("p=0");
        var cfg = config(dir,"{\"textAudits\":" + enabled + ",\"goBackRate\":1,\"submissions\":3}");
        success(simulate(input,output,"-c",cfg.toString()));
        assertTrue(reportFiles(output).stream().noneMatch(n -> n.contains("TA_")));
        assertFalse(Files.exists(output.resolve("media")) && !snapshot(output.resolve("media")).isEmpty());
        var wide = output.resolve("Audit_WIDE.csv");
        var keys = column(wide,"KEY");
        var cells = column(wide,"log");
        assertEquals(cells,column(output.resolve("Audit.csv"),"log"));
        for (int i = 0; i < 3; i++) {
            String uuid = keys.get(i).replaceFirst("^uuid:","");
            assertEquals(enabled ? "" : SurveyCtoExporterTestSupport.BASE + "uuid%3A" + uuid + "&file=TA_" + uuid + ".csv",
                    cells.get(i));
        }
        assertTrue(auditWarnings(output).isEmpty());
    }

    static List<String> auditWarnings(Path output) throws Exception {
        return warnings(output).stream().map(w -> w.toLowerCase(Locale.ROOT))
                .filter(w -> w.contains("audit")).toList();
    }

    @Test void absentAuditFieldAddsOneWarningAndDoesNotStopTheRun() throws Exception {
        var other = fixture(dir.resolve("ordinary"),"backcheck/survey","main.xml");
        success(simulate(other,output,"-n","3","--text-audits"));
        assertTrue(Files.isRegularFile(output.resolve(CliBackCheckSupport.MAIN + "_WIDE.csv")));
        assertTrue(reportFiles(output).stream().noneMatch(f -> f.contains("TA_")));
        var messages = auditWarnings(output);
        assertEquals(1,messages.size(),messages.toString());
        String warning = messages.get(0);
        assertTrue(warning.contains("text"),warning);
        assertTrue(warning.matches(".*(request|ask|enabled|--text-audits|textaudits|turned on).*"),warning);
        assertTrue(warning.matches(".*(no |none|without|not |missing|lack|absent|doesn't).*"),warning);
        var plain = dir.resolve("plain");
        success(simulate(other,plain,"-n","3"));
        assertTrue(auditWarnings(plain).isEmpty());
    }
}
