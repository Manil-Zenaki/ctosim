import java.nio.file.*;
import java.util.*;
import static java.nio.charset.StandardCharsets.UTF_8;

// Spec 10 Amendment 19. Only run-report.txt carries these entries.
public final class Never37 {
    private static void insert(List<String> lines, boolean back, int count) {
        if (count == 0) return;
        String prefix = back ? "Back-check form: " : "";
        String stem = back ? "audit37_" : "survey37_";
        int at = 0;
        if (back) {
            while (!lines.get(at).startsWith("Back-check:")) at++;
            at++;
        }
        // This repeat can also occur in the preceding correction section.
        boolean overlap = false;
        while (true) {
            String line = lines.get(at);
            if (line.startsWith(prefix + "ANSWERS THAT DO NOT FOLLOW")) overlap = true;
            if (line.startsWith(prefix + "WHAT ALWAYS STAYS BLANK:") ||
                line.startsWith(prefix + "CHOICE FILTERS ON AN UNKNOWN COLUMN:") ||
                line.startsWith(prefix + "Unsatisfied constraints:") ||
                line.startsWith(prefix + "Repaired blocks:") ||
                line.startsWith("Back-check:") || line.equals("Files:")) break;
            at++;
        }

        List<String> block = new ArrayList<>();
        block.add(prefix + "REPEAT INSTANCES THAT MAY NEVER BE ASKED: " + count);
        for (int i = 0; i < count; i++) {
            boolean shared = overlap && i == 0;
            String name = shared ? (back ? "audit33_1" : "survey33_1") : stem + i;
            int row = shared ? 301 : 601 + i;
            block.add("  " + name + ", row " + row + ": the instances after a hidden one are never asked");
            block.add("    relevance: index() != ${" + stem + "skip" + i + "}");
            block.add("    protection, inside the repeat: a group around all its questions with this relevance");
            block.add("    to correct: Remember that count() also counts hidden instances of " + name + ".");
        }
        lines.addAll(at, block);
    }

    public static void main(String[] args) throws Exception {
        Notices36.main(args);
        List<String> options = Arrays.asList(args);
        int index = options.indexOf("-o");
        if (index < 0) index = options.indexOf("--output");
        Path path = Paths.get(options.get(index + 1)).resolve("run-report.txt");
        List<String> lines = Files.readAllLines(path, UTF_8);
        Path cases = Paths.get(System.getenv("CTOSIM_TEST_WORK"), "never37.txt");
        try (Scanner input = new Scanner(cases, "UTF-8")) {
            insert(lines, false, input.nextInt());
            if (options.contains("--backcheck")) insert(lines, true, input.nextInt());
        }
        Files.write(path, lines, UTF_8);
    }
}
