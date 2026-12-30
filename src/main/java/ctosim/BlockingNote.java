package ctosim;

import java.util.Map;

/** A required note shown at the end of a form, which cannot be finalised. See specs/07-form-walker.md, Amendment 21. */
public record BlockingNote(int submission, String field, String path, String relevance, Map<String, String> references) {
}
