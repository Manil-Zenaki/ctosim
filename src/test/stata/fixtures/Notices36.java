import java.nio.file.*;
import java.util.*;
import static java.nio.charset.StandardCharsets.UTF_8;

// Extend the saved report only. Neither section has a CLI summary.
public final class Notices36 {
    private static void insert(List<String> report, boolean back, int blanks, int filters) {
        String prefix = back ? "Back-check form: " : "";
        String stem = back ? "audit36_" : "survey36_";
        int at = 0;
        if (back) {
            while (!report.get(at).startsWith("Back-check:")) at++;
            at++;
        }
        // Between correction risks and constraints, or at the end of this form.
        while (true) {
            String s = report.get(at);
            if (s.startsWith(prefix + "Unsatisfied constraints:") ||
                s.startsWith(prefix + "Repaired blocks:") ||
                s.startsWith("Back-check:") || s.equals("Files:")) break;
            at++;
        }
        List<String> block = new ArrayList<>();
        if (blanks > 0) block.add(prefix + "WHAT ALWAYS STAYS BLANK: " + blanks);
        for (int i = 0; i < blanks; i++) {
            // Two entries for one field. Two expressions in the second entry.
            String row = "  " + stem + "date" + (i / 2) + ", row " + (401 + i / 2) + ": ";
            if (i % 2 == 0) {
                block.add(row + "never displayed, so the enumerator never answers it");
                block.add("    appearance: background");
                block.add("    to correct: Remove the background appearance.");
            } else {
                block.add(row + "refers to one instance with brackets, which gives a blank");
                block.add("    relevance: ${" + stem + "age}[2] > 0");
                block.add("    constraint: . >= ${" + stem + "birth}[position]");
                block.add("    to correct: Use indexed-repeat() instead of brackets.");
            }
        }
        if (filters > 0) block.add(prefix + "CHOICE FILTERS ON AN UNKNOWN COLUMN: " + filters);
        for (int i = 0; i < filters; i++) {
            block.add("  " + stem + "fruit" + i + ", row " + (501 + i)
                    + ": value, region36 cannot be used in a filter and is always blank");
            block.add("    choice filter: value != ${" + stem + "crop} and region36 != 'north'");
            block.add("    to correct: Copy the values into a new column and filter on it.");
        }
        report.addAll(at, block);
    }

    public static void main(String[] args) throws Exception {
        Follow33.main(args);
        List<String> options = Arrays.asList(args);
        int output = options.indexOf("-o");
        if (output < 0) output = options.indexOf("--output");
        Path path = Paths.get(options.get(output + 1)).resolve("run-report.txt");
        List<String> report = Files.readAllLines(path, UTF_8);
        Path cases = Paths.get(System.getenv("CTOSIM_TEST_WORK"), "notices36.txt");
        try (Scanner sizes = new Scanner(cases, "UTF-8")) {
            insert(report, false, sizes.nextInt(), sizes.nextInt());
            if (options.contains("--backcheck")) insert(report, true, sizes.nextInt(), sizes.nextInt());
        }
        Files.write(path, report, UTF_8);
    }
}
