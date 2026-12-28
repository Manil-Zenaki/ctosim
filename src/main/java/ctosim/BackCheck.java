package ctosim;

import java.util.List;

/** The simulated back-check of a survey. See specs/15-back-check.md. */
public final class BackCheck {

    /** A question of the back-check form and the main form's question it corresponds to. */
    public record SharedQuestion(String question, String mainQuestion, int type, boolean classified, boolean exact) { }

    /** The back-checks, in number order, and how their answers differ from the interviews'. */
    public record Result(List<Submission> submissions, List<Visit> visits, List<Integer> interviews,
                         List<Difference> differences, List<String> warnings) { }

    /** One answer of a back-check that differs from the interview's. */
    public record Difference(int backCheck, String key, String interviewKey, String id, String enumerator,
                             String backchecker, String variable, String mainVariable, int type,
                             String value, String backCheckValue, String reason) { }

    public BackCheck(LoadedForm main, LoadedForm backCheck, SimulationConfig config) {
        throw new UnsupportedOperationException("not implemented yet");
    }

    public List<String> configWarnings() {
        throw new UnsupportedOperationException("not implemented yet");
    }

    public List<SharedQuestion> sharedQuestions() {
        throw new UnsupportedOperationException("not implemented yet");
    }

    public Result run(List<Submission> interviews, List<Visit> visits, List<InjectedProblem> problems) {
        throw new UnsupportedOperationException("not implemented yet");
    }

    public static String csv(List<Difference> differences) {
        throw new UnsupportedOperationException("not implemented yet");
    }
}
