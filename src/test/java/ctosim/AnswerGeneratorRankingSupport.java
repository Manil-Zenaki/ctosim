package ctosim;

import java.util.List;
import java.util.Set;

import static ctosim.QuestionKind.SELECT_MULTIPLE;

final class AnswerGeneratorRankingSupport {
    static final String PLUGIN = "custom-rankingchoices";
    static final List<String> THREE = List.of("z", "10", "a");
    static final List<String> ORDERS = List.of(
            "z 10 a", "z a 10", "10 z a", "10 a z", "a z 10", "a 10 z");

    private AnswerGeneratorRankingSupport() { }

    static Question ranking(List<String> choices) {
        return new Question("answer", SELECT_MULTIPLE, choices, PLUGIN, true);
    }

    static Question optional(String appearance) {
        return new Question("answer", SELECT_MULTIPLE, THREE, appearance, false);
    }

    // A satisfiable ordinary-select constraint that would force the answer "10".
    static ConstraintHints onlyTen() {
        return new ConstraintHints(null, null, null, null, null, null, null, null,
                Set.of("a"), Set.of("10"), 1, 1, List.of(), List.of());
    }
}
