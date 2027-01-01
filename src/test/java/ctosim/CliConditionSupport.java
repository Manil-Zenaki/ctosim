package ctosim;

import static org.junit.jupiter.api.Assertions.assertFalse;

abstract class CliConditionSupport extends CliStaticReportSupport {
    static final String NEVER = "QUESTIONS THAT CAN NEVER BE DISPLAYED: ";
    static final String SHARED = "CHOICES THAT SHARE A VALUE: ";
    static final String LATER = "RELEVANCES THAT DEPEND ON A LATER QUESTION: ";
    static final String SINGLE = "CONDITIONS THAT EXPECT A SINGLE TICKED CHOICE: ";

    Run conditions(String fixture, String... options) throws Exception {
        return simulateForm("conditions/" + fixture, 3, null, options);
    }

    Lines section(String fixture, String header) throws Exception {
        Lines lines = conditions(fixture).problems();
        lines.expect(header);
        return lines;
    }

    static void silent(Run run, boolean backCheck) {
        noStaticNotice(run, backCheck);
        for (String line : run.out()) {
            for (String title : new String[]{NEVER, SHARED, LATER, SINGLE}) {
                assertFalse(line.contains(title.strip()), line);
            }
        }
    }

    static String impossible(Lines lines, String element, String relevance, String... missing) {
        lines.expect("  " + element + ": its relevance is never true", "    relevance: " + relevance);
        for (String detail : missing) lines.expect("    no choice " + detail);
        return guidance(lines);
    }

    static void differentLabels(String advice) {
        mentions(advice, "distinguish|tell.*apart|same|differentiat|confus|separat|identif|"
                + "cannot tell|can.t tell|impossible to tell|which|indistinct|indiscern|ambig|identical");
        mentions(advice, "distinct|unique|different|own|separate|one (?:value|code) per");
    }

    static void repeatedLabel(String advice) {
        mentions(advice, "display|show|appear|see|list|offer|present|repeat");
        mentions(advice, "repeat|twice|more|multiple|several|times|duplicate|again|extra|redundan");
        mentions(advice, "remov|delet|drop|keep|eliminat|dedup|leav|discard|retain");
    }

    static void later(Lines lines, String element, String relevance, String questions) {
        lines.expect("  " + element + ": decided by an answer that is given after it",
                "    relevance: " + relevance, "    depends on: " + questions);
        String advice = guidance(lines);
        mentions(advice, "before|yet|unknown|too (?:early|late)|blank|empty|unanswered|"
                + "unavailable|not (?:already )?(?:known|given|available|answered|filled)|skip|pass");
        mentions(advice, "mov|put|plac|reorder|ask|position|shift|display|show");
        mentions(advice, "after|below|later|follow");
    }

    static String single(Lines lines, String element, String relevance, String questions,
                         String... replacements) {
        lines.expect("  " + element + ": compares a select_multiple question with one value",
                "    relevance: " + relevance, "    depends on: " + questions);
        for (String change : replacements) lines.expect("    instead of " + change);
        String advice = guidance(lines);
        mentions(advice, "another|other|more|too|also|additional|extra|several|multiple|"
                + "second|alongside|together|else|only|alone");
        mentions(advice, "want|intend|intention|mean|deliberate|purpose|desir|aim|goal|"
                + "correct|right|fine|ok\\b|keep|acceptable|expect|need");
        return advice;
    }
}
