package ctosim;

import java.util.HashSet;
import java.util.List;

/** SurveyCTO's field plug-in "Ranking choices", used by a select_multiple question. See spec 05, Amendment 5. */
final class Ranking {

    private static final String PLUGIN = "custom-rankingchoices";

    private Ranking() { }

    /** Whether the appearance of a select_multiple question makes it a ranking. */
    static boolean is(String appearance) {
        return appearance != null && find(appearance) >= 0;
    }

    /** Whether the plug-in's parameter allowdef is 1: the order first shown is already an answer. */
    static boolean defaultAllowed(String appearance) {
        int open = find(appearance) + PLUGIN.length();
        if (open >= appearance.length() || appearance.charAt(open) != '(') {
            return false;
        }
        int close = EngineExpressions.closingParen(appearance, open);
        if (close < 0) {
            return false;
        }
        for (String parameter : EngineExpressions.splitArguments(appearance.substring(open + 1, close))) {
            int equals = parameter.indexOf('=');
            if (equals > 0 && parameter.substring(0, equals).strip().equals("allowdef")) {
                return List.of("1", "'1'", "\"1\"").contains(parameter.substring(equals + 1).strip());
            }
        }
        return false;
    }

    /** Whether a ranking written in the instance holds each of the choices exactly once. */
    static boolean complete(String answer, List<String> choices) {
        List<String> values = values(answer);
        HashSet<String> distinct = new HashSet<>(values);
        return distinct.size() == values.size() && distinct.equals(new HashSet<>(choices));
    }

    static List<String> values(String answer) {
        return List.of(answer.strip().split("\\s+"));
    }

    /** Where the plug-in's name stands as a word of the appearance, or -1. */
    private static int find(String appearance) {
        for (int i = appearance.indexOf(PLUGIN); i >= 0; i = appearance.indexOf(PLUGIN, i + 1)) {
            int end = i + PLUGIN.length();
            if ((i == 0 || Character.isWhitespace(appearance.charAt(i - 1)))
                    && (end == appearance.length() || appearance.charAt(end) == '('
                            || Character.isWhitespace(appearance.charAt(end)))) {
                return i;
            }
        }
        return -1;
    }
}
