package ctosim;

import java.util.List;

import static ctosim.FormWalkerAmendment3SearchSupport.attribute;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** Spec 07, Amendment 17. Build ordinary XLSForm-style secondary instance selects. */
final class FormWalkerLostAnswerSupport {
    private FormWalkerLostAnswerSupport() {}

    static final String PHASE = "not(stop =  /data/phase )";
    static final String CLOSE = "\"phase\":{\"value\":\"close\"}";
    static final String PICK_A = "\"pick\":{\"value\":\"a\"}";

    static String options() throws Exception {
        return resource("amendment17/options.xml");
    }

    static LoadedForm survey(String nodes, String binds, String controls) throws Exception {
        return form(nodes, binds, controls, "", options());
    }

    static String selectFrom(String control, String path, String filter, String appearance) {
        String predicate = filter.isEmpty() ? "" : "[" + attribute(filter) + "]";
        return "<" + control + " ref=\"/data/" + path + "\" appearance=\"" + appearance + "\">"
                + "<label>" + path + "</label>"
                + "<itemset nodeset=\"instance('options')/root/item" + predicate + "\">"
                + "<label ref=\"label\"/><value ref=\"name\"/></itemset></" + control + ">";
    }

    static String one(String path, String filter) {
        return selectFrom("select1", path, filter, "");
    }

    static String many(String path, String filter) {
        return selectFrom("select", path, filter, "");
    }

    static String calc(String path, String expression) {
        return bind(path, "string", "calculate=\"" + attribute(expression) + "\"");
    }

    static String fields(String... overrides) {
        return "\"fields\":{" + String.join(",", overrides) + "}";
    }

    static Submission interview(LoadedForm form, String... overrides) throws Exception {
        return FormWalkerRepairSupport.run(form, fields(overrides));
    }

    static LostAnswer only(Submission s, String field, LostAnswer.Cause cause) {
        List<LostAnswer> records = s.lostAnswers();
        assertEquals(1, records.size(), records::toString);
        LostAnswer record = records.get(0);
        assertEquals(s.number(), record.submission());
        assertEquals(field, record.field());
        assertTrue(record.path().matches("(?:.*/)?" + field + "(?:\\[1\\])?"), record::path);
        assertEquals(cause, record.cause());
        return record;
    }

    static LoadedForm closingForm() throws Exception {
        return survey(METADATA + "<pick/><phase/>",
                METADATA_BINDS + bind("pick", "string", "") + bind("phase", "string", ""),
                one("pick", PHASE) + input("phase"));
    }
}
