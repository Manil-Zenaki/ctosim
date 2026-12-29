import java.nio.file.*;
import java.util.*;
import static java.nio.charset.StandardCharsets.UTF_8;

// Spec 10 report fixture. Each form has independently selectable section sizes.
// Problems_WIDE.csv also works with the two Amendment 6 import templates.
public final class Problems30 {
    private static final String EMPTY = "QUESTIONS WITHOUT ANY CHOICE";
    private static final String LOST = "ANSWERS ERASED BY THE FORM";
    private static final String[] TITLES = {
        "FORM ERRORS (an enumerator would be blocked)", EMPTY, LOST,
        "Unsatisfied constraints", "Repaired blocks"
    };
    private static final StringBuilder report = new StringBuilder();
    private static final Deque<String> summaries = new ArrayDeque<>();

    private static void line(String s) { report.append(s).append('\n'); }

    private static void sections(boolean bc, Scanner sizes) {
        int n = bc ? 7 : 25;
        String prefix = bc ? "Back-check form: " : "";
        String suffix = bc ? "_bc" : "_main";
        String[] fields = {"amount", "village", "crop", "age", "check"};
        for (int kind = 0; kind < TITLES.length; kind++) {
            int count = sizes.nextInt();
            if (count == 0) continue;
            line(prefix + TITLES[kind] + ": " + count);
            List<String> names = new ArrayList<>();
            for (int i = 1; i <= count; i++) {
                String field = fields[kind] + suffix + i;
                names.add(field);
                String entry = "  " + field + ", row " + ((bc ? 100 : 10) + kind * 20 + i);
                String hits = "    submissions (3 of " + n + "): 1, 3, 5";
                switch (kind) {
                case 0:
                    line(entry + ": invalid expression");
                    line(hits);
                    if (i == 2) {
                        line("    repeat count: ${members} + 1");
                        break;
                    }
                    line("    calculation: 9 div ${size" + suffix + i + "}");
                    line("    relevance: ${active} = 1");
                    line("    constraint: . > 0");
                    line("    required: ${active} = 2");
                    line("    read only: ${closed} = 1");
                    line("    choice filter: district = ${area}");
                    break;
                case 1:
                    line(entry + (i == 1 ? ": not required, left blank" :
                            ": required, an enumerator would be blocked"));
                    if (!bc && i == 1) {
                        line("    submissions (21 of 25): 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, ...");
                    } else line(hits);
                    if (i > 1) {
                        line("    choice filter: zone = ${region" + suffix + i + "}");
                        line("    search: search('villages', 'matches', 'district', ${district})");
                        line("    in submission 1: region" + suffix + i + " = Béjaïa; district = (blank)");
                    }
                    break;
                case 2:
                    line(entry + ": maize is not always offered");
                    if (i >= 3) line("    erased in submissions (2 of " + n + "): 1, 2");
                    if (i != 2) line("    may be erased, depending on the order of calculations, in submissions (1 of " + n + "): 3");
                    if (i >= 2) line("    would be erased if the enumerator came back, in submissions (2 of " + n + "): 4, 6");
                    line("    choice filter: season = ${month" + suffix + i + "}");
                    line("    in submission " + (i == 1 ? 3 : i == 2 ? 4 : 1) +
                            ", answer maize rice: month" + suffix + i + " = 12");
                    if (i != 2) {
                        line("    choice maize: season = 8");
                        line("    choices read again by: label" + suffix + i + ", row 183; total, row 184");
                    }
                    break;
                case 3:
                    line(entry + ": . < ${limit" + suffix + i + "}");
                    line(hits);
                    line("    in submission 1: limit" + suffix + i + " = -1");
                    break;
                case 4:
                    line(entry);
                    line("    submissions (1 of " + n + "): 7");
                    line("    fix" + suffix + i + " changed in 1 submissions; in submission 7: 8 -> 9");
                    line("    constraint: ${fix" + suffix + i + "} = 9");
                    break;
                }
                line("    to correct: Check the XLSForm expression for " + field + ".");
            }
            if (bc) continue;
            if (kind == 0)
                summaries.add("FORM ERRORS: " + count + " errors would block an enumerator; see run-report.txt");
            if (kind == 1 || kind == 2)
                summaries.addLast(TITLES[kind] + ": " + count + " (" + String.join(", ", names) + "); see run-report.txt");
        }
    }

    private static void csv(Path dir, String title, int n) throws Exception {
        StringBuilder csv = new StringBuilder("id,answer\n");
        for (int i = 1; i <= n; i++) csv.append(i).append(",yes\n");
        Files.write(dir.resolve(title + "_WIDE.csv"), csv.toString().getBytes(UTF_8));
        Files.write(dir.resolve(title + ".csv"), csv.toString().getBytes(UTF_8));
    }

    public static void main(String[] args) throws Exception {
        List<String> options = Arrays.asList(args);
        boolean bc = options.contains("--backcheck");
        int index = options.indexOf("-o");
        if (index < 0) index = options.indexOf("--output");
        Path dir = Files.createDirectories(Paths.get(options.get(index + 1)));
        Path work = Paths.get(System.getenv("CTOSIM_TEST_WORK"));
        Scanner sizes = new Scanner(work.resolve("sizes.txt"), "UTF-8");
        int warnings = sizes.nextInt();
        System.out.println(warnings + " warnings; see run-report.txt");
        line("ctosim run report\nForm: Problems (survey30, version none)\nSource: survey26.xml");
        line("Configuration: defaults\nSeed: 73\nSubmissions: 25");
        line("Fieldwork: 2026-01-05T08:00:00 for 30 days, time zone UTC\nEnumerators: 5");
        csv(dir, "Problems", 25);
        sections(false, sizes);
        if (bc) {
            Path sub = Files.createDirectories(dir.resolve("backcheck"));
            csv(sub, "Repeat", 7);
            Files.write(sub.resolve("differences.csv"),
                "KEY,main_KEY,id,enumerator,backchecker,variable,main_variable,type,value,backcheck_value,reason\n".getBytes(UTF_8));
            line("Back-check: 7 of 25 interviews checked, Repeat (repeat30, version none)");
            line("  compared: 1 questions, 0 differences\n  type 1 (1): answer\n  type 2 (0)\n  type 3 (0)");
            line("  type 3 because not classified (0)\n  not compared (0)");
            line("  differences: 0 drawn, 0 from injected problems, 0 blank on one side, 0 other");
            int before = report.length();
            sections(true, sizes);
            if (report.length() > before)
                System.out.println("Back-check form: problems found; see run-report.txt");
        }
        sizes.close();
        line("Files:\n  Problems_WIDE.csv\n  Problems.csv");
        if (bc) line("  backcheck/Repeat_WIDE.csv\n  backcheck/Repeat.csv\n  backcheck/differences.csv");
        line("  run-report.txt\nWarnings: " + warnings);
        for (int i = 1; i <= warnings; i++)
            line("  " + (bc && i == warnings ? "back-check: " : "") + "FP30_warning_" + i + " check the input");
        Files.write(dir.resolve("run-report.txt"), report.toString().getBytes(UTF_8));
        if (!summaries.isEmpty() && summaries.getFirst().startsWith("FORM ERRORS:"))
            summaries.addLast(summaries.removeFirst());
        summaries.forEach(System.out::println);
    }
}
