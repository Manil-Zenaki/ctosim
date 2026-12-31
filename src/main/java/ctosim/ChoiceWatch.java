package ctosim;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import org.javarosa.core.model.Constants;
import org.javarosa.core.model.FormDef;
import org.javarosa.core.model.GroupDef;
import org.javarosa.core.model.IFormElement;
import org.javarosa.core.model.ItemsetBinding;
import org.javarosa.core.model.QuestionDef;
import org.javarosa.core.model.SelectChoice;
import org.javarosa.core.model.condition.EvaluationContext;
import org.javarosa.core.model.data.IAnswerData;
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
 * Watches the select questions of one interview: the answers that finalisation removes, the pre-filled
 * ones that are not offered, those that another order of calculation would remove, those that search()
 * no longer finds, and the questions that offer nothing (spec 07, Amendments 17 to 19). It changes
 * nothing in the form.
 */
final class ChoiceWatch {

    private final int number;
    private final FormExpressions expressions;
    private final FormDef def;
    /** The values that search() loads for a question now, or null when that cannot be known. */
    private final BiFunction<QuestionDef, TreeReference, List<String>> loaded;
    /** The first record of each question instance, by path: at a finalisation, and during the interview. */
    private final Map<String, LostAnswer> erased = new HashMap<>();
    private final Map<String, LostAnswer> found = new HashMap<>();
    private List<LostAnswer> lost = List.of();
    private final Map<String, EmptyChoiceList> empty = new LinkedHashMap<>();
    private final Set<String> examined = new HashSet<>();
    private final Map<String, List<TreeReference>> references = new HashMap<>();
    /** Above 0 while a repair changes answers on purpose. */
    private int paused;
    private boolean repaired;
    private boolean trying;
    private final Set<String> held = new HashSet<>();
    private boolean finalising;
    private boolean stopped;

    ChoiceWatch(int number, FormExpressions expressions, FormDef def,
                BiFunction<QuestionDef, TreeReference, List<String>> loaded) {
        this.loaded = loaded;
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

    /** The interview is over: from now on, only finalisation is watched. */
    void stop() {
        stopped = true;
    }

    void pause() {
        paused++;
    }

    void resume() {
        paused--;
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
        if (!stopped && !trying && !finalising) {
            recordEmpty(ref, required);
        }
    }

    /** The form is being finalised, or no longer: what is still blank in the end is recorded by blocked(). */
    void finalising(boolean on) {
        finalising = on;
    }

    /** Notes the questions that hold an answer, before a finalisation or the changes that lead to it. */
    void hold() {
        each(def, new EvaluationContext(def.getMainInstance()), null, ref -> {
            if (checked(ref) != null && relevant(ref)
                    && def.getMainInstance().resolveReference(ref).getValue() != null) {
                held.add(ref.toString(true));
            }
        });
    }

    /**
     * Records the required questions that lost the answer they held and offer nothing in its place: the
     * enumerator cannot finalise the form (Amendment 20).
     */
    void blocked() {
        each(def, new EvaluationContext(def.getMainInstance()), null, ref -> {
            if (!held.contains(ref.toString(true)) || !relevant(ref)) {
                return;
            }
            TreeElement node = def.getMainInstance().resolveReference(ref);
            if (node.getValue() == null && node.isRequired() && node.isEnabled()) {
                Collection<String> offered = offered(ref);
                if (offered != null && offered.isEmpty()) {
                    recordEmpty(ref, true);
                }
            }
        });
        held.clear();
    }

    private void recordEmpty(TreeReference ref, boolean required) {
        FormExpressions.Choices choices = expressions.choices(generic(ref));
        if (choices == null || empty.containsKey(ref.toString(true))) {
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

    // --- Filters that change by themselves (Amendment 28) ------------------------------------

    /** The choices made for a question the last time it was asked, with the fields that the filter refers to. */
    record Shown(ItemsetBinding list, List<SelectChoice> choices, Map<String, String> fields) { }

    private final Map<String, Shown> shown = new HashMap<>();
    /** What the filters with random() offer in this attempt to finalise the form. */
    private final Map<String, Collection<String>> drawn = new HashMap<>();

    private boolean moving(TreeReference ref) {
        FormExpressions.Choices choices = filtered(ref);
        return choices != null && choices.moving();
    }

    /** The interview asks the question at {@code ref}: a filter that changes by itself is evaluated again. */
    void asked(TreeReference ref) {
        if (!moving(ref)) {
            return;
        }
        QuestionDef question = FormDef.findQuestionByRef(ref, def);
        if (question == null || question.getDynamicChoices() == null) {
            return;
        }
        question.setDynamicChoices(copy(question.getDynamicChoices())); // the engine keeps the list in the binding
        TreeElement node = def.getMainInstance().resolveReference(ref);
        IAnswerData answer = node.getValue();
        node.setValue(null); // reading the choices makes the engine drop an answer that they do not hold
        try {
            shown.put(ref.toString(true), new Shown(question.getDynamicChoices(),
                    question.getDynamicChoices().getChoices(def, ref), fields(ref)));
        } catch (RuntimeException e) {
            shown.remove(ref.toString(true)); // the engine reports the error when the question is answered
        } finally {
            node.setValue(answer);
        }
        attempt(); // the enumerator was sent back to a question: finalising is another attempt
    }

    /** What {@link #asked} replaced, for {@link #notAsked}; null when nothing was. */
    Shown before(TreeReference ref) {
        return shown.get(ref.toString(true));
    }

    /** The question was not asked after all: it has the choices of {@code before} again. */
    void notAsked(TreeReference ref, Shown before) {
        if (before != null) {
            shown.put(ref.toString(true), before);
        }
    }

    /** The choices of the question the last time it was asked; null when its filter does not change by itself. */
    List<SelectChoice> last(TreeReference ref) {
        Shown last = shown.get(ref.toString(true));
        return last == null ? null : last.choices();
    }

    /** The same, made again when a field that the filter refers to has changed since. */
    List<SelectChoice> current(TreeReference ref) {
        Shown last = shown.get(ref.toString(true));
        if (last != null && !last.fields().equals(fields(ref))) {
            asked(ref);
            last = shown.get(ref.toString(true));
        }
        if (last == null) {
            return null;
        }
        FormDef.findQuestionByRef(ref, def).setDynamicChoices(last.list()); // that of another instance may be there
        return last.choices();
    }

    private Map<String, String> fields(TreeReference ref) {
        return values(expressions.choices(generic(ref)).filterXPath(), ref, null);
    }

    /** From now on, finalising the form draws the filters with random() again. */
    void attempt() {
        drawn.clear();
    }

    static ItemsetBinding copy(ItemsetBinding itemset) {
        ItemsetBinding copy = new ItemsetBinding();
        copy.nodesetRef = itemset.nodesetRef;
        copy.nodesetExpr = itemset.nodesetExpr;
        copy.contextRef = itemset.contextRef;
        copy.labelRef = itemset.labelRef;
        copy.labelExpr = itemset.labelExpr;
        copy.labelIsItext = itemset.labelIsItext;
        copy.valueRef = itemset.valueRef;
        copy.valueExpr = itemset.valueExpr;
        copy.randomize = itemset.randomize;
        copy.randomSeedExpr = itemset.randomSeedExpr;
        copy.copyMode = itemset.copyMode;
        copy.copyExpr = itemset.copyExpr;
        copy.copyRef = itemset.copyRef;
        return copy;
    }

    // --- Answers that are not offered ------------------------------------------------------

    /** Gives {@code data} to the question at {@code ref} through {@code act}; another order may erase it. */
    boolean giving(TreeReference ref, IAnswerData data, BooleanSupplier act) {
        FormExpressions.Choices choices = stopped || paused > 0 ? null : filtered(ref);
        if (choices == null || choices.random() || choices.readers().isEmpty() || !def.evaluateConstraint(ref, data)) {
            return act.getAsBoolean();
        }
        TreeElement node = def.getMainInstance().resolveReference(ref);
        IAnswerData before = node.getValue();
        List<String> early;
        node.setValue(data);
        try {
            early = refused(ref);
        } finally {
            node.setValue(before);
        }
        Map<String, String> values = early.isEmpty() ? Map.of() : values(choices.filterXPath(), ref, text(data));
        if (!act.getAsBoolean()) {
            return false;
        }
        if (!early.isEmpty()) {
            found.putIfAbsent(ref.toString(true), record(ref, choices, LostAnswer.Cause.ORDER, text(data), early, values));
        }
        return true;
    }

    /** The values held by the question at {@code ref} that it does not offer now; none when it is not checked. */
    List<String> notOffered(TreeReference ref) {
        return checked(ref) == null ? List.of() : refused(ref);
    }

    /** Whether the question at {@code ref} holds an answer that its {@code search()} no longer finds. */
    boolean stale(TreeReference ref) {
        return checked(ref) != null && filtered(ref) == null && relevant(ref) && !refused(ref).isEmpty();
    }

    /** The question at {@code ref}, reached with a value, does not offer {@code gone}. */
    void prefilled(TreeReference ref, List<String> gone) {
        if (!stopped) {
            found.put(ref.toString(true), now(ref, LostAnswer.Cause.PREFILLED, gone));
        }
    }

    /** The form is finalised while the question at {@code ref} does not offer {@code gone}. */
    void erased(TreeReference ref, List<String> gone) {
        erased.putIfAbsent(ref.toString(true), now(ref, LostAnswer.Cause.ERASED, gone));
    }

    /** The relevant questions with a choice filter whose answers are no longer offered, in form order. */
    List<TreeReference> toErase() {
        List<TreeReference> refs = new ArrayList<>();
        each(def, new EvaluationContext(def.getMainInstance()), null, ref -> {
            if (filtered(ref) != null && relevant(ref) && !gone(ref).isEmpty()) {
                refs.add(ref);
            }
        });
        return refs;
    }

    /** The values held by the question at {@code ref} that finalising the form erases. */
    List<String> gone(TreeReference ref) {
        return filtered(ref) == null ? List.of() : refused(ref, filtered(ref).random()
                ? drawn.computeIfAbsent(ref.toString(true), k -> evaluated(ref)) : evaluated(ref));
    }

    /** Puts the records in form order, with the answers that search() no longer finds. */
    void finalised() {
        List<LostAnswer> ordered = new ArrayList<>();
        Map<String, LostAnswer> left = new LinkedHashMap<>(found);
        if (!repaired) {
            left.putAll(erased);
        }
        each(def, new EvaluationContext(def.getMainInstance()), null, ref -> {
            LostAnswer record = left.remove(ref.toString(true));
            if (record == null && !repaired && filtered(ref) == null && checked(ref) != null && relevant(ref)) {
                List<String> gone = refused(ref);
                record = gone.isEmpty() ? null : now(ref, LostAnswer.Cause.RETURN, gone);
            }
            if (record != null) {
                ordered.add(record);
            }
        });
        ordered.addAll(left.values()); // of instances that no longer exist
        lost = List.copyOf(ordered);
    }

    private LostAnswer now(TreeReference ref, LostAnswer.Cause cause, List<String> gone) {
        FormExpressions.Choices choices = checked(ref);
        String answer = text(def.getMainInstance().resolveReference(ref).getValue());
        Map<String, String> values = new LinkedHashMap<>();
        for (String text : choices.search().isEmpty() ? List.of(choices.filterXPath()) : choices.searchArguments()) {
            values(text, ref, answer).forEach(values::putIfAbsent);
        }
        return record(ref, choices, cause, answer, gone, values);
    }

    private LostAnswer record(TreeReference ref, FormExpressions.Choices choices, LostAnswer.Cause cause, String answer,
                              List<String> gone, Map<String, String> values) {
        boolean search = !choices.search().isEmpty();
        return new LostAnswer(number, ref.getNameLast(), ref.toString(true), cause, answer, List.copyOf(gone),
                search ? "" : choices.filter(), Collections.unmodifiableMap(values),
                search ? Map.of() : Collections.unmodifiableMap(columns(ref, choices, gone.get(0))),
                search ? List.of() : choices.readers(), choices.search());
    }

    private boolean relevant(TreeReference ref) {
        TreeElement node = def.getMainInstance().resolveReference(ref);
        return node != null && node.isRelevant();
    }

    /** Gives {@code to} every question of the form, with its repeat instances, in order. */
    private static void each(IFormElement parent, EvaluationContext context, TreeReference around,
                             Consumer<TreeReference> to) {
        if (parent.getChildren() == null) {
            return;
        }
        for (IFormElement child : parent.getChildren()) {
            if (child instanceof GroupDef group && group.getRepeat()) {
                for (TreeReference instance : nodes(context, group.getBind().getReference(), around)) {
                    each(group, context, instance, to);
                }
            } else if (child instanceof QuestionDef question && question.getBind() != null) {
                nodes(context, question.getBind().getReference(), around).forEach(to);
            } else {
                each(child, context, around, to);
            }
        }
    }

    private static List<TreeReference> nodes(EvaluationContext context, Object bound, TreeReference around) {
        TreeReference ref = (TreeReference) bound;
        List<TreeReference> nodes = context.expandReference(around == null ? ref : ref.contextualize(around));
        return nodes == null ? List.of() : nodes;
    }

    // --- What a question offers -----------------------------------------------------------

    /** The question at {@code ref} when it has a filter and no search(); else null. */
    private FormExpressions.Choices filtered(TreeReference ref) {
        FormExpressions.Choices choices = checked(ref);
        return choices == null || !choices.search().isEmpty() ? null : choices;
    }

    /** The question at {@code ref} when it is known what it offers and that this can change; else null. */
    private FormExpressions.Choices checked(TreeReference ref) {
        FormExpressions.Choices choices = expressions.choices(generic(ref));
        if (choices == null || choices.search().isEmpty() && choices.filterXPath().isEmpty()) {
            return null;
        }
        QuestionDef question = FormDef.findQuestionByRef(ref, def);
        return question == null || several(question) && Ranking.is(question.getAppearanceAttr()) ? null : choices;
    }

    /** The values held by the question at {@code ref} that it does not offer now. */
    private List<String> refused(TreeReference ref) {
        TreeElement node = def.getMainInstance().resolveReference(ref);
        return node == null || node.getValue() == null ? List.of() : refused(ref, offered(ref));
    }

    private List<String> refused(TreeReference ref, Collection<String> offered) {
        TreeElement node = def.getMainInstance().resolveReference(ref);
        String text = node == null ? "" : text(node.getValue());
        if (text.isEmpty()) {
            return List.of();
        }
        if (offered == null) {
            return List.of();
        }
        QuestionDef question = FormDef.findQuestionByRef(ref, def);
        List<String> refused = new ArrayList<>(several(question) ? List.of(text.trim().split("\\s+")) : List.of(text));
        refused.removeAll(offered);
        return refused;
    }

    /** What the question at {@code ref} offers now, or null when that cannot be known. */
    private Collection<String> offered(TreeReference ref) {
        QuestionDef question = FormDef.findQuestionByRef(ref, def);
        if (!expressions.choices(generic(ref)).search().isEmpty()) {
            return loaded.apply(question, ref);
        }
        List<SelectChoice> last = moving(ref) ? last(ref) : null;
        return last != null ? last.stream().map(SelectChoice::getValue).toList() : evaluated(ref);
    }

    /** What the filter of the question at {@code ref} offers when it is evaluated now; null when it cannot be. */
    private Collection<String> evaluated(TreeReference ref) {
        QuestionDef question = FormDef.findQuestionByRef(ref, def);
        ItemsetBinding itemset = question.getDynamicChoices();
        if (itemset == null) {
            return null;
        }
        Set<String> offered = new HashSet<>();
        try {
            EvaluationContext context = new EvaluationContext(def.getEvaluationContext(),
                    itemset.contextRef.contextualize(ref));
            for (TreeReference item : itemset.nodesetExpr.evalNodeset(def.getMainInstance(), context)) {
                offered.add(value(itemset, item));
            }
        } catch (RuntimeException e) {
            return null; // the engine reports the error where it matters
        }
        return offered;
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
            return expression.isBlank() ? null : XPathParseTool.parseXPath(
                    EngineExpressions.rewriteExpression(expression, new int[] {1_000_000, 1_000_000}, null));
        } catch (XPathSyntaxException e) {
            return null; // refused by the engine when the form was loaded, or not an expression
        }
    }

    /** The node references of an expression, in the order they are written. */
    static void visit(XPathExpression expression, Consumer<TreeReference> to) {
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

    private static boolean several(QuestionDef question) {
        return question.getControlType() == Constants.CONTROL_SELECT_MULTI;
    }
}
