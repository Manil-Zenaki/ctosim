package ctosim;

import java.util.List;
import java.util.Map;

/** An answer that is lost, may be, or is not offered. See specs/07-form-walker.md, Amendments 17 and 19. */
public record LostAnswer(int submission, String field, String path, Cause cause, String answer, List<String> lost,
                         String choiceFilter, Map<String, String> references, Map<String, String> choice,
                         List<String> readers, String search) {

    /** How the answer is lost. */
    public enum Cause { ERASED, PREFILLED, ORDER, RETURN }

    /** A record of a question without {@code search()}. */
    public LostAnswer(int submission, String field, String path, Cause cause, String answer, List<String> lost,
                      String choiceFilter, Map<String, String> references, Map<String, String> choice,
                      List<String> readers) {
        this(submission, field, path, cause, answer, lost, choiceFilter, references, choice, readers, "");
    }
}
