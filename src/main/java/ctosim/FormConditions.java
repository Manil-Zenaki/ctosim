package ctosim;

import static ctosim.FormLoader.XFORMS_NS;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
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
import org.javarosa.xpath.expr.XPathEqExpr;
import org.javarosa.xpath.expr.XPathExpression;
import org.javarosa.xpath.expr.XPathFuncExpr;
import org.javarosa.xpath.expr.XPathNumNegExpr;
import org.javarosa.xpath.expr.XPathNumericLiteral;
import org.javarosa.xpath.expr.XPathPathExpr;
import org.javarosa.xpath.expr.XPathStringLiteral;
import org.javarosa.xpath.expr.XPathUnaryOpExpr;
import org.javarosa.xpath.parser.XPathSyntaxException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/**
 * The relevances and the choice lists that the form accepts without a message and that do not do what
 * they say (spec 10, Amendment 21), all in form order.
 */
final class FormConditions {

    /** A value that the list of {@code question} has not; {@code instead}: the value of the choice with this label, or null. */
    record Missing(String question, String value, List<String> choices, String instead) { }

    /** An element whose relevance is never true, because of the choices it expects. */
    record Never(String path, String relevance, List<Missing> missing) { }

    /** A list with values that several of its rows have: their labels by value, in the order of the list. */
    record Shared(String list, List<String> questions, Map<String, List<String>> labels) { }

    /** An element decided by questions that come after it. */
    record Later(String path, String relevance, List<String> questions) { }

    /** An element that compares select_multiple questions with one value; the comparisons as written and what to write. */
    record Single(String path, String relevance, List<String> questions, Map<String, String> instead) { }

    /** A row of a choice list: its value, its label in the default language and those in every language. */
    private record Row(String value, String label, List<String> labels) { }

    /** A fixed value: as written, and its text. */
    private record Fixed(String written, String text) { }

    /** A question compared with a fixed value. */
    private record Comparison(String question, Fixed value, boolean equality, boolean different) { }

    private static final Pattern LITERAL = Pattern.compile("'[^']*'|\"[^\"]*\""
            + "|(?<![\\p{L}_][\\p{L}\\p{N}_.\\-]{0,200})(?<![\\p{N}.])(?:\\d+(?:\\.\\d*)?|\\.\\d+)");
    private static final Pattern INDEXED = Pattern.compile("(?<![\\p{L}\\p{N}_.\\-:])indexed-repeat\\s*\\(");
    private static final Pattern COUNT_SELECTED = Pattern.compile("(?<![\\p{L}\\p{N}_.\\-:])count-selected\\s*\\(");
    private static final Pattern ITEXT = Pattern.compile("jr:itext\\(\\s*(['\"]?)([^'\")]+)\\1\\s*\\)");

    private final FormExpressions form;
    private final Map<String, List<Row>> lists = new LinkedHashMap<>();
    /** The list of the choices sheet of each select question without search(), by path. */
    private final Map<String, String> listOf = new HashMap<>();
    private final Set<String> screens = new HashSet<>();
    private final Map<String, String> defaults = new HashMap<>();

    private final List<Never> never = new ArrayList<>();
    private final List<Shared> shared = new ArrayList<>();
    private final List<Later> later = new ArrayList<>();
    private final List<Single> single = new ArrayList<>();

    FormConditions(Document doc, FormExpressions form) {
        this.form = form;
        Element root = doc.getDocumentElement();
        Element data = FormLoader.firstElement(FormLoader.descendants(root, XFORMS_NS, "instance").get(0));
        defaults(data, "/" + data.getLocalName());
        for (Element setvalue : FormLoader.descendants(root, XFORMS_NS, "setvalue")) {
            defaults.put(setvalue.getAttribute("ref").strip(), null);
        }
        for (Element group : FormLoader.descendants(root, XFORMS_NS, "group")) {
            List<String> words = List.of(group.getAttribute("appearance").strip().split("\\s+"));
            if (words.contains("field-list") || words.contains("table-list")) {
                screens.add(group.getAttribute("ref").strip());
            }
        }
        readLists(root);

        Set<String> displayed = new HashSet<>();
        for (String control : EngineExpressions.CONTROLS) {
            for (Element question : FormLoader.descendants(root, XFORMS_NS, control)) {
                String path = question.getAttribute("ref").strip();
                if (!form.hidden(path)) {
                    for (String at = path; at.lastIndexOf('/') > 0; at = at.substring(0, at.lastIndexOf('/'))) {
                        displayed.add(at);
                    }
                }
            }
        }
        for (String path : form.ordered(displayed)) {
            String relevance = form.relevance(path);
            if (!relevance.isBlank()) {
                read(path, relevance);
            }
        }
    }

    List<Never> never() {
        return never;
    }

    List<Shared> shared() {
        return shared;
    }

    List<Later> later() {
        return later;
    }

    List<Single> single() {
        return single;
    }

    // --- Relevances ---------------------------------------------------------------------

    private void read(String path, String relevance) {
        String written = form.sheet(relevance).strip();
        List<String> after = after(path, relevance);
        if (!after.isEmpty()) {
            later.add(new Later(path, written, after));
        }
        XPathExpression expression;
        try {
            expression = XPathParseTool.parseXPath(relevance);
        } catch (XPathSyntaxException e) {
            return; // reported by the engine when it parses the form
        }
        List<Comparison> comparisons = new ArrayList<>();
        Map<XPathExpression, Comparison> byNode = new java.util.IdentityHashMap<>();
        collect(expression, path, literals(expression, relevance), comparisons, byNode);

        Map<List<String>, Missing> missing = new LinkedHashMap<>();
        for (Comparison comparison : comparisons) {
            if (!comparison.different()) {
                for (String value : missing(comparison)) {
                    missing.putIfAbsent(List.of(comparison.question(), value), new Missing(comparison.question(), value,
                            rows(comparison.question()).stream().map(Row::value).distinct().toList(),
                            labelled(comparison.question(), value)));
                }
            }
        }
        if (!missing.isEmpty() && Boolean.FALSE.equals(value(expression, byNode))) {
            never.add(new Never(path, written, List.copyOf(missing.values())));
        }

        Map<String, String> instead = new LinkedHashMap<>();
        Set<String> compared = new HashSet<>();
        for (Comparison comparison : comparisons) {
            String question = comparison.question();
            String text = comparison.value().text();
            if (comparison.equality() && form.choices(question).several() && !text.isBlank() && !text.contains(" ")
                    && has(question, text) && !alone(question, text)) {
                String name = "${" + question.substring(question.lastIndexOf('/') + 1) + "}";
                String selected = "selected(" + name + ", '" + text + "')";
                instead.putIfAbsent(name + (comparison.different() ? " != " : " = ") + comparison.value().written(),
                        comparison.different() ? "not(" + selected + ")" : selected);
                compared.add(question);
            }
        }
        if (!instead.isEmpty()) {
            single.add(new Single(path, written, form.ordered(compared), instead));
        }
    }

    /** The comparisons of a question of the choices sheet with a fixed value, in the order of the expression. */
    private void collect(XPathExpression expression, String path, Map<XPathExpression, String> literals,
                         List<Comparison> to, Map<XPathExpression, Comparison> byNode) {
        Comparison found = null;
        if (expression instanceof XPathEqExpr equality) {
            String question = question(equality.a, path);
            Fixed value = fixed(question == null ? equality.a : equality.b, literals);
            question = question == null ? question(equality.b, path) : question;
            if (question != null && value != null) {
                found = new Comparison(question, value, true, !equality.equal);
            }
        } else if (expression instanceof XPathFuncExpr call && call.id.toString().equals("selected") && call.args.length == 2) {
            String question = question(call.args[0], path);
            Fixed value = fixed(call.args[1], literals);
            if (question != null && value != null) {
                found = new Comparison(question, value, false, false);
            }
        }
        if (found != null) {
            to.add(found);
            byNode.put(expression, found);
        } else if (expression instanceof XPathBinaryOpExpr op) {
            collect(op.a, path, literals, to, byNode);
            collect(op.b, path, literals, to, byNode);
        } else if (expression instanceof XPathUnaryOpExpr op) {
            collect(op.a, path, literals, to, byNode);
        } else if (expression instanceof XPathFuncExpr call) {
            for (XPathExpression argument : call.args) {
                collect(argument, path, literals, to, byNode);
            }
        }
    }

    /** The select question with a list of the choices sheet that an expression is, or null. */
    private String question(XPathExpression expression, String path) {
        if (!(expression instanceof XPathPathExpr reference)) {
            return null;
        }
        try {
            TreeReference ref = reference.getReference();
            String at = ref.getInstanceName() != null ? "" : FormExpressions.absolute(ref, path);
            return listOf.containsKey(at) ? at : null;
        } catch (RuntimeException e) {
            return null; // not a plain reference
        }
    }

    private static Fixed fixed(XPathExpression expression, Map<XPathExpression, String> literals) {
        if (expression instanceof XPathStringLiteral text) {
            return new Fixed(literals.get(expression), text.s.strip());
        }
        if (expression instanceof XPathNumericLiteral) {
            return new Fixed(literals.get(expression), literals.get(expression));
        }
        if (expression instanceof XPathNumNegExpr negative && negative.a instanceof XPathNumericLiteral) {
            return new Fixed("-" + literals.get(negative.a), "-" + literals.get(negative.a));
        }
        return null;
    }

    /** Each literal of the expression as its author wrote it; as the engine reads it when that is not clear. */
    private static Map<XPathExpression, String> literals(XPathExpression expression, String source) {
        List<XPathExpression> nodes = new ArrayList<>();
        literals(expression, nodes);
        List<String> texts = new ArrayList<>();
        Matcher m = LITERAL.matcher(source);
        while (m.find()) {
            texts.add(m.group());
        }
        Map<XPathExpression, String> result = new java.util.IdentityHashMap<>();
        for (int i = 0; i < nodes.size(); i++) {
            String text;
            if (nodes.size() == texts.size()) {
                text = texts.get(i);
            } else if (nodes.get(i) instanceof XPathStringLiteral literal) {
                text = literal.s.contains("'") ? '"' + literal.s + '"' : "'" + literal.s + "'";
            } else {
                double d = ((XPathNumericLiteral) nodes.get(i)).d;
                text = d == Math.rint(d) && Math.abs(d) < 1e15 ? String.valueOf((long) d) : String.valueOf(d);
            }
            result.put(nodes.get(i), text);
        }
        return result;
    }

    private static void literals(XPathExpression expression, List<XPathExpression> to) {
        if (expression instanceof XPathStringLiteral || expression instanceof XPathNumericLiteral) {
            to.add(expression);
        } else if (expression instanceof XPathBinaryOpExpr op) {
            literals(op.a, to);
            literals(op.b, to);
        } else if (expression instanceof XPathUnaryOpExpr op) {
            literals(op.a, to);
        } else if (expression instanceof XPathFuncExpr call) {
            for (XPathExpression argument : call.args) {
                literals(argument, to);
            }
        }
    }

    /** What an expression is when only the missing choices are known: true, false, or null when it depends. */
    private Boolean value(XPathExpression expression, Map<XPathExpression, Comparison> comparisons) {
        Comparison comparison = comparisons.get(expression);
        if (comparison != null) {
            return !comparison.different() && !missing(comparison).isEmpty() ? false : null;
        }
        if (expression instanceof XPathBoolExpr op) {
            Boolean a = value(op.a, comparisons);
            Boolean b = value(op.b, comparisons);
            boolean decides = op.op == XPathBoolExpr.OR;
            return Boolean.valueOf(decides).equals(a) || Boolean.valueOf(decides).equals(b) ? (Boolean) decides
                    : a == null || b == null ? null : (Boolean) !decides;
        }
        if (expression instanceof XPathFuncExpr call && call.id.toString().equals("not") && call.args.length == 1) {
            Boolean a = value(call.args[0], comparisons);
            return a == null ? null : (Boolean) !a;
        }
        return null;
    }

    /** The values of a comparison that its question cannot hold. */
    private List<String> missing(Comparison comparison) {
        String question = comparison.question();
        String text = comparison.value().text();
        if (text.isBlank() || form.calculated(question) || defaults.containsKey(question) && defaults.get(question) == null) {
            return List.of();
        }
        List<String> held = List.of(defaults.getOrDefault(question, "").strip().split("\\s+"));
        List<String> words = comparison.equality() ? List.of(text.split("\\s+")) : List.of(text);
        return words.stream().distinct()
                .filter(word -> !has(question, word) && held.stream().noneMatch(value -> same(value, word))).toList();
    }

    private List<Row> rows(String question) {
        return lists.get(listOf.get(question));
    }

    private boolean has(String question, String value) {
        return rows(question).stream().anyMatch(row -> same(row.value(), value));
    }

    private static boolean same(String a, String b) {
        if (a.equals(b)) {
            return true;
        }
        try {
            return Double.parseDouble(a) == Double.parseDouble(b);
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /** The value of the choice that has {@code text} as its label, or null. */
    private String labelled(String question, String text) {
        return rows(question).stream().filter(row -> row.labels().stream().anyMatch(text::equalsIgnoreCase))
                .map(Row::value).findFirst().orElse(null);
    }

    /** Whether the question's own constraint is about {@code value} and counts the ticked choices. */
    private boolean alone(String question, String value) {
        String constraint = form.written(question).getOrDefault("constraint", "");
        if (!COUNT_SELECTED.matcher(FormExpressions.maskLiterals(constraint)).find()) {
            return false;
        }
        try {
            XPathExpression expression = XPathParseTool.parseXPath(constraint);
            return fixedValues(expression, literals(expression, constraint)).stream().anyMatch(text -> same(text, value));
        } catch (XPathSyntaxException e) {
            return false;
        }
    }

    private static List<String> fixedValues(XPathExpression expression, Map<XPathExpression, String> literals) {
        List<String> values = new ArrayList<>();
        Fixed fixed = fixed(expression, literals);
        if (fixed != null) {
            values.add(fixed.text());
        } else if (expression instanceof XPathBinaryOpExpr op) {
            values.addAll(fixedValues(op.a, literals));
            values.addAll(fixedValues(op.b, literals));
        } else if (expression instanceof XPathUnaryOpExpr op) {
            values.addAll(fixedValues(op.a, literals));
        } else if (expression instanceof XPathFuncExpr call) {
            for (XPathExpression argument : call.args) {
                values.addAll(fixedValues(argument, literals));
            }
        }
        return values;
    }

    // --- Later questions ----------------------------------------------------------------

    /** The questions after {@code path} that its relevance depends on, also through calculations. */
    private List<String> after(String path, String relevance) {
        Set<String> found = new HashSet<>();
        Set<String> seen = new HashSet<>();
        Deque<String> pending = new ArrayDeque<>(references(relevance, path));
        while (!pending.isEmpty()) {
            String at = pending.pop();
            if (!seen.add(at)) {
                continue;
            }
            if (form.answerable(at)) {
                if (form.place(at) != Integer.MAX_VALUE && form.place(at) > form.place(path) && !form.calculated(at)
                        && !defaults.containsKey(at) && screens.stream().noneMatch(screen ->
                        path.startsWith(screen + "/") && at.startsWith(screen + "/"))) {
                    found.add(at);
                }
            } else {
                form.calculations(at).forEach(calculation -> pending.addAll(references(calculation, at)));
            }
        }
        return form.ordered(found);
    }

    /** What an expression refers to, but for the instances that it reads with indexed-repeat(). */
    private static Collection<String> references(String expression, String path) {
        String rest = expression;
        Matcher m = INDEXED.matcher(FormExpressions.maskLiterals(rest));
        while (m.find()) {
            int close = EngineExpressions.closingParen(rest, m.end() - 1);
            if (close < 0) {
                break;
            }
            rest = rest.substring(0, m.start()) + "0" + rest.substring(close + 1);
            m = INDEXED.matcher(FormExpressions.maskLiterals(rest));
        }
        return FormExpressions.references(rest, path);
    }

    // --- Lists --------------------------------------------------------------------------

    private void readLists(Element root) {
        List<Map<String, String>> languages = new ArrayList<>(); // the default one first
        for (Element translation : FormLoader.descendants(root, XFORMS_NS, "translation")) {
            Map<String, String> texts = new HashMap<>();
            for (Element text : FormLoader.descendants(translation, XFORMS_NS, "text")) {
                for (Element value : FormLoader.descendants(text, XFORMS_NS, "value")) {
                    if (value.getAttribute("form").isEmpty()) {
                        texts.putIfAbsent(text.getAttribute("id"), label(value));
                    }
                }
            }
            languages.add(translation.hasAttribute("default") ? 0 : languages.size(), texts);
        }
        Map<String, Element> instances = new HashMap<>();
        for (Element instance : FormLoader.descendants(root, XFORMS_NS, "instance")) {
            if (!instance.getAttribute("id").isEmpty() && !instance.hasAttribute("src")) {
                instances.putIfAbsent(instance.getAttribute("id"), instance);
            }
        }
        Map<String, Set<String>> unfiltered = new HashMap<>();
        for (String control : List.of("select1", "select")) {
            for (Element select : FormLoader.descendants(root, XFORMS_NS, control)) {
                String path = select.getAttribute("ref").strip();
                List<Element> itemsets = FormLoader.descendants(select, XFORMS_NS, "itemset");
                if (itemsets.isEmpty() || SearchChoices.searchArguments(select.getAttribute("appearance")) != null) {
                    continue;
                }
                Matcher list = FormExpressions.LIST.matcher(itemsets.get(0).getAttribute("nodeset"));
                if (!list.find() || !instances.containsKey(list.group(1))) {
                    continue;
                }
                String name = list.group(1);
                lists.computeIfAbsent(name, k -> rows(instances.get(k), itemsets.get(0), languages));
                if (lists.get(name).isEmpty()) {
                    continue;
                }
                listOf.put(path, name);
                if (form.choices(path).filter().isBlank()) {
                    unfiltered.computeIfAbsent(name, k -> new HashSet<>()).add(path);
                }
            }
        }
        unfiltered.forEach((name, questions) -> {
            Map<String, List<String>> labels = new LinkedHashMap<>();
            lists.get(name).forEach(row -> labels.computeIfAbsent(row.value(), k -> new ArrayList<>()).add(row.label()));
            labels.values().removeIf(rows -> rows.size() < 2);
            if (!labels.isEmpty()) {
                shared.add(new Shared(name, form.ordered(questions), labels));
            }
        });
        shared.sort(java.util.Comparator.comparingInt(s -> form.place(s.questions().get(0))));
    }

    private List<Row> rows(Element instance, Element itemset, List<Map<String, String>> languages) {
        String valueColumn = column(itemset, "value");
        String labelColumn = column(itemset, "label");
        Matcher itext = ITEXT.matcher(labelColumn);
        boolean translated = itext.find();
        List<Row> rows = new ArrayList<>();
        for (Element item : FormLoader.descendants(instance, XFORMS_NS, "item")) {
            Element value = cell(item, valueColumn);
            if (value == null || value.getTextContent().isBlank()) {
                continue;
            }
            Element label = cell(item, translated ? itext.group(2).strip() : labelColumn);
            List<String> labels = new ArrayList<>();
            if (label != null && !translated) {
                labels.add(label(label));
            } else if (label != null) {
                String id = label.getTextContent().strip();
                languages.forEach(texts -> labels.add(texts.getOrDefault(id, "")));
            }
            rows.add(new Row(value.getTextContent().strip(), labels.isEmpty() ? "" : labels.get(0), labels));
        }
        return rows;
    }

    private static String column(Element itemset, String element) {
        List<Element> found = FormLoader.descendants(itemset, XFORMS_NS, element);
        return found.isEmpty() ? "" : found.get(0).getAttribute("ref").strip();
    }

    private static Element cell(Element item, String column) {
        for (Node child = item.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child instanceof Element e && e.getLocalName().equals(column)) {
                return e;
            }
        }
        return null;
    }

    /** A label on one line, with its fields written ${name}. */
    private String label(Element element) {
        StringBuilder text = new StringBuilder();
        for (Node child = element.getFirstChild(); child != null; child = child.getNextSibling()) {
            text.append(child instanceof Element e && e.getLocalName().equals("output")
                    ? form.sheet(e.getAttribute("value")).strip() : child.getTextContent());
        }
        return text.toString().strip().replaceAll("\\s*\\R\\s*", " ");
    }

    /** The defaults of the questions, by path. */
    private void defaults(Element element, String path) {
        boolean leaf = true;
        for (Node child = element.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child instanceof Element e) {
                leaf = false;
                defaults(e, path + "/" + e.getLocalName());
            }
        }
        if (leaf && !element.getTextContent().isBlank()) {
            defaults.put(path, element.getTextContent());
        }
    }
}
