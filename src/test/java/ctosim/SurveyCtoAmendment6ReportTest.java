package ctosim;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static ctosim.CliTestSupport.*;
import static ctosim.SurveyCtoTestSupport.fixture;
import static org.junit.jupiter.api.Assertions.*;

class SurveyCtoAmendment6ReportTest {
    @Test
    void reportPreservesTheOriginalCallsSpacingAndQuotedText(
            @TempDir(factory = WorkspaceTempFactory.class) Path directory) throws Exception {
        var form = write(directory.resolve("survey.xml"), fixture("amendment6-report.xml"));
        var catalog = write(directory.resolve("survey.fields.json"), fixture("amendment6-report.fields.json"));
        var output = directory.resolve("output");
        success(simulate(new Input(form, catalog), output, "-n", "1", "-s", "617"));

        String report = report(output);
        String expected = "  answer, row 3: coalesce('', ${flag},  coalesce('','a','b'), 'c')"
                + " = 'coalesce(x,y,z)'";
        assertTrue(report.lines().anyMatch(expected::equals), report);
    }
}
