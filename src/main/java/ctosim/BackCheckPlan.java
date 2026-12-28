package ctosim;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/** How the back-check of a survey is simulated. See specs/04-simulation-config.md, Amendment 21. */
public record BackCheckPlan(double share, int minDays, int maxDays, int backcheckers,
        List<String> type1, List<String> type2, List<String> type3,
        double rate1, double rate2, double rate3, Map<String, String> match,
        List<String> same, List<String> own, Optional<String> backchecker) {

    public static BackCheckPlan defaults() {
        throw new UnsupportedOperationException("not implemented yet");
    }

    public double rate(int type) {
        throw new UnsupportedOperationException("not implemented yet");
    }
}
