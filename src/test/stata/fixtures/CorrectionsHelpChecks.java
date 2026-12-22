import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Lexical checks of the visible help for spec 11, Amendment 21 (U1-U3). */
public final class CorrectionsHelpChecks {
    private static final String QUESTION = "questions?|fields?|items?";
    private static final String ANSWER = "answers?|responses?|values?";
    private static final String CORRECT = "correct(?:s|ed|ing|ions?)?|edit(?:ed|s|ing)?|chang(?:e|es|ed|ing)";
    private static final String OPEN = "re-?open(?:s|ed|ing)?|open(?:ed|s)? again";
    private static final String PERSON = "enumerators?|interviewers?";
    private static final String START = "start(?: ?time)?|beginning";
    private static final String END = "end(?: ?time)?|finish time";
    private static final String GAP = "(?:time |interval |gap |wait )?(?:in )?between (?:them|the (?:two )?sessions?|sessions?|visits?)|gap|break|pause|idle time";
    private static final String DEFAULT = "defaults?|unless (?:specified|set|overridden)|if (?:omitted|unspecified|not (?:set|specified))";
    private static final String FIVE = "(?:(?<![.\\d])5(?:\\.0+)?|five) *(?:%|per ?cent)|(?<![.\\d])0?\\.050*(?!\\d| *(?:%|per ?cent))";
    private static final String STRING = "\"(?:[^\"\\\\]|\\\\.)*\"";

    // Unwrap SMCL without discarding literal JSON objects or escaped braces.
    private static String visible(String raw) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < raw.length();) {
            if (raw.startsWith("{*", i)) {
                int depth = 1;
                i += 2;
                while (i < raw.length() && depth > 0) {
                    char c = raw.charAt(i++);
                    if (c == '{') depth++;
                    if (c == '}') depth--;
                }
                out.append(' ');
            } else out.append(raw.charAt(i++));
        }
        String s = out.toString().replace("{c -(}", "{").replace("{c )-}", "}")
            .replace("{{", "{").replaceAll("\\{(?:title|dlgtab):", "|TITLE|{title:");
        for (int i = 0; i < 12 && s.contains("{"); i++) {
            String next = s.replaceAll("\\{title:([^{}]*)\\}", "$1. ").replaceAll("\\{[a-zA-Z][\\w ]*:([^{}]*)\\}", "$1");
            if (s.equals(next)) break;
            s = next;
        }
        return s.replaceAll("\\{[a-zA-Z][\\w ]*\\}", " ")
            .replace('\u2018', '\'').replace('\u2019', '\'')
            .replace('\u201c', '"').replace('\u201d', '"')
            .replace('\u2011', '-').replace('\u2013', '-').replace('\u2014', '-')
            .replace('\u00a0', ' ').replaceAll("\\s+", " ").trim();
    }

    private static String word(String pattern) {
        return "(?<!\\w)(?:" + pattern + ")(?!\\w)";
    }

    private static boolean has(String s, String... patterns) {
        for (String p : patterns)
            if (!Pattern.compile(word(p)).matcher(s).find()) return false;
        return true;
    }

    private static boolean near(String s, String a, String b, int span) {
        String between = "[^;!?]{0," + span + "}";
        return has(s, word(a) + between + word(b) + "|" + word(b) + between + word(a));
    }

    // A list entry needs a concrete question name. Optional keys may be omitted
    // or appear in any order. Quoted values may themselves contain punctuation.
    private static boolean example(String text) {
        String name = "\"(?:[^\"\\\\]|\\\\.)+\"";
        String number = "-?(?:0|[1-9]\\d*)(?:\\.\\d+)?(?:[eE][+-]?\\d+)?";
        String field = "\"field\"\\s*:\\s*" + name;
        String pair = "(?:" + field + "|\"rate\"\\s*:\\s*" + number
            + "|\"value\"\\s*:\\s*(?:" + STRING + "|" + number + "|true|false))";
        String entry = "\\{\\s*" + pair + "(?:\\s*,\\s*" + pair + ")*\\s*\\}";
        Matcher list = Pattern.compile("\"corrections\"\\s*:\\s*\\[\\s*(" + entry
            + "(?:\\s*,\\s*" + entry + ")*)\\s*\\]").matcher(text);
        while (list.find()) {
            Matcher items = Pattern.compile(entry).matcher(list.group(1));
            boolean named = true;
            while (items.find())
                named &= Pattern.compile("\"field\"\\s*:\\s*\"(?!\\s*\")").matcher(items.group()).find();
            if (named) return true;
        }
        return false;
    }

    private static boolean prohibited(String s, String subject) {
        String ban = "(?:cannot|can't|may not|must not|can never|are not allowed to) (?:be )?"
            + "(?:correct\\w*|edit\\w*|chang\\w*)|(?:not allowed|forbidden|excluded|off limits|ineligible|not eligible)"
            + "(?: (?:in|for|from) corrections)?|never (?:be )?corrected|not correctable|cannot be (?:listed|included|used) in corrections";
        // A list may share one prohibition, but not across contrasting clauses.
        for (String clause : s.split(";| (?:but|whereas|while|except) ")) {
            if (has(clause, CORRECT) && near(clause, subject, ban, 165)) return true;
        }
        return false;
    }

    // Keep each action with its own change in relevance, even when both
    // directions are explained in one sentence.
    private static boolean consequence(String s, String condition, String action) {
        for (String clause : s.split("[,;]| (?:and|while|whereas|but) "))
            if (near(clause, condition, action, 52)) return true;
        return false;
    }

    private static boolean reopening(String s, String detail) {
        return has(s, OPEN, detail)
            && !has(s, "(?:not|never|cannot|can't) (?:be )?re-?open\\w*");
    }

    private static boolean rule(String area, String s) {
        switch (area) {
        case "configuration":
            return has(s, "corrections", "lists?|array|collection|entries|one entry per", QUESTION)
                && !has(s, "not (?:a )?list");
        case "field":
            return near(s, "field", "names?|identif(?:ies|y)|which question|question to (?:correct|edit)", 45)
                && has(s, "questions?|field name|name of (?:the )?field|name of (?:a |the )?item");
        case "value":
            return near(s, "value", "(?:new|replacement|corrected|fixed|desired|revised) (?:" + ANSWER + ")|answer to (?:use|substitute|put in its place)", 50)
                && !has(s, "not optional|mandatory|required value")
                && has(s, "optional(?:ly)?|may (?:give|set|supply|be omitted)|can (?:specify|be omitted)|if (?:given|supplied|present)");
        case "rate":
            return near(s, "rate", "probability|chance|likelihood|fraction|share|how often|proportion|percentage", 65)
                && has(s, "interviews?|submissions?|per[- ]interview", CORRECT)
                && !has(s, "not corrected|uncorrected|left unchanged");
        case "default_rate":
            return has(s, "rate|probability|chance|corrections") && near(s, DEFAULT, FIVE, 36);
        case "draw":
            return has(s, "(?:without|omit(?:s|ted|ting)?|leave out|no|absent) (?:a |the )?value|value (?:is |was )?(?:omitted|absent|missing|not (?:given|provided|set|specified|supplied)|left out|unspecified)",
                "another|different|alternative|new|fresh|redraw\\w*|redrawn", ANSWER,
                "draw\\w*|drew|redraw\\w*|drawn|redrawn|sampl\\w*|generat\\w*|random\\w*|pick\\w*|choos\\w*|chosen")
                && !has(s, "(?:not|never) (?:be )?(?:draw\\w*|sampl\\w*|generat\\w*)");
        case "opt_in":
            return has(s, "only|nothing|none|no (?:questions?|answers?|corrections?|fields?)|never|unless",
                "you|users?|team|explicitly|configured|configuration|corrections",
                "nam(?:e|es|ed)|list(?:s|ed)?|specif(?:y|ies|ied)|select(?:s|ed)?|provid(?:e|ed)|set|without corrections",
                CORRECT) && !has(s, "even (?:if|without)|whether or not");
        case "after_interview":
            return has(s, CORRECT + "|" + OPEN, "after (?:the |an |each )?(?:original |first )?interviews?|post[- ]interview|once (?:the |an )?interview (?:is |has )?(?:over|ended|finished|complete\\w*)|following (?:the |an )?interview");
        case "same_day":
            return reopening(s, "(?:same|that) (?:calendar )?day|day of (?:the )?interview|later that day")
                && !has(s, "not (?:on )?(?:the )?same day");
        case "before_sending":
            return reopening(s, "(?:before|prior to) (?:\\w+ ){0,5}(?:sent|send\\w*|submi\\w*|upload\\w*|transmi\\w*|sync\\w*)|not yet (?:sent|submitted|uploaded)|unsent");
        case "enumerator":
            return reopening(s, "(?:any|any one of the|whichever) (?:" + PERSON + ")|need not be the same (?:" + PERSON + ")|same or (?:a )?(?:different|another) (?:" + PERSON + ")");
        case "logic":
            return has(s, "(?:form(?:'s)? |skip |branching )?logic|relevan(?:ce|cy)|skip patterns?|routing",
                "(?:new|changed|corrected|updated|replacement|revised) (?:" + ANSWER + ")",
                "follow\\w*|re-?(?:evaluat|comput|calculat|appl|run)\\w*|appl\\w*|based on|according to|depend\\w*|determin\\w*|driv\\w*|reflect\\w*|updat\\w*|respect\\w*|trigger\\w*")
                && !has(s, "(?:not|never) follow\\w*|ignor\\w*");
        case "cleared":
            return consequence(s, "no longer relevant|(?:become|becomes|now|made|are) (?:irrelevant|hidden|inapplicable)|lose relevance|cease to (?:be|apply)(?: relevant)?|newly irrelevant",
                "empt(?:y|ies|ied)|clear(?:s|ed)?|blank(?:s|ed)?|remov\\w*|eras\\w*|delet\\w*|discard\\w*|drop\\w*|set to missing")
                && !has(s, "(?:not|never) (?:be )?(?:empt\\w*|clear\\w*|blank\\w*)");
        case "answered":
            return consequence(s, "(?:become|becomes|newly|now|made|turn) (?:relevant|visible|applicable)|gain relevance",
                "answered|answers|filled(?: in)?|receive\\w* (?:an? )?answer|populated|gets? (?:an? )?(?:answer|response)")
                && !has(s, "(?:not|never) (?:be )?(?:answered|filled|populated)");
        case "start":
            return !has(s, "not (?:the )?(?:same|unchanged|kept)|start(?: ?time)? changes")
                && near(s, START, "unchanged|same|original|kept|keeps?|retain\\w*|preserv\\w*|fixed|(?:does not|doesn't|never) change|stays? (?:put|as it was)|first session|remains? (?:as|that of)", 35);
        case "end":
            return near(s, END, "(?:last|latest|final|second|most recent) (?:finali[sz]\\w*|completion|finish)|finali[sz]ed (?:again|last|for the last time)|end of (?:the )?second session", 52);
        case "sessions":
            return has(s, "duration", "both (?:\\w+ )?sessions?|(?:two|2) sessions?|original (?:interview|session) and (?:the )?(?:correction|second session)|both periods",
                "counts?|includ\\w*|sum\\w*|add\\w*|combin\\w*|total\\w*|cover\\w*|across|measure\\w*|time (?:on|in|spent)")
                && !has(s, "(?:not|never|doesn't) (?:count|include|cover)|excludes? both");
        case "gap":
            return has(s, "duration") && near(s, GAP,
                "not|never|doesn't|exclud\\w*|omit\\w*|ignor\\w*|without|minus|except|leav\\w* out", 35)
                && !has(s, "(?:not|never|doesn't) (?:exclude|omit|ignore)");
        case "interval":
            return has(s, "other interviews?|another interview|intervening interviews?|other submissions?",
                "can|may|might|possible|sometimes|could", "contain\\w*|includ\\w*|overlap\\w*|between|during|within|inside|fall\\w*|fit\\w*|span\\w*",
                START, END) && !has(s, "may not|can not|never");
        case "answer_key":
            return has(s, "answer[- ]key(?:\\.csv)?", "corrections?|corrected answers?|edits?",
                "(?:not|never|doesn't|don't|aren't|isn't) (?:be )?(?:list\\w*|appear\\w*|record\\w*|report\\w*|includ\\w*|show\\w*|in|on|part of|enter\\w*|flag\\w*)|absent|exclud\\w*|omit\\w*|no corrections|leaves? out|kept out");
        case "survey_id": return prohibited(s, "survey (?:id|identifier)|id\\(\\)");
        case "consent": return prohibited(s, "consent");
        case "availability": return prohibited(s, "availability");
        case "visit_number": return prohibited(s, "visit[- ]number|number of (?:the )?visit|visit no\\.");
        default: throw new IllegalArgumentException(area);
        }
    }

    private static boolean matches(String raw, String area) {
        String text = visible(raw);
        if (area.equals("example")) return example(text);
        // Settings in an example do not explain the keys or establish defaults.
        String prose = text.replaceAll("\"corrections\"\\s*:\\s*\\[.*?\\]", " ");
        for (String section : prose.split("\\|TITLE\\|")) {
            String lower = section.toLowerCase(Locale.ROOT);
            Matcher topic = Pattern.compile("\\b(?:corrections?|corrected answers?|correcting answers?|answers? corrected)\\b").matcher(lower);
            while (topic.find()) {
                // Allow a heading or preceding sentence to introduce the topic.
                int from = Math.max(0, topic.start() - 260);
                int to = Math.min(lower.length(), topic.end() + 1250);
                String passage = lower.substring(from, to);
                if (area.equals("configuration") && !has(passage, "config(?:uration)?|json|settings?|keys?")
                        && !example(text)) continue;
                for (String s : passage.split("(?<=[.!?]) +")) {
                    if (rule(area, s)) return true;
                }
            }
        }
        return false;
    }

    private static final String[][] TESTS = {
        {"configuration", "Describe corrections as a configuration list of questions."},
        {"field", "Identify field as the question name."},
        {"value", "Describe value as an optional replacement answer."},
        {"rate", "Link rate to the probability of correcting an interview's answer."},
        {"default_rate", "Identify five percent as the default rate."},
        {"example", "Illustrate corrections with a named question in the configuration."},
        {"draw", "Explain how another answer is drawn when value is absent."},
        {"opt_in", "Explain that only questions named by the user can be corrected."},
        {"after_interview", "Place corrections after the interview."},
        {"same_day", "Reopen the form on the day of the interview."},
        {"before_sending", "Reopen the form before it is sent."},
        {"enumerator", "Allow any enumerator to reopen the form."},
        {"logic", "Explain that the new answer drives the form's logic."},
        {"cleared", "Clear answers that are no longer relevant."},
        {"answered", "Answer newly relevant questions."},
        {"start", "Keep the original start time."},
        {"end", "Use the last finalisation as the end time."},
        {"sessions", "Count both sessions in duration."},
        {"gap", "Exclude time between sessions from duration."},
        {"interval", "Allow other interviews within the reopened form's start-to-end interval."},
        {"answer_key", "Exclude corrections from the answer key."},
        {"survey_id", "Disallow corrections to the survey id."},
        {"consent", "Disallow corrections to consent questions."},
        {"availability", "Disallow corrections to the availability question."},
        {"visit_number", "Disallow corrections to the visit number question."},
    };

    public static int help(String[] args) throws Exception {
        String raw = new String(Files.readAllBytes(Paths.get(args[0])), StandardCharsets.UTF_8);
        for (String[] test : TESTS) {
            if (!test[0].equals(args[1])) continue;
            if (matches(raw, test[0])) return 0;
            Files.write(Paths.get(args[2]), ("Amendment 21: " + test[1] + "\n").getBytes(StandardCharsets.UTF_8));
            return 9;
        }
        throw new IllegalArgumentException(args[1]);
    }

    private static final String EXAMPLE = "\"corrections\": [{\"field\": \"age\", \"value\": 31, \"rate\": 0.12}]";
    private static final String GOOD =
        "{title:Answers corrected after the interview}{pstd}"
        + "The configuration key {cmd:corrections} is a list of questions, each with its name (field), "
        + "an optional new answer (value) and the probability that an interview's answer is corrected "
        + "(rate, 5 % by default). For example, {" + EXAMPLE + "}. "
        + "Without value another answer is drawn. The user names the questions: none is corrected otherwise. "
        + "The form is reopened the same day, before it is sent, by any enumerator. "
        + "The form's logic follows the new answer: questions no longer relevant are emptied, "
        + "and those that become relevant are answered. "
        + "The start time does not change, the end time is the last finalisation, and the duration "
        + "counts both sessions but not the time between them, so that the interval from start to end "
        + "of a reopened form can contain other interviews. Corrections are not listed in the answer key. "
        + "The survey id, the consent questions and the availability and visit number questions cannot be corrected.";

    private static void reject(String area, String bad) {
        if (matches(bad, area)) throw new AssertionError("Unexpected match: " + area + " in " + bad);
    }

    private static final String ALTERNATE =
        "{title:Corrections}{pstd}After an interview, answers may be corrected. "
        + "In the config file, {bf:{cmd:corrections}} lists the fields to edit. "
        + "Each field names a question. Value is the optional replacement response. "
        + "Rate sets the chance of correction per interview (default .05). "
        + "{c -(}\"corrections\": [{c -(}\"field\": \"région\"{c )-}]{c )-} "
        + "If value is omitted, the simulator draws a different response. "
        + "Only questions you specify can be corrected. "
        + "Any interviewer can re-open the form later that day before submission. "
        + "Skip logic is recomputed based on the revised response. "
        + "Newly irrelevant fields are cleared. Newly relevant fields are filled in. "
        + "Starttime stays the same. Endtime records the latest finalization. "
        + "Duration adds the two sessions, excluding the gap. "
        + "Another interview may fall between starttime and endtime. "
        + "The answer-key.csv file omits corrections. "
        + "You cannot correct consent, survey identifier, visit-number or availability.";

    private static void rejectChange(String area, String old, String replacement) {
        reject(area, GOOD.replace(old, replacement));
    }

    public static void main(String[] args) throws Exception {
        for (String[] test : TESTS) {
            String area = test[0];
            for (String good : new String[]{GOOD, ALTERNATE, GOOD.replace(" ", "\r\n").replace("'", "\u2019")})
                if (!matches(good, area)) throw new AssertionError("Missed " + area + " in " + good);
            reject(area, "");
            reject(area, "{* " + GOOD + "}");
            reject(area, "A revisit keeps the same survey id. A form left open can contain another interview. "
                + "The answer key does not list revisits. Duration excludes the gap.");
        }
        rejectChange("configuration", "configuration key {cmd:corrections}", "configuration key {cmd:changes}");
        rejectChange("configuration", "list of questions", "single question");
        rejectChange("field", "name (field)", "type (field)");
        rejectChange("value", "optional", "mandatory");
        rejectChange("value", "new answer", "old answer");
        rejectChange("rate", "an interview's answer", "an enumerator");
        for (String rate : new String[]{"0.05", "five percent", "5.0%"})
            if (!matches(GOOD.replace("5 %", rate), "default_rate")) throw new AssertionError(rate);
        for (String wrong : new String[]{"0.5%", "15%", "5", "0.05%", "0.051", "5% for example"})
            rejectChange("default_rate", "5 % by default", wrong);
        for (String wrong : new String[]{"", "\"corrections\": []", "\"corrections\": [{\"field\":\" \"}]",
                "\"corrections\": {\"field\":\"age\"}", "\"visits\": [{\"field\":\"age\"}]",
                "\"corrections\": [{\"value\":\"age\"}]", "\"corrections\": [{\"field\":\"age\",}]" })
            rejectChange("example", EXAMPLE, wrong);
        rejectChange("draw", "Without value", "With value");
        rejectChange("draw", "another answer is drawn", "the original answer is kept");
        rejectChange("opt_in", "none is corrected otherwise", "all answers are corrected otherwise");
        rejectChange("after_interview", "after the interview", "during the interview");
        for (String area : new String[]{"same_day", "before_sending", "enumerator"})
            rejectChange(area, "is reopened", "cannot be reopened");
        rejectChange("same_day", "same day", "next day");
        rejectChange("before_sending", "before it is sent", "after it is sent");
        rejectChange("enumerator", "any enumerator", "the original enumerator only");
        rejectChange("logic", "logic follows the new", "logic follows the original");
        rejectChange("answered", "are emptied, and those that become relevant are answered",
            "are answered, and those that become relevant are emptied");
        rejectChange("cleared", "emptied", "retained");
        rejectChange("answered", "are answered", "remain blank");
        rejectChange("start", "does not change", "changes");
        rejectChange("end", "last finalisation", "first finalisation");
        rejectChange("sessions", "both sessions", "the first session only");
        rejectChange("gap", "but not", "including");
        rejectChange("gap", "but not", "and does not exclude");
        rejectChange("interval", "can contain", "cannot contain");
        rejectChange("answer_key", "not listed", "listed");
        rejectChange("survey_id", "survey id, the consent", "survey id can be corrected but the consent");
        for (String area : new String[]{"survey_id", "consent", "availability", "visit_number"}) {
            rejectChange(area, area.replace('_', ' '), "address");
            rejectChange(area, "cannot be corrected", "can be corrected");
        }
        if (args.length == 1) Files.write(Paths.get(args[0]), GOOD.getBytes(StandardCharsets.UTF_8));
        System.out.println("Amendment 21: " + TESTS.length + " help checks verified");
    }
}
