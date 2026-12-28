package ctosim;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/** How the back-check of a survey is simulated. See specs/04-simulation-config.md, Amendment 21. */
public record BackCheckPlan(double share, int minDays, int maxDays, int backcheckers,
        List<String> type1, List<String> type2, List<String> type3,
        double rate1, double rate2, double rate3, Map<String, String> match,
        List<String> same, List<String> own, Optional<String> backchecker) {

    private static final BackCheckPlan DEFAULTS = new BackCheckPlan(0.15, 1, 7, 2, List.of(), List.of(), List.of(),
            0.05, 0.10, 0.20, Map.of(), List.of(), List.of(), Optional.empty());

    public static BackCheckPlan defaults() {
        return DEFAULTS;
    }

    /** The probability that the answer to a question of this type differs. */
    public double rate(int type) {
        return switch (type) {
            case 1 -> rate1;
            case 2 -> rate2;
            case 3 -> rate3;
            default -> throw new IllegalArgumentException("a question is of type 1, 2 or 3, not " + type);
        };
    }
}
