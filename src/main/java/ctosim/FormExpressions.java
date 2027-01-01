package ctosim;

import static ctosim.FormLoader.XFORMS_NS;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.javarosa.core.model.instance.TreeReference;
import org.javarosa.xpath.XPathParseTool;
import org.javarosa.xpath.expr.XPathBinaryOpExpr;
import org.javarosa.xpath.expr.XPathBoolExpr;
import org.javarosa.xpath.expr.XPathCmpExpr;
import org.javarosa.xpath.expr.XPathExpression;
import org.javarosa.xpath.expr.XPathFuncExpr;
import org.javarosa.xpath.expr.XPathPathExpr;
import org.javarosa.xpath.expr.XPathUnaryOpExpr;
import org.javarosa.xpath.parser.XPathSyntaxException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/**
 * The form's expressions as its author wrote them in the XLSForm, for the reports (spec 07,
 * Amendments 17 and 18; spec 10, Amendment 10). They come from the form as loaded, not from the copy
 * that is adapted to the engine.
 */
final class FormExpressions {

    /** What decides the choices of a select question; an empty text for what it has not. */
    record Choices(String filter, String filterXPath, String search, List<String> searchArguments,
                   List<String> readers, boolean several, List<String> listed) {

        /** Whether the filter calls random(): what it offers cannot be known without another draw. */
        boolean random() {
            return RANDOM.matcher(maskLiterals(filterXPath)).find();
        }

        /** Whether the filter can offer something else although no answer changed (spec 07, Amendment 28). */
        boolean moving() {
            return MOVING.matcher(maskLiterals(filterXPath)).find();
        }
    }

    private static final Pattern FIELD = Pattern.compile(
            "(?:current\\(\\)/)?(?:\\.\\./)+(?:[\\p{L}\\p{N}_.\\-]+/)*([\\p{L}_][\\p{L}\\p{N}_.\\-]*)");
    private static final Pattern RANDOM = Pattern.compile("(?<![\\p{L}\\p{N}_.\\-:])random\\s*\\(");
    private static final Pattern MOVING = Pattern.compile("(?<![\\p{L}\\p{N}_.\\-:])(now|today|duration|random|uuid)\\s*\\(");
    private static final Pattern SINGLE = Pattern.compile("\\$\\{[^{}]+}|-?\\d+(\\.\\d+)?|'[^']*'|\"[^\"]*\"");
    private static final Pattern POSITION = Pattern.compile("(?<![\\p{L}\\p{N}_.\\-:])(index|position)\\s*\\(");
    /** A path followed by brackets that hold only a whole number or only a name. */
    private static final Pattern BRACKETS = Pattern.compile("(?<![\\p{L}\\p{N}_.\\-/)\\]])((?:current\\(\\)/)?(?:(?:\\.\\./)+|/)"
            + "[\\p{L}\\p{N}_.\\-]+(?:/[\\p{L}\\p{N}_.\\-]+)*)\\s*\\[\\s*(?:\\d+|[\\p{L}_][\\p{L}\\p{N}_.\\-]*)\\s*]");
    /** A name that a filter uses as a column: neither a step of a path nor a function. */
    private static final Pattern COLUMN = Pattern.compile("(?<![\\p{L}\\p{N}_.\\-:/$])[\\p{L}_][\\p{L}\\p{N}_.\\-:]*+(?!\\s*[(/])");
    static final Pattern LIST = Pattern.compile("^\\s*(?:randomize\\s*\\(\\s*)?instance\\(\\s*['\"]([^'\"]+)['\"]\\s*\\)");
    private static final Pattern SELECTED_AT = Pattern.compile("(?<![\\p{L}\\p{N}_.\\-:])selected-at\\s*\\(");
    private static final Pattern CHOICE_NAME = Pattern.compile("jr:choice-name\\s*\\(");

    private final String root;
    private final Map<String, Map<String, String>> binds = new HashMap<>();
    private final Map<String, String> types = new HashMap<>();
    private final Map<String, String> repeatCounts = new HashMap<>();
    private final Map<String, Choices> choices = new LinkedHashMap<>();
    /** The columns that a question's filter uses and its list has not, in the filter's order (spec 10, A17). */
    private final Map<String, List<String>> unknownColumns = new HashMap<>();

    /** The place of each element of the form, by path. */
    private final Map<String, Integer> places = new HashMap<>();
    /** The questions that the enumerator can answer: displayed, and not always read only. */
    private final Set<String> answerable = new HashSet<>();
    /** The appearance of the questions that are never displayed (spec 07, Amendment 26). */
    private final Map<String, String> undisplayed = new HashMap<>();
    /** The paths that are not in the survey sheet: the converter puts the counts of repeats there. */
    private final Set<String> generated = new HashSet<>();
    private final Set<String> repeats = new HashSet<>();
    private final FormConditions conditions;

    /**
     * A field that is always blank: never displayed, with that {@code appearance}, or whose
     * {@code expressions}, by name, take one instance with brackets (spec 10, Amendment 16).
     */
    record Blank(String path, String appearance, Map<String, String> expressions) { }

    /**
     * A question filled in once by a calculation, or a repeat whose count can go down: neither follows
     * when the enumerator changes {@code dependsOn} (spec 10, Amendment 14).
     */
    record Risk(String path, boolean repeat, String expression, List<String> dependsOn) {

        /** The expression, ready to be compared with something. */
        String term() {
            return SINGLE.matcher(expression).matches() ? expression : "(" + expression + ")";
        }
    }

    /**
     * A repeat whose instances take another subject when a choice is unticked: the {@code uses}, each
     * the field at {@code path} with one of its expressions, by name (spec 10, Amendment 18).
     */
    record Moving(String path, List<Use> uses, List<String> dependsOn) {
        record Use(String name, String path, String expression) { }
    }

    /** A question whose choice filter uses {@code columns} that its list has not (spec 10, Amendment 17). */
    record UnknownColumns(String path, List<String> columns, String filter) { }

    FormExpressions(Document doc) {
        Element model = FormLoader.descendants(doc.getDocumentElement(), XFORMS_NS, "model").get(0);
        Element data = null;
        for (Element instance : FormLoader.descendants(model, XFORMS_NS, "instance")) {
            data = FormLoader.firstElement(instance);
            break;
        }
        root = data.getLocalName();
        number(data, "/" + root, places);

        Map<String, Set<String>> readers = new HashMap<>(); // question -> the paths of the fields that read its choices
        for (Element bind : FormLoader.descendants(doc.getDocumentElement(), XFORMS_NS, "bind")) {
            String path = bind.getAttribute("nodeset").strip();
            types.put(path, bind.getAttribute("type").strip());
            Map<String, String> expressions = new HashMap<>();
            for (String name : List.of("calculate", "relevant", "constraint", "required", "readonly")) {
                String text = bind.getAttribute(name);
                if (!text.isBlank()) {
                    expressions.put(name, text);
                    for (String question : name.equals("calculate") ? read(text, path) : List.<String>of()) {
                        readers.computeIfAbsent(question, k -> new LinkedHashSet<>()).add(path);
                    }
                }
            }
            String here = bind.getAttributeNS(FormLoader.CTOSIM_NS, FormLoader.CALCULATE_HERE);
            if (!here.isBlank()) {
                expressions.put(FormLoader.CALCULATE_HERE, here);
            }
            binds.put(path, expressions);
        }
        for (Element repeat : FormLoader.descendants(doc.getDocumentElement(), XFORMS_NS, "repeat")) {
            repeats.add(repeat.getAttribute("nodeset").strip());
            String count = repeat.getAttributeNS(EngineExpressions.JAVAROSA_NS, "count").strip();
            if (!count.isEmpty()) {
                String path = repeat.getAttribute("nodeset").strip();
                // The converter puts a count that is an expression in a field of its own.
                Map<String, String> helper = binds.getOrDefault(count, Map.of());
                if (count.equals(path + "_count") && helper.containsKey("calculate")) {
                    generated.add(count);
                    count = helper.get("calculate");
                }
                repeatCounts.put(path, count);
            }
        }
        for (String control : EngineExpressions.CONTROLS) {
            for (Element question : FormLoader.descendants(doc.getDocumentElement(), XFORMS_NS, control)) {
                String path = question.getAttribute("ref").strip();
                if (control.equals("input") && EngineExpressions.undisplayed(question, types.getOrDefault(path, ""))) {
                    undisplayed.put(path, question.getAttribute("appearance").strip());
                } else if (!binds.getOrDefault(path, Map.of()).getOrDefault("readonly", "").strip().equals("true()")) {
                    answerable.add(path);
                }
            }
        }
        for (String control : List.of("select1", "select")) {
            for (Element select : FormLoader.descendants(doc.getDocumentElement(), XFORMS_NS, control)) {
                String path = select.getAttribute("ref").strip();
                String filter = "";
                for (Element itemset : FormLoader.descendants(select, XFORMS_NS, "itemset")) {
                    filter = predicates(itemset.getAttribute("nodeset"));
                    List<String> columns = unknownColumns(itemset.getAttribute("nodeset"), filter, model);
                    if (!columns.isEmpty()) {
                        unknownColumns.put(path, columns);
                    }
                }
                String appearance = select.getAttribute("appearance");
                List<String> arguments = SearchChoices.searchArguments(appearance);
                List<String> names = new ArrayList<>(readers.getOrDefault(path, Set.of()));
                names.sort(java.util.Comparator.comparingInt(p -> places.getOrDefault(p, Integer.MAX_VALUE)));
                names.replaceAll(p -> p.substring(p.lastIndexOf('/') + 1));
                choices.put(path, new Choices(sheet(filter), filter,
                        arguments == null ? "" : sheet(call(appearance, "search")),
                        arguments == null ? List.of() : arguments, List.copyOf(names), control.equals("select"),
                        listed(select, model)));
            }
        }
        conditions = new FormConditions(doc, this);
    }

    /** The relevances and lists that do not do what they say (spec 10, Amendment 21). */
    FormConditions conditions() {
        return conditions;
    }

    /** Whether nothing of the element at {@code path} is displayed: a hidden question, or a calculated field. */
    boolean hidden(String path) {
        return undisplayed.containsKey(path) || binds.getOrDefault(path, Map.of()).containsKey(FormLoader.CALCULATE_HERE);
    }

    /** The relevance of the element at {@code path} as the form has it, or an empty text. */
    String relevance(String path) {
        return binds.getOrDefault(path, Map.of()).getOrDefault("relevant", "");
    }

    /** Whether the enumerator can answer the question at {@code path}. */
    boolean answerable(String path) {
        return answerable.contains(path);
    }

    boolean calculated(String path) {
        return !calculations(path).isEmpty();
    }

    /** The calculations of the field at {@code path}. */
    List<String> calculations(String path) {
        Map<String, String> bind = binds.getOrDefault(path, Map.of());
        return java.util.stream.Stream.of("calculate", FormLoader.CALCULATE_HERE).filter(bind::containsKey).map(bind::get).toList();
    }

    /** The questions and repeats that do not follow a correction, in form order. */
    List<Risk> risks() {
        List<Risk> risks = new ArrayList<>();
        for (String path : answerable) {
            String calculation = binds.getOrDefault(path, Map.of()).get("calculate");
            List<String> questions = calculation == null ? List.of() : questions(calculation, path);
            if (!questions.isEmpty()) {
                risks.add(new Risk(path, false, sheet(calculation).strip(), questions));
            }
        }
        repeatCounts.forEach((path, count) -> {
            List<String> questions = questions(count, path);
            if (!questions.isEmpty() && questions.stream().noneMatch(q -> q.startsWith(path + "/")) && !limited(path)) {
                risks.add(new Risk(path, true, sheet(count).strip(), questions));
            }
        });
        risks.sort(Comparator.comparingInt(r -> places.getOrDefault(r.path(), Integer.MAX_VALUE)));
        return risks;
    }

    /** The repeats whose instances follow the choices ticked in a question, in form order. */
    List<Moving> moving() {
        Map<String, List<Moving.Use>> uses = new LinkedHashMap<>();
        Map<String, Set<String>> sources = new HashMap<>();
        List<String> ordered = ordered(places.keySet());
        for (String path : ordered) {
            String repeat = repeats.stream().filter(r -> path.equals(r) || path.startsWith(r + "/"))
                    .max(Comparator.comparingInt(String::length)).orElse(null);
            if (repeat == null || generated.contains(path)) {
                continue;
            }
            written(path).forEach((name, expression) -> {
                Set<String> found = subjects(expression, path, repeat);
                if (!found.isEmpty()) {
                    uses.computeIfAbsent(repeat, k -> new ArrayList<>())
                            .add(new Moving.Use(name, path, sheet(expression).strip()));
                    sources.computeIfAbsent(repeat, k -> new HashSet<>()).addAll(found);
                }
            });
        }
        return ordered.stream()
                .filter(r -> uses.containsKey(r) && answerable.stream().anyMatch(q -> q.startsWith(r + "/")))
                .map(r -> new Moving(r, uses.get(r), ordered(sources.get(r)))).toList();
    }

    /** A repeat that may hide an instance before others, which are then never made (spec 10, Amendment 19). */
    record Hidden(String path, String relevance) { }

    /** The repeats with a count whose own relevance may hide an instance before others, in form order. */
    List<Hidden> hidden() {
        return ordered(repeatCounts.keySet()).stream()
                .filter(r -> binds.getOrDefault(r, Map.of()).containsKey("relevant")
                        && answerable.stream().anyMatch(q -> q.startsWith(r + "/")))
                .filter(r -> {
                    String relevance = binds.get(r).get("relevant");
                    try {
                        return !onlyLast(XPathParseTool.parseXPath(relevance), r);
                    } catch (XPathSyntaxException e) {
                        return POSITION.matcher(maskLiterals(relevance)).find();
                    }
                })
                .map(r -> new Hidden(r, sheet(binds.get(r).get("relevant")).strip())).toList();
    }

    /** Whether a relevance of {@code repeat} shows all the instances, none, or hides only the last ones. */
    private static boolean onlyLast(XPathExpression expression, String repeat) {
        if (!perInstance(expression, repeat)) {
            return true;
        }
        if (expression instanceof XPathBoolExpr and && and.op == XPathBoolExpr.AND) {
            return onlyLast(and.a, repeat) && onlyLast(and.b, repeat);
        }
        if (expression instanceof XPathCmpExpr compare) {
            boolean below = compare.op == XPathCmpExpr.LT || compare.op == XPathCmpExpr.LTE;
            return position(below ? compare.a : compare.b) && !perInstance(below ? compare.b : compare.a, repeat);
        }
        return false;
    }

    private static boolean position(XPathExpression expression) {
        return expression instanceof XPathFuncExpr call && Set.of("index", "position").contains(call.id.toString());
    }

    /** Whether {@code expression}, on the repeat itself, depends on the instance. */
    private static boolean perInstance(XPathExpression expression, String repeat) {
        if (position(expression)) {
            return true;
        }
        if (expression instanceof XPathBinaryOpExpr op) {
            return perInstance(op.a, repeat) || perInstance(op.b, repeat);
        }
        if (expression instanceof XPathUnaryOpExpr op) {
            return perInstance(op.a, repeat);
        }
        if (expression instanceof XPathFuncExpr call) {
            return Arrays.stream(call.args).anyMatch(a -> perInstance(a, repeat));
        }
        boolean[] found = {false};
        ChoiceWatch.visit(expression, ref -> found[0] |= ref.getInstanceName() == null
                && inside(ref, repeat));
        return found[0];
    }

    private static boolean inside(TreeReference ref, String repeat) {
        try {
            TreeReference at = ((XPathPathExpr) XPathParseTool.parseXPath(repeat)).getReference();
            TreeReference full = ref.isAbsolute() ? ref : ref.contextualize(at);
            return full != null && full.removePredicates().genericize().toString(false).startsWith(repeat + "/");
        } catch (XPathSyntaxException | RuntimeException e) {
            return false;
        }
    }

    /** The select_multiple questions outside {@code repeat} whose choice is taken by the position of the instance. */
    private Set<String> subjects(String expression, String path, String repeat) {
        Set<String> found = new HashSet<>();
        Matcher m = SELECTED_AT.matcher(maskLiterals(expression));
        while (m.find()) {
            int close = EngineExpressions.closingParen(expression, m.end() - 1);
            List<String> args = close < 0 ? List.of()
                    : EngineExpressions.splitArguments(expression.substring(m.end(), close));
            if (args.size() == 2 && POSITION.matcher(maskLiterals(args.get(1))).find()) {
                String question = absolute(args.get(0).strip(), path);
                if (choices.containsKey(question) && choices.get(question).several()
                        && !question.startsWith(repeat + "/")) {
                    found.add(question);
                }
            }
        }
        return found;
    }

    List<String> ordered(Set<String> paths) {
        return paths.stream().sorted(Comparator.comparingInt(this::place)).toList();
    }

    /** The place of the element at {@code path} in the form. */
    int place(String path) {
        return places.getOrDefault(path, Integer.MAX_VALUE);
    }

    /** The choice filters that use a column which does not exist, in form order. */
    List<UnknownColumns> unknownColumns() {
        return ordered(unknownColumns.keySet()).stream()
                .map(path -> new UnknownColumns(path, unknownColumns.get(path), choices.get(path).filter().strip())).toList();
    }

    /** The columns of {@code filter} that no row of the list of {@code nodeset} has; none for a list kept elsewhere. */
    private static List<String> unknownColumns(String nodeset, String filter, Element model) {
        Matcher list = LIST.matcher(nodeset);
        Set<String> columns = new LinkedHashSet<>();
        Matcher m = COLUMN.matcher(outsideBrackets(maskLiterals(filter)));
        while (m.find()) {
            if (!EngineExpressions.OPERATORS.contains(m.group())) {
                columns.add(m.group());
            }
        }
        if (columns.isEmpty() || !list.find()) {
            return List.of();
        }
        for (Element instance : FormLoader.descendants(model, XFORMS_NS, "instance")) {
            if (instance.getAttribute("id").equals(list.group(1)) && !instance.hasAttribute("src")) {
                columns.removeIf(name -> !FormLoader.descendants(instance, XFORMS_NS, name).isEmpty());
                return List.copyOf(columns);
            }
        }
        return List.of();
    }

    /** The text with what is between brackets blanked out: it is about another list. */
    private static String outsideBrackets(String masked) {
        StringBuilder out = new StringBuilder(masked.length());
        int depth = 0;
        for (char c : masked.toCharArray()) {
            depth -= c == ']' ? 1 : 0;
            out.append(depth > 0 ? ' ' : c);
            depth += c == '[' ? 1 : 0;
        }
        return out.toString();
    }

    /** What always stays blank, in form order. */
    List<Blank> blanks() {
        List<Blank> blanks = new ArrayList<>();
        places.keySet().stream().sorted(Comparator.comparingInt(places::get)).forEach(path -> {
            if (undisplayed.containsKey(path) && !binds.getOrDefault(path, Map.of()).containsKey("calculate")) {
                blanks.add(new Blank(path, undisplayed.get(path), Map.of()));
            }
            Map<String, String> expressions = generated.contains(path) ? new LinkedHashMap<>() : written(path);
            expressions.values().removeIf(expression -> !takesInstance(expression, path));
            if (!expressions.isEmpty()) {
                expressions.replaceAll((name, expression) -> sheet(expression).strip());
                blanks.add(new Blank(path, null, expressions));
            }
        });
        return blanks;
    }

    /** Whether {@code expression}, at {@code path}, takes one instance of a repeated field with brackets. */
    private boolean takesInstance(String expression, String path) {
        Matcher m = BRACKETS.matcher(maskLiterals(expression));
        while (m.find()) {
            String field = absolute(m.group(1), path);
            if (places.containsKey(field) && places.keySet().stream().noneMatch(p -> p.startsWith(field + "/"))
                    && !repeats.contains(field) && repeats.stream().anyMatch(repeat -> field.startsWith(repeat + "/"))) {
                return true;
            }
        }
        return false;
    }

    /** Whether a question of that name is never displayed (spec 07, Amendment 26). */
    boolean undisplayed(String name) {
        return undisplayed.keySet().stream().anyMatch(path -> path.endsWith("/" + name));
    }

    /** Whether the field at {@code path} is an integer. */
    boolean integer(String path) {
        return types.getOrDefault(path, "").matches("(.*:)?(int|integer)");
    }

    /**
     * Whether the position of the instance decides the relevance of a repeat (spec 10, Amendment 15),
     * or that of every question in it.
     */
    private boolean limited(String repeat) {
        return POSITION.matcher(maskLiterals(binds.getOrDefault(repeat, Map.of()).getOrDefault("relevant", ""))).find()
                || answerable.stream().filter(q -> q.startsWith(repeat + "/")).allMatch(question -> {
            for (String at = question; !at.equals(repeat); at = at.substring(0, at.lastIndexOf('/'))) {
                if (POSITION.matcher(maskLiterals(binds.getOrDefault(at, Map.of()).getOrDefault("relevant", ""))).find()) {
                    return true;
                }
            }
            return false;
        });
    }

    /** The questions that {@code expression}, at {@code path}, refers to, also through other calculations. */
    private List<String> questions(String expression, String path) {
        Set<String> found = new HashSet<>();
        Set<String> seen = new HashSet<>();
        Deque<String> pending = new ArrayDeque<>(references(expression, path));
        while (!pending.isEmpty()) {
            String at = pending.pop();
            if (!seen.add(at)) {
                continue;
            }
            if (answerable.contains(at)) {
                if (!at.equals(path)) {
                    found.add(at);
                }
                continue;
            }
            calculations(at).forEach(calculation -> pending.addAll(references(calculation, at)));
        }
        return found.stream().sorted(Comparator.comparingInt(q -> places.getOrDefault(q, Integer.MAX_VALUE))).toList();
    }

    /** The paths that {@code expression}, at {@code path}, refers to, those read with jr:choice-name included. */
    static List<String> references(String expression, String path) {
        List<String> paths = new ArrayList<>(read(expression, path));
        List<TreeReference> references = new ArrayList<>();
        try {
            FormWalker.collectReferences(XPathParseTool.parseXPath(expression), references, false);
        } catch (XPathSyntaxException e) {
            return paths; // reported by the engine when it parses the form
        }
        for (TreeReference reference : references) {
            if (reference.getInstanceName() != null) {
                continue;
            }
            paths.add(absolute(reference, path));
        }
        return paths;
    }

    /** The path, without indices, of what {@code reference} is at {@code path}. */
    static String absolute(TreeReference reference, String path) {
        String steps = reference.genericize().toString(false);
        return reference.isAbsolute() ? steps : absolute(steps.startsWith("./") ? steps.substring(2) : steps, path);
    }

    /** What decides the choices of the select question at {@code path} (without indices), or null. */
    Choices choices(String path) {
        return choices.get(path);
    }

    /** The values that the choices sheet has for a question, in order. */
    private static List<String> listed(Element select, Element model) {
        List<String> values = new ArrayList<>();
        for (Element item : FormLoader.descendants(select, XFORMS_NS, "item")) {
            for (Element value : FormLoader.descendants(item, XFORMS_NS, "value")) {
                values.add(value.getTextContent().strip());
            }
        }
        for (Element itemset : FormLoader.descendants(select, XFORMS_NS, "itemset")) {
            Matcher list = LIST.matcher(itemset.getAttribute("nodeset"));
            List<Element> value = FormLoader.descendants(itemset, XFORMS_NS, "value");
            String column = value.isEmpty() ? "" : value.get(0).getAttribute("ref").strip();
            for (Element instance : !column.isEmpty() && list.find() ? FormLoader.descendants(model, XFORMS_NS, "instance") : List.<Element>of()) {
                if (instance.getAttribute("id").equals(list.group(1))) {
                    for (Element cell : FormLoader.descendants(instance, XFORMS_NS, column)) {
                        values.add(cell.getTextContent().strip());
                    }
                }
            }
        }
        return List.copyOf(values);
    }

    /** Whether the field at {@code path} is required whatever the answers are. */
    boolean alwaysRequired(String path) {
        return binds.getOrDefault(path, Map.of()).getOrDefault("required", "").replaceAll("\\s", "")
                .matches("true(\\(\\))?");
    }

    /** Whether the control at {@code path} can be a note that is required: the form cannot go past it. */
    boolean mayBlock(String path) {
        Map<String, String> bind = binds.getOrDefault(path, Map.of());
        return !bind.getOrDefault("readonly", "").replaceAll("\\s", "").matches("|false(\\(\\))?")
                && !bind.getOrDefault("required", "").replaceAll("\\s", "").matches("|false(\\(\\))?");
    }

    /** The column of the attached file that holds the values of a question's search(). */
    String searchKey(String path) {
        return SearchChoices.valueColumn(choices.get(path).listed());
    }

    /**
     * The condition that an answer {@code x} to a question comes from a row that its {@code search()}
     * finds, in the words of the XLSForm; empty when it cannot be written so (spec 10, Amendment 12).
     */
    String searchTest(String path, String x) {
        Choices question = choices.get(path);
        List<String> args = question == null ? List.of() : question.searchArguments();
        String key = question == null ? null : SearchChoices.valueColumn(question.listed());
        if (key == null || question.several() || args.size() != 4 && args.size() != 6
                || !args.get(1).matches("(['\"])matches\\1") || args.get(2).contains(",")) {
            return "";
        }
        String test = pulled(args.get(0), args.get(2), key, x, args.get(3));
        if (args.size() == 6) {
            test += " and " + pulled(args.get(0), args.get(4), key, x, args.get(5));
        }
        List<String> others = new ArrayList<>(question.listed());
        others.remove(key);
        for (String other : others) {
            test += " or " + x + " = '" + other + "'";
        }
        return test;
    }

    private String pulled(String file, String column, String key, String x, String value) {
        String text = sheet(" " + value + " ").strip(); // with the spaces that the converter puts around a field
        return "pulldata(" + sheet(file) + ", " + sheet(column) + ", '" + key + "', " + x + ") = "
                + (SINGLE.matcher(text).matches() ? text : "(" + text + ")");
    }

    /** The constraint of the field at {@code path}, or an empty text. */
    String constraint(String path) {
        return sheet(binds.getOrDefault(path, Map.of()).getOrDefault("constraint", ""));
    }

    /** The same constraint with its relative paths left as they are (spec 07, Amendment 8). */
    String unmetConstraint(String path) {
        return FormWalker.readable(binds.getOrDefault(path, Map.of()).getOrDefault("constraint", ""), root);
    }

    /** Every expression of the field at {@code path} by its name in the report, in the report's order. */
    Map<String, String> of(String path) {
        Map<String, String> result = written(path);
        result.replaceAll((name, expression) -> sheet(expression).strip());
        return Collections.unmodifiableMap(result);
    }

    /** The same expressions, as the form has them. */
    Map<String, String> written(String path) {
        Map<String, String> result = new LinkedHashMap<>();
        Map<String, String> bind = binds.getOrDefault(path, Map.of());
        put(result, "calculation", bind.get("calculate"));
        put(result, "relevance", bind.get("relevant"));
        put(result, "constraint", bind.get("constraint"));
        put(result, "required", variable(bind.get("required")));
        put(result, "read only", variable(bind.get("readonly")));
        Choices list = choices.get(path);
        put(result, "choice filter", list == null ? null : list.filterXPath());
        put(result, "repeat count", repeatCounts.get(path));
        return result;
    }

    private static void put(Map<String, String> to, String name, String expression) {
        if (expression != null && !expression.isBlank()) {
            to.put(name, expression);
        }
    }

    private static String variable(String condition) {
        return condition == null || condition.replaceAll("\\s", "").matches("(true|false)(\\(\\))?") ? null : condition;
    }

    /** An XForm expression with its fields written ${name}, whether by an absolute or a relative path. */
    String sheet(String expression) {
        String absolute = FormWalker.readable(expression, root);
        return FormWalker.named(absolute, FIELD.matcher(maskLiterals(absolute)), name -> name);
    }

    /** The conditions between the brackets of a nodeset, joined when there are several. */
    private static String predicates(String nodeset) {
        String masked = maskLiterals(nodeset);
        List<String> found = new ArrayList<>();
        int depth = 0;
        int from = 0;
        for (int i = 0; i < masked.length(); i++) {
            if (masked.charAt(i) == '[' && depth++ == 0) {
                from = i + 1;
            } else if (masked.charAt(i) == ']' && --depth == 0) {
                found.add(nodeset.substring(from, i));
            }
        }
        if (found.size() == 1) {
            return found.get(0).strip().isEmpty() ? "" : found.get(0);
        }
        return String.join(" and ", found.stream().map(p -> "(" + p + ")").toList());
    }

    /** The questions whose choices {@code expression}, at {@code path}, reads with jr:choice-name. */
    private static List<String> read(String expression, String path) {
        List<String> questions = new ArrayList<>();
        Matcher m = CHOICE_NAME.matcher(maskLiterals(expression));
        while (m.find()) {
            int close = EngineExpressions.closingParen(expression, m.end() - 1);
            String call = close < 0 ? "" : expression.substring(m.end(), close).strip();
            if (call.isEmpty() || call.charAt(call.length() - 1) != '\'' && call.charAt(call.length() - 1) != '"') {
                continue;
            }
            int open = call.lastIndexOf(call.charAt(call.length() - 1), call.length() - 2);
            questions.add(absolute(call.substring(open + 1, call.length() - 1).strip(), path));
        }
        return questions;
    }

    private static String absolute(String reference, String from) {
        String at = from;
        String rest = reference.startsWith("current()/") ? reference.substring("current()/".length()) : reference;
        while (rest.startsWith("../")) {
            at = at.contains("/") ? at.substring(0, at.lastIndexOf('/')) : "";
            rest = rest.substring(3);
        }
        return rest.startsWith("/") ? rest : at + "/" + rest;
    }

    /** The first call of {@code function} in an appearance, as written. */
    private static String call(String appearance, String function) {
        Matcher m = Pattern.compile("(?<!\\S)" + function + "\\s*\\(").matcher(appearance);
        if (!m.find()) {
            return "";
        }
        int close = EngineExpressions.closingParen(appearance, m.end() - 1);
        return close < 0 ? "" : appearance.substring(m.start(), close + 1);
    }

    /** The same text with the content of its string literals replaced, so that nothing is found there. */
    static String maskLiterals(String expression) {
        char[] masked = expression.toCharArray();
        char quote = 0;
        for (int i = 0; i < masked.length; i++) {
            if (quote == 0) {
                if (masked[i] == '\'' || masked[i] == '"') {
                    quote = masked[i];
                }
            } else if (masked[i] == quote) {
                quote = 0;
            } else {
                masked[i] = '\u0001';
            }
        }
        return new String(masked);
    }

    private static void number(Element element, String path, Map<String, Integer> places) {
        places.putIfAbsent(path, places.size());
        for (Node child = element.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child instanceof Element e) {
                number(e, path + "/" + e.getLocalName(), places);
            }
        }
    }
}
