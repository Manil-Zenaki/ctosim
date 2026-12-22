package ctosim;

import java.util.List;

/**
 * A question whose answer is corrected after the interview: its name, the new answer (null: another
 * one is drawn), the probability of a correction, the repeat instance corrected (positions from the
 * outermost repeat; empty: any) and the condition the interview must meet (null: none). See
 * specs/04-simulation-config.md, Amendments 17 and 18.
 */
public record Correction(String field, String value, double rate, List<Integer> instance, String condition) {
    static final double DEFAULT_RATE = 0.05;

    /** A correction of any instance, without condition. */
    public Correction(String field, String value, double rate) {
        this(field, value, rate, List.of(), null);
    }
}
