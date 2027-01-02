package ctosim;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Rewrites the form's own expressions where the engine's behaviour differs from SurveyCTO's.
 * The engine parses the rewritten copy; the user's form is never changed.
 *
 * <ul>
 *   <li><b>{@code index()}.</b> The engine merges binds whose expressions are identical and
 *   evaluates them once, in the common ancestor of their nodes. For an expression that
 *   references no field, that ancestor is the form root, so every repeat instance would get
 *   position 1. Each call becomes {@code ctosim-index(N)}, with N unique in the form, which
 *   keeps the expressions apart. {@code ctosim-index} behaves like {@code index()}.</li>
 *   <li><b>Select functions on numbers.</b> SurveyCTO stores every value as text, so
 *   {@code selected(${arm}, '1')} works when {@code arm} was calculated as a number; the
 *   engine stores such results as numbers and its select functions then fail. The first
 *   argument of {@code selected}, {@code selected-at} and {@code count-selected} is wrapped in
 *   {@code string()}, which leaves text values unchanged.</li>
 *   <li><b>Time and randomness.</b> {@code today()}, {@code now()}, {@code random()} and
 *   {@code uuid()} become internal functions whose meaning depends on the session (native, or
 *   simulated clock and seed; see {@link SessionEnvironment}). {@code random()} and
 *   {@code uuid()} are numbered like {@code index()}, so that two identical
 *   {@code once(random())} binds are not merged into a single draw.</li>
 *   <li><b>Conditional repeat functions.</b> The engine evaluates every argument of a function
 *   before calling it, so the condition of {@code count-if(${rows}, ${kind} = 'odd')} would be
 *   evaluated once, for all instances together. Each call becomes the native function on the
 *   nodes selected by a predicate, {@code count(/data/rows[boolean(/data/rows/kind = 'odd')])},
 *   which the engine evaluates for each instance; relative references in the condition are
 *   first made absolute from the expression's own node. {@code rank-index-if} becomes
 *   {@code ctosim-rank-index-if(position, all nodes, included nodes)}.</li>
 *   <li><b>Built-ins with SurveyCTO behaviour.</b> The engine matches its own functions before
 *   custom ones, so {@code format-date-time} and {@code decimal-time} are renamed to internal
 *   functions (English names; times written as text).</li>
 *   <li><b>{@code coalesce()} and {@code version()}.</b> The engine has both, the first with two
 *   arguments only and the second always blank, and custom functions cannot replace its own. More
 *   arguments become calls in each other, {@code coalesce(a, coalesce(b, c))}, and
 *   {@code version()} an internal function. This also applies to the labels.</li>
 *   <li><b>Choice filters.</b> All these rewrites apply to them, too.</li>
 *   <li><b>Counted repeats.</b> The engine creates the instances of a repeat with a count
 *   ({@code jr:count}) as it needs them, but keeps the instance written in the form's primary
 *   instance, so a count of 0 still left one instance. That initial instance is removed when the
 *   repeat has a template ({@code jr:template}) to create instances from. For an interview, so are
 *   those of the other repeats, see {@link #interview}.</li>
 *   <li><b>Dates stored by calculations.</b> Every {@code calculate} (except on time fields) is
 *   wrapped in {@code ctosim-store(...)}, which stores a date or date-time result as its date
 *   only, as SurveyCTO does. On a field of type {@code today} it is {@code ctosim-store-today(...)}, which
 *   in a simulated session gives the date itself for a text that is not a date.</li>
 *   <li><b>Questions with a calculation that can be changed.</b> Their calculation goes through
 *   {@link Prefilled}, which stops it once the question has been reached.</li>
 * </ul>
 */
final class EngineExpressions {

    static final String INTERNAL_INDEX = "ctosim-index";
    static final String JAVAROSA_NS = "http://openrosa.org/javarosa";
    static final String STORE = "ctosim-store";
    static final String STORE_TODAY = "ctosim-store-today";
    static final String RANK_INDEX_IF = "ctosim-rank-index-if";
    static final String FORMAT_DATE_TIME = "ctosim-format-date-time";
    static final String DECIMAL_TIME = "ctosim-decimal-time";

    /** SurveyCTO's conditional repeat functions, with the function each one becomes. */
    private static final Map<String, String> CONDITIONAL = Map.of(
            "count-if", "count", "sum-if", "sum", "min-if", "min", "max-if", "max",
            "join-if", "join", "rank-index-if", RANK_INDEX_IF);
    /** Arguments of each conditional function: the repeated nodes, then the condition, come last. */
    private static final Map<String, Integer> CONDITIONAL_ARITY = Map.of(
            "count-if", 2, "sum-if", 2, "min-if", 2, "max-if", 2, "join-if", 3, "rank-index-if", 3);
    private static final Map<String, String> RENAMED = Map.of(
            "format-date-time", FORMAT_DATE_TIME, "decimal-time", DECIMAL_TIME);
    /** The elements of the body that are questions. */
    static final List<String> CONTROLS = List.of("input", "select1", "select", "upload", "range", "trigger", "rank");
    static final Set<String> OPERATORS = Set.of("and", "or", "div", "mod");
    private static final Pattern NUMERIC_REFERENCE = Pattern.compile("&#(\\d{5,7});");

    private static final Set<String> SELECT_FUNCTIONS = Set.of("selected", "selected-at", "count-selected");

    /** Zero-argument calls replaced by internal functions; see the class comment and SessionEnvironment. */
    private static final Map<String, String> ZERO_ARGUMENT_REWRITES = Map.of(
            "index", INTERNAL_INDEX,
            "today", SessionEnvironment.TODAY,
            "now", SessionEnvironment.NOW,
            "random", SessionEnvironment.RANDOM,
            "uuid", SessionEnvironment.UUID);

    /** Calls whose identical copies the engine must not merge into one evaluation. */
    private static final Set<String> NUMBERED = Set.of("index", "random", "uuid");
    private static final String[] BIND_EXPRESSIONS = {"calculate", "relevant", "constraint", "required", "readonly"};

    private EngineExpressions() {
    }

    /** The form with its expressions rewritten, or {@code original} when nothing changes. */
    static byte[] rewrite(Document doc, byte[] original) throws TransformerException {
        int[] indexCounter = {0, 0}; // the numbered calls, and the calls uuid(length)
        List<Element> binds = elements(doc, "bind");
        boolean changed = rewriteAttributes(binds, BIND_EXPRESSIONS, "nodeset", indexCounter);
        changed |= rewriteAttributes(elements(doc, "setvalue"), new String[] {"value"}, "ref", indexCounter);
        for (Element bind : binds) {
            if (bind.hasAttributeNS(FormLoader.CTOSIM_NS, FormLoader.CALCULATE_HERE)) {
                String before = bind.getAttributeNS(FormLoader.CTOSIM_NS, FormLoader.CALCULATE_HERE);
                String after = store(bind, rewriteExpression(before, indexCounter, contextPath(bind, "nodeset")));
                if (!after.equals(before)) {
                    bind.setAttributeNS(FormLoader.CTOSIM_NS,
                            bind.getAttributeNodeNS(FormLoader.CTOSIM_NS, FormLoader.CALCULATE_HERE).getName(), after);
                    changed = true;
                }
            }
        }
        changed |= rewriteFilters(elements(doc, "itemset"));
        changed |= rewriteEverywhere(elements(doc, "output"), "value");
        changed |= prefilledQuestions(doc, binds);
        changed |= dropInitialInstances(doc, true);
        changed |= dropUndisplayedQuestions(doc, binds);
        if (!changed) {
            return original;
        }
        return write(doc, original.length);
    }

    /**
     * The engine form {@code xml} as an interview starts from it: the repeats that the enumerator
     * controls have no instance yet (spec 07, Amendment 29). {@code xml} itself when there is none.
     */
    static byte[] interview(Document doc, byte[] xml) throws TransformerException {
        return dropInitialInstances(doc, false) ? write(doc, xml.length) : xml;
    }

    private static byte[] write(Document doc, int length) throws TransformerException {
        Transformer transformer = TransformerFactory.newInstance().newTransformer();
        transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
        ByteArrayOutputStream out = new ByteArrayOutputStream(length + 256);
        transformer.transform(new DOMSource(doc), new StreamResult(out));
        return supplementaryCharacters(out.toString(StandardCharsets.UTF_8)).getBytes(StandardCharsets.UTF_8);
    }

    /**
     * The serialiser writes characters outside the Basic Multilingual Plane (emoji, rare CJK) as
     * numeric references, which the engine's XML parser decodes wrongly; they are written as
     * themselves instead.
     */
    private static String supplementaryCharacters(String xml) {
        Matcher m = NUMERIC_REFERENCE.matcher(xml);
        StringBuilder out = new StringBuilder(xml.length());
        while (m.find()) {
            int codePoint = Integer.parseInt(m.group(1));
            m.appendReplacement(out, codePoint > 0xFFFF && Character.isValidCodePoint(codePoint)
                    ? Matcher.quoteReplacement(new String(Character.toChars(codePoint))) : "$0");
        }
        m.appendTail(out);
        return out.toString();
    }

    /**
     * The XForms elements of that name, copied once: the live list getElementsByTagNameNS returns
     * rescans the document after every change, which made large forms load in quadratic time.
     */
    private static List<Element> elements(Document doc, String localName) {
        NodeList live = doc.getElementsByTagNameNS(FormLoader.XFORMS_NS, localName);
        List<Element> copy = new ArrayList<>(live.getLength());
        for (int i = 0; i < live.getLength(); i++) {
            copy.add((Element) live.item(i));
        }
        return copy;
    }

    private static boolean rewriteAttributes(List<Element> elements, String[] attributes, String contextAttribute,
                                             int[] indexCounter) {
        boolean changed = false;
        for (Element e : elements) {
            String context = contextPath(e, contextAttribute);
            for (String attribute : attributes) {
                if (e.hasAttribute(attribute)) {
                    String before = e.getAttribute(attribute);
                    String after = rewriteExpression(before, indexCounter, context);
                    if (attribute.equals("calculate")) {
                        after = store(e, after);
                    }
                    if (!after.equals(before)) {
                        e.setAttribute(attribute, after);
                        changed = true;
                    }
                }
            }
        }
        return changed;
    }

    /**
     * The choice filters (spec 06, Amendment 10). The numbers of their calls come from the question's
     * path, so that a filter changes the random values of nothing else.
     */
    private static boolean rewriteFilters(List<Element> itemsets) {
        boolean changed = false;
        for (Element itemset : itemsets) {
            String question = contextPath((Element) itemset.getParentNode(), "ref");
            int first = 1_000_000 + (String.valueOf(question).hashCode() & 0xFFFFFF) * 64;
            String before = itemset.getAttribute("nodeset");
            String after = rewriteExpression(before, new int[] {first, first}, question);
            if (!after.equals(before)) {
                itemset.setAttribute("nodeset", after);
                changed = true;
            }
        }
        return changed;
    }

    private static boolean rewriteEverywhere(List<Element> elements, String attribute) {
        boolean changed = false;
        for (Element e : elements) {
            String before = e.getAttribute(attribute);
            String after = everywhere(before);
            if (!after.equals(before)) {
                e.setAttribute(attribute, after);
                changed = true;
            }
        }
        return changed;
    }

    /** Removes the questions that SurveyCTO never displays; their fields stay (spec 07, Amendment 26). */
    private static boolean dropUndisplayedQuestions(Document doc, List<Element> binds) {
        Map<String, String> types = new java.util.HashMap<>();
        binds.forEach(bind -> types.put(bind.getAttribute("nodeset").strip(), bind.getAttribute("type").strip()));
        boolean changed = false;
        for (Element question : elements(doc, "input")) {
            if (undisplayed(question, types.getOrDefault(question.getAttribute("ref").strip(), ""))) {
                question.getParentNode().removeChild(question);
                changed = true;
            }
        }
        return changed;
    }

    /** Whether a question, whose bind has {@code type}, is a date or a time in the background. */
    static boolean undisplayed(Element question, String type) {
        String local = type.substring(type.indexOf(':') + 1);
        return (local.equals("date") || local.equals("time"))
                && List.of(question.getAttribute("appearance").strip().split("\\s+")).contains("background");
    }

    /**
     * Removes the initial instances of the repeats that have a template, either those with a count or
     * those that the enumerator controls; true when any was removed.
     */
    private static boolean dropInitialInstances(Document doc, boolean counted) {
        Element primary = primaryInstance(doc);
        if (primary == null) {
            return false;
        }
        boolean changed = false;
        NodeList repeats = doc.getElementsByTagNameNS(FormLoader.XFORMS_NS, "repeat");
        for (int i = 0; i < repeats.getLength(); i++) {
            Element repeat = (Element) repeats.item(i);
            String path = repeat.getAttribute("nodeset").strip();
            boolean hasCount = !repeat.getAttributeNS(JAVAROSA_NS, "count").isBlank();
            // Without a count nor the right to add, the written instances are all there can be.
            boolean fixed = !hasCount && !repeat.getAttributeNS(JAVAROSA_NS, "noAddRemove").isBlank();
            if (hasCount != counted || fixed || !path.startsWith("/")) {
                continue;
            }
            String[] steps = path.substring(1).split("/");
            if (!steps[0].equals(primary.getLocalName())) {
                continue;
            }
            List<Element> parents = List.of(primary);
            for (int k = 1; k < steps.length - 1; k++) {
                parents = children(parents, steps[k]);
            }
            for (Element parent : parents) {
                List<Element> instances = children(List.of(parent), steps[steps.length - 1]);
                if (instances.stream().anyMatch(e -> e.hasAttributeNS(JAVAROSA_NS, "template"))) {
                    for (Element instance : instances) {
                        if (!instance.hasAttributeNS(JAVAROSA_NS, "template")) {
                            parent.removeChild(instance);
                            changed = true;
                        }
                    }
                }
            }
        }
        return changed;
    }

    /** Wraps the calculations of the questions that are not always read only; true when there is any. */
    private static boolean prefilledQuestions(Document doc, List<Element> binds) {
        Set<String> questions = new java.util.HashSet<>();
        for (String control : CONTROLS) {
            for (Element e : elements(doc, control)) {
                questions.add(e.getAttribute("ref").strip());
            }
        }
        int count = 0;
        for (Element bind : binds) {
            String calculation = bind.getAttribute("calculate");
            if (!calculation.isBlank() && questions.contains(bind.getAttribute("nodeset").strip())
                    && !bind.getAttribute("readonly").strip().equals("true()")) {
                bind.setAttribute("calculate", Prefilled.NAME + "(" + ++count + ", " + calculation + ")");
            }
        }
        return count > 0;
    }

    private static Element primaryInstance(Document doc) {
        NodeList instances = doc.getElementsByTagNameNS(FormLoader.XFORMS_NS, "instance");
        for (int i = 0; i < instances.getLength(); i++) {
            Element instance = (Element) instances.item(i);
            if (!instance.hasAttribute("id")) {
                for (org.w3c.dom.Node n = instance.getFirstChild(); n != null; n = n.getNextSibling()) {
                    if (n instanceof Element e) {
                        return e;
                    }
                }
            }
        }
        return null;
    }

    /** The child elements named {@code name} of every element of {@code parents}, in order. */
    private static List<Element> children(List<Element> parents, String name) {
        List<Element> result = new ArrayList<>();
        for (Element parent : parents) {
            for (org.w3c.dom.Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
                if (n instanceof Element e && name.equals(e.getLocalName())) {
                    result.add(e);
                }
            }
        }
        return result;
    }

    /** The absolute path an element's expressions are evaluated for, or null when it has none. */
    private static String contextPath(Element e, String attribute) {
        String path = e.getAttribute(attribute).strip();
        return path.startsWith("/") ? path : null;
    }

    /**
     * A calculation wrapped so that a date result is stored as a date only; time fields are left
     * alone. The engine turns any text stored in a dateTime field back into a date-time, so a
     * calculated dateTime field is declared as text, which is what SurveyCTO stores.
     */
    private static String store(Element bind, String calculation) {
        String type = bind.getAttribute("type");
        int colon = type.indexOf(':');
        String local = type.substring(colon + 1);
        if (calculation.isBlank() || local.equals("time")) {
            return calculation;
        }
        if (local.equals("dateTime")) {
            bind.setAttribute("type", type.substring(0, colon + 1) + "string");
        }
        boolean today = local.equals("date") && bind.getAttributeNS(JAVAROSA_NS, "preload").equals("date")
                && bind.getAttributeNS(JAVAROSA_NS, "preloadParams").equals("today");
        return (today ? STORE_TODAY : STORE) + "(" + calculation + ")";
    }

    /**
     * Applies the rewrites to one expression evaluated for the node at {@code context} (an
     * absolute path, or null when unknown); text inside string literals is never touched.
     */
    static String rewriteExpression(String expr, int[] indexCounter, String context) {
        return rewriteCalls(everywhere(expr), indexCounter, context);
    }

    /** {@code coalesce()} with two arguments per call, and the internal {@code version()}. */
    static String everywhere(String expr) {
        if (!expr.contains("coalesce") && !expr.contains("version")) {
            return expr;
        }
        StringBuilder out = new StringBuilder(expr.length() + 16);
        int i = 0;
        while (i < expr.length()) {
            char c = expr.charAt(i);
            int end = i;
            if (c == '\'' || c == '"') {
                end = stringEnd(expr, i);
            } else {
                while (end < expr.length() && isPathChar(expr.charAt(end))) {
                    end++;
                }
            }
            String word = expr.substring(i, Math.max(end, i + 1));
            i += word.length();
            out.append(word);
            int open = skipSpaces(expr, i);
            int close = open < expr.length() && expr.charAt(open) == '(' ? closingParen(expr, open) : -1;
            if (close < 0 || !word.equals("coalesce") && !word.equals("version")) {
                continue;
            }
            List<String> args = splitArguments(expr.substring(open + 1, close));
            if (word.equals("version") && args.size() == 1 && args.get(0).isBlank()) {
                out.setLength(out.length() - word.length());
                out.append(SessionEnvironment.VERSION).append("()");
                i = close + 1;
            } else if (word.equals("coalesce")) {
                int last = args.size() - 1;
                out.append(expr, i, open + 1);
                for (int k = 0; k <= last; k++) {
                    out.append(k == 0 ? "" : k < last ? ", coalesce(" : ",").append(everywhere(args.get(k)));
                }
                out.append(")".repeat(Math.max(1, last)));
                i = close + 1;
            }
        }
        return out.toString();
    }

    private static String rewriteCalls(String expr, int[] indexCounter, String context) {
        StringBuilder out = new StringBuilder(expr.length() + 16);
        int i = 0;
        while (i < expr.length()) {
            char c = expr.charAt(i);
            if (c == '\'' || c == '"') {
                int end = stringEnd(expr, i);
                out.append(expr, i, end);
                i = end;
                continue;
            }
            String name = functionNameAt(expr, i);
            if (name != null) {
                int open = skipSpaces(expr, i + name.length());
                int close = closingParen(expr, open);
                if (close > 0) {
                    List<String> args = splitArguments(expr.substring(open + 1, close));
                    Integer arity = CONDITIONAL_ARITY.get(name);
                    if (arity != null && args.size() == arity) {
                        List<String> rewritten = new ArrayList<>();
                        for (String arg : args) {
                            rewritten.add(rewriteCalls(arg, indexCounter, context).strip());
                        }
                        String nodes = rewritten.get(arity - 2);
                        String included = nodes + "[boolean(" + absolute(rewritten.get(arity - 1), context) + ")]";
                        List<String> call = new ArrayList<>(rewritten.subList(0, arity - 2));
                        if (name.equals("rank-index-if")) {
                            call.add(nodes);
                        }
                        call.add(included);
                        out.append(CONDITIONAL.get(name)).append('(').append(String.join(", ", call)).append(')');
                        i = close + 1;
                        continue;
                    }
                    String renamed = RENAMED.get(name);
                    if (renamed != null) {
                        out.append(renamed).append('(');
                        for (int k = 0; k < args.size(); k++) {
                            out.append(k > 0 ? "," : "").append(rewriteCalls(args.get(k), indexCounter, context));
                        }
                        out.append(')');
                        i = close + 1;
                        continue;
                    }
                    String internal = ZERO_ARGUMENT_REWRITES.get(name);
                    if (internal != null && args.size() == 1 && args.get(0).isBlank()) {
                        out.append(internal).append('(');
                        if (NUMBERED.contains(name)) {
                            out.append(++indexCounter[0]);
                        }
                        out.append(')');
                        i = close + 1;
                        continue;
                    }
                    if (name.equals("uuid") && args.size() == 1) { // uuid(length), with numbers of its own
                        out.append(SessionEnvironment.UUID).append('(').append(++indexCounter[1]).append(',')
                                .append(rewriteCalls(args.get(0), indexCounter, context)).append(')');
                        i = close + 1;
                        continue;
                    }
                    if (SELECT_FUNCTIONS.contains(name)) {
                        out.append(expr, i, open + 1);
                        for (int k = 0; k < args.size(); k++) {
                            String arg = rewriteCalls(args.get(k), indexCounter, context);
                            if (k > 0) {
                                out.append(',');
                            }
                            // the list, and the value tested by selected() unless it is a literal,
                            // are used as strings
                            boolean asString = k == 0 || (k == 1 && name.equals("selected") && !isLiteral(arg));
                            out.append(asString && !arg.isBlank() ? "string(" + arg + ")" : arg);
                        }
                        out.append(')');
                        i = close + 1;
                        continue;
                    }
                }
                out.append(name);
                i += name.length();
                continue;
            }
            out.append(c);
            i++;
        }
        return out.toString();
    }

    /** The name of a function call starting at {@code at} (index or a select function), or null. */
    private static String functionNameAt(String expr, int at) {
        if (at > 0 && isNameChar(expr.charAt(at - 1))) {
            return null;
        }
        int end = at;
        while (end < expr.length() && isNameChar(expr.charAt(end))) {
            end++;
        }
        if (end == at) {
            return null;
        }
        String name = expr.substring(at, end);
        if (!ZERO_ARGUMENT_REWRITES.containsKey(name) && !SELECT_FUNCTIONS.contains(name)
                && !CONDITIONAL.containsKey(name) && !RENAMED.containsKey(name)) {
            return null;
        }
        int next = skipSpaces(expr, end);
        return next < expr.length() && expr.charAt(next) == '(' ? name : null;
    }

    /** Whether an argument is a single string literal ('a' or "a"). */
    private static boolean isLiteral(String arg) {
        String a = arg.strip();
        return a.length() >= 2 && (a.charAt(0) == '\'' || a.charAt(0) == '"')
                && a.indexOf(a.charAt(0), 1) == a.length() - 1;
    }

    /**
     * The condition with its relative location paths made absolute from {@code context}, so that
     * inside a predicate they still designate what they designate from the expression's node.
     * Paths starting with {@code .} or a name are relative; function names, operators and
     * numbers are not paths. Without a context the condition is returned unchanged.
     */
    private static String absolute(String condition, String context) {
        if (context == null) {
            return condition;
        }
        StringBuilder out = new StringBuilder(condition.length() + 32);
        int i = 0;
        while (i < condition.length()) {
            char c = condition.charAt(i);
            if (c == '\'' || c == '"') {
                int end = stringEnd(condition, i);
                out.append(condition, i, end);
                i = end;
                continue;
            }
            if (c == '[') { // a predicate's paths are relative to the node it filters
                int end = closingParen(condition, i);
                end = end < 0 ? condition.length() : end + 1;
                out.append(condition, i, end);
                i = end;
                continue;
            }
            boolean starts = (c == '.' || Character.isLetter(c) || c == '_')
                    && (i == 0 || !isPathChar(condition.charAt(i - 1)) && condition.charAt(i - 1) != '$');
            if (!starts) {
                out.append(c);
                i++;
                continue;
            }
            int end = i;
            while (end < condition.length() && isPathChar(condition.charAt(end))) {
                end++;
            }
            String path = condition.substring(i, end);
            int next = skipSpaces(condition, end);
            boolean function = next < condition.length() && condition.charAt(next) == '(';
            boolean number = c == '.' && path.length() > 1 && Character.isDigit(path.charAt(1));
            out.append(function || number || OPERATORS.contains(path) || path.contains("::")
                    ? path : resolve(context, path));
            i = end;
        }
        return out.toString();
    }

    /** {@code relative} resolved from the absolute path {@code context}. */
    private static String resolve(String context, String relative) {
        List<String> steps = new ArrayList<>();
        for (String step : context.split("/")) {
            if (!step.isEmpty()) {
                steps.add(step);
            }
        }
        for (String step : relative.split("/")) {
            if (step.equals("..")) {
                if (!steps.isEmpty()) {
                    steps.remove(steps.size() - 1);
                }
            } else if (!step.isEmpty() && !step.equals(".")) {
                steps.add(step);
            }
        }
        return "/" + String.join("/", steps);
    }

    private static boolean isPathChar(char c) {
        return isNameChar(c) || c == '/';
    }

    /** Index of the ')' matching the '(' at {@code open}, or -1 when unbalanced. */
    static int closingParen(String expr, int open) {
        int depth = 0;
        for (int i = open; i < expr.length(); i++) {
            char c = expr.charAt(i);
            if (c == '\'' || c == '"') {
                i = stringEnd(expr, i) - 1;
            } else if (c == '(' || c == '[') {
                depth++;
            } else if (c == ')' || c == ']') {
                if (--depth == 0) {
                    return i;
                }
            }
        }
        return -1;
    }

    /** Top-level arguments of a call, exactly as written (white space kept). */
    static List<String> splitArguments(String inside) {
        List<String> args = new ArrayList<>();
        int depth = 0;
        int start = 0;
        for (int i = 0; i < inside.length(); i++) {
            char c = inside.charAt(i);
            if (c == '\'' || c == '"') {
                i = stringEnd(inside, i) - 1;
            } else if (c == '(' || c == '[') {
                depth++;
            } else if (c == ')' || c == ']') {
                depth--;
            } else if (c == ',' && depth == 0) {
                args.add(inside.substring(start, i));
                start = i + 1;
            }
        }
        args.add(inside.substring(start));
        return args;
    }

    private static int stringEnd(String s, int quote) {
        int end = s.indexOf(s.charAt(quote), quote + 1);
        return end < 0 ? s.length() : end + 1;
    }

    private static int skipSpaces(String s, int from) {
        while (from < s.length() && Character.isWhitespace(s.charAt(from))) {
            from++;
        }
        return from;
    }

    private static boolean isNameChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_' || c == '-' || c == '.' || c == ':';
    }
}
