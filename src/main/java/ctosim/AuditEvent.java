package ctosim;

import java.time.LocalDateTime;
import java.util.List;

/** One event of a submission's text audit. See specs/16-text-audits.md. */
public record AuditEvent(Type type, LocalDateTime at, long formTime, String field, long duration,
                         List<String> choiceValues, List<String> choiceLabels) {

    public enum Type { START, VISIT, EXIT, REOPEN, FINALIZE }
}
