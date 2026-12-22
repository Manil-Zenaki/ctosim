package ctosim;

import java.util.List;

/**
 * What to change when a question is blocked: its name ("*": any other one) and the questions to change,
 * in order (empty: those its constraint and relevance refer to). See specs/04-simulation-config.md,
 * Amendment 19.
 */
public record RepairRule(String blocker, List<String> fix) {
}
