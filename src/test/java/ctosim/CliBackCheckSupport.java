package ctosim;

import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;

import static ctosim.CliTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

abstract class CliBackCheckSupport {
    static final String MAIN = "Main étude";
    static final String DIFF = "differences.csv";
    static final String DO = "ipabcstats.do";
    static final String HEADER = "KEY,main_KEY,id,enumerator,backchecker,variable,main_variable,"
            + "type,value,backcheck_value,reason";

    @TempDir(factory = WorkspaceTempFactory.class) Path dir;
    Path output, bc;
    Input main, follow;
    ObjectNode settings, plan;

    @BeforeEach void prepareForms() throws Exception {
        output = dir.resolve("output");
        bc = output.resolve("backcheck");
        main = fixture(dir.resolve("main"), "backcheck/survey", "house.xml");
        follow = fixture(dir.resolve("other"), "backcheck/follow", "visite numéro 2.XmL");
        settings = (ObjectNode) JSON.readTree(resource("backcheck/plan.json"));
        plan = (ObjectNode) settings.get("backcheck");
    }

    Result checkedRun(String... options) throws Exception {
        var args = new ArrayList<>(List.of("--backcheck", follow.form().toString(),
                "-c", config(dir, settings.toString()).toString(), main.form().toString(),
                "-o", output.toString()));
        args.addAll(List.of(options));
        var result = run(args.toArray(String[]::new));
        success(result);
        return result;
    }

    String section() throws Exception {
        String report = report(output);
        int start = report.indexOf("\nBack-check: ");
        int end = report.indexOf("\nFiles:");
        assertTrue(start >= 0 && end > start, report);
        return report.substring(start + 1, end + 1);
    }

    void noScript(String explanation) throws Exception {
        assertFalse(Files.exists(bc.resolve(DO)));
        assertFalse(reportFiles(output).contains("backcheck/" + DO));
        var warnings = warnings(output);
        assertTrue(warnings.stream().anyMatch(w -> w.matches("(?i).*(" + explanation + ").*")),
                warnings.toString());
        assertTrue(Files.isRegularFile(bc.resolve(DIFF)));
    }
}
