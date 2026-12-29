package ctosim;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import org.javarosa.core.model.FormDef;
import org.javarosa.core.model.GroupDef;
import org.javarosa.core.model.IFormElement;
import org.javarosa.core.model.ItemsetBinding;
import org.javarosa.core.model.QuestionDef;
import org.javarosa.core.model.condition.EvaluationContext;
import org.javarosa.core.model.data.IAnswerData;
import org.javarosa.core.model.data.MultipleItemsData;
import org.javarosa.core.model.instance.DataInstance;
import org.javarosa.core.model.instance.TreeElement;
import org.javarosa.core.model.instance.TreeReference;
import org.javarosa.xpath.XPathParseTool;
import org.javarosa.xpath.expr.XPathBinaryOpExpr;
import org.javarosa.xpath.expr.XPathExpression;
import org.javarosa.xpath.expr.XPathFilterExpr;
import org.javarosa.xpath.expr.XPathFuncExpr;
import org.javarosa.xpath.expr.XPathPathExpr;
import org.javarosa.xpath.expr.XPathStep;
import org.javarosa.xpath.expr.XPathUnaryOpExpr;
import org.javarosa.xpath.parser.XPathSyntaxException;

/**
 * Watches the select questions of one interview: the answers that the engine removes when it reads
 * their choices again, those it would remove in another order of calculation or at a later visit, and
 * the questions that offer nothing (spec 07, Amendments 17 and 18). It changes nothing in the form.
 */
final class ChoiceWatch {

    /** An answered question whose choices some expression reads again: the engine may empty it at any time. */
    private static final class Held {
        private final TreeReference ref;
        private final TreeElement node;
        private final FormExpressions.Choices choices;
        private final boolean multiple;
        private String answer = "";

        private Held(TreeReference ref, TreeElement node, FormExpressions.Choices choices, boolean multiple) {
            this.multiple = multiple;
            this.ref = ref;
            this.node = node;
            this.choices = choices;
        }
    }

    private final int number;
    private final FormExpressions expressions;
    private final FormDef def;
    private final Map<String, Held> held = new LinkedHashMap<>();
    private final Map<String, LostAnswer> found = new LinkedHashMap<>();
    private List<LostAnswer> lost = List.of();
    private final Map<String, EmptyChoiceList> empty = new LinkedHashMap<>();
    private final Set<String> examined = new HashSet<>();
    private final Map<String, List<TreeReference>> references = new HashMap<>();
    /** Above 0 while a repair changes answers on purpose. */
    private int paused;
    private boolean repaired;
    private boolean trying;
    private boolean stopped;

    ChoiceWatch(int number, FormExpressions expressions, FormDef def) {
        this.number = number;
        this.expressions = expressions;
        this.def = def;
    }

    List<LostAnswer> lost() {
        return lost;
    }

    List<EmptyChoiceList> empty() {
        return List.copyOf(empty.values());
    }

    /** The interview is over: what a correction does to the answers is not the form's doing. */
    void stop() {
        stopped = true;
    }

    void pause() {
        paused++;
    }

    void resume() {
        if (--paused == 0) {
            held.values().forEach(h -> h.answer = text(h.node.getValue()));
        }
    }

    /** Whether answers are being tried, so that what the form offers means nothing. */
    void trying(boolean on) {
        trying = on;
    }

    /** A repair changed answers: those that are no longer offered were changed on purpose. */
    void repaired() {
        repaired = true;
    }

    // --- Questions without any choice ---------------------------------------------------

    void examine(TreeReference ref, boolean nothing, boolean required) {
        examined.add(ref.toString(true));
        if (nothing) {
            empty(ref, required);
        }
    }

    boolean examined(TreeReference ref) {
        return examined.contains(ref.toString(true));
    }

    void empty(TreeReference ref, boolean required) {
        FormExpressions.Choices choices = expressions.choices(generic(ref));
        if (stopped || trying || choices == null || empty.containsKey(ref.toString(true))) {
            return;
        }
        Map<String, String> values = new LinkedHashMap<>();
        List<String> texts = new ArrayList<>(List.of(choices.filterXPath()));
        texts.addAll(choices.searchArguments());
        for (String text : texts) {
            values(text, ref, null).forEach(values::putIfAbsent);
        }
        values.remove(ref.getNameLast());
        empty.put(ref.toString(true), new EmptyChoiceList(number, ref.getNameLast(), ref.toString(true), required,
                choices.filter(), choices.search(), Collections.unmodifiableMap(values)));
    }

    // --- Answers that the form erases ---------------------------------------------------

    /** Gives {@code data} to the question at {@code ref} through {@code act}, and looks at what the form does. */
    boolean giving(TreeReference ref, IAnswerData data, BooleanSupplier act) {
        if (stopped || paused > 0) {
            return act.getAsBoolean();
        }
        FormExpressions.Choices choices = filtered(ref);
        if (choices == null || !choices.readAgain()) {
            return watching(ref, act);
        }
        TreeElement node = def.getMainInstance().resolveReference(ref);
        String given = text(data);
        Map<String, String> values = values(choices.filterXPath(), ref, given);
        List<String> early = choices.readers().isEmpty() || !def.evaluateConstraint(ref, data) ? List.of()
                : refusedEarly(ref, node, data, choices);
        if (!watching(ref, act)) {
            return false;
        }
        String kept = text(node.getValue());
        List<String> gone = without(given, kept, several(data));
        if (!gone.isEmpty()) {
            record(ref, choices, LostAnswer.Cause.ERASED, given, gone, values);
        } else if (!early.isEmpty()) {
            record(ref, choices, LostAnswer.Cause.ORDER, given, early, values);
        }
        Held h = held.computeIfAbsent(ref.toString(true), k -> new Held(ref, node, choices, several(data)));
        h.answer = kept;
        return true;
    }

    /** Changes the question at {@code ref} otherwise than by an answer. */
    void changing(TreeReference ref, Runnable act) {
        if (stopped || paused > 0) {
            act.run();
            return;
        }
        watching(ref, () -> {
            act.run();
            return true;
        });
        settled(ref);
    }

    /** The question at {@code ref} is done: what it holds now is its answer. */
    void settled(TreeReference ref) {
        Held h = held.get(ref.toString(true));
        if (h != null) {
            h.answer = text(h.node.getValue());
        }
    }

    /** Runs {@code act} and records the answers to other questions that it makes the form erase. */
    private boolean watching(TreeReference ref, BooleanSupplier act) {
        if (held.isEmpty()) {
            return act.getAsBoolean();
        }
        String self = ref.toString(true);
        Map<Held, Map<String, String>> before = new LinkedHashMap<>();
        held.forEach((path, h) -> {
            if (!h.answer.isEmpty() && !path.equals(self)) {
                before.put(h, values(h.choices.filterXPath(), h.ref, h.answer));
            }
        });
        boolean done = act.getAsBoolean();
        before.forEach((h, values) -> {
            String kept = text(h.node.getValue());
            if (!kept.equals(h.answer)) {
                List<String> gone = without(h.answer, kept, h.multiple);
                if (!gone.isEmpty() && !expressions.of(generic(h.ref)).containsKey("calculation")) {
                    record(h.ref, h.choices, LostAnswer.Cause.ERASED, h.answer, gone, values);
                }
                h.answer = kept;
            }
        });
        return done;
    }

    private void record(TreeReference ref, FormExpressions.Choices choices, LostAnswer.Cause cause, String answer,
                        List<String> gone, Map<String, String> values) {
        LostAnswer known = found.get(ref.toString(true));
        if (known == null || cause.compareTo(known.cause()) < 0) {
            found.put(ref.toString(true), new LostAnswer(number, ref.getNameLast(), ref.toString(true), cause, answer,
                    List.copyOf(gone), choices.filter(), Collections.unmodifiableMap(values),
                    Collections.unmodifiableMap(columns(ref, choices, gone.get(0))), choices.readers()));
        }
    }

    /** The values of {@code data} not offered when the question holds it and nothing was computed from it yet. */
    private List<String> refusedEarly(TreeReference ref, TreeElement node, IAnswerData data,
                                      FormExpressions.Choices choices) {
        IAnswerData before = node.getValue();
        node.setValue(data);
        try {
            return refused(ref, data);
        } finally {
            node.setValue(before);
        }
    }

    /** Looks for the answers that a new visit would lose, then puts the records in form order. */
    void endOfInterview() {
        List<LostAnswer> ordered = new ArrayList<>();
        collect(def, new EvaluationContext(def.getMainInstance()), null, ordered);
        ordered.addAll(found.values()); // of instances that no longer exist
        lost = List.copyOf(ordered);
    }

    private void collect(IFormElement parent, EvaluationContext context, TreeReference around, List<LostAnswer> to) {
        if (parent.getChildren() == null) {
            return;
        }
        for (IFormElement child : parent.getChildren()) {
            if (child instanceof GroupDef group && group.getRepeat()) {
                for (TreeReference instance : nodes(context, group.getBind().getReference(), around)) {
                    collect(group, context, instance, to);
                }
            } else if (child instanceof QuestionDef question && question.getBind() != null) {
                for (TreeReference ref : nodes(context, question.getBind().getReference(), around)) {
                    FormExpressions.Choices choices = filtered(ref);
                    if (choices != null) {
                        String path = ref.toString(true);
                        if (!found.containsKey(path) && !repaired) {
                            comeBack(ref, choices);
                        }
                        LostAnswer record = found.remove(path);
                        if (record != null) {
                            to.add(record);
                        }
                    }
                }
            } else {
                collect(child, context, around, to);
            }
        }
    }

    private void comeBack(TreeReference ref, FormExpressions.Choices choices) {
        TreeElement node = def.getMainInstance().resolveReference(ref);
        if (node == null || !node.isRelevant() || node.getValue() == null) {
            return;
        }
        String answer = text(node.getValue());
        List<String> gone = refused(ref, node.getValue());
        if (!gone.isEmpty()) {
            record(ref, choices, LostAnswer.Cause.RETURN, answer, gone, values(choices.filterXPath(), ref, answer));
        }
    }

    private static List<TreeReference> nodes(EvaluationContext context, Object bound, TreeReference around) {
        TreeReference ref = (TreeReference) bound;
        List<TreeReference> nodes = context.expandReference(around == null ? ref : ref.contextualize(around));
        return nodes == null ? List.of() : nodes;
    }

    // --- What a question offers -----------------------------------------------------------

    /** How the choices of the question at {@code ref} are filtered, or null without a filter or with search(). */
    private FormExpressions.Choices filtered(TreeReference ref) {
        FormExpressions.Choices choices = expressions.choices(generic(ref));
        return choices == null || choices.filterXPath().isEmpty() || !choices.search().isEmpty()
                || choices.filterXPath().contains("random(") ? null : choices; // a draw would change the data
    }

    /** The values of {@code data} that the question at {@code ref} does not offer now. */
    private List<String> refused(TreeReference ref, IAnswerData data) {
        QuestionDef question = FormDef.findQuestionByRef(ref, def);
        ItemsetBinding itemset = question == null ? null : question.getDynamicChoices();
        if (itemset == null) {
            return List.of();
        }
        Set<String> offered = new HashSet<>();
        try {
            EvaluationContext context = new EvaluationContext(def.getEvaluationContext(),
                    itemset.contextRef.contextualize(ref));
            for (TreeReference item : itemset.nodesetExpr.evalNodeset(def.getMainInstance(), context)) {
                offered.add(value(itemset, item));
            }
        } catch (RuntimeException e) {
            return List.of(); // the engine reports the error where it matters
        }
        List<String> refused = new ArrayList<>(values(data));
        refused.removeAll(offered);
        return refused;
    }

    private String value(ItemsetBinding itemset, TreeReference item) {
        return itemset.valueExpr.evalReadable(source(itemset), new EvaluationContext(def.getEvaluationContext(), item));
    }

    private DataInstance<?> source(ItemsetBinding itemset) {
        String name = itemset.nodesetRef.getInstanceName();
        return name == null ? def.getMainInstance() : def.getNonMainInstance(name);
    }

    /** The columns of the list that the filter uses, for the choice {@code value}. */
    private Map<String, String> columns(TreeReference ref, FormExpressions.Choices choices, String value) {
        Map<String, String> result = new LinkedHashMap<>();
        QuestionDef question = FormDef.findQuestionByRef(ref, def);
        ItemsetBinding itemset = question == null ? null : question.getDynamicChoices();
        XPathExpression filter = parsed(choices.filterXPath());
        if (itemset == null || filter == null) {
            return result;
        }
        try {
            TreeReference all = itemset.nodesetRef.removePredicates();
            EvaluationContext context = new EvaluationContext(def.getEvaluationContext(),
                    itemset.contextRef.contextualize(ref));
            for (TreeReference item : context.expandReference(all.isAbsolute() ? all
                    : all.contextualize(itemset.contextRef.contextualize(ref)))) {
                if (!value(itemset, item).equals(value)) {
                    continue;
                }
                Set<String> names = new LinkedHashSet<>();
                columns(filter, names);
                for (String name : names) {
                    List<TreeReference> cells = context.expandReference(item.extendRef(name, TreeReference.INDEX_UNBOUND));
                    IAnswerData cell = cells == null || cells.isEmpty() ? null : context.resolveReference(cells.get(0)).getValue();
                    result.put(name, text(cell));
                }
                return result;
            }
        } catch (RuntimeException e) {
            result.clear(); // a list the engine cannot go through without its filter
        }
        return result;
    }

    // --- The fields that a filter refers to -------------------------------------------------

    /** The fields of the form in {@code expression}, by name, with their values; {@code answer} for the question. */
    private Map<String, String> values(String expression, TreeReference ref, String answer) {
        Map<String, String> result = new LinkedHashMap<>();
        for (TreeReference mention : references.computeIfAbsent(expression, this::fields)) {
            TreeReference at;
            try {
                at = mention.isAbsolute() ? mention : mention.anchor(ref);
            } catch (RuntimeException e) {
                continue; // a reference the engine cannot place
            }
            if (at == null || result.containsKey(at.getNameLast())) {
                continue;
            }
            if (at.genericize().equals(ref.genericize())) {
                result.put(at.getNameLast(), answer == null ? "" : answer);
                continue;
            }
            List<TreeReference> nodes = new EvaluationContext(def.getMainInstance()).expandReference(at.contextualize(ref));
            if (nodes != null && nodes.stream().noneMatch(this::isGroup)) { // indexed-repeat() names its repeat
                List<String> texts = new ArrayList<>();
                for (TreeReference node : nodes) {
                    TreeElement element = def.getMainInstance().resolveReference(node);
                    texts.add(element == null ? "" : text(element.getValue()));
                }
                result.put(at.getNameLast(), String.join(" ", texts));
            }
        }
        return result;
    }

    private boolean isGroup(TreeReference node) {
        TreeElement element = def.getMainInstance().resolveReference(node);
        return element != null && element.hasChildren();
    }

    private List<TreeReference> fields(String expression) {
        List<TreeReference> fields = new ArrayList<>();
        XPathExpression parsed = parsed(expression);
        if (parsed != null) {
            visit(parsed, ref -> {
                if (ref.getInstanceName() == null && (ref.isAbsolute() || ref.getRefLevel() > 0)) {
                    TreeReference plain = ref.removePredicates();
                    fields.add(plain);
                }
            });
        }
        return fields;
    }

    private static void columns(XPathExpression filter, Set<String> names) {
        visit(filter, ref -> {
            if (!ref.isAbsolute() && ref.getRefLevel() == 0 && ref.size() == 1
                    && ref.getContext() != TreeReference.CONTEXT_ORIGINAL) {
                names.add(ref.getNameLast());
            }
        });
    }

    private static XPathExpression parsed(String expression) {
        try {
            return expression.isBlank() ? null : XPathParseTool.parseXPath(expression);
        } catch (XPathSyntaxException e) {
            return null; // refused by the engine when the form was loaded, or not an expression
        }
    }

    /** The node references of an expression, in the order they are written. */
    private static void visit(XPathExpression expression, java.util.function.Consumer<TreeReference> to) {
        if (expression instanceof XPathBinaryOpExpr op) {
            visit(op.a, to);
            visit(op.b, to);
        } else if (expression instanceof XPathUnaryOpExpr op) {
            visit(op.a, to);
        } else if (expression instanceof XPathFuncExpr function) {
            for (XPathExpression argument : function.args) {
                visit(argument, to);
            }
        } else if (expression instanceof XPathFilterExpr filter) {
            visit(filter.x, to);
            for (XPathExpression predicate : filter.predicates) {
                visit(predicate, to);
            }
        } else if (expression instanceof XPathPathExpr path) {
            try {
                to.accept(path.getReference());
            } catch (RuntimeException e) {
                if (path.filtExpr != null) { // not a plain reference
                    visit(path.filtExpr, to);
                }
            }
            for (XPathStep step : path.steps) {
                for (XPathExpression predicate : step.predicates) {
                    visit(predicate, ref -> {
                        if (ref.isAbsolute()) {
                            to.accept(ref);
                        }
                    });
                }
            }
        }
    }

    // --- Values -------------------------------------------------------------------------------

    private static String generic(TreeReference ref) {
        return ref.genericize().toString(false);
    }

    private static String text(IAnswerData value) {
        return value == null ? "" : value.uncast().getString();
    }

    /** The choices of an answer: several for a select_multiple. */
    private static List<String> values(IAnswerData data) {
        String text = text(data);
        if (text.isEmpty()) {
            return List.of();
        }
        return several(data) ? List.of(text.split(" ")) : List.of(text);
    }

    private static boolean several(IAnswerData data) {
        return data instanceof MultipleItemsData;
    }

    /** The values of the answer {@code before} that {@code after} no longer has. */
    private static List<String> without(String before, String after, boolean multiple) {
        if (before.equals(after) || before.isEmpty()) {
            return List.of();
        }
        if (!multiple) {
            return List.of(before);
        }
        List<String> gone = new ArrayList<>(List.of(before.split(" ")));
        gone.removeAll(List.of(after.split(" ")));
        return gone;
    }
}
