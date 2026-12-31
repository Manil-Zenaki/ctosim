import java.nio.file.*;
import java.util.*;
import static java.nio.charset.StandardCharsets.UTF_8;

// Spec 10 Amendment 14 adds no stdout summary. Only the saved report changes.
public final class Follow33 {
    private static void insert(List<String> lines, boolean back, String entries) {
        if (entries.equals("0")) return;
        String prefix = back ? "Back-check form: " : "";
        String stem = back ? "audit33" : "survey33";
        int at = 0;
        if (back) {
            while (!lines.get(at).startsWith("Back-check:")) at++;
            at++;
        }
        // After blocking notes, before constraints, repairs or the next form.
        while (true) {
            String line = lines.get(at);
            if (line.startsWith(prefix + "Unsatisfied constraints:") ||
                line.startsWith(prefix + "Repaired blocks:") ||
                line.startsWith("Back-check:") || line.equals("Files:")) break;
            at++;
        }

        List<String> block = new ArrayList<>();
        block.add(prefix + "ANSWERS THAT DO NOT FOLLOW A CORRECTION: " + entries.length());
        for (int i = 0; i < entries.length(); i++) {
            String name = stem + "_" + (i + 1);
            String row = "  " + name + ", row " + (301 + i) + ": ";
            String count = "${" + stem + "_n}";
            String deps = "    depends on: " + stem + "_n, row 280";
            if (entries.charAt(i) == 'q') {
                block.add(row + "filled in once from other answers, and can be changed");
                block.add("    calculation: " + count + " + ${" + stem + "_extra}");
                block.add(deps + "; " + stem + "_extra, row 281");
                block.add("    protection, read only: yes");
                block.add("    to correct: Make " + name + " read only.");
            } else {
                block.add(row + "its extra instances stay when the count goes down");
                block.add("    repeat count: " + count);
                block.add(deps);
                block.add("    protection, inside the repeat: a group around all its questions with relevance index() <= "
                        + count + " (not yet tried on SurveyCTO)");
                block.add("    to correct: Put the questions in " + name + " inside a relevant group.");
            }
        }
        lines.addAll(at, block);
    }

    public static void main(String[] args) throws Exception {
        Notes32.main(args);
        List<String> options = Arrays.asList(args);
        int output = options.indexOf("-o");
        if (output < 0) output = options.indexOf("--output");
        Path path = Paths.get(options.get(output + 1)).resolve("run-report.txt");
        Path work = Paths.get(System.getenv("CTOSIM_TEST_WORK"));
        List<String> cases = Files.readAllLines(work.resolve("follow33.txt"), UTF_8);
        List<String> lines = Files.readAllLines(path, UTF_8);
        insert(lines, false, cases.get(0));
        if (options.contains("--backcheck")) insert(lines, true, cases.get(1));
        Files.write(path, lines, UTF_8);
    }
}
