package ctosim;

import java.util.List;
import java.util.regex.Pattern;

import static ctosim.FormWalkerAmendment3SearchSupport.attribute;
import static ctosim.FormWalkerTestSupport.bind;
import static org.junit.jupiter.api.Assertions.*;

final class FormWalkerAmendment21Support {
    private FormWalkerAmendment21Support() {}

    static final String READ_ONLY = "readonly=\"true()\" ";
    static final String MUST = "required=\"true()\" ";
    static final String CLOSE_PHASE = "\"fields\":{\"phase\":{\"value\":\"close\"}}";

    static String alert(String path, String relevance) {
        return bind(path, "string", READ_ONLY + MUST
                + (relevance.isEmpty() ? "" : "relevant=\"" + attribute(relevance) + "\""));
    }

    static void path(String expected, String actual) {
        StringBuilder pattern = new StringBuilder("(?:/data(?:\\[1\\])?)?");
        for (String part : expected.split("/")) {
            pattern.append('/').append(Pattern.quote(part));
            if (!part.contains("[")) pattern.append("(?:\\[1\\])?");
        }
        assertTrue((actual.startsWith("/") ? actual : "/" + actual).matches(pattern.toString()),
                () -> "Expected path to " + expected + ", got " + actual);
    }

    static BlockingNote singleBlock(Submission row, String field) {
        assertEquals(List.of(field), row.blockingNotes().stream().map(BlockingNote::field).toList());
        BlockingNote note = row.blockingNotes().get(0);
        assertEquals(row.number(), note.submission());
        path(field, note.path());
        return note;
    }

    static void clearOfBlocks(Submission row) {
        assertEquals(List.of(), row.blockingNotes());
    }

    static void noIntervention(Submission row) {
        FormWalkerAmendment19Support.silent(row);
        assertEquals(List.of(), row.repairs());
    }
}
