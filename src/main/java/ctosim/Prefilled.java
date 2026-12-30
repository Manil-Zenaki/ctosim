package ctosim;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import org.javarosa.core.model.FormDef;
import org.javarosa.core.model.condition.EvaluationContext;
import org.javarosa.core.model.condition.IFunctionHandler;
import org.javarosa.core.model.data.IAnswerData;
import org.javarosa.core.model.instance.TreeElement;
import org.javarosa.core.model.instance.TreeReference;
import org.javarosa.xpath.expr.XPathFuncExpr;
import org.javarosa.xpath.expr.XPathPathExpr;

/**
 * The calculation of a question that the enumerator can change: once the question has been reached,
 * it gives the answer that the question holds. See specs/07-form-walker.md, Amendment 25.
 */
final class Prefilled implements IFunctionHandler {

    /** The internal function around these calculations: a number that keeps them apart, then the calculation. */
    static final String NAME = "ctosim-prefill";

    private final FormDef def;
    private final Set<TreeElement> reached = Collections.newSetFromMap(new IdentityHashMap<>());

    Prefilled(FormDef def) {
        this.def = def;
    }

    /**
     * From now on, the calculation of the question at {@code ref} no longer changes it. Whether the
     * question is one of these and had already been reached.
     */
    static boolean reach(FormDef def, TreeReference ref) {
        if (def.getEvaluationContext().getFunctionHandlers().get(NAME) instanceof Prefilled prefilled) {
            return !prefilled.reached.add(def.getMainInstance().resolveReference(ref));
        }
        return false;
    }

    @Override
    public String getName() {
        return NAME;
    }

    @Override
    public List<Class<?>[]> getPrototypes() {
        return List.of();
    }

    @Override
    public boolean rawArgs() {
        return true;
    }

    @Override
    public Object eval(Object[] args, EvaluationContext ec) {
        if (!reached.isEmpty() && ec.getContextRef() != null) {
            TreeElement node = def.getMainInstance().resolveReference(ec.getContextRef());
            if (node != null && reached.contains(node)) {
                IAnswerData held = node.getValue();
                return held == null ? "" : XPathPathExpr.unpackValue(held);
            }
        }
        return XPathFuncExpr.unpack(args[1]);
    }
}
