package ctosim;

import java.nio.file.Files;
import java.util.function.UnaryOperator;

import static ctosim.CliTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

abstract class CliNeverAskedSupport extends CliStaticReportSupport {
    static final String NEVER = "REPEAT INSTANCES THAT MAY NEVER BE ASKED: ";
    static final String RISK = ": the instances after a hidden one are never asked";
    static final String GROUP = "    protection, inside the repeat: a group around all its questions with ";
    static final String VISITS = "visit-risk";
    static final String MIXED = "mixed-risks";
    static final String RELEVANCE = " relevant=\"index() != 2\"";

    Input variant(String fixture, UnaryOperator<String> change) throws Exception {
        Input input = form(fixture);
        write(input.form(), change.apply(Files.readString(input.form())));
        return input;
    }

    Run survey(Input main, String... options) throws Exception {
        var result = simulate(main, output(), options);
        success(result);
        return new Run(report(output()).lines().toList(), result.out().lines().toList());
    }

    Run survey(Input main) throws Exception {
        return survey(main, "-n", "3", "-s", "4711");
    }

    Run withBackCheck(Input main, Input follow) throws Exception {
        return survey(main, "-n", "3", "-s", "4711", "--backcheck", follow.form().toString(),
                "-c", config(dir, "{\"backcheck\":{\"share\":1}}").toString());
    }

    static String risk(Lines lines, String where, String expression) {
        lines.expect("  " + where + RISK,
                "    relevance: " + expression,
                GROUP + "this relevance");
        return guidance(lines);
    }

    static void countAdvice(String advice) {
        mentions(advice, "\\bcount\\s*\\(");
        mentions(advice, "hidden|hid(?:e|ing)|invisible|irrelevant|not (?:shown|displayed|asked|visible)"
                + "|unasked|skipp|suppress|conceal|filtered out|all (?:the )?(?:instances|repetitions)"
                + "|every (?:instance|repetition)");
    }

    static void noNotice(Run run, boolean backCheck) {
        noStaticNotice(run, backCheck);
        for (String line : run.out()) assertFalse(line.contains(NEVER.strip()), line);
    }
}
