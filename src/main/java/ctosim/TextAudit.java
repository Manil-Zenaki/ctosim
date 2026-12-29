package ctosim;

import java.util.List;
import java.util.Optional;
import java.util.SortedMap;

/** The text audit files of a form's submissions. See specs/16-text-audits.md. */
public final class TextAudit {

    private TextAudit() {
    }

    public static Optional<TextAudit> of(FieldCatalog catalog, SimulationConfig config) {
        throw new UnsupportedOperationException();
    }

    public boolean eventLog() {
        throw new UnsupportedOperationException();
    }

    public boolean choices() {
        throw new UnsupportedOperationException();
    }

    public double share() {
        throw new UnsupportedOperationException();
    }

    public String fileName(Submission submission) {
        throw new UnsupportedOperationException();
    }

    public String csv(Submission submission) {
        throw new UnsupportedOperationException();
    }

    public SortedMap<String, String> files(List<Submission> submissions) {
        throw new UnsupportedOperationException();
    }
}
