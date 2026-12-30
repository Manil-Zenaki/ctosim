package ctosim;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.FormWalkerAmendment3SearchSupport.items;
import static ctosim.FormWalkerAmendment3SearchSupport.selectControl;
import static ctosim.FormWalkerTestSupport.*;
import static ctosim.TextAuditSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class TextAuditChoicesTest {
    @TempDir(factory = CliTestSupport.WorkspaceTempFactory.class) Path dir;

    @Test void defaultLanguageLabelsAndOfferedOrderSurviveBlankSelectAndRanking() throws Exception {
        var form = form("<color/><ranking/>", bind("color","string","") + bind("ranking","select",""),
                selectControl("select1","color","", """
                    <item><label ref="jr:itext('b')"/><value>blue</value></item>
                    <item><label ref="jr:itext('r')"/><value>red</value></item>
                    """) + FormWalkerRankingSupport.ranking("ranking","3","1","2"), "", """
                <itext>
                  <translation lang="English">
                    <text id="b"><value>Blue</value></text><text id="r"><value>Red</value></text>
                  </translation>
                  <translation lang="French" default="true()">
                    <text id="b"><value>Bleu</value></text><text id="r"><value>Rouge</value></text>
                  </translation>
                </itext>
                """);
        var s = walk(form, "\"textAudits\":true,\"goBackRate\":0,\"fields\":{"
                + "\"color\":{\"missingRate\":1},\"ranking\":{\"value\":\"2 1 3\"}}");
        assertEquals("", value(s, "color"));
        assertEquals(List.of("blue","red"), visits(s).get(0).choiceValues());
        assertEquals(List.of("Bleu","Rouge"), visits(s).get(0).choiceLabels());
        assertEquals(List.of("3","1","2"), visits(s).get(1).choiceValues());
        assertEquals(List.of("Label for 3","Label for 1","Label for 2"), visits(s).get(1).choiceLabels());
    }

    @Test void searchRespectsFilterSortDuplicatesStaticChoicesAndFallbackLabels() throws Exception {
        Files.copy(resourcePath("places.csv"), dir.resolve("places.csv"));
        var control = selectControl("select","place","minimal search('places','matches','area','west')",
                items("99") + "<item><label>display</label><value>code</value></item>" + items("0"));
        var missing = selectControl("select1","other","search('places','matches','area','east')",
                "<item><label>absent</label><value>code</value></item>");
        var empty = selectControl("select1","empty","search('places','matches','area','nowhere')",
                "<item><label>display</label><value>code</value></item>");
        var xml = resource("form-template.xml").replace("__INSTANCE__","<place/><other/><empty/>")
                .replace("__BINDS__",bind("place","select","") + bind("other","string","") + bind("empty","string",""))
                .replace("__BODY__",control + missing + empty).replace("__ACTIONS__","").replace("__SECONDARY__","");
        var path = Files.writeString(dir.resolve("search.xml"), xml);
        var form = FormLoader.load(path, dir);
        var s = new FormWalker(form,enabled(0)).walk(8);
        var offered = visits(s).get(0);
        assertEquals(List.of("99","A","C","D","0"), offered.choiceValues());
        assertEquals(List.of("Label for 99","東京","C","Café, nord","Label for 0"), offered.choiceLabels());
        assertEquals(List.of("B"), visits(s).get(1).choiceValues());
        assertEquals(List.of("B"), visits(s).get(1).choiceLabels());
        assertEquals("empty", visits(s).get(2).field());
        assertEquals(List.of(), visits(s).get(2).choiceValues());
        assertEquals(List.of(), visits(s).get(2).choiceLabels());
        assertEquals(s.audit(), new FormWalker(FormLoader.load(path,dir),enabled(0)).walk(8).audit());
    }

    @Test void correctionOfRegionGivesEveryCityVisitAndSummaryTheLastOffer() throws Exception {
        var form = form(METADATA + "<region/><city/><log/>", METADATA_BINDS
                + bind("region","string","") + bind("city","string","required=\"true()\"")
                + bind("log","string","readonly=\"true()\""),
                input("region") + selectControl("select1","city","", """
                  <itemset nodeset="instance('cities')/root/item[area = /data/region]">
                    <label ref="label"/><value ref="code"/>
                  </itemset>
                  """), "", """
                  <instance id="cities"><root>
                    <item><area>north</area><code>z</code><label>Zulu</label></item>
                    <item><area>south</area><code>b</code><label>Beta</label></item>
                    <item><area>north</area><code>a</code><label>Alpha</label></item>
                  </root></instance>
                  """);
        var cfg = FieldworkAmendment8Support.config8(1,1,
                "\"fields\":{\"region\":{\"value\":\"north\"}},\"goBackRate\":0,\"textAudits\":true",
                FieldworkAmendment8Support.change("region","south"));
        var s = new Fieldwork(form,cfg).walkAll().get(0);
        assertEquals(List.of("region","city","region","city"), fields(s));
        for (var visit : visits(s)) {
            if (!visit.field().equals("city")) continue;
            assertEquals(List.of("b"), visit.choiceValues());
            assertEquals(List.of("Beta"), visit.choiceLabels());
        }
        var summary = audit(dir,cfg,"choices").csv(s);
        assertTrue(summary.endsWith(",\"b\",\"Beta\"\n"), summary);
        assertFalse(summary.contains("Zulu"));
        var detail = audit(dir,cfg,"choices;eventlog").csv(s);
        var cityRows = detail.lines().filter(line -> line.contains(",\"city\",\"Visit field\",")).toList();
        assertEquals(2, cityRows.size(), detail);
        for (var row : cityRows) assertTrue(row.endsWith(",\"b\",\"Beta\""), row);
    }

    private static final List<String> CODES = List.of("x","z","a","c","b","y");

    private static LoadedForm shuffled(String appearance) throws Exception {
        String choices = items(CODES.toArray(String[]::new));
        return form("<seed/><n>2</n><row jr:template=\"\"><answer/></row><other/>",
                bind("seed","int","") + bind("n","int","readonly=\"true()\"")
                + bind("row/answer","string","") + bind("other","select",""),
                input("seed") + "<repeat nodeset=\"/data/row\" jr:count=\"/data/n\">"
                + selectControl("select1","row/answer",appearance,choices) + "</repeat>"
                + selectControl("select","other",appearance,choices));
    }

    private static List<String> order(Submission s, String path) {
        var matches = visits(s).stream().filter(e -> e.field().equals(path)).toList();
        assertFalse(matches.isEmpty(), path);
        var order = matches.get(0).choiceValues();
        assertEquals(CODES.size(), order.size());
        assertEquals(Set.copyOf(CODES), Set.copyOf(order));
        for (var e : matches) {
            assertEquals(order,e.choiceValues(), "order changed during revisits");
            assertEquals(order.stream().map(code -> "Label for " + code).toList(), e.choiceLabels());
        }
        return order;
    }

    private static List<String> middle(List<String> order) {
        assertEquals("x",order.get(0));
        assertEquals(List.of("b","y"),order.subList(4,6));
        return order.subList(1,4);
    }

    @ParameterizedTest @ValueSource(strings = {"randomized", "minimal randomized(1, 2)"})
    void randomOrderVariesBySubmissionAndIndexedPathAndSurvivesRevisits(String appearance) throws Exception {
        var form = shuffled(appearance);
        var cfg = enabled(1);
        var walker = new FormWalker(form,cfg);
        var orders = new HashSet<List<String>>();
        boolean independentRepeats = false, independentFields = false, revisited = false;
        for (int n = 1; n <= 90; n++) {
            var s = walker.walk(n);
            var a = order(s,"row[1]/answer");
            var b = order(s,"row[2]/answer");
            var c = order(s,"other");
            independentRepeats |= !a.equals(b);
            independentFields |= !b.equals(c);
            revisited |= visits(s).stream().filter(e -> e.field().equals("row[1]/answer")).count() > 1;
            if (appearance.contains("(")) {
                orders.add(middle(a));
                middle(b);
                middle(c);
            } else orders.add(a);
            if (n == 1) {
                assertEquals(s.audit(), new FormWalker(form,cfg).walk(n).audit());
                sameInterview(new FormWalker(form,cfg.withTextAudits(false)).walk(n), s);
            }
        }
        assertTrue(revisited);
        assertTrue(independentRepeats);
        assertTrue(independentFields);
        if (appearance.contains("(")) assertEquals(6,orders.size(),"all permutations of three middle choices");
        else for (int index = 0; index < CODES.size(); index++) {
            var seen = new HashSet<String>();
            for (var order : orders) seen.add(order.get(index));
            assertEquals(Set.copyOf(CODES), seen, "unrestricted position " + index);
        }
    }

    @ParameterizedTest @ValueSource(strings = {"", ", 1, 2"})
    void explicitSeedAloneDeterminesOrderAcrossFormsQuestionsAndSubmissions(String pins) throws Exception {
        var field = shuffled("randomized(/data/seed" + pins + ") minimal");
        var seen = new HashSet<List<String>>();
        for (int seed = 1; seed <= 60; seed++) {
            var cfg = config("\"seed\":93,\"fields\":{\"seed\":{\"value\":\"" + seed
                    + "\"}},\"textAudits\":true,\"goBackRate\":0");
            var s = new FormWalker(field,cfg).walk(1);
            var a = order(s,"row[1]/answer");
            assertEquals(a,order(s,"row[2]/answer"));
            assertEquals(a,order(s,"other"));
            var literal = shuffled("randomized(" + seed + pins + ")");
            assertEquals(a, order(new FormWalker(literal,enabled(1)).walk(22),"other"));
            seen.add(pins.isEmpty() ? a : middle(a));
        }
        assertTrue(seen.size() > 1,"changing the explicit seed must matter");
    }
}
