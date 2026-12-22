package ctosim;

/**
 * A question whose answer is corrected after the interview: its name, the new answer (null: another
 * one is drawn) and the probability of a correction. See specs/04-simulation-config.md, Amendment 17.
 */
public record Correction(String field, String value, double rate) {
    static final double DEFAULT_RATE = 0.05;
}
