package ctosim;

import java.util.List;
import org.javarosa.core.model.FormDef;
import org.javarosa.core.model.ItemsetBinding;
import org.javarosa.core.model.QuestionDef;
import org.javarosa.core.model.SelectChoice;
import org.javarosa.core.model.condition.ChoiceNameFunctionHandler;
import org.javarosa.core.model.condition.EvaluationContext;
import org.javarosa.core.model.data.IAnswerData;
import org.javarosa.core.model.instance.TreeElement;
import org.javarosa.core.model.instance.TreeReference;
import org.javarosa.model.xform.XPathReference;
import org.javarosa.xpath.XPathConditional;
import org.javarosa.xpath.expr.XPathFuncExpr;
import org.javarosa.xpath.parser.XPathSyntaxException;

/**
 * The engine's {@code jr:choice-name()}, as a phone does it (spec 07, Amendment 19): reading the choices
 * of a question does not empty its answer, and a choice that the filter leaves out has its label too.
 */
final class ChoiceNames extends ChoiceNameFunctionHandler {

    private final FormDef form;

    ChoiceNames(FormDef form) {
        super(form);
        this.form = form;
    }

    @Override
    public Object eval(Object[] args, EvaluationContext ec) {
        String value = XPathFuncExpr.toString(XPathFuncExpr.unpack(args[0]));
        TreeReference ref = question(XPathFuncExpr.toString(XPathFuncExpr.unpack(args[1])), ec);
        QuestionDef question = ref == null ? null : FormDef.findQuestionByRef(ref, form);
        if (question == null || question.getDynamicChoices() == null) {
            return super.eval(args, ec);
        }
        TreeElement node = form.getMainInstance().resolveReference(ref);
        IAnswerData answer = node == null ? null : node.getValue();
        try {
            Object label = super.eval(args, ec);
            return value.isEmpty() || !"".equals(label) ? label : unfiltered(question.getDynamicChoices(), ref, value);
        } finally {
            if (node != null && node.getValue() != answer) {
                node.setValue(answer);
            }
        }
    }

    /** The question's own node, found as the engine finds it. */
    private static TreeReference question(String path, EvaluationContext ec) {
        TreeReference ref;
        try {
            ref = XPathReference.getPathExpr(path).getReference().anchor(ec.getContextRef());
        } catch (RuntimeException e) {
            return null; // the engine reports it
        }
        if (ref.isAmbiguous()) {
            ref = ref.contextualize(ec.getContextRef());
            for (int i = 0; i < ref.size(); i++) {
                if (ref.getMultiplicity(i) == TreeReference.INDEX_UNBOUND) {
                    ref.setMultiplicity(i, 0);
                }
            }
        }
        return ref;
    }

    /** The label of the choice {@code value} of the list without its filter; empty when there is none. */
    String unfiltered(ItemsetBinding itemset, TreeReference ref, String value) {
        ItemsetBinding whole = new ItemsetBinding();
        whole.nodesetRef = itemset.nodesetRef.removePredicates();
        whole.contextRef = itemset.contextRef;
        whole.labelRef = itemset.labelRef;
        whole.labelExpr = itemset.labelExpr;
        whole.labelIsItext = itemset.labelIsItext;
        whole.valueRef = itemset.valueRef;
        whole.valueExpr = itemset.valueExpr;
        whole.copyMode = itemset.copyMode;
        whole.copyExpr = itemset.copyExpr;
        whole.copyRef = itemset.copyRef;
        List<SelectChoice> choices;
        try {
            whole.nodesetExpr = new XPathConditional(expression(whole.nodesetRef));
            choices = whole.getChoices(form, ref);
        } catch (RuntimeException | XPathSyntaxException e) {
            return ""; // a list the engine cannot go through without its filter
        }
        for (SelectChoice choice : choices) {
            if (value.equals(choice.getValue())) {
                String label = choice.getTextID() != null ? form.getLocalizer().getText(choice.getTextID())
                        : choice.getLabelInnerText();
                return label == null ? "" : form.fillTemplateString(label, ref);
            }
        }
        return "";
    }

    private static String expression(TreeReference list) {
        if (list.getInstanceName() == null) {
            return list.toString(false);
        }
        StringBuilder path = new StringBuilder("instance('" + list.getInstanceName() + "')");
        for (int i = 0; i < list.size(); i++) {
            path.append('/').append(list.getName(i));
        }
        return path.toString();
    }
}
