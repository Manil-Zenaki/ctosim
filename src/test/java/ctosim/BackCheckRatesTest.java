package ctosim;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;

import static ctosim.BackCheckSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class BackCheckRatesTest {
    private static final String TYPES = """
            "share":1,"type1":["first"],"type2":["second"],"type3":["third"]
            """;

    @Test void eachTypeUsesItsConfiguredRateAndUnclassifiedQuestionsUseTypeThree() throws Exception {
        checkRates(TYPES + ",\"rates\":{\"type1\":0.88,\"type2\":0.08,\"type3\":0.48}",
                new double[]{.88, .08, .48, .48});
    }

    @Test void omittedRatesGiveFiveTenAndTwentyPercent() throws Exception {
        checkRates(TYPES, new double[]{.05, .1, .2, .2});
    }

    private static void checkRates(String plan, double[] probabilities) throws Exception {
        // Two choices make a change possible in every cell. Each position is a separate draw.
        int rows = 50, instances = 32;
        var names = List.of("first", "second", "third", "otherQ");
        var nodes = new StringBuilder("<n>").append(instances).append("</n><item jr:template=\"\">");
        var binds = new StringBuilder(bind("n", "int", ""));
        var body = new StringBuilder("<repeat nodeset=\"/data/item\" jr:count=\"/data/n\">");
        for (String name : names) {
            nodes.append("<").append(name).append("/>");
            binds.append(bind("item/" + name, "string", ""));
            body.append(binary(name).body().replace("/data/", "/data/item/"));
        }
        var form = survey(new Part(nodes + "</item>", binds.toString(), body + "</repeat>"));
        var cfg = settings(rows, 2, plan, "");
        var data = fieldwork(form, cfg);
        var result = data.check(new BackCheck(form, form, cfg));
        assertEquals(numbers(rows), result.interviews());
        var changed = new HashMap<String, Integer>();
        var listed = new HashSet<String>();
        for (var diff : result.differences()) {
            assertEquals("rate", diff.reason());
            assertTrue(listed.add(diff.backCheck() + "/" + diff.variable()));
        }
        for (int i = 0; i < rows; i++) {
            var before = xml(data.rows().get(i));
            var after = xml(result.submissions().get(i));
            for (String name : names) {
                var original = before.getElementsByTagNameNS("*", name);
                var checked = after.getElementsByTagNameNS("*", name);
                assertEquals(instances, checked.getLength());
                for (int j = 0; j < instances; j++) {
                    String next = checked.item(j).getTextContent();
                    assertTrue(next.equals("yes") || next.equals("no"));
                    if (!original.item(j).getTextContent().equals(next)) {
                        changed.merge(name, 1, Integer::sum);
                        assertTrue(listed.remove((i + 1) + "/" + name + "_" + (j + 1)));
                    }
                }
            }
        }
        assertTrue(listed.isEmpty(), "No differences for unchanged cells");
        for (int i = 0; i < names.size(); i++) {
            double p = probabilities[i];
            int n = rows * instances;
            double tolerance = 5.5 * Math.sqrt(n * p * (1 - p)) + 1;
            assertEquals(n * p, changed.getOrDefault(names.get(i), 0).doubleValue(), tolerance, names.get(i));
        }
    }
}
