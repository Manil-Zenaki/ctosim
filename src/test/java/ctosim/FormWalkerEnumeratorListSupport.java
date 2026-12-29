package ctosim;

import java.util.Map;
import java.util.Set;

import static ctosim.FormWalkerAmendment3SearchSupport.items;
import static ctosim.FormWalkerAmendment3SearchSupport.selectControl;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

final class FormWalkerEnumeratorListSupport {
    private FormWalkerEnumeratorListSupport() { }

    static final String BY_TEAM = "leader = current()/../team";
    static final Map<String, Set<String>> PEOPLE = Map.of(
            "N", Set.of("n1", "n2", "n3"), "S", Set.of("s1", "s2", "س٣"));

    record Assignment(String team, String person) { }

    static String choice(String path, String... codes) {
        return selectControl("select1", path, "", items(codes));
    }

    private static String filteredPeople(String predicate) {
        return """
                <select1 ref="/data/answer"><label>Interviewer</label>
                  <itemset nodeset="instance('people')/root/item[%s]">
                    <label ref="label"/><value ref="name"/>
                  </itemset>
                </select1>
                """.formatted(predicate);
    }

    static LoadedForm teams(String... codes) throws Exception {
        return roster("<team/>", bind("team", "string", ""), choice("team", codes), BY_TEAM);
    }

    static LoadedForm roster(String instance, String binds, String body, String predicate) throws Exception {
        return form(instance + "<answer/><who/>" + METADATA,
                binds + bind("answer", "string", "") + bind("who", "string", "calculate=\"username()\"")
                        + METADATA_BINDS,
                body + filteredPeople(predicate), "", resource("amendment16/people.xml"));
    }

    static Assignment assignment(Submission row) throws Exception {
        String team = value(row, "team");
        String person = value(row, "answer");
        assertTrue(PEOPLE.containsKey(team), () -> "Unexpected team '" + team + "' in " + row.instanceXml());
        assertTrue(PEOPLE.get(team).contains(person), () -> person + " is not offered for team " + team);
        return new Assignment(team, person);
    }
}
