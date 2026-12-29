package ctosim;

import java.util.List;
import java.util.Map;

/** An answer that the form erases, or may erase. See specs/07-form-walker.md, Amendment 17. */
public record LostAnswer(int submission, String field, String path, Cause cause, String answer, List<String> lost,
                         String choiceFilter, Map<String, String> references, Map<String, String> choice,
                         List<String> readers) {

    /** How the answer is lost. */
    public enum Cause { ERASED, ORDER, RETURN }
}
