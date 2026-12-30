package ctosim;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.FieldworkAmendment8Support.*;
import static ctosim.FieldworkTestSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

@Isolated
class FieldworkAmendment8LogicTest {
    private static Pair branch() throws Exception {
        try (var in = FieldworkAmendment8LogicTest.class.getResourceAsStream(
                "/ctosim/fieldwork-plan/amendment8/branch.xml")) {
            assertNotNull(in);
            var form = FormLoader.load(in, "branch.xml");
            String extra = """
                    "fields":{
                      "route":{"value":1},
                      "before":{"value":"remove"},
                      "after":{"expr":"concat('route-', /data/route)"},
                      "quantity":{"expr":"/data/route * 10"},
                      "labelCopy":{"expr":"concat('initial-', /data/route)"},
                      "blank":{"missingRate":1,"when":[{"if":"/data/route = 2","missingRate":0,"value":"filled"}]}
                    }
                    """;
            return oneRow(form, extra, change("route", "2"), change("after", "not-eligible"));
        }
    }

    @Test void newlyIrrelevantAnswersDisappearAndNewlyRelevantQuestionsGetOrdinaryAnswers() throws Exception {
        var p = branch();
        assertEquals("remove", value(p.original(), "before"));
        assertEquals("", value(p.original(), "after"));
        assertEquals("2", value(p.result(), "route"));
        assertEquals("", value(p.result(), "before"));
        assertEquals("route-2", value(p.result(), "after"), "not eligible for correction at first finalisation");
    }

    @Test void optionalFilteredChoiceIsClearedWhenTheCorrectedRouteNoLongerOffersIt() throws Exception {
        var p = branch();
        assertEquals("North", value(p.original(), "stop"));
        assertEquals("2", value(p.result(), "route"));
        assertEquals("", value(p.result(), "stop"));
    }

    @Test void invalidatedAnswersAreGivenAgainAndDependentCalculationsFollow() throws Exception {
        var p = branch();
        assertEquals("10", value(p.original(), "quantity"));
        assertEquals("11", value(p.original(), "total"));
        assertEquals("20", value(p.result(), "quantity"));
        assertEquals("22", value(p.result(), "total"));
    }

    @Test void stillValidAnswersAndBlanksSurviveEvenWhenANewDrawWouldDiffer() throws Exception {
        var p = branch();
        assertEquals("2", value(p.result(), "route"));
        for (var row : List.of(p.original(), p.result())) {
            assertEquals("initial-1", value(row, "labelCopy"));
            assertEquals("", value(row, "blank"));
        }
    }

    @Test void editingTimeIncludesEachReplacementAndNewAnswerButNoUntouchedQuestion() throws Exception {
        var p = branch();
        long answers = 120 + 180 + 300; // route, after and quantity. Clearing stop takes no answer time.
        between(30, 180, editingSeconds(p.original(), p.result()) - answers, "opening overhead");
    }

    @Test void anImpossibleBackwardConstraintCannotLeaveAnInvalidAnswerInTheFinalInstance() throws Exception {
        var form = fixture("<early/><later/>",
                bind("early", "int", "constraint=\"/data/later != 'closed' and . > 0\"")
                + bind("later", "string", ""), input("early") + input("later"));
        var p = oneRow(form, "\"fields\":{\"early\":{\"value\":17},\"later\":{\"value\":\"open\"}}",
                change("later", "closed"));
        assertEquals("17", value(p.original(), "early"));
        assertEquals("closed", value(p.result(), "later"));
        assertEquals("", value(p.result(), "early"));
    }

    @ParameterizedTest @ValueSource(ints = {0, 1})
    void increasingACountAddsOrdinaryRowsAndKeepsExistingAnswers(int initial) throws Exception {
        var form = repeat(true, false);
        var p = oneRow(form, "\"fields\":{\"size\":{\"value\":" + initial
                + "},\"answer\":{\"expr\":\"concat('size-', /data/size)\"}}", change("size", "3"));
        assertEquals(initial, count(p.original(), "row"));
        assertEquals(3, count(p.result(), "row"));
        for (int i = 1; i <= 3; i++) assertEquals("size-" + (i <= initial ? initial : 3),
                value(p.result(), "row[" + i + "]/answer"));
        assertEquals(value(p.original(), "after"), value(p.result(), "after"));
    }

    @Test void onlyOneOfThreeAnsweredRepeatInstancesIsCorrectedWithEqualProbability() throws Exception {
        int n = 600;
        var cfg = config8(n, 4, "\"fields\":{\"size\":{\"value\":3},\"answer\":{\"value\":\"old\"}}",
                change("answer", "new"));
        var rows = new Fieldwork(repeat(true, false), cfg).walkAll();
        int[] hits = new int[3];
        for (var row : rows) {
            var nodes = xml(row).getElementsByTagNameNS("*", "answer");
            assertEquals(3, nodes.getLength());
            int changes = 0;
            for (int j = 0; j < 3; j++) {
                String answer = nodes.item(j).getTextContent();
                if (answer.equals("new")) { hits[j]++; changes++; }
                else assertEquals("old", answer);
            }
            assertEquals(1, changes, "submission " + row.number());
        }
        for (int bin : hits) assertEquals(n / 3.0, bin, 6 * Math.sqrt(n * 2.0 / 9));
    }

    @ParameterizedTest @ValueSource(ints = {0, 4})
    void onlyAnsweredInstancesCanBeSelectedIncludingWhenThereAreNone(int size) throws Exception {
        String extra = "\"fields\":{\"size\":{\"value\":" + size
                + "},\"answer\":{\"value\":\"old\",\"missingRate\":0.5}}";
        var p = compare(repeat(true, false), config8(64, 2, extra),
                config8(64, 2, extra, change("answer", "new")));
        int partial = 0;
        for (int i = 0; i < p.first().size(); i++) {
            var before = p.first().get(i);
            var after = p.last().get(i);
            assertEquals(size, count(before, "row"));
            assertEquals(size, count(after, "row"));
            int answered = 0, changed = 0;
            for (int j = 1; j <= size; j++) {
                String path = "row[" + j + "]/answer";
                if (value(before, path).isEmpty()) assertEquals("", value(after, path));
                else {
                    answered++;
                    if (value(after, path).equals("new")) changed++;
                    else assertEquals("old", value(after, path));
                }
            }
            if (answered > 0 && answered < size) partial++;
            if (answered == 0) same(before, after);
            else assertEquals(1, changed);
        }
        if (size > 0) assertTrue(partial > 0);
    }
}
