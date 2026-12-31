package ctosim;

import java.nio.file.Files;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.CliTestSupport.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

class CliChangingFilterAdviceTest extends CliNeverAskedSupport {
    private static final String FORM = "changing-list";
    private static final String PREDICATE = "zone =  /data/area  and string-length(string(now())) &gt;= 0";

    private static void keepCalculatedValue(Lines lines) {
        String advice = lines.advice("pick");
        mentions(advice, "\\bonce\\s*\\(");
        mentions(advice, "calculat|computed");
        mentions(advice, "filter");
        mentions(advice, "\\buse\\b|us(?:ing|es)\\b|refer|point|replace|substitut|read|reus|"
                + "put|based? on|depend|apply|instead|\\$\\{");
    }

    // The second item is always offered. The first item's zone is blank, so its
    // default is certainly lost, independently of the clock, UUID or random draw.
    private static void prefilled(Lines lines, String prefix, String call) {
        lines.expect(prefix + LOST + ": 1",
                "  pick, row 8: a is not always offered",
                PREFILLED + " (3 of 3): 1, 2, 3",
                "    choice filter: zone = ${area} and string-length(string(" + call + ")) >= 0",
                "    in submission 1, answer a: area = west",
                "    choice a: zone = (blank)");
        keepCalculatedValue(lines);
        lines.expect("    protection, choices sheet: fill in column zone of choice a",
                "    protection, required: yes",
                "Files:");
    }

    @ParameterizedTest
    @ValueSource(strings = {"now()", "today()", "duration()", "random()", "uuid()"})
    void recommendsOnceForEachDirectCallWhileKeepingTheLossDetailsAndProtections(String call)
            throws Exception {
        var input = variant(FORM, s -> s.replace("now()", call));
        var run = survey(input);
        prefilled(run.problems(), "", call);
        summary(run.out().get(run.out().size() - 1), LOST, "pick");
    }

    @Test
    void aChangingFilterWithNoLostAnswerDoesNotCreateAnErasureEntry() throws Exception {
        var input = variant(FORM, s -> s.replace("<pick>a</pick>", "<pick>b</pick>"));
        var run = survey(input);
        run.problems().expect("Files:");
        assertEquals(2, run.out().size(), run.out().toString());
    }

    @Test
    void aMultipleSelectAlsoGetsTheAdvice() throws Exception {
        var input = variant(FORM, s -> s.replace("select1", "select"));
        write(input.catalog(), Files.readString(input.catalog()).replace("select_one", "select_multiple"));
        prefilled(survey(input).problems(), "", "now()");
    }

    @Test
    void aChoiceLostAtFinalisationGetsTheAdviceWithoutAnExtraRequiredProtection() throws Exception {
        // The first question is asked at zero seconds. Answering it advances
        // the clock, so only b survives the next list and the required retry.
        var input = variant(FORM, s -> s.replace("<pick>a</pick>", "<pick/>")
                .replace("pick\" type=\"string\"", "pick\" type=\"string\" required=\"true()\"")
                .replace(PREDICATE, "stage = if(duration() = 0 and  /data/area  = 'west', 'early', 'late')"));
        var lines = survey(input).problems();
        lines.expect(LOST + ": 1",
                "  pick, row 8: a is not always offered",
                ERASED + " (3 of 3): 1, 2, 3",
                "    choice filter: stage = if(duration() = 0 and ${area} = 'west', 'early', 'late')",
                "    in submission 1, answer a: area = west",
                "    choice a: stage = early");
        keepCalculatedValue(lines);
        lines.expect("Files:");
    }

    @Test
    void anActualBackCheckLossStillTriggersOneNoticeAlongsideASilentSurveyRisk() throws Exception {
        var run = withBackCheck(form(VISITS), form(FORM));
        var main = run.problems();
        main.expect(NEVER + "1");
        risk(main, "visits, row 17", "index() != 2");
        main.starting("Back-check: ");
        prefilled(run.after("  differences: "), CHECK, "now()");
        assertEquals(4, run.out().size(), run.out().toString());
        checkNotice(run.out().get(3));
    }
}
