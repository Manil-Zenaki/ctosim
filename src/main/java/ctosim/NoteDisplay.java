package ctosim;

/**
 * Whether a note was displayed during the interview, and is displayed in the form as sent.
 * See specs/07-form-walker.md, Amendment 15.
 */
public record NoteDisplay(String field, String path, boolean shown, boolean atEnd) {
}
