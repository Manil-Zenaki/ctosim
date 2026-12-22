package ctosim;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;

import static ctosim.FormWalkerAmendment3SearchSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

final class FormWalkerRankingSupport {
    private FormWalkerRankingSupport() {}

    static final String PLUGIN = "custom-rankingchoices";
    static final String CODES = """
            "specialValues":["S"],"dontKnowCodes":["D"],"refuseCodes":["R"],"otherCodes":["O"]
            """.strip();

    static LoadedForm fixture13(String file) throws Exception {
        Path directory = Path.of(FormWalkerRankingSupport.class
                .getResource("/ctosim/form-walker/amendment13/").toURI());
        return FormLoader.load(directory.resolve(file + ".xml"), directory);
    }

    static String ranking(String field, String... codes) {
        return selectControl("select", field, PLUGIN, items(codes));
    }

    static LoadedForm constrained(String condition, String... codes) throws Exception {
        return form("<ranking/>", bind("ranking", "select", "constraint=\"" + attribute(condition) + "\""),
                ranking("ranking", codes));
    }

    static String fields(String members) {
        return "\"fields\":{\"ranking\":{" + members + "}}";
    }

    static Submission answer(LoadedForm form, String members) throws Exception {
        return walk(form, "\"seed\":12835,\"missingRate\":0," + fields(members));
    }

    static String assertRanking(Submission row, String... offered) throws Exception {
        String actual = value(row, "ranking");
        // Retain empty tokens, including trailing ones. Multiplicities and separators matter.
        assertEquals(Arrays.stream(offered).sorted().toList(),
                Arrays.stream(actual.split(" ", -1)).sorted().toList(), "ranking: " + actual);
        return actual;
    }

    static void assertOrder(Submission row, String expected) throws Exception {
        String[] order = expected.split(" ");
        assertEquals(expected, value(row, "ranking"));
        assertEquals(order[0], value(row, "first"));
        assertEquals(order[1], value(row, "second"));
        assertEquals(order[2], value(row, "last"));
        assertEquals(Map.of("3", "Water", "10", "Thé vert", "2", "Café").get(order[0]),
                value(row, "winner"));
    }
}
