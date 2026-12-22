package ctosim;

/** An answer changed because a question was blocked. See specs/07-form-walker.md, Amendment 14. */
public record Repair(int submission, String blocker, String blockerPath, String field, String path,
                     String before, String after) {
}
