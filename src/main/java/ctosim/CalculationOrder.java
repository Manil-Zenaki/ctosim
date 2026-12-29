package ctosim;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import org.javarosa.core.model.FormDef;
import org.javarosa.core.model.QuickTriggerable;
import org.javarosa.core.model.TriggerableDag;
import org.javarosa.core.model.condition.Triggerable;
import org.javarosa.core.model.instance.TreeElement;
import org.javarosa.core.model.instance.TreeReference;

/**
 * Gives the engine a fixed order for its calculations (spec 06, Amendment 4). The engine only makes
 * sure that a field is computed after those its expression uses; it takes the others from sets
 * ordered by identity hash codes, which change from one run to another.
 */
final class CalculationOrder {

    private static final Field DAG = field(FormDef.class, "dagImpl");
    private static final Field ORDER = field(TriggerableDag.class, "triggerablesDAG");
    private static final Field TRIGGERABLE = field(QuickTriggerable.class, "triggerable");

    private CalculationOrder() {
    }

    /** Orders the calculations of {@code def} as the form does, each still after those it depends on. */
    static void fix(FormDef def) {
        try {
            Object dag = DAG.get(def);
            @SuppressWarnings("unchecked")
            Set<QuickTriggerable> engine = (Set<QuickTriggerable>) ORDER.get(dag);
            ORDER.set(dag, sorted(engine, positions(def.getMainInstance().getRoot())));
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    private record Node(QuickTriggerable quick, Triggerable triggerable, int position, String text) { }

    private static Set<QuickTriggerable> sorted(Set<QuickTriggerable> engine, Map<String, Integer> positions)
            throws IllegalAccessException {
        Map<Triggerable, Node> nodes = new IdentityHashMap<>();
        Map<Triggerable, Integer> waiting = new IdentityHashMap<>(); // how many it still depends on
        for (QuickTriggerable quick : engine) {
            Triggerable t = (Triggerable) TRIGGERABLE.get(quick);
            int position = Integer.MAX_VALUE;
            List<String> targets = new ArrayList<>();
            for (TreeReference target : t.getTargets()) {
                String path = target.genericize().toString(false);
                targets.add(path);
                position = Math.min(position, positions.getOrDefault(path, Integer.MAX_VALUE));
            }
            Collections.sort(targets);
            nodes.put(t, new Node(quick, t, position, t.getClass().getName() + targets + t.getExpr()));
        }
        for (Triggerable t : nodes.keySet()) {
            for (QuickTriggerable next : t.getImmediateCascades()) {
                waiting.merge((Triggerable) TRIGGERABLE.get(next), 1, Integer::sum);
            }
        }
        PriorityQueue<Node> ready = new PriorityQueue<>(Comparator.comparingInt(Node::position).thenComparing(Node::text));
        nodes.forEach((t, node) -> {
            if (!waiting.containsKey(t)) {
                ready.add(node);
            }
        });
        Set<QuickTriggerable> order = new LinkedHashSet<>();
        while (!ready.isEmpty()) {
            Node node = ready.poll();
            order.add(node.quick());
            for (QuickTriggerable next : node.triggerable().getImmediateCascades()) {
                Triggerable t = (Triggerable) TRIGGERABLE.get(next);
                if (waiting.merge(t, -1, Integer::sum) == 0) {
                    ready.add(nodes.get(t));
                }
            }
        }
        if (order.size() != engine.size()) {
            throw new IllegalStateException("calculations left out of the order: " + (engine.size() - order.size()));
        }
        return order;
    }

    /** The place of each element of the form, by path. */
    private static Map<String, Integer> positions(TreeElement root) {
        Map<String, Integer> positions = new HashMap<>();
        number(root, positions);
        return positions;
    }

    private static void number(TreeElement element, Map<String, Integer> positions) {
        positions.putIfAbsent(element.getRef().genericize().toString(false), positions.size());
        for (int i = 0; i < element.getNumChildren(); i++) {
            number(element.getChildAt(i), positions);
        }
    }

    private static Field field(Class<?> type, String name) {
        try {
            Field field = type.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (NoSuchFieldException e) {
            throw new IllegalStateException(e);
        }
    }
}
