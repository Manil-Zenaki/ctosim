package ctosim;

import com.fasterxml.jackson.databind.node.ArrayNode;
import java.nio.file.Files;
import org.junit.jupiter.api.Test;

import static ctosim.CliTestSupport.*;
import static ctosim.TextAuditCliTest.*;
import static org.junit.jupiter.api.Assertions.*;

class TextAuditBackCheckTest extends CliBackCheckSupport {
    // Add a calculated, control-free field only to the temporary copies of the forms.
    private void addAudit(Input input, String name, String appearance) throws Exception {
        var xml = Files.readString(input.form()).replace("<meta>", "<" + name + "/><meta>")
                .replace("</model>", "<bind nodeset=\"/data/" + name
                        + "\" type=\"string\" readonly=\"true()\" calculate=\"''\"/></model>");
        write(input.form(),xml);
        var catalog = JSON.readTree(input.catalog().toFile());
        var fields = (ArrayNode)catalog.get("fields");
        fields.addObject().put("type","text audit").put("name",name).put("row",fields.size() + 2)
                .put("xpath","/data/" + name).put("appearance",appearance);
        write(input.catalog(),catalog.toString());
    }

    @Test void surveyAndBackCheckUseTheirOwnCatalogMediaAndReportEntries() throws Exception {
        addAudit(main,"survey_log","eventlog");
        addAudit(follow,"check_log","choices");
        checkedRun("--text-audits");
        verifyMedia(output,MAIN,"survey_log",4,true);
        verifyMedia(bc,"Visite été","check_log",4,false);
        var files = reportFiles(output);
        int firstCheck = files.indexOf("backcheck/Visite été_WIDE.csv");
        assertTrue(firstCheck > 0, files.toString());
        assertEquals("media/TA_*.csv (4 files)",files.get(firstCheck-1));
        assertEquals("backcheck/media/TA_*.csv (4 files)",files.get(files.size()-2));
        assertEquals("run-report.txt",files.get(files.size()-1));
        assertEquals(2,files.stream().filter(n -> n.contains("TA_")).count());
        assertTrue(auditWarnings(output).isEmpty());
    }

    @Test void missingBackCheckFieldIsSilent() throws Exception {
        addAudit(main,"survey_log","eventlog");
        settings.put("textAudits",true);
        checkedRun();
        verifyMedia(output,MAIN,"survey_log",4,true);
        assertTrue(auditWarnings(output).isEmpty());
        assertTrue(reportFiles(output).stream().noneMatch(n -> n.startsWith("backcheck/media/")));
    }

    @Test void missingSurveyFieldWarnsOnceAndBackCheckStillGetsItsOwnFiles() throws Exception {
        addAudit(follow,"check_log","eventlog");
        checkedRun("--text-audits");
        assertEquals(1,auditWarnings(output).size());
        verifyMedia(bc,"Visite été","check_log",4,true);
        assertTrue(reportFiles(output).stream().noneMatch(n -> n.startsWith("media/")));
    }
}
