package ctosim;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static ctosim.FormWalkerTestSupport.*;
import static ctosim.InjectedProblemsTestSupport.fixture;
import static ctosim.InjectedProblemsTestSupport.key;
import static org.junit.jupiter.api.Assertions.*;

/** Small XForm fragments use the existing username and instanceID fixture. */
final class BackCheckSupport {
    private BackCheckSupport() {}

    static final String ALL = "\"share\":1";
    static final String ALWAYS = "\"rates\":{\"type1\":1,\"type2\":1,\"type3\":1}";
    static final String NEVER = "\"rates\":{\"type1\":0,\"type2\":0,\"type3\":0}";
    static final String NO_ACCIDENTS = """
            "resent":0,"reinterview":0,"shortDuration":0,"longDuration":0,
            "offHours":0,"overlap":0,"travel":0,"outliers":0
            """;

    static SimulationConfig settings(int n, int enumerators, String plan, String extra) throws Exception {
        return seeded(731991, n, enumerators, plan, extra);
    }

    static SimulationConfig seeded(long seed, int n, int enumerators, String plan, String extra) throws Exception {
        return config("\"seed\":" + seed + ",\"submissions\":" + n + ",\"enumerators\":" + enumerators
                + ",\"start\":\"2026-03-02T08:17:23\",\"missingRate\":0,\"specialRate\":0"
                + (plan == null ? "" : ",\"backcheck\":{" + plan + "}")
                + (extra.isEmpty() ? "" : "," + extra));
    }

    record Part(String nodes, String binds, String body) {}

    static Part field(String name, String type, String attrs) {
        return new Part("<" + name + "/>", bind(name, type, attrs), input(name));
    }

    static Part field(String name, String type) {
        return field(name, type, "");
    }

    static Part textField(String name) {
        return field(name, "string");
    }

    static Part choices(String name, String control, String attrs, String... values) {
        StringBuilder body = new StringBuilder("<" + control + " ref=\"/data/" + name + "\"><label>Pick</label>");
        for (String v : values) {
            body.append("<item><label>").append(v).append("</label><value>").append(v).append("</value></item>");
        }
        return new Part("<" + name + "/>", bind(name, "string", attrs), body + "</" + control + ">");
    }

    static Part one(String name, String... values) {
        return choices(name, "select1", "", values);
    }

    static Part binary(String name) {
        return one(name, "yes", "no");
    }

    static LoadedForm survey(Part... parts) throws Exception {
        StringBuilder nodes = new StringBuilder(), binds = new StringBuilder(), controls = new StringBuilder();
        for (Part p : parts) {
            nodes.append(p.nodes());
            binds.append(p.binds());
            controls.append(p.body());
        }
        return fixture(nodes.toString(), binds.toString(), controls.toString());
    }

    static LoadedForm withDevice(Part... parts) throws Exception {
        List<Part> fields = new ArrayList<>(List.of(parts));
        fields.add(new Part("<device/>",
                bind("device", "string", "jr:preload=\"property\" jr:preloadParams=\"deviceid\""), ""));
        return survey(fields.toArray(Part[]::new));
    }

    record Interviews(List<Submission> rows, List<Visit> visits, List<InjectedProblem> problems) {
        BackCheck.Result check(BackCheck checker) {
            return checker.run(rows, visits, problems);
        }

        InjectedProblem problem(int number, String name, String field, String answer) throws Exception {
            Submission row = rows.get(number - 1);
            boolean outlier = name.equals("outlier");
            return new InjectedProblem(number, key(row), value(row, "username"),
                    outlier ? "outlier" : "enumerator", name, outlier ? "ipacheckoutliers" : "ipacheckenumdb",
                    field, answer, "", "", false);
        }
    }

    static Interviews fieldwork(LoadedForm main, SimulationConfig config) {
        var work = new Fieldwork(main, config);
        var rows = work.walkAll();
        return new Interviews(rows, work.visits(), work.problems());
    }

    static Interviews walkVisits(LoadedForm main, SimulationConfig config, List<Visit> visits) {
        FormWalker walker = new FormWalker(main, config);
        List<Submission> rows = new ArrayList<>();
        for (Visit v : visits) rows.add(walker.walk(rows.size() + 1, v));
        return new Interviews(List.copyOf(rows), List.copyOf(visits), List.of());
    }

    static Visit at(int enumerator, LocalDateTime start, String id) {
        return new Visit(enumerator, start, 12.3 + enumerator / 1000.0, -5.67, id);
    }

    static BackCheck.Result check(LoadedForm main, LoadedForm follow, SimulationConfig config) {
        return fieldwork(main, config).check(new BackCheck(main, follow, config));
    }

    static List<Integer> numbers(int n) {
        return IntStream.rangeClosed(1, n).boxed().toList();
    }

    static void sameResult(BackCheck.Result a, BackCheck.Result b) {
        assertEquals(a.interviews(), b.interviews());
        assertEquals(a.visits(), b.visits());
        assertEquals(a.differences(), b.differences());
        assertEquals(a.warnings(), b.warnings());
        assertEquals(a.submissions().size(), b.submissions().size());
        for (int i = 0; i < a.submissions().size(); i++) {
            var left = a.submissions().get(i);
            var right = b.submissions().get(i);
            assertSameSubmission(left, right);
            assertEquals(left.submitted(), right.submitted());
            assertEquals(left.unsatisfiedConstraints(), right.unsatisfiedConstraints());
            assertEquals(left.formErrors(), right.formErrors());
            assertEquals(left.repairs(), right.repairs());
            assertEquals(left.notes(), right.notes());
        }
    }
}
