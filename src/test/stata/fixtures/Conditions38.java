import java.nio.file.*;
import java.util.*;
import static java.nio.charset.StandardCharsets.UTF_8;

// Spec 10 Amendment 21. Only the saved report changes, never the CLI summary.
public final class Conditions38 {
    private static final String[] TITLES = {
        "QUESTIONS THAT CAN NEVER BE DISPLAYED",
        "CHOICES THAT SHARE A VALUE",
        "RELEVANCES THAT DEPEND ON A LATER QUESTION",
        "CONDITIONS THAT EXPECT A SINGLE TICKED CHOICE"
    };

    // Several detail lines per entry, including two decisions or comparisons.
    private static void entry(List<String> lines, String stem, int kind, int i) {
        String field = stem + "item" + kind + "_" + i;
        String row = "  " + field + ", row " + (701 + 50 * kind + i) + ": ";
        String a = stem + "crop", b = stem + "fruit";
        switch (kind) {
        case 0:
            lines.add(row + "its relevance is never true");
            lines.add("    relevance: ${" + a + "} = 17 or ${" + a + "} = 19");
            for (int value : new int[] {17, 19})
                lines.add("    no choice " + value + " in " + a + ", row 42: its choices are 7, 8, 9");
            lines.add("    to correct: Correct the values in the relevance of " + field + " or add the choices.");
            break;
        case 1:
            lines.add("  " + stem + "list" + i + ", used by " + field + ", row " + (751 + i)
                    + "; " + field + "_other, row " + (781 + i));
            lines.add("    value 13: Café | Thé");
            lines.add("    value 14: Lait (3 times)");
            lines.add("    to correct: In " + field + " the data cannot distinguish the first two answers."
                    + " Give each choice its own value and remove the extra rows displayed for Lait.");
            break;
        case 2:
            lines.add(row + "decided by an answer that is given after it");
            lines.add("    relevance: ${" + stem + "adult} = 1 and ${" + stem + "age} > 21");
            lines.add("    depends on: " + stem + "adult, row 951; " + stem + "age, row 952");
            lines.add("    to correct: " + field + " is passed before the answers are known. Move it after both questions.");
            break;
        case 3:
            lines.add(row + "compares a select_multiple question with one value");
            lines.add("    relevance: ${" + a + "} = 8 and ${" + b + "} != 7");
            lines.add("    depends on: " + a + ", row 42; " + b + ", row 43");
            lines.add("    instead of ${" + a + "} = 8: selected(${" + a + "}, '8')");
            lines.add("    instead of ${" + b + "} != 7: not(selected(${" + b + "}, '7'))");
            lines.add("    to correct: With another tick the first comparison in " + field
                    + " is false and the second true. Keep them if intended.");
            break;
        }
    }

    private static void insert(List<String> report, Scanner counts, boolean back) {
        String prefix = back ? "Back-check form: " : "";
        int at = 0;
        if (back) {
            while (!report.get(at).startsWith("Back-check:")) at++;
            at++;
        }
        // After unknown filters, before the next problem or the end of this form.
        for (;; at++) {
            String s = report.get(at);
            if (s.startsWith(prefix + "Unsatisfied constraints:") || s.startsWith(prefix + "Repaired blocks:")
                    || s.startsWith("Back-check:") || s.equals("Files:")) break;
        }
        List<String> block = new ArrayList<>();
        for (int k = 0; k < TITLES.length; k++) {
            int count = counts.nextInt();
            if (count == 0) continue;
            block.add(prefix + TITLES[k] + ": " + count);
            for (int i = 0; i < count; i++) entry(block, back ? "audit38_" : "survey38_", k, i);
        }
        report.addAll(at, block);
    }

    public static void main(String[] args) throws Exception {
        Never37.main(args);
        List<String> options = Arrays.asList(args);
        int output = options.indexOf("-o");
        if (output < 0) output = options.indexOf("--output");
        Path path = Paths.get(options.get(output + 1)).resolve("run-report.txt");
        List<String> report = Files.readAllLines(path, UTF_8);
        Path input = Paths.get(System.getenv("CTOSIM_TEST_WORK"), "conditions38.txt");
        try (Scanner counts = new Scanner(input, "UTF-8")) {
            insert(report, counts, false);
            if (options.contains("--backcheck")) insert(report, counts, true);
        }
        Files.write(path, report, UTF_8);
    }
}
