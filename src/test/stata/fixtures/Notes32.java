import java.io.*;
import java.nio.file.*;
import java.util.*;
import static java.nio.charset.StandardCharsets.UTF_8;

// Add spec 10 Amendment 13 sections to the existing form-problem reports.
public final class Notes32 {
    private static final String TITLE = "NOTES THAT BLOCK THE FORM: ";
    private static final String BC = "Back-check form: ";

    private static List<String> insert(List<String> report, boolean bc, int count) {
        List<String> names = new ArrayList<>();
        if (count == 0) return names;
        String prefix = bc ? BC : "";
        int pos = 0;
        if (bc) {
            while (!report.get(pos).startsWith("Back-check:")) pos++;
            pos++;
        }
        while (true) {
            String line = report.get(pos);
            if (line.startsWith(prefix + "Unsatisfied constraints:") ||
                line.startsWith(prefix + "Repaired blocks:") ||
                line.startsWith("Back-check:") || line.equals("Files:")) break;
            pos++;
        }
        List<String> block = new ArrayList<>();
        block.add(prefix + TITLE + count);
        for (int i = 1; i <= count; i++) {
            String name = (bc ? "verify" : "alert") + i;
            names.add(name);
            String row = i == 2 ? "" : ", row " + (200 + i);
            block.add("  " + name + row + ": required and still shown at the end, the form cannot be finalised");
            if (!bc && i == 1)
                block.add("    submissions (21 of 25): 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, ...");
            else
                block.add(bc ? "    submissions (2 of 7): 1, 6" : "    submissions (1 of 25): 1");
            if (i == 1) {
                block.add("    relevance: ${town} = 'Béjaïa' and ${code} = ''");
                block.add("    in submission 1: town = Béjaïa; code = (blank)");
            }
            if (i == 3) block.add("    relevance: 1 = 1");
            block.add("    to correct: Check when " + name + " is required in the XLSForm.");
        }
        report.addAll(pos, block);
        return names;
    }

    // The exportnotes cases have one ordinary note and at most one blocking note.
    private static void exported(Path dir, List<String> report, int survey) throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add("Notes: " + (survey + 1));
        lines.add("  notice, row 190");
        lines.add("    interview: shown in 1 of 25 submissions: 23");
        lines.add("    final form: shown in 1 of 25 submissions: 23");
        if (survey == 1) {
            lines.add("  alert1, row 201");
            String hits = " shown in 21 of 25 submissions: 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, ...";
            lines.add("    interview:" + hits);
            lines.add("    final form:" + hits);
        }
        report.addAll(report.indexOf("Files:"), lines);
        for (String csv : Arrays.asList("Problems_WIDE.csv", "Problems.csv")) {
            Path path = dir.resolve(csv);
            List<String> rows = Files.readAllLines(path, UTF_8);
            rows.set(0, rows.get(0) + ",notice__shown,notice__final" +
                     (survey == 1 ? ",alert1__shown,alert1__final" : ""));
            for (int i = 1; i < rows.size(); i++)
                rows.set(i, rows.get(i) + (i == 23 ? ",1,1" : ",0,0") +
                         (survey == 0 ? "" : i <= 21 ? ",1,1" : ",0,0"));
            Files.write(path, rows, UTF_8);
        }
    }

    public static void main(String[] args) throws Exception {
        List<String> options = Arrays.asList(args);
        int index = options.indexOf("-o");
        if (index < 0) index = options.indexOf("--output");
        Path dir = Paths.get(options.get(index + 1));
        Path work = Paths.get(System.getenv("CTOSIM_TEST_WORK"));
        int survey, back;
        try (Scanner input = new Scanner(work.resolve("notes32.txt"), "UTF-8")) {
            survey = input.nextInt();
            back = input.nextInt();
        }

        PrintStream out = System.out;
        ByteArrayOutputStream messages = new ByteArrayOutputStream();
        try (PrintStream capture = new PrintStream(messages, true, "UTF-8")) {
            System.setOut(capture);
            Problems30.main(args);
        } finally {
            System.setOut(out);
        }
        Path path = dir.resolve("run-report.txt");
        List<String> report = Files.readAllLines(path, UTF_8);
        List<String> names = insert(report, false, survey);
        if (options.contains("--backcheck")) insert(report, true, back);
        if (options.contains("--export-notes")) exported(dir, report, survey);
        Files.write(path, report, UTF_8);

        // CLI summaries are separate from the full sections the command must show.
        List<String> stdout = new ArrayList<>(Arrays.asList(messages.toString("UTF-8").split("\\r?\\n")));
        if (back > 0 && stdout.stream().noneMatch(s -> s.startsWith(BC)))
            stdout.add(1, BC + "problems found; see run-report.txt");
        if (survey > 0) {
            int end = stdout.size();
            if (stdout.get(end - 1).startsWith("FORM ERRORS:")) end--;
            stdout.add(end, TITLE + survey + " (" + String.join(", ", names) + "); see run-report.txt");
        }
        stdout.forEach(out::println);
    }
}
