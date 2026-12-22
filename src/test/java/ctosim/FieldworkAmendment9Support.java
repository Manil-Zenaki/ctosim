package ctosim;

import java.util.ArrayList;
import java.util.List;

import static ctosim.FieldworkAmendment7Support.quote;
import static ctosim.FieldworkAmendment8Support.*;
import static ctosim.FieldworkTestSupport.warning;
import static ctosim.FormWalkerTestSupport.xml;
import static org.junit.jupiter.api.Assertions.*;

/** Spec 13, Amendment 9. Job one has a marker but no code. */
final class FieldworkAmendment9Support {
    private FieldworkAmendment9Support() {}

    static final String JOBS = """
            "fields":{
              "marker":{"expr":"concat('m', position(..))"},
              "job_code":{"expr":"if(position(..) = 1, '', concat('c', position(..)))"}
            }
            """;

    static LoadedForm jobs() throws Exception {
        try (var in = FieldworkAmendment9Support.class.getResourceAsStream(
                "/ctosim/fieldwork-plan/amendment9/jobs.xml")) {
            assertNotNull(in);
            return FormLoader.load(in, "jobs.xml");
        }
    }

    static String rule(String name, String value, double rate, String positions, String condition) {
        String simple = edit(name, value, rate);
        return simple.substring(0, simple.length() - 1)
                + (positions == null ? "" : ",\"instance\":" + positions)
                + (condition == null ? "" : ",\"if\":" + quote(condition)) + "}";
    }

    static String at(String field, String positions) {
        return rule(field, "fixed", 1, positions, null);
    }

    static String when(String field, String condition) {
        return rule(field, "fixed", 1, null, condition);
    }

    static Pair jobsWith(String... corrections) throws Exception {
        return oneRow(jobs(), JOBS, corrections);
    }

    static List<String> answers(Submission submission, String field) throws Exception {
        var nodes = xml(submission).getElementsByTagNameNS("*", field);
        var answers = new ArrayList<String>();
        for (int i = 0; i < nodes.getLength(); i++) {
            answers.add(nodes.item(i).getTextContent());
        }
        return answers;
    }

    static void noMisses(Fieldwork plan) {
        assertEquals(List.of(), plan.configWarnings());
        assertEquals(List.of(), plan.warnings());
    }

    static void oneMissReport(Fieldwork plan, String field, int missed) {
        assertEquals(1, plan.warnings().size(), plan.warnings().toString());
        warning(plan.warnings(), field, missed);
    }
}
