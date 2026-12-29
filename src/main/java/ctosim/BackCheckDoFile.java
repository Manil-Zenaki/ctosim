package ctosim;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The Stata do-file that compares a survey with its back-check (spec 10, Amendment 8). */
final class BackCheckDoFile {

    /** The do-file, or null with the reason why there is none. */
    record Script(String text, String missing) { }

    /** ipabcstats adds a prefix to the names of the variables it compares. */
    private static final int LONGEST_COMPARED = 29;
    private static final int LONGEST = 32;
    private static final Pattern NAME = Pattern.compile("[a-z_][a-z0-9_]*");
    private static final Pattern RESERVED = Pattern.compile(
            "_all|_b|byte|_coef|_cons|double|float|if|in|int|long|_n|_pi|_pred|_rc|_skip|str[0-9]+|strl|using|with|_bc.*");

    private BackCheckDoFile() {
    }

    /** One compared column: its name in Stata, the survey's, and the type of its question. */
    private record Compared(String name, String mainName, int type) { }

    static Script of(BackCheck check, SimulationConfig config, FieldCatalog mainCatalog, FieldCatalog catalog,
                     String mainFile, String file, List<String> mainHeader, List<String> header) {
        if (config.id().isEmpty()) {
            return missing("the configuration has no survey id (id)");
        }
        String id = check.idQuestion();
        if (id == null) {
            return missing("no question of the back-check corresponds to the survey id '" + config.id().get() + "'");
        }
        Map<String, String> mainNames = imported(mainHeader);
        Map<String, String> names = imported(header);
        String mainId = mainNames.get(config.id().get());
        String stataId = names.get(id);
        if (mainId == null || stataId == null) {
            return missing("Stata cannot import the survey id '" + (mainId == null ? config.id().get() : id)
                    + "' under its own name, or it is in a repeat");
        }
        String agent = person(mainCatalog, mainNames, config.enumeratorQuestion().orElse(null));
        String checker = person(catalog, names,
                config.backCheck().orElse(BackCheckPlan.defaults()).backchecker().orElse(null));
        if (agent == null) {
            return missing("the survey's form has no username field; name in enumeratorQuestion, in the configuration,"
                    + " the question outside repeats that holds the enumerator");
        }
        if (checker == null) {
            return missing("the back-check's form has no username field; name in backcheck.backchecker, in the"
                    + " configuration, the question outside repeats that holds the back-checker");
        }

        List<Compared> compared = new ArrayList<>();
        List<String> leftOut = new ArrayList<>();
        for (BackCheck.Link link : check.compared()) {
            String question = link.shared().question();
            Pattern columns = Pattern.compile(Pattern.quote(question) + "((?:_\\d+){" + link.depth() + "})");
            for (String column : header) {
                Matcher m = columns.matcher(column);
                if (!m.matches()) {
                    continue;
                }
                List<Integer> positions = new ArrayList<>();
                for (String p : m.group(1).split("_")) {
                    if (!p.isEmpty()) {
                        positions.add(Integer.valueOf(p));
                    }
                }
                String mainColumn = BackCheck.column(link.shared().mainQuestion(), link.mainPositions(positions));
                if (!mainHeader.contains(mainColumn)) {
                    continue; // an instance that only the back-check has
                }
                String name = names.get(column);
                String mainName = mainNames.get(mainColumn);
                if (name == null || mainName == null) {
                    leftOut.add((name == null ? column : mainColumn) + ": Stata cannot import it under its own name");
                } else if (name.length() > LONGEST_COMPARED) {
                    leftOut.add(column + ": more than " + LONGEST_COMPARED + " characters");
                } else {
                    compared.add(new Compared(name, mainName, link.shared().type()));
                }
            }
        }
        if (compared.isEmpty()) {
            return missing("there is nothing to compare: no question that both files have");
        }
        return new Script(text(compared, leftOut, mainId, stataId, agent, checker, mainFile, file), null);
    }

    private static Script missing(String why) {
        return new Script(null, why);
    }

    /** The columns Stata imports under their own name in lower case, with that name. */
    private static Map<String, String> imported(List<String> header) {
        Map<String, Integer> count = new HashMap<>();
        header.forEach(c -> count.merge(c.toLowerCase(Locale.ROOT), 1, Integer::sum));
        Map<String, String> names = new HashMap<>();
        for (String column : header) {
            String name = column.toLowerCase(Locale.ROOT);
            if (count.get(name) == 1 && name.length() <= LONGEST && NAME.matcher(name).matches()
                    && !RESERVED.matcher(name).matches()) {
                names.put(column, name);
            }
        }
        return names;
    }

    /** The column that tells who filled the form: its username field, else {@code question} (Amendment 9). */
    private static String person(FieldCatalog catalog, Map<String, String> names, String question) {
        for (FieldInfo field : catalog.fields()) {
            if (field.type().trim().equalsIgnoreCase("username") && names.containsKey(field.name())) {
                return names.get(field.name());
            }
        }
        boolean asked = catalog.fields().stream().anyMatch(f -> f.name().equals(question));
        return asked ? names.get(question) : null; // not a column made from another question, such as cost_1
    }

    private static String text(List<Compared> compared, List<String> leftOut, String mainId, String id,
                               String agent, String checker, String mainFile, String file) {
        List<String> lines = new ArrayList<>(List.of(
                "* Compares the simulated survey with its simulated back-check.",
                "* Written by ctosim. Run it from its own directory. It needs IPA's command:",
                "*   https://github.com/PovertyAction/ipabcstats",
                "* differences.csv lists every difference and its reason."));
        if (!leftOut.isEmpty()) {
            lines.add("* Not compared:");
            leftOut.forEach(s -> lines.add("*   " + s));
        }
        lines.addAll(List.of(
                "",
                "version 16",
                "preserve",
                "capture which ipabcstats",
                "if _rc {",
                "    display as error \"IPA's command for back-checks is not installed; see the top of this do-file\"",
                "    exit 199",
                "}",
                "tempfile survey backcheck",
                "",
                "* The survey, with the names of the back-check's questions"));
        lines.add(importing("../" + mainFile));

        // The first question that takes a survey's variable renames it; any other gets a copy.
        Map<String, String> renamed = new LinkedHashMap<>();
        List<String> copies = new ArrayList<>();
        renamed.put(mainId, id);
        for (Compared c : compared) {
            String first = renamed.putIfAbsent(c.mainName(), c.name());
            if (first != null) {
                copies.add("clonevar " + c.name() + " = " + first);
            }
        }
        lines.add("encode " + agent + ", generate(ctosim_enumerator)");
        lines.add("generate double ctosim_surveydate = clock(submissiondate, \"MDYhms\")");
        lines.add("format ctosim_surveydate %tc");
        lines.add("generate long ctosim_row = _n");
        lines.add("keep ctosim_*" + wrapped(new ArrayList<>(renamed.keySet())));
        List<String> old = new ArrayList<>();
        List<String> now = new ArrayList<>();
        renamed.forEach((from, to) -> {
            if (!from.equals(to)) {
                old.add(from);
                now.add(to);
            }
        });
        if (now.stream().noneMatch(renamed::containsKey)) {
            for (int i = 0; i < old.size(); i++) {
                lines.add("rename " + old.get(i) + " " + now.get(i));
            }
        } else { // a new name is also an old one: all at once
            lines.add("rename (" + wrapped(old).strip() + ") ///\n    (" + wrapped(now).strip() + ")");
        }
        lines.addAll(copies);
        lines.addAll(List.of(
                "drop if missing(" + id + ")",
                "* the first interview of each household",
                "bysort " + id + " (ctosim_row): keep if _n == 1",
                "drop ctosim_row",
                "save \"`survey'\"",
                "",
                "* The back-check"));
        lines.add(importing(file));
        lines.add("encode " + checker + ", generate(ctosim_backchecker)");
        lines.add("generate double ctosim_bcdate = clock(submissiondate, \"MDYhms\")");
        lines.add("format ctosim_bcdate %tc");
        Set<String> kept = new HashSet<>();
        List<String> own = new ArrayList<>();
        own.add(id);
        kept.add(id);
        compared.stream().map(Compared::name).filter(kept::add).forEach(own::add);
        lines.add("keep ctosim_*" + wrapped(own));
        lines.addAll(List.of("drop if missing(" + id + ")", "save \"`backcheck'\"", ""));

        StringBuilder call = new StringBuilder("ipabcstats, surveydata(\"`survey'\") bcdata(\"`backcheck'\") id(" + id + ")");
        call.append(" ///\n    enumerator(ctosim_enumerator) backchecker(ctosim_backchecker)");
        call.append(" ///\n    surveydate(ctosim_surveydate) bcdate(ctosim_bcdate)");
        for (int type = 1; type <= 3; type++) {
            int t = type;
            List<String> variables = compared.stream().filter(c -> c.type() == t).map(Compared::name).toList();
            if (!variables.isEmpty()) {
                call.append(" ///\n    t").append(t).append("vars(").append(wrapped(variables).strip()).append(")");
            }
        }
        call.append(" ///\n    excludemissing filename(\"ipabcstats.xlsx\") replace");
        lines.add(call.toString());
        return String.join("\n", lines) + "\n";
    }

    private static String importing(String file) {
        return "import delimited using \"" + file.replace("`", "\\`").replace("$", "\\$")
                + "\", varnames(1) stringcols(_all) encoding(\"utf-8\") bindquotes(strict) clear";
    }

    /** The names, each preceded by a space, on lines of a readable length. */
    private static String wrapped(List<String> names) {
        StringBuilder out = new StringBuilder();
        int length = 40;
        for (String name : names) {
            if (length + name.length() > 100) {
                out.append(" ///\n       ");
                length = 8;
            }
            out.append(' ').append(name);
            length += name.length() + 1;
        }
        return out.toString();
    }
}
