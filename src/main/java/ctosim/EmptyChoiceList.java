package ctosim;

import java.util.Map;

/** A select question reached without any choice to offer. See specs/07-form-walker.md, Amendment 18. */
public record EmptyChoiceList(int submission, String field, String path, boolean required, String choiceFilter,
                              String search, Map<String, String> references) {
}
