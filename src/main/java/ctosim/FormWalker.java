package ctosim;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.TimeZone;
import org.javarosa.core.model.Constants;
import org.javarosa.core.model.FormDef;
import org.javarosa.core.model.FormIndex;
import org.javarosa.core.model.GroupDef;
import org.javarosa.core.model.IFormElement;
import org.javarosa.core.model.ItemsetBinding;
import org.javarosa.core.model.QuestionDef;
import org.javarosa.core.model.SelectChoice;
import org.javarosa.core.model.condition.EvaluationContext;
import org.javarosa.core.model.data.AnswerDataFactory;
import org.javarosa.core.model.data.IAnswerData;
import org.javarosa.core.model.data.MultipleItemsData;
import org.javarosa.core.model.data.SelectMultiData;
import org.javarosa.core.model.data.SelectOneData;
import org.javarosa.core.model.data.StringData;
import org.javarosa.core.model.data.UncastData;
import org.javarosa.core.model.data.helper.Selection;
import org.javarosa.core.model.instance.TreeElement;
import org.javarosa.core.model.instance.TreeReference;
import org.javarosa.form.api.FormEntryController;
import org.javarosa.form.api.FormEntryPrompt;
import org.javarosa.model.xform.XFormSerializingVisitor;
import org.javarosa.xpath.XPathConditional;
import org.javarosa.xpath.XPathParseTool;
import org.javarosa.xpath.expr.XPathBinaryOpExpr;
import org.javarosa.xpath.expr.XPathExpression;
import org.javarosa.xpath.expr.XPathFilterExpr;
import org.javarosa.xpath.expr.XPathFuncExpr;
import org.javarosa.xpath.expr.XPathPathExpr;
import org.javarosa.xpath.expr.XPathStep;
import org.javarosa.xpath.expr.XPathUnaryOpExpr;
import org.javarosa.xpath.parser.XPathSyntaxException;

/** Fills one form from beginning to end. See specs/07-form-walker.md. */
public final class FormWalker {

    static final int MAX_ATTEMPTS = 50;
    /** Draws of an answer other than the first one, before giving up its correction. */
    private static final int CORRECTION_ATTEMPTS = 1_000;
    /** Repairs of blocked questions in one submission, so that contradictory checks end (spec 07, Amendment 14). */
    private static final int MAX_REPAIRS = 20;
    /** Draws of a new answer to a question changed by a repair, and of an answer to the blocked question. */
    private static final int REPAIR_DRAWS = 50;
    private static final int BLOCKER_DRAWS = 20;
    /** Rounds, and questions, when several answers must change together. */
    private static final int JOINT_ROUNDS = 100;
    private static final int JOINT_QUESTIONS = 6;
    /** Converter bind attributes (spec 02, Amendment 3), in {@link FormLoader#CTOSIM_NS}. */
    static final String MINIMUM_SECONDS = "minimum-seconds";
    static final String SPEED_VIOLATIONS = "speed-violations";
    static final int MAX_STEPS = 100_000;
    /** Draws of an answer other than the interview's in a back-check, then the closest numbers tried (spec 15). */
    private static final int OTHER_DRAWS = 50;
    private static final int CLOSEST = 1_000;
    /** Passes of the end-of-form constraint check that may answer questions again (Amendment 5). */
    static final int MAX_CONSTRAINT_PASSES = 5;
    private static final int START_MINUTES = 540;
    private static final int MIN_SECONDS = 5;
    private static final int MAX_SECONDS = 60;

    private final LoadedForm form;
    private final SimulationConfig config;
    private final AnswerGenerator generator;
    private final List<String> configWarnings;
    private final String[] deviceIds;
    /** Generic paths of the questions that set a repeat count (spec 07, Amendment 9). */
    private final Set<String> countQuestions;
    /** Generic paths of every question a repeat count depends on, whatever its type (spec 14, Amendment 7). */
    private final Set<String> countControllers;
    /** Probability that the fault other replaces an eligible answer (spec 14, Amendment 8). */
    private static final double OTHER_PROBABILITY = 0.25;
    /** The modules of the form (spec 14, Amendment 1). */
    private final List<Module> modules;
    /** The select_one questions of a repeat that its count depends on, by generic path (spec 14, Amendment 2). */
    private final Map<String, Extender> extenders;
    /** The "other, specify" text questions of each select question, in form order (spec 14, Amendment 8). */
    private final Map<String, List<TreeReference>> specifyQuestions;
    /** Generic path of each field name of the form (its first occurrence), for ${name} in expressions. */
    private final Map<String, String> paths = new HashMap<>();
    /** The generic paths of the questions, in form order. */
    private final Set<String> questionPaths = new java.util.LinkedHashSet<>();
    /** The rules of config.repairs() by blocked question, without the names of fix that cannot be changed. */
    private final Map<String, RepairRule> repairRules = new HashMap<>();

    public FormWalker(LoadedForm form, SimulationConfig config) {
        this.form = Objects.requireNonNull(form, "form");
        this.config = Objects.requireNonNull(config, "config");
        this.versions = FormVersions.of(form, config);
        this.generator = new AnswerGenerator(config);
        this.deviceIds = deviceIds(config);
        this.countQuestions = countQuestions(form, true);
        this.countControllers = countQuestions(form, false);
        List<Module> found = new ArrayList<>();
        modules(form.newEntryController().getModel().getForm(), found);
        this.modules = List.copyOf(found);
        this.extenders = extenders(form);
        this.specifyQuestions = specifyQuestions(form);

        Set<String> names = new HashSet<>();
        collectNames(form.newEntryController().getModel().getForm().getMainInstance().getRoot(), names);
        List<String> warnings = new ArrayList<>();
        for (String name : config.overriddenFields()) {
            if (!names.contains(name)) {
                warnings.add("configuration: field '" + name + "' does not name any element of form '"
                        + form.formId() + "'");
            }
        }
        collectPaths(form.newEntryController().getModel().getForm().getMainInstance().getRoot(), "", paths);
        Set<String> referenced = new java.util.TreeSet<>();
        for (String name : config.overriddenFields()) {
            FieldOverride override = config.field(name).orElseThrow();
            override.expression().ifPresent(e -> referenced.addAll(references(e)));
            for (OverrideRule rule : override.rules()) {
                referenced.addAll(references(rule.condition()));
                rule.override().expression().ifPresent(e -> referenced.addAll(references(e)));
            }
        }
        for (Correction correction : config.corrections()) {
            if (correction.condition() != null) { // spec 13, Amendment 9
                referenced.addAll(references(correction.condition()));
            }
        }
        for (String name : referenced) {
            if (!names.contains(name) && !config.overriddenFields().contains(name)) {
                warnings.add("configuration: field '" + name + "' (in an expression) does not name any element of form '"
                        + form.formId() + "'");
            }
        }
        warnings.sort(null);
        for (String field : config.consent().map(Consent::fields).orElse(List.of())) {
            if (!names.contains(field)) { // spec 07, Amendment 11
                warnings.add("configuration: consent field '" + field + "' does not name any element of form '"
                        + form.formId() + "'");
            }
        }
        config.enumeratorQuestion().filter(name -> !names.contains(name)).ifPresent(name -> // spec 07, Amendment 16
                warnings.add("configuration: enumeratorQuestion: '" + name + "' does not name any element of form '"
                        + form.formId() + "'"));
        FormDef def = form.newEntryController().getModel().getForm();
        this.language = Languages.of(def, config);
        Languages.warning(def, form.formId(), config).ifPresent(warnings::add);
        List<QuestionDef> ordered = new ArrayList<>();
        questionsInOrder(def, ordered);
        Set<String> questionNames = new HashSet<>();
        for (QuestionDef q : ordered) {
            TreeReference ref = ((TreeReference) q.getBind().getReference()).genericize();
            questionPaths.add(ref.toString(false));
            questionNames.add(ref.getNameLast());
            mayBlock |= form.expressions().mayBlock(ref.toString(false));
        }
        enumeratorLists(ordered);
        for (RepairRule rule : config.repairs()) { // spec 07, Amendment 14
            if (!rule.blocker().equals("*") && !questionNames.contains(rule.blocker())) {
                warnings.add("configuration: repairs: the blocker '" + rule.blocker()
                        + "' does not name any question of form '" + form.formId() + "'");
            }
            List<String> fix = new ArrayList<>();
            for (String name : rule.fix()) {
                if (Fieldwork.correctable(def, def, name) && !config.id().equals(java.util.Optional.of(name))
                        && !(config.consent().isPresent() && config.consent().get().fields().contains(name))
                        && !(config.visits().isPresent() && (name.equals(config.visits().get().field())
                                || name.equals(config.visits().get().number())))) {
                    fix.add(name);
                } else {
                    warnings.add("configuration: repairs: '" + name + "' (in fix) does not name a question that can be"
                            + " changed in form '" + form.formId() + "'; it is ignored");
                }
            }
            if (rule.fix().isEmpty() || !fix.isEmpty()) {
                repairRules.put(rule.blocker(), new RepairRule(rule.blocker(), fix));
            } else {
                repairRules.put(rule.blocker(), null); // nothing can be changed
            }
        }
        Set<String> unchecked = new HashSet<>(); // spec 07, Amendment 19
        for (QuestionDef q : ordered) {
            String path = ((TreeReference) q.getBind().getReference()).genericize().toString(false);
            FormExpressions.Choices choices = form.expressions().choices(path);
            if (choices != null && choices.search().isEmpty() && choices.random() && unchecked.add(path)) {
                warnings.add("field '" + path.substring(path.lastIndexOf('/') + 1) + "' (" + path + "): its answers can be "
                        + "erased when the form is finalised, because its choice filter uses random() and is drawn again then");
            }
        }
        this.configWarnings = List.copyOf(warnings);
    }

    /** The version of each interview, and the enumerators whose tablet is never updated (spec 07, Amendment 27). */
    private final FormVersions versions;
    private final Set<Integer> outdated = new HashSet<>();
    /** The form's own name of the language of the interviews, or null for the default one. */
    private final String language;

    /** From now on, this enumerator's tablet keeps the previous version of the form (spec 14, Amendment 9). */
    void outdated(int enumerator) {
        outdated.add(enumerator);
    }

    /** Whether the form has a note that can be required (spec 07, Amendment 21). */
    private boolean mayBlock;

    /** Names of the select questions that filter the list of enumerators (spec 07, Amendment 16). */
    private final Set<String> enumeratorLists = new HashSet<>();

    /** Finds the select questions that the enumerator's choices depend on, directly or not. */
    private void enumeratorLists(List<QuestionDef> questions) {
        Map<String, QuestionDef> selects = new HashMap<>();
        Deque<QuestionDef> pending = new ArrayDeque<>();
        for (QuestionDef q : questions) {
            TreeReference ref = ((TreeReference) q.getBind().getReference()).genericize();
            if (q.getControlType() == Constants.CONTROL_SELECT_ONE || q.getControlType() == Constants.CONTROL_SELECT_MULTI
                    || q.getControlType() == Constants.CONTROL_RANK) {
                selects.put(ref.toString(false), q);
            }
            if (config.enumeratorQuestion().filter(ref.getNameLast()::equals).isPresent()) {
                pending.add(q);
            }
        }
        while (!pending.isEmpty()) {
            org.javarosa.core.model.ItemsetBinding itemset = pending.poll().getDynamicChoices();
            if (itemset == null) {
                continue;
            }
            for (TreeReference trigger : itemset.nodesetExpr.getTriggers(itemset.contextRef)) {
                QuestionDef upper = trigger.getInstanceName() != null ? null
                        : selects.get(trigger.genericize().toString(false));
                if (upper != null && enumeratorLists.add(trigger.getNameLast())) {
                    pending.add(upper);
                }
            }
        }
        config.enumeratorQuestion().ifPresent(enumeratorLists::remove);
    }

    /**
     * What a blocked question depends on: the questions its constraint and relevance refer to, in the
     * order a repair tries them; the fields they refer to, calculations included; and whether the
     * constraint refers to the question's own answer.
     */
    private record Cited(List<String> questions, List<TreeReference> fields, boolean self) { }

    private final Map<String, Cited> cited = new java.util.concurrent.ConcurrentHashMap<>();

    /** The fields an expression refers to, in order of appearance, seen from {@code ref}. */
    private static List<TreeReference> fieldsOf(String expression, TreeReference ref) {
        List<TreeReference> mentioned = new ArrayList<>();
        try {
            collectReferences(XPathParseTool.parseXPath(expression), mentioned, false);
        } catch (XPathSyntaxException e) {
            return List.of(); // reported by the engine when it parses the form
        }
        List<TreeReference> fields = new ArrayList<>();
        for (TreeReference mention : mentioned) {
            try {
                TreeReference absolute = mention.isAbsolute() ? mention : mention.anchor(ref);
                if (absolute != null && absolute.getInstanceName() == null) {
                    fields.add(absolute.genericize());
                }
            } catch (RuntimeException e) {
                // a reference the engine cannot place
            }
        }
        return fields;
    }

    private Cited cited(TreeReference blocked) {
        return cited(blocked, false, false);
    }

    /**
     * {@code subject}: without the groups around the question when it says by itself what it is about: a
     * note by its own relevance or its constraint (Amendments 22 and 24), another question by a field or an
     * answer that they refer to (Amendment 23).
     */
    private Cited cited(TreeReference blocked, boolean subject, boolean note) {
        TreeReference generic = blocked.genericize();
        String own = generic.toString(false);
        return cited.computeIfAbsent(subject ? own + " alone" : own, k -> {
            List<TreeReference> direct = new ArrayList<>(fieldsOf(form.constraints().getOrDefault(own, "true()"), generic));
            boolean self = direct.stream().anyMatch(r -> r.toString(false).equals(own));
            Map<String, String> relevances = form.relevances();
            for (TreeReference at = generic; at != null && at.size() > 0; at = at.getParentRef()) {
                String relevance = relevances.get(at.toString(false));
                if (relevance != null) {
                    direct.addAll(fieldsOf(relevance, at));
                }
                if (subject && at == generic && (note && relevance != null || !direct.isEmpty())) {
                    break;
                }
            }
            Set<String> questions = new java.util.LinkedHashSet<>();
            Map<String, TreeReference> fields = new LinkedHashMap<>();
            Deque<TreeReference> calculated = new ArrayDeque<>();
            Set<String> reached = new java.util.LinkedHashSet<>();
            for (TreeReference r : direct) {
                String path = r.toString(false);
                if (!path.equals(own) && fields.putIfAbsent(path, r) == null) {
                    if (questionPaths.contains(path)) {
                        questions.add(path);
                    } else {
                        calculated.add(r);
                    }
                }
            }
            while (!calculated.isEmpty()) {
                TreeReference at = calculated.poll();
                String calculation = form.calculations().get(at.toString(false));
                for (TreeReference r : calculation == null ? List.<TreeReference>of() : fieldsOf(calculation, at)) {
                    String path = r.toString(false);
                    if (!path.equals(own) && fields.putIfAbsent(path, r) == null) {
                        if (questionPaths.contains(path)) {
                            reached.add(path);
                        } else {
                            calculated.add(r);
                        }
                    }
                }
            }
            questions.addAll(reached);
            return new Cited(List.copyOf(questions), List.copyOf(fields.values()), self);
        });
    }

    public List<String> configWarnings() {
        return configWarnings;
    }

    public Submission walk(int number) {
        if (number < 1) {
            throw new IllegalArgumentException("submission numbers start at 1: " + number);
        }
        // Stored date-times carry the offset of the JVM's default zone (spec 07, Amendment 1).
        TimeZone previous = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone(config.timeZone()));
        try {
            return new Walk(number, null, null, Injection.NONE).run();
        } finally {
            TimeZone.setDefault(previous);
        }
    }

    /**
     * The survey ids given at the question during one plan (spec 13, Amendment 2): the ids already
     * received and how many submissions got one that was used before.
     */
    static final class IdHistory {
        final Set<String> received = new HashSet<>();
        int reused;
        /** The upper questions of the id's cascade, by name (spec 13, Amendment 3). */
        final Map<String, Upper> uppers = new HashMap<>();
        /** The questions of a place, the highest first and the village question last (spec 13, Amendment 4). */
        final List<String> levels = new ArrayList<>();
        /** The located villages, or null. */
        VillageMap villages;

        /** A copy whose received ids can change without changing this history's. */
        IdHistory copy() {
            IdHistory copy = new IdHistory();
            copy.received.addAll(received);
            copy.reused = reused;
            copy.uppers.putAll(uppers);
            copy.levels.addAll(levels);
            copy.villages = villages;
            return copy;
        }
    }

    /**
     * An enumerator's place of the day, given to one walk, and what the walk did with it (spec 13,
     * Amendment 4; spec 14, Amendment 4). Use a fresh route for each walk.
     */
    static final class Route {
        /** The place of the day to keep, by question; null for the enumerator's first interview of a day. */
        final Map<String, String> place;
        /** For a trip: the coordinates of the previous interview's village, and how far the village must be. */
        final double[] travelFrom;
        final double travelMetres;
        /** The place the walk answers, once decided at the first question of the place; null: drawn as usual. */
        Map<String, String> plan;
        boolean decided;
        /** Set when the village of the day was no longer viable. */
        boolean moved;
        /** Set when a trip found no village far enough. */
        boolean noCandidate;

        Route(Map<String, String> place, double[] travelFrom, double travelMetres) {
            this.place = place;
            this.travelFrom = travelFrom;
            this.travelMetres = travelMetres;
        }

        Route fresh() {
            return new Route(place, travelFrom, travelMetres);
        }
    }

    /**
     * What injected problems change in one walk (spec 14): a factor on the clock's advances, location
     * questions never left blank, answers given to questions by name, and the faults and outlier of
     * Amendment 1. A walk also reports here what it changed; use a fresh injection for each walk.
     */
    static final class Injection {
        static final Injection NONE = new Injection(1, false, Map.of());

        private final double timeFactor;
        private final boolean keepLocations;
        private final Map<String, String> answers;
        /** Multiplies the probability of a speed violation (tooFast). */
        double violationFactor = 1;
        boolean skipModules;
        boolean dontKnow;
        /** Answers with the team's "refused" codes (refuse). */
        boolean refuseAnswers;
        /** Ticks "Other" and types an offered choice in its "specify" question (other). */
        boolean other;
        /** The question that gets an outlier value at its first instance, or null. */
        String outlierField;
        /** When set, the questions that could get an outlier are listed in {@link #eligible}. */
        boolean collectEligible;
        final List<String> eligible = new ArrayList<>();
        /** What faults and the outlier changed, in walk order. */
        final List<Change> changes = new ArrayList<>();
        /** Set when the outlier question got no value of its interval that the engine accepts. */
        boolean outlierRefused;
        /** The respondent refuses although they would consent (fakeRefusal). */
        boolean refuse;
        /** Shortens rosters built by "add another" questions (skipModules); off for their clean walk. */
        boolean shortenRosters = true;
        /** The repeats whose roster this walk shortened. */
        final Set<String> shortened = new java.util.LinkedHashSet<>();
        /** Screen seconds after which the walk pauses once (leftOpen), or NaN for no pause. */
        double pauseAt = Double.NaN;
        /** How long the pause lasts. */
        Duration pauseLength = Duration.ZERO;
        /** When the pause began, once it has. */
        LocalDateTime pausedAt;
        /** The place of the day, or null outside the fieldwork plan's villages. */
        Route route;
        /** A failed visit of a household found later: its reason is never final (spec 13, Amendment 6). */
        boolean notFinal;
        /** At a revisit, the first visit's answers before the availability question, by path (spec 13, A7). */
        Map<String, String> replay;
        /** The form is opened again after its finalisation (spec 13, Amendment 8), or null. */
        Reopening reopening;
        /** The interview a back-check repeats (spec 15), or null. */
        Guide guide;
        /** Set by the walk when it was, with at least one answer corrected. */
        boolean reopened;
        /** The questions of the corrections due whose instance or condition no answer met (spec 13, Amendment 9). */
        final Set<String> unmatched = new java.util.HashSet<>();
        /** When set, the walk records here its answers before the availability question, by path. */
        Map<String, String> recorded;

        Injection(double timeFactor, boolean keepLocations, Map<String, String> answers) {
            this.timeFactor = timeFactor;
            this.keepLocations = keepLocations;
            this.answers = answers;
        }

        double timeFactor() {
            return timeFactor;
        }

        boolean keepLocations() {
            return keepLocations;
        }

        Map<String, String> answers() {
            return answers;
        }

        /** A fresh injection with the same settings and other given answers. */
        Injection withAnswers(Map<String, String> given) {
            return copy(timeFactor, given);
        }

        /** A fresh injection with the same settings and another time factor. */
        Injection with(double factor) {
            return copy(factor, answers);
        }

        private Injection copy(double factor, Map<String, String> given) {
            Injection copy = new Injection(factor, keepLocations, given);
            copy.violationFactor = violationFactor;
            copy.skipModules = skipModules;
            copy.dontKnow = dontKnow;
            copy.refuseAnswers = refuseAnswers;
            copy.other = other;
            copy.outlierField = outlierField;
            copy.refuse = refuse;
            copy.shortenRosters = shortenRosters;
            copy.pauseAt = pauseAt;
            copy.pauseLength = pauseLength;
            copy.route = route == null ? null : route.fresh();
            copy.notFinal = notFinal;
            copy.replay = replay;
            copy.reopening = reopening;
            copy.guide = guide;
            copy.recorded = recorded == null ? null : new java.util.LinkedHashMap<>();
            return copy;
        }
    }

    /** How a question of a back-check is answered from its interview (spec 15). */
    enum HintKind {
        /** The interview's answer. */
        SAME,
        /** Another answer. */
        OTHER,
        /** Another answer, close to the interview's when it is a number. */
        CLOSE,
        /** One value for each back-checker. */
        PERSON
    }

    /** The interview's answer, or the back-checker's number; {@code fixed} when no repair can change it. */
    record Hint(HintKind kind, String value, boolean fixed, SplittableRandom random) { }

    /** What a back-check's walk knows of the interview it checks (spec 15). */
    interface Guide {
        String username();

        /** How to answer the question at {@code ref}; null: as usual. */
        Hint at(TreeReference ref);

        /** The question at {@code ref} was given another answer than the interview's, for {@link HintKind#CLOSE}. */
        void differs(TreeReference ref);

        /** The number of instances of a repeat the enumerator extends, or -1: as usual. */
        int instances(TreeReference parent, String repeat);
    }

    /** One answer changed by a fault or an outlier (spec 14, Amendment 1). */
    record Change(String problem, String field, String value, String clean, String path) { }

    /**
     * A finalised form opened again to correct answers (spec 13, Amendment 8): the corrections due, the
     * wait after the first finalisation and the seconds it takes to open the form and find the question.
     */
    record Reopening(List<Correction> corrections, Duration delay, int seconds) { }

    /** A group or repeat holding at least three questions (spec 14, Amendment 1). */
    private record Module(TreeReference ref, boolean repeat) { }

    /** A repeat whose number of instances a question inside it extends, and the node of that number. */
    private record Extender(String repeat, TreeReference count) { }

    /** Whether the respondent of a submission consents (spec 07, Amendment 11); true without consent questions. */
    static boolean consents(SimulationConfig config, int number) {
        return config.consent().map(c -> new SplittableRandom(seed(config.seed(), number, 27)).nextDouble() < c.rate())
                .orElse(true);
    }

    /**
     * An upper question of the id's cascade: the question below it, whose search() call
     * ({@code appearance}, with its form choices) has the argument {@code reference} naming it.
     */
    record Upper(String below, boolean belowIsId, String appearance, List<String> formChoices, String reference) { }

    /** Fills the form for one visit of the fieldwork plan. See specs/13-fieldwork-plan.md. */
    public Submission walk(int number, Visit visit) {
        return walk(number, visit, null);
    }

    /** As {@link #walk(int, Visit)}, giving the id question an id not yet received when {@code history} is set. */
    Submission walk(int number, Visit visit, IdHistory history) {
        return walk(number, visit, history, Injection.NONE);
    }

    /** As {@link #walk(int, Visit, IdHistory)}, with an injected problem's changes. */
    Submission walk(int number, Visit visit, IdHistory history, Injection injection) {
        Objects.requireNonNull(visit, "visit");
        Objects.requireNonNull(visit.start(), "visit.start");
        if (number < 1) {
            throw new IllegalArgumentException("submission numbers start at 1: " + number);
        }
        if (visit.enumerator() < 1 || visit.enumerator() > config.enumerators()) {
            throw new IllegalArgumentException("the enumerator must be between 1 and " + config.enumerators() + ": "
                    + visit.enumerator());
        }
        if (!(visit.latitude() >= -90 && visit.latitude() <= 90)) {
            throw new IllegalArgumentException("the latitude must be between -90 and 90: " + visit.latitude());
        }
        if (!(visit.longitude() >= -180 && visit.longitude() <= 180)) {
            throw new IllegalArgumentException("the longitude must be between -180 and 180: " + visit.longitude());
        }
        if (visit.attempt() < 1) {
            throw new IllegalArgumentException("visit numbers start at 1: " + visit.attempt());
        }
        TimeZone previous = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone(config.timeZone()));
        try {
            return new Walk(number, visit, history, injection).run();
        } finally {
            TimeZone.setDefault(previous);
        }
    }

    /**
     * One 16-character hexadecimal device id (like an Android id) per enumerator, drawn in enumerator order from the seed alone, so
     * an enumerator keeps its device whatever the number of enumerators.
     */
    private static String[] deviceIds(SimulationConfig config) {
        SplittableRandom random = new SplittableRandom(seed(config.seed(), 0, 6));
        String[] ids = new String[config.enumerators()];
        Set<String> seen = new HashSet<>();
        for (int e = 0; e < ids.length; e++) {
            String id;
            do {
                StringBuilder digits = new StringBuilder(15);
                for (int k = 0; k < 16; k++) {
                    digits.append(Character.forDigit(random.nextInt(16), 16));
                }
                id = digits.toString();
            } while (!seen.add(id));
            ids[e] = id;
        }
        return ids;
    }

    static String username(int enumerator, int enumerators) {
        int width = Math.max(2, String.valueOf(enumerators).length());
        return "enumerator" + String.format(Locale.ROOT, "%0" + width + "d", enumerator);
    }

    private static final java.util.regex.Pattern REFERENCE = java.util.regex.Pattern.compile("\\$\\{([^}]*)\\}");

    /** The field names written as ${name} in an expression of the configuration. */
    /** A label as an enumerator types it: one space between words, lower case, no accents. */
    static String plain(String label) {
        String spaced = label.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
        return java.text.Normalizer.normalize(spaced, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
    }

    /** {@code text} without one of its letters other than the first, when it has at least four letters. */
    static String typo(String text, SplittableRandom random) {
        List<Integer> letters = new ArrayList<>();
        for (int i = 0; i < text.length(); i += Character.charCount(text.codePointAt(i))) {
            if (Character.isLetter(text.codePointAt(i))) {
                letters.add(i);
            }
        }
        if (letters.size() < 4) {
            return text;
        }
        int at = letters.get(1 + random.nextInt(letters.size() - 1));
        return text.substring(0, at) + text.substring(at + Character.charCount(text.codePointAt(at)));
    }

    private static Set<String> references(String expression) {
        Set<String> names = new HashSet<>();
        java.util.regex.Matcher m = REFERENCE.matcher(expression);
        while (m.find()) {
            names.add(m.group(1));
        }
        return names;
    }

    private static void collectPaths(TreeElement element, String parent, Map<String, String> paths) {
        String path = parent + "/" + element.getName();
        paths.putIfAbsent(element.getName(), path);
        for (int i = 0; i < element.getNumChildren(); i++) {
            collectPaths(element.getChildAt(i), path, paths);
        }
    }

    private static void collectNames(TreeElement element, Set<String> names) {
        names.add(element.getName());
        for (int i = 0; i < element.getNumChildren(); i++) {
            collectNames(element.getChildAt(i), names);
        }
    }

    /**
     * The select_one questions inside a counted repeat whose count depends on them, through
     * calculations (spec 14, Amendment 2).
     */
    private static Map<String, Extender> extenders(LoadedForm form) {
        FormDef def = form.newEntryController().getModel().getForm();
        Map<String, String> calculations = form.calculations();
        Map<String, Integer> questions = new HashMap<>();
        scanForm(def, questions, new ArrayDeque<>());
        List<GroupDef> repeats = new ArrayList<>();
        countedRepeats(def, repeats);
        Map<String, Extender> result = new HashMap<>();
        for (GroupDef repeat : repeats) {
            TreeReference repeatRef = ((TreeReference) repeat.getBind().getReference()).genericize();
            String prefix = repeatRef.toString(false) + "/";
            TreeReference count = (TreeReference) repeat.getCountReference().getReference();
            try {
                count = count.isAbsolute() ? count : count.anchor(repeatRef);
            } catch (RuntimeException e) {
                continue;
            }
            Deque<TreeReference> pending = new ArrayDeque<>(List.of(count));
            Set<String> seen = new HashSet<>();
            while (!pending.isEmpty()) {
                TreeReference ref = pending.pop().genericize();
                String path = ref.toString(false);
                if (!seen.add(path)) {
                    continue;
                }
                Integer control = questions.get(path);
                if (control != null) {
                    if (control == Constants.CONTROL_SELECT_ONE && path.startsWith(prefix)) {
                        result.put(path, new Extender(repeatRef.getNameLast(), count.genericize()));
                    }
                    continue;
                }
                String expression = calculations.get(path);
                if (expression == null) {
                    continue;
                }
                List<TreeReference> mentioned = new ArrayList<>();
                try {
                    collectReferences(XPathParseTool.parseXPath(expression), mentioned, false);
                } catch (XPathSyntaxException e) {
                    continue;
                }
                for (TreeReference mention : mentioned) {
                    try {
                        TreeReference absolute = mention.isAbsolute() ? mention : mention.anchor(ref);
                        if (absolute != null && absolute.getInstanceName() == null) {
                            pending.push(absolute);
                        }
                    } catch (RuntimeException e) {
                        // a reference the engine cannot place
                    }
                }
            }
        }
        return Map.copyOf(result);
    }

    private static void countedRepeats(IFormElement element, List<GroupDef> out) {
        if (element instanceof GroupDef g && g.getRepeat() && g.getCountReference() != null && g.getBind() != null) {
            out.add(g);
        }
        if (element.getChildren() != null) {
            for (IFormElement child : element.getChildren()) {
                countedRepeats(child, out);
            }
        }
    }

    /** Finds the groups and repeats that hold at least three questions, at any depth. */
    private static int modules(IFormElement element, List<Module> out) {
        int questions = 0;
        if (element.getChildren() != null) {
            for (IFormElement child : element.getChildren()) {
                questions += modules(child, out);
            }
        }
        if (element instanceof QuestionDef) {
            return 1;
        }
        if (element instanceof GroupDef group && group.getBind() != null && questions >= 3) {
            out.add(new Module(((TreeReference) group.getBind().getReference()).genericize(), group.getRepeat()));
        }
        return questions;
    }

    /**
     * The generic paths of the questions that a repeat count depends on, directly or through
     * calculates (spec 07, Amendment 9): the integer inputs only when {@code integers}.
     */
    private static Set<String> countQuestions(LoadedForm form, boolean integers) {
        FormDef def = form.newEntryController().getModel().getForm();
        Map<String, String> calculations = form.calculations();
        Map<String, Integer> questions = new HashMap<>(); // generic path -> control type
        Deque<TreeReference> pending = new ArrayDeque<>();
        scanForm(def, questions, pending);
        Set<String> seen = new HashSet<>();
        Set<String> result = new HashSet<>();
        while (!pending.isEmpty()) {
            TreeReference ref = pending.pop().genericize();
            String path = ref.toString(false);
            if (!seen.add(path)) {
                continue;
            }
            Integer control = questions.get(path);
            if (control != null) {
                TreeElement template = def.getMainInstance().getTemplatePath(ref);
                int type = template == null ? Constants.DATATYPE_NULL : template.getDataType();
                if (!integers || (control == Constants.CONTROL_INPUT || control == Constants.CONTROL_RANGE)
                        && (type == Constants.DATATYPE_INTEGER || type == Constants.DATATYPE_LONG)) {
                    result.add(path);
                }
                continue; // the expressions of a field with a control are not followed
            }
            String expression = calculations.get(path);
            if (expression != null) {
                List<TreeReference> mentioned = new ArrayList<>();
                try {
                    collectReferences(XPathParseTool.parseXPath(expression), mentioned, false);
                } catch (XPathSyntaxException e) {
                    continue; // reported by the engine when it parses the form
                }
                for (TreeReference mention : mentioned) {
                    try {
                        TreeReference absolute = mention.isAbsolute() ? mention : mention.anchor(ref);
                        if (absolute != null && absolute.getInstanceName() == null) {
                            pending.push(absolute);
                        }
                    } catch (RuntimeException e) {
                        // a reference the engine cannot place
                    }
                }
            }
        }
        return Set.copyOf(result);
    }

    /**
     * For each select question, the later text questions whose relevance refers to it, in form order
     * (spec 14, Amendment 8).
     */
    private static Map<String, List<TreeReference>> specifyQuestions(LoadedForm form) {
        FormDef def = form.newEntryController().getModel().getForm();
        Map<String, String> relevances = form.relevances();
        List<QuestionDef> ordered = new ArrayList<>();
        questionsInOrder(def, ordered);
        Set<String> selects = new HashSet<>();
        Map<String, List<TreeReference>> result = new HashMap<>();
        for (QuestionDef q : ordered) {
            TreeReference ref = ((TreeReference) q.getBind().getReference()).genericize();
            String path = ref.toString(false);
            int control = q.getControlType();
            if (control == Constants.CONTROL_SELECT_ONE || control == Constants.CONTROL_SELECT_MULTI) {
                selects.add(path);
                continue;
            }
            TreeElement template = def.getMainInstance().getTemplatePath(ref);
            String relevance = relevances.get(path);
            if (control != Constants.CONTROL_INPUT || template == null
                    || template.getDataType() != Constants.DATATYPE_TEXT || relevance == null) {
                continue;
            }
            List<TreeReference> mentioned = new ArrayList<>();
            try {
                collectReferences(XPathParseTool.parseXPath(relevance), mentioned, false);
            } catch (XPathSyntaxException e) {
                continue; // reported by the engine when it parses the form
            }
            Set<String> referred = new java.util.LinkedHashSet<>();
            for (TreeReference mention : mentioned) {
                try {
                    TreeReference absolute = mention.isAbsolute() ? mention : mention.anchor(ref);
                    if (absolute != null && absolute.getInstanceName() == null) {
                        referred.add(absolute.genericize().toString(false));
                    }
                } catch (RuntimeException e) {
                    // a reference the engine cannot place
                }
            }
            for (String select : referred) {
                if (selects.contains(select)) {
                    result.computeIfAbsent(select, k -> new ArrayList<>()).add(ref);
                }
            }
        }
        return result;
    }

    private static void questionsInOrder(IFormElement element, List<QuestionDef> out) {
        if (element instanceof QuestionDef q && q.getBind() != null) {
            out.add(q);
        }
        if (element.getChildren() != null) {
            for (IFormElement child : element.getChildren()) {
                questionsInOrder(child, out);
            }
        }
    }

    /** Collects the questions' generic paths and the count references of counted repeats. */
    private static void scanForm(IFormElement element, Map<String, Integer> questions, Deque<TreeReference> counts) {
        if (element instanceof QuestionDef q && q.getBind() != null) {
            questions.put(((TreeReference) q.getBind().getReference()).genericize().toString(false), q.getControlType());
        }
        if (element instanceof GroupDef g && g.getRepeat() && g.getCountReference() != null) {
            TreeReference count = (TreeReference) g.getCountReference().getReference();
            TreeReference repeat = g.getBind() == null ? null : (TreeReference) g.getBind().getReference();
            try {
                counts.push(count.isAbsolute() || repeat == null ? count : count.anchor(repeat));
            } catch (RuntimeException e) {
                // a count the engine cannot place
            }
        }
        if (element.getChildren() != null) {
            for (IFormElement child : element.getChildren()) {
                scanForm(child, questions, counts);
            }
        }
    }

    /**
     * The node references written in an expression, in the order they appear. Inside predicates only
     * absolute references are kept: relative ones there designate nodes of the filtered set.
     */
    static void collectReferences(XPathExpression expression, List<TreeReference> out, boolean inPredicate) {
        if (expression instanceof XPathBinaryOpExpr op) {
            collectReferences(op.a, out, inPredicate);
            collectReferences(op.b, out, inPredicate);
        } else if (expression instanceof XPathUnaryOpExpr op) {
            collectReferences(op.a, out, inPredicate);
        } else if (expression instanceof XPathFuncExpr function) {
            for (XPathExpression arg : function.args) {
                collectReferences(arg, out, inPredicate);
            }
        } else if (expression instanceof XPathFilterExpr filter) {
            collectReferences(filter.x, out, inPredicate);
            for (XPathExpression predicate : filter.predicates) {
                collectReferences(predicate, out, true);
            }
        } else if (expression instanceof XPathPathExpr path) {
            if (path.init_context == XPathPathExpr.INIT_CONTEXT_EXPR) {
                collectReferences(path.filtExpr, out, inPredicate);
            } else {
                try {
                    TreeReference ref = path.getReference();
                    if (!inPredicate || ref.isAbsolute()) {
                        out.add(ref);
                    }
                } catch (RuntimeException e) {
                    // not a plain node reference
                }
            }
            for (XPathStep step : path.steps) {
                for (XPathExpression predicate : step.predicates) {
                    collectReferences(predicate, out, true);
                }
            }
        }
    }

    /**
     * An XForm expression with each absolute field path written ${name}, as in the XLSForm, without
     * the space the converter puts on each side of it. Paths inside string literals are left alone.
     */
    static String readable(String expression, String root) {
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
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("/" + java.util.regex.Pattern.quote(root) + "((?:/[\\p{L}\\p{N}_.\\-]+)+)")
                .matcher(new String(masked));
        return named(expression, m, steps -> steps.substring(steps.lastIndexOf('/') + 1));
    }

    /**
     * {@code expression} with each match of {@code paths} written ${name}, the name coming from its
     * first group; a space on both sides of a path is the converter's and goes with it.
     */
    static String named(String expression, java.util.regex.Matcher paths, java.util.function.UnaryOperator<String> name) {
        StringBuilder out = new StringBuilder();
        int last = 0;
        while (paths.find()) {
            int from = paths.start();
            int to = paths.end();
            if (from > last && expression.charAt(from - 1) == ' ' && to < expression.length()
                    && expression.charAt(to) == ' ') {
                from--;
                to++;
            }
            out.append(expression, last, from).append("${").append(name.apply(paths.group(1))).append('}');
            last = to;
        }
        return out.append(expression.substring(last)).toString();
    }

    /** The engine's message for an error in a field's expression: "Error evaluating field 'x' (/data/x[1]): ...". */
    private static final java.util.regex.Pattern FAILING_FIELD =
            java.util.regex.Pattern.compile("^Error evaluating field '([^']*)' \\((/[^)\\s]*)\\)");
    /** The expression an XPath error comes from: "Calculate expression for /data/x". */
    private static final java.util.regex.Pattern SOURCE_PATH = java.util.regex.Pattern.compile(" for (/\\S+)");

    /** The simulator's own limit of navigation steps (Limits): not a form error. */
    private static final class WalkLimitException extends IllegalStateException {
        WalkLimitException(String message) {
            super(message);
        }
    }

    /** True for an error raised while the engine was at work, that is, evaluating the form (Amendment 10). */
    static boolean fromEngine(RuntimeException e) {
        if (e instanceof WalkLimitException) {
            return false;
        }
        for (StackTraceElement frame : e.getStackTrace()) {
            if (frame.getClassName().startsWith("org.javarosa.")) {
                return true;
            }
        }
        return false;
    }

    /** Where the engine says an XPath error comes from, when it says so. */
    private static String engineSource(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause() == t ? null : t.getCause()) {
            if (t instanceof org.javarosa.xpath.XPathException x && x.getSource() != null) {
                return x.getSource();
            }
        }
        return null;
    }

    /** Half the side of the square where a visit's GPS answers are drawn: its corners are within 30 m (spec 13). */
    static final double HOUSEHOLD_METRES = 20;
    static final double EARTH_RADIUS_METRES = 6_371_000;

    /** The square of half-side {@code metres} around a point, in degrees. */
    static Area around(double latitude, double longitude, double metres) {
        double dLat = Math.toDegrees(metres / EARTH_RADIUS_METRES);
        double cos = Math.max(Math.cos(Math.toRadians(latitude)), 1e-6);
        double dLon = Math.min(180, dLat / cos);
        return new Area(Math.max(-90, latitude - dLat), Math.min(90, latitude + dLat),
                Math.max(-180, longitude - dLon), Math.min(180, longitude + dLon));
    }

    /** Mixes the configuration seed, the submission number and a stream id into one seed. */
    static final double SKIP_PROBABILITY = 0.5;
    static final double DONT_KNOW_PROBABILITY = 0.25;
    /** How often skipModules declares fewer repeat instances (spec 14, Amendment 2). */
    static final double ROSTER_PROBABILITY = 0.25;
    /** Values of an outlier interval tried when random draws are refused. */
    private static final int OUTLIER_GRID = 200;
    static final int OUTLIER_ATTEMPTS = 20;
    /** The standard normal quantile of 0.75. */
    private static final double QUARTILE_Z = 0.6744897501960817;

    /** The seed of a correction's draws: they depend on the submission and the question's name alone. */
    static long correctionSeed(long base, int number, String field, long stream) {
        return seed(seed(base, number, 50), field.hashCode(), stream);
    }

    /** The first of the four streams of text audits (spec 16), out of reach of those counted from 30. */
    static final long AUDIT_STREAM = 1_000_000_001L;

    static long seed(long base, long number, long stream) {
        long h = base * 0x9E3779B97F4A7C15L + number;
        h = (h ^ (h >>> 31)) * 0xBF58476D1CE4E5B9L + stream;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        return h ^ (h >>> 31);
    }

    /** The state of one submission's walk. */
    private final class Walk {
        private final int number;
        private final SplittableRandom answers;
        private final SplittableRandom timing;
        private final SplittableRandom repeats;
        private final SimulatedClock clock;
        private final LocalDateTime start;
        private final FormEntryController session;
        private final List<String> warnings = new ArrayList<>();
        private final List<UnsatisfiedConstraint> unsatisfied = new ArrayList<>();
        private final List<FormError> errors = new ArrayList<>();
        private final List<Repair> repairs = new ArrayList<>();
        /** The paths of the notes displayed during the interview (spec 07, Amendment 15). */
        private final Set<String> notesShown = new HashSet<>();
        /** What the text audit tells, or null without text audits (spec 16). */
        private final AuditTrail trail;
        /** False once the form was finalised a first time. */
        private boolean interview = true;
        /** Watches what becomes of the answers to filtered questions (spec 07, Amendments 17 to 19). */
        private final ChoiceWatch choices;
        private int repairRounds;
        private final SplittableRandom repairDraws;
        /** The answers known while the form is gone through again, or null (spec 07, Amendment 14). */
        private Filled filled;
        /** Above 0 during a repair, when the enumerator goes through the form again screen by screen. */
        private int repairing;
        /** The paths of the answers a reopening corrects: no repair changes them. */
        private Set<String> corrected = Set.of();
        private final Map<String, Integer> repeatTargets = new HashMap<>();
        private final SplittableRandom violationDraws;
        /** The submission's profile (spec 07, Amendment 7); "" without profiles. */
        private final String profile;
        private final List<String> violations = new ArrayList<>();
        private int answered;
        /** The visit of the fieldwork plan (spec 13), or null. */
        private final Visit visit;
        /** Where GPS answers are drawn for the visit: a square of {@link #HOUSEHOLD_METRES} around it. */
        private final Area household;

        /** The plan's history of ids given at the question (spec 13, Amendment 2), or null. */
        private final IdHistory history;
        private final Injection injection;
        /** Counts the answers seen by faults, so that each has its own draws (spec 14, Amendment 1). */
        private int adjusted;
        /** The texts the fault other types in specify questions not yet reached: typed, then unaltered. */
        private final Map<String, List<String>> specifyTexts = new HashMap<>();
        private boolean outlierDone;
        /** Whether the walk has answered the availability question (spec 13, Amendment 7). */
        private boolean availabilityAnswered;
        /** Screen seconds so far (spec 07, Amendment 12). */
        private long screen;
        /** Who does the interview, from 1. */
        private final int enumerator;
        /** The enumerator's place, from 0, among those with the same answers to the questions met so far. */
        private int place;
        /** The sum of the ranks of their choices so far: it shifts the next ones, so that each question varies. */
        private int shift;
        /** The place and the shift when each question that filters the enumerators was first met, by path. */
        private final Map<String, int[]> places = new HashMap<>();

        /** The version of the form on the enumerator's tablet, or null. */
        private final String version;

        Walk(int number, Visit visit, IdHistory history, Injection injection) {
            this.injection = injection;
            this.visit = visit;
            this.history = history;
            this.number = number;
            long base = config.seed();
            this.answers = new SplittableRandom(seed(base, number, 2));
            this.timing = new SplittableRandom(seed(base, number, 3));
            this.repeats = new SplittableRandom(seed(base, number, 4));
            LocalDateTime drawn = config.start()
                    .plusDays(timing.nextInt(config.fieldworkDays()))
                    .plusMinutes(timing.nextInt(START_MINUTES + 1));
            this.start = visit == null ? drawn : visit.start(); // the draws are made either way
            this.household = visit == null ? null : around(visit.latitude(), visit.longitude(), HOUSEHOLD_METRES);
            this.violationDraws = new SplittableRandom(seed(base, number, 8));
            this.repairDraws = new SplittableRandom(seed(base, number, 60));
            this.profile = drawProfile(new SplittableRandom(seed(base, number, 9)));
            this.trail = config.textAudits()
                    ? new AuditTrail(config.goBackRate(), seed(base, number, AUDIT_STREAM)) : null;
            this.clock = new SimulatedClock(start);
            int drawnEnumerator = 1 + new SplittableRandom(seed(base, number, 5)).nextInt(config.enumerators());
            this.enumerator = visit == null ? drawnEnumerator : visit.enumerator();
            this.place = enumerator - 1;
            this.version = versions.at(start.toLocalDate(), outdated.contains(enumerator));
            this.session = form.newSimulatedSession(clock, seed(base, number, 1), Map.of(
                    "username", injection.guide != null ? injection.guide.username()
                            : username(enumerator, config.enumerators()),
                    "deviceid", deviceIds[enumerator - 1]), version, language);
            this.choices = new ChoiceWatch(number, form.expressions(), session.getModel().getForm(),
                    (question, ref) -> {
                        SearchChoices.Result search = search(question, ref);
                        return search == null || search.warning() != null ? null : search.choices();
                    });
        }

        Submission run() {
            int steps = 0;
            String failedAt = null; // the point of the last error met while moving forward
            while (true) {
                int event;
                try {
                    event = step(++steps);
                } catch (RuntimeException e) {
                    TreeReference at = formError(e, session.getModel().getFormIndex().getReference());
                    String point = at == null ? "" : at.toString(true);
                    if (point.equals(failedAt)) {
                        warn("the walk cannot get past " + (at == null ? "the beginning of the form" : point)
                                + "; the submission was cut short there");
                        break;
                    }
                    failedAt = point;
                    continue;
                }
                failedAt = null;
                if (event == FormEntryController.EVENT_END_OF_FORM) {
                    break;
                }
                TreeReference ref = session.getModel().getFormIndex().getReference();
                try {
                    if (event == FormEntryController.EVENT_QUESTION) {
                        question(session.getModel().getQuestionPrompt());
                    } else if (event == FormEntryController.EVENT_PROMPT_NEW_REPEAT) {
                        newRepeatPrompt();
                    }
                } catch (RuntimeException e) {
                    formError(e, ref);
                    if (event == FormEntryController.EVENT_QUESTION) {
                        clearAfterError(ref);
                    }
                }
            }
            Submission first = finalise();
            interview = false;
            choices.stop();
            if (!repairs.isEmpty() || first.lostAnswers().stream().anyMatch(l -> l.cause() == LostAnswer.Cause.ERASED)) {
                injection.changes.removeIf(change -> !holds(change));
            }
            return injection.reopening == null ? first : reopen(first, injection.reopening);
        }

        /** Checks the constraints and writes the instance, as when the enumerator finalises the form. */
        private Submission finalise() {
            choices.hold();
            choices.finalising(true);
            choices.attempt();
            settle();
            choices.finalising(false);
            choices.finalised();
            choices.blocked();
            List<BlockingNote> blocking = blockingNotes();
            FormDef def = session.getModel().getForm();
            reportSpeedViolations(def, def.getMainInstance().getRoot());
            refreshDurations(def, def.getMainInstance().getRoot());
            def.postProcessInstance();
            String xml;
            try {
                xml = new String(new XFormSerializingVisitor().serializeInstance(def.getInstance()), StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new UncheckedIOException("submission " + number + ": the instance could not be serialised", e);
            }
            if (version != null && !version.equals(form.version())) {
                xml = FormVersions.stamp(xml, version);
            }
            LocalDateTime end = clock.now();
            LocalDateTime submitted = end.plusMinutes(1 + new SplittableRandom(seed(config.seed(), number, 7)).nextInt(240));
            return new Submission(number, xml, start, end, submitted, answered, warnings, unsatisfied, errors, repairs, notes(def),
                    trail == null ? List.of() : trail.events(start, seed(config.seed(), number, AUDIT_STREAM + 1)),
                    choices.lost(), choices.empty(), blocking);
        }

        // --- Answers that are no longer offered (Amendment 19) -------------------------------

        /**
         * Erases, as the engine does when a form is finalised, the answers that their questions no longer
         * offer; the enumerator is sent back to those that are required. The constraints hold in the end.
         */
        private void settle() {
            enforceConstraints();
            for (int round = 1; round <= MAX_CONSTRAINT_PASSES; round++) {
                List<TreeReference> asked = eraseNotOffered();
                if (asked == null) {
                    if (!unblockNotes()) {
                        return;
                    }
                    choices.attempt();
                } else if (!asked.isEmpty()) {
                    if (trail != null) {
                        trail.end(); // the enumerator was at the end of the form
                    }
                    sendBack(asked);
                    choices.attempt();
                }
                enforceConstraints();
            }
            for (List<TreeReference> left = eraseNotOffered(); left != null; left = eraseNotOffered()) {
                for (TreeReference ref : left) {
                    warnIfRequired(true, ref.getNameLast(), ref.toString(true));
                }
                while (constraintPass(true)) {
                    // each pass clears at least one value, so this ends
                }
            }
        }

        /** Erases what is not offered; the required questions left blank, or null when there was nothing to erase. */
        private List<TreeReference> eraseNotOffered() {
            List<TreeReference> refs = choices.toErase();
            if (refs.isEmpty()) {
                return null;
            }
            List<TreeReference> blank = new ArrayList<>();
            FormDef def = session.getModel().getForm();
            for (TreeReference ref : refs) {
                List<String> gone = choices.gone(ref);
                if (!gone.isEmpty()) {
                    choices.erased(ref, gone);
                    remove(ref, gone);
                    TreeElement node = def.getMainInstance().resolveReference(ref);
                    if (node.getValue() == null && node.isRequired() && node.isEnabled()) {
                        blank.add(ref);
                    }
                }
            }
            return blank;
        }

        /** The enumerator answers the questions {@code asked} again, and those that this makes relevant. */
        private void sendBack(List<TreeReference> asked) {
            Filled before = filled;
            filled = new Filled();
            choices.trying(true); // what is still blank in the end is recorded then
            try {
                pass((prompt, ref) -> {
                    filled.add(prompt, ref);
                    return false;
                }, null);
                asked.forEach(ref -> filled.met.remove(ref.toString(true)));
                for (int i = 0; i < MAX_CONSTRAINT_PASSES; i++) {
                    forgetIrrelevant();
                    if (!pass(this::again, null)) {
                        break;
                    }
                }
            } finally {
                choices.trying(false);
                filled = before;
            }
        }

        /** Takes {@code gone} out of the answer of the question at {@code ref}. */
        private void remove(TreeReference ref, List<String> gone) {
            FormDef def = session.getModel().getForm();
            IAnswerData value = def.getMainInstance().resolveReference(ref).getValue();
            IAnswerData left = null;
            if (value instanceof MultipleItemsData several) {
                List<Selection> kept = ((List<?>) several.getValue()).stream().map(Selection.class::cast)
                        .filter(selection -> !gone.contains(selection.getValue())).toList();
                left = kept.isEmpty() ? null : new SelectMultiData(kept);
            } else {
                List<String> kept = new ArrayList<>(List.of(value.uncast().getString().trim().split("\\s+")));
                if (kept.size() > gone.size()) { // several choices in a field of type string
                    kept.removeAll(gone);
                    left = new StringData(String.join(" ", kept));
                }
            }
            def.setValue(left, ref, true);
        }

        /** What search() loads for {@code question} now, or null when it has none. */
        private SearchChoices.Result search(QuestionDef question, TreeReference ref) {
            // A choice filter does not apply: the placeholder and static choices come from the whole list.
            return question.getAppearanceAttr() == null ? null : SearchChoices.load(question.getAppearanceAttr(),
                    SurveyCtoExporter.choiceValues(session.getModel().getForm(), question),
                    expression -> evaluate(expression, ref), form.attachments());
        }

        // --- Notes (Amendment 15) -----------------------------------------------------------

        /** Remembers that the current question, if it is a note, is displayed during the interview. */
        private void display(FormEntryPrompt prompt, TreeReference ref) {
            if (interview && config.exportNotes() && prompt.isReadOnly() && TreeElement.getAttribute(
                    prompt.getBindAttributes(), FormLoader.CTOSIM_NS, FormLoader.CALCULATE_HERE) == null) {
                notesShown.add(ref.toString(true));
            }
        }

        private List<NoteDisplay> notes(FormDef def) {
            List<NoteDisplay> notes = new ArrayList<>();
            if (config.exportNotes()) {
                collectNotes(def, def, new EvaluationContext(def.getMainInstance()), null, notes);
            }
            return notes;
        }

        /** The notes of {@code parent} in the repeat instance {@code around} (null outside repeats), in form order. */
        private void collectNotes(FormDef def, IFormElement parent, EvaluationContext context, TreeReference around,
                                  List<NoteDisplay> notes) {
            if (parent.getChildren() == null) {
                return;
            }
            for (IFormElement child : parent.getChildren()) {
                if (child instanceof GroupDef group && group.getRepeat()) {
                    for (TreeReference instance : nodes(context, group.getBind().getReference(), around)) {
                        collectNotes(def, group, context, instance, notes);
                    }
                } else if (child instanceof QuestionDef question && question.getBind() != null) {
                    for (TreeReference ref : nodes(context, question.getBind().getReference(), around)) {
                        TreeElement element = def.getMainInstance().resolveReference(ref);
                        if (element == null || element.isEnabled() || element.getBindAttributeValue(
                                FormLoader.CTOSIM_NS, FormLoader.CALCULATE_HERE) != null) {
                            continue;
                        }
                        String path = ref.toString(true);
                        boolean shown = notesShown.contains(path);
                        if (shown || ((TreeElement) element.getParent()).isRelevant()) {
                            notes.add(new NoteDisplay(element.getName(), path, shown, element.isRelevant()));
                        }
                    }
                } else {
                    collectNotes(def, child, context, around, notes);
                }
            }
        }

        private static List<TreeReference> nodes(EvaluationContext context, Object bound, TreeReference around) {
            TreeReference ref = (TreeReference) bound;
            List<TreeReference> nodes = context.expandReference(around == null ? ref : ref.contextualize(around));
            return nodes == null ? List.of() : nodes;
        }

        // --- Text audits (spec 16) ------------------------------------------------------------

        /**
         * Tells the text audit that the enumerator is on a question or a note; {@code again}: because of a
         * repair or a correction. Returns a mark for {@link #unvisited}.
         */
        private int visiting(FormEntryPrompt prompt, TreeReference ref, boolean again) {
            if (trail == null) {
                return -1;
            }
            int mark = trail.mark();
            if (TreeElement.getAttribute(prompt.getBindAttributes(), FormLoader.CTOSIM_NS,
                    FormLoader.CALCULATE_HERE) == null) {
                FormDef def = session.getModel().getForm();
                FormIndex index = prompt.getIndex();
                trail.visit(screenOf(def, index), offered(prompt, index, ref), again, other -> {
                    TreeElement node = def.getMainInstance().resolveReference(other);
                    return node != null && node.isRelevant();
                }, field -> field.prompt() == null ? field : offered(field.prompt(), field.index(), field.ref()));
            }
            return mark;
        }

        /** The enumerator was not on the question after all. */
        private void unvisited(int mark) {
            if (trail != null) {
                trail.forget(mark);
            }
        }

        /** A question with the choices it now offers, in the order displayed. */
        private AuditTrail.Field offered(FormEntryPrompt prompt, FormIndex index, TreeReference ref) {
            String path = violationPath(ref);
            QuestionKind kind = kind(prompt);
            List<String[]> choices = new ArrayList<>(); // values and labels
            boolean select = kind == QuestionKind.SELECT_ONE || kind == QuestionKind.SELECT_MULTIPLE;
            if (select) {
                try {
                    choices = displayed(prompt, ref, path);
                } catch (RuntimeException e) { // reported when the question is answered
                    if (!fromEngine(e)) {
                        throw e;
                    }
                }
            }
            return new AuditTrail.Field(index, ref, path, select ? prompt : null, choices.stream().map(c -> c[0]).toList(),
                    choices.stream().map(c -> c[1]).toList());
        }

        private List<String[]> displayed(FormEntryPrompt prompt, TreeReference ref, String path) {
            List<String[]> choices = new ArrayList<>();
            Map<String, String> labels = new HashMap<>();
            ItemsetBinding itemset = prompt.getQuestion().getDynamicChoices();
            List<SelectChoice> last = this.choices.last(ref);
            List<SelectChoice> read = last != null ? last
                    : itemset == null ? prompt.getQuestion().getChoices() : read(itemset, ref);
            for (SelectChoice choice : read == null ? List.<SelectChoice>of() : read) {
                String value = choice.getValue();
                choices.add(new String[] {value, label(prompt, choice)});
                labels.putIfAbsent(value, choices.get(choices.size() - 1)[1]);
            }
            String appearance = prompt.getQuestion().getAppearanceAttr() == null ? ""
                    : prompt.getQuestion().getAppearanceAttr();
            if (itemset != null && itemset.randomize && itemset.randomSeedExpr == null) {
                appearance += " randomized"; // the engine's own order could not be reproduced
            }
            if (SearchChoices.searchArguments(appearance) != null) {
                List<String> formChoices = SurveyCtoExporter.choiceValues(session.getModel().getForm(), prompt.getQuestion());
                SearchChoices.Result search = SearchChoices.load(appearance, formChoices,
                        expression -> evaluate(expression, ref), form.attachments());
                if (search != null) {
                    String placeholder = SearchChoices.valueColumn(formChoices);
                    String column = labels.get(placeholder);
                    if (column == null) { // the filter leaves it out; search() reads it all the same
                        column = itemset == null || placeholder == null ? "" : new ChoiceNames(
                                session.getModel().getForm()).unfiltered(itemset, ref, placeholder);
                    }
                    choices.clear();
                    for (String value : search.choices()) {
                        String label = search.rows().containsKey(value) ? search.cell(value, column)
                                : labels.getOrDefault(value, "");
                        choices.add(new String[] {value, label.isEmpty() ? value : label});
                    }
                }
            }
            randomize(choices, appearance, ref, path);
            return choices;
        }

        /**
         * The choices of a list, without what the engine does when it is asked for them: it keeps them for
         * later, and empties the answer that they do not hold. Text audits must change nothing.
         */
        private List<SelectChoice> read(ItemsetBinding itemset, TreeReference ref) {
            ItemsetBinding copy = ChoiceWatch.copy(itemset);
            copy.randomize = itemset.randomize && itemset.randomSeedExpr != null;
            FormDef def = session.getModel().getForm();
            TreeElement node = def.getMainInstance().resolveReference(ref);
            IAnswerData answer = node.getValue();
            node.setValue(null);
            try {
                return copy.getChoices(def, ref);
            } finally {
                node.setValue(answer);
            }
        }

        private static String label(FormEntryPrompt prompt, SelectChoice choice) {
            String label = null;
            try {
                label = prompt.getSelectChoiceText(choice);
            } catch (RuntimeException e) {
                // a label without a translation: the value stands for it
            }
            return label == null || label.isEmpty() ? choice.getValue() : label;
        }

        /** Shuffles the choices when the appearance asks for it, the first and last ones kept in place if need be. */
        private void randomize(List<String[]> choices, String appearance, TreeReference ref, String path) {
            List<String> args = SearchChoices.arguments(appearance, "randomized");
            if (args == null && !List.of(appearance.trim().split("\\s+")).contains("randomized")) {
                return;
            }
            if (args == null || args.equals(List.of(""))) {
                args = List.of();
            }
            long order = seed(seed(config.seed(), number, AUDIT_STREAM + 2), path.hashCode(), 0);
            if (args.size() % 2 == 1) {
                order = seed(argument(args.get(0), ref).hashCode(), 0, AUDIT_STREAM + 2);
            }
            boolean pinned = args.size() == 2 || args.size() == 3;
            int first = pinned ? count(argument(args.get(args.size() - 2), ref)) : 0;
            int last = choices.size() - (pinned ? count(argument(args.get(args.size() - 1), ref)) : 0);
            SplittableRandom random = new SplittableRandom(order);
            for (int i = last - 1; i > first; i--) {
                Collections.swap(choices, i, first + random.nextInt(i - first + 1));
            }
        }

        private String argument(String expression, TreeReference ref) {
            try {
                return evaluate(expression, ref);
            } catch (RuntimeException e) {
                return expression;
            }
        }

        private static int count(String text) {
            try {
                return (int) Math.max(0, Math.min(Integer.MAX_VALUE / 2, Double.parseDouble(text)));
            } catch (NumberFormatException e) {
                return 0;
            }
        }

        /** What identifies the screen of a question: its outermost group shown on one screen, or itself. */
        private static String screenOf(FormDef def, FormIndex index) {
            StringBuilder screen = new StringBuilder();
            IFormElement at = def;
            for (FormIndex i = index; i != null; i = i.getNextLevel()) {
                at = at.getChild(i.getLocalIndex());
                screen.append(i.getLocalIndex()).append('_').append(i.getInstanceIndex()).append('/');
                if (at instanceof GroupDef group && group.getAppearanceAttr() != null) {
                    List<String> words = List.of(group.getAppearanceAttr().trim().split("\\s+"));
                    if (words.contains("field-list") || words.contains("table-list")) {
                        break;
                    }
                }
            }
            return screen.toString();
        }

        // --- Reopened forms (spec 13, Amendment 8) ----------------------------------------

        /**
         * Opens the finalised form again and corrects the answers that are due. Returns {@code first},
         * with the warnings met, when none could be corrected.
         */
        private Submission reopen(Submission first, Reopening reopening) {
            Filled known = new Filled();
            Map<Correction, List<String>> qualifying = new LinkedHashMap<>(); // the answers each correction can change
            for (Correction correction : reopening.corrections()) {
                qualifying.put(correction, new ArrayList<>());
            }
            Set<Correction> failed = new java.util.HashSet<>(); // those whose condition gave a warning
            pass((prompt, ref) -> {
                String path = ref.toString(true);
                String value = currentText(ref);
                QuestionKind kind = kind(prompt);
                known.add(prompt, ref);
                if (value != null && !value.isEmpty() && kind != null && !automatic(prompt)) {
                    qualifying.forEach((correction, paths) -> {
                        if (correction.field().equals(ref.getNameLast()) && qualifies(correction, path, ref, failed)) {
                            paths.add(path);
                        }
                    });
                }
                return false;
            }, null);
            Map<String, Correction> due = new HashMap<>();
            for (Correction correction : reopening.corrections()) {
                List<String> paths = qualifying.get(correction);
                if (paths.isEmpty()) {
                    if (!correction.instance().isEmpty() || correction.condition() != null) {
                        injection.unmatched.add(correction.field());
                    }
                } else {
                    SplittableRandom random = correctionDraws(correction, 51);
                    due.put(paths.get(random.nextInt(paths.size())), correction);
                }
            }
            if (due.isEmpty()) {
                return kept(first);
            }
            clock.pause(reopening.delay());
            clock.advance(Duration.ofSeconds(reopening.seconds()));
            screen += reopening.seconds();
            if (trail != null) {
                trail.reopen(reopening.delay(), reopening.seconds());
            }
            choices.hold();
            corrected = Set.copyOf(due.keySet());
            filled = known;
            // An answer can change questions before it: the form is gone over until nothing is left to do.
            for (int i = 0; i < MAX_CONSTRAINT_PASSES; i++) {
                boolean changed = pass((prompt, ref) -> {
                    String path = ref.toString(true);
                    if (!due.containsKey(path)) {
                        return again(prompt, ref);
                    }
                    choices.asked(ref);
                    int mark = visiting(prompt, ref, true);
                    boolean did = correct(prompt, ref, due.remove(path));
                    if (!did) {
                        unvisited(mark);
                    }
                    injection.reopened |= did;
                    known.add(prompt, ref);
                    return did;
                }, null);
                if (!changed) {
                    break;
                }
            }
            filled = null;
            if (!injection.reopened) {
                return kept(first);
            }
            Submission last = finalise();
            injection.changes.removeIf(change -> !holds(change));
            return last;
        }

        /** The submission as first finalised, with the warnings its corrections gave. */
        private Submission kept(Submission first) {
            return new Submission(number, first.instanceXml(), first.start(), first.end(), first.submitted(),
                    first.answered(), warnings, first.unsatisfiedConstraints(), first.formErrors(), first.repairs(), first.notes(),
                    first.audit(), first.lostAnswers(), first.emptyChoiceLists(), first.blockingNotes());
        }

        /** Whether the current answer is the instance a correction names, if any, and meets its condition, if any. */
        private boolean qualifies(Correction correction, String path, TreeReference ref, Set<Correction> failed) {
            if (!correction.instance().isEmpty()) {
                List<Integer> positions = new ArrayList<>();
                for (FormIndex at = session.getModel().getFormIndex(); at != null; at = at.getNextLevel()) {
                    if (at.getInstanceIndex() >= 0) {
                        positions.add(at.getInstanceIndex() + 1);
                    }
                }
                if (!positions.equals(correction.instance())) {
                    return false;
                }
            }
            if (correction.condition() == null) {
                return true;
            }
            int before = warnings.size();
            Object value = configExpression(correction.condition(), correction.field(), path, ref);
            if (value == null && !failed.add(correction)) {
                warnings.subList(before, warnings.size()).clear(); // one warning, whatever the number of instances
            }
            return value != null && truth(value);
        }

        private interface Handler {
            /** Handles the question at {@code ref}; true when it did something. */
            boolean handle(FormEntryPrompt prompt, TreeReference ref);
        }

        /** What is known of the form's answers while it is gone through again. */
        private final class Filled {
            /** The questions already passed, blank ones included, by path. */
            final Map<String, TreeReference> met = new HashMap<>();
            /** Those that hold an answer. */
            final Set<String> answered = new HashSet<>();
            /** The selects whose choices held their answer. */
            final Set<String> offered = new HashSet<>();

            /** Notes the current question as it stands. */
            void add(FormEntryPrompt prompt, TreeReference ref) {
                String path = ref.toString(true);
                String value = currentText(ref);
                QuestionKind kind = kind(prompt);
                met.put(path, ref);
                if (value == null || value.isEmpty()) {
                    answered.remove(path);
                } else if (kind != null && !automatic(prompt)) {
                    answered.add(path);
                    if (offers(prompt, ref, kind, value)) {
                        offered.add(path);
                    }
                }
            }
        }

        /** Forgets the questions that are no longer relevant: they are asked if they become relevant again. */
        private void forgetIrrelevant() {
            FormDef def = session.getModel().getForm();
            filled.met.entrySet().removeIf(entry -> {
                TreeElement node = def.getMainInstance().resolveReference(entry.getValue());
                boolean gone = node == null || !node.isRelevant();
                if (gone) {
                    filled.answered.remove(entry.getKey());
                    filled.offered.remove(entry.getKey());
                }
                return gone;
            });
        }

        /**
         * Handles a question while the form is gone through again: a question never met is answered, and
         * an answer no longer offered or whose constraint no longer holds is given again.
         */
        private boolean again(FormEntryPrompt prompt, TreeReference ref) {
            display(prompt, ref);
            String path = ref.toString(true);
            if (!filled.met.containsKey(path)) {
                filled.met.put(path, ref);
                question(prompt);
            } else if (filled.answered.contains(path) && !leftAlone(ref.getNameLast())
                    && !stands(prompt, ref, filled.offered.contains(path))) {
                clear(ref);
                question(session.getModel().getQuestionPrompt());
            } else {
                return false;
            }
            filled.add(prompt, ref);
            return true;
        }

        // --- Notes that block the form (Amendment 21) ---------------------------------------

        /** Whether the current question is a required note: the enumerator cannot go on. */
        private boolean blocks(FormEntryPrompt prompt, TreeReference ref) {
            return mayBlock && prompt.isReadOnly() && TreeElement.getAttribute(prompt.getBindAttributes(),
                    FormLoader.CTOSIM_NS, FormLoader.CALCULATE_HERE) == null && blocks(ref);
        }

        /** The same for a read-only question at {@code ref}, as the form stands. */
        private boolean blocks(TreeReference ref) {
            TreeElement node = session.getModel().getForm().getMainInstance().resolveReference(ref);
            return node != null && node.isRelevant() && !node.isEnabled() && node.isRequired() && node.getValue() == null;
        }

        /** The notes that block the form as it stands, in form order. */
        private List<Target> blocking() {
            List<Target> notes = new ArrayList<>();
            if (mayBlock) {
                pass((prompt, ref) -> {
                    if (blocks(prompt, ref)) {
                        notes.add(new Target(session.getModel().getFormIndex(), ref));
                    }
                    return false;
                }, null);
            }
            return notes;
        }

        /**
         * At a finalisation, goes back from each blocking note to the answers that search() no longer finds,
         * then repairs what still blocks when a rule says so; false when nothing was changed.
         */
        private boolean unblockNotes() {
            boolean changed = false;
            for (Target note : blocking()) {
                if (!blocks(note.ref())) {
                    continue; // an earlier note led to the same answers
                }
                List<Target> stale = stale(note.ref());
                if (!stale.isEmpty()) {
                    session.jumpToIndex(note.index());
                    if (trail != null) {
                        trail.end();
                    }
                    visiting(session.getModel().getQuestionPrompt(), note.ref(), true);
                    for (Target question : stale) {
                        if (choices.stale(question.ref())) {
                            clear(question.ref());
                            session.jumpToIndex(question.index());
                            question(session.getModel().getQuestionPrompt());
                        }
                    }
                    sendBack(List.of());
                    changed = true;
                }
                if (blocks(note.ref())) {
                    session.jumpToIndex(note.index());
                    changed |= repair(note.ref(), true);
                }
            }
            return changed;
        }

        /** The questions that a note refers to and whose answers search() no longer finds, direct ones first. */
        private List<Target> stale(TreeReference note) {
            Cited cites = cited(note);
            Map<String, List<Target>> found = new HashMap<>();
            if (cites.questions().stream().anyMatch(path -> {
                FormExpressions.Choices question = form.expressions().choices(path);
                return question != null && !question.search().isEmpty();
            })) {
                pass((prompt, ref) -> {
                    String path = ref.genericize().toString(false);
                    if (cites.questions().contains(path) && sameInstances(ref, note) && changeable(prompt, ref, true)
                            && choices.stale(ref)) {
                        found.computeIfAbsent(path, k -> new ArrayList<>())
                                .add(new Target(session.getModel().getFormIndex(), ref));
                    }
                    return false;
                }, null);
            }
            return cites.questions().stream().flatMap(path -> found.getOrDefault(path, List.of()).stream()).toList();
        }

        /** The records of the notes that still block the form. */
        private List<BlockingNote> blockingNotes() {
            List<BlockingNote> records = new ArrayList<>();
            for (Target note : blocking()) {
                TreeReference ref = note.ref();
                Map<String, String> values = new LinkedHashMap<>();
                for (TreeReference at = ref.genericize(); at != null && at.size() > 0; at = at.getParentRef()) {
                    String relevance = form.relevances().get(at.toString(false));
                    for (TreeReference field : relevance == null ? List.<TreeReference>of() : fieldsOf(relevance, at)) {
                        if (!values.containsKey(field.getNameLast())) {
                            List<String> held = held(field, ref);
                            if (held != null) {
                                values.put(field.getNameLast(), String.join(" ", held));
                            }
                        }
                    }
                }
                records.add(new BlockingNote(number, ref.getNameLast(), ref.toString(true),
                        form.expressions().of(ref.genericize().toString(false)).getOrDefault("relevance", ""),
                        Collections.unmodifiableMap(values)));
            }
            return records;
        }

        /** The values of {@code field}, seen from {@code ref}; null when the engine cannot place it. */
        private List<String> held(TreeReference field, TreeReference ref) {
            FormDef def = session.getModel().getForm();
            List<TreeReference> nodes = new EvaluationContext(def.getMainInstance())
                    .expandReference(field.contextualize(ref));
            if (nodes == null) {
                return null;
            }
            List<String> values = new ArrayList<>();
            for (TreeReference node : nodes) {
                TreeElement element = def.getMainInstance().resolveReference(node);
                IAnswerData value = element == null ? null : element.getValue();
                values.add(value == null ? "" : value.uncast().getString());
            }
            return values;
        }

        // --- Blocked questions (Amendment 14) ----------------------------------------------

        /** A question a repair can change, with where it stands in the form. */
        private record Target(FormIndex index, TreeReference ref) { }

        /**
         * Changes an earlier answer so that the current question, for which no answer is accepted, is no
         * longer blocked, and goes through the form again; false, with nothing changed, when it cannot.
         */
        private boolean repair(TreeReference blocked, boolean atEndOfForm) {
            String name = blocked.getNameLast();
            RepairRule rule = repairRules.containsKey(name) ? repairRules.get(name) : repairRules.get("*");
            if (rule == null || repairRounds >= MAX_REPAIRS) {
                return false;
            }
            repairRounds++;
            FormIndex at = session.getModel().getFormIndex();
            FormIndex until = atEndOfForm ? null : at;
            boolean outermost = filled == null;
            Cited cites = cited(blocked, rule.fix().isEmpty(), blocks(blocked));
            Set<String> wanted = new java.util.LinkedHashSet<>();
            if (rule.fix().isEmpty()) {
                wanted.addAll(cites.questions());
            } else {
                for (String field : rule.fix()) {
                    for (String path : questionPaths) {
                        if (path.endsWith("/" + field)) {
                            wanted.add(path);
                        }
                    }
                }
            }
            if (outermost) {
                filled = new Filled();
            }
            // During the interview the enumerator is on the blocked question already.
            int mark = atEndOfForm ? visiting(session.getModel().getQuestionPrompt(), blocked, true) : -1;
            choices.pause();
            repairing++;
            try {
                Map<String, List<Target>> found = new HashMap<>();
                pass((prompt, ref) -> {
                    if (outermost) {
                        filled.add(prompt, ref);
                    }
                    String path = ref.genericize().toString(false);
                    if (wanted.contains(path) && filled.met.containsKey(ref.toString(true)) && sameInstances(ref, blocked)
                            && changeable(prompt, ref, rule.fix().isEmpty())) {
                        found.computeIfAbsent(path, k -> new ArrayList<>())
                                .add(new Target(session.getModel().getFormIndex(), ref));
                    }
                    return false;
                }, until);
                List<Target> targets = new ArrayList<>();
                for (String path : wanted) {
                    targets.addAll(found.getOrDefault(path, List.of()));
                }
                Map<Target, String> before = new LinkedHashMap<>();
                for (Target target : targets) {
                    String old = currentText(target.ref());
                    before.put(target, old == null ? "" : old);
                }
                Map<Target, ChoiceWatch.Shown> lists = new HashMap<>();
                for (Target target : targets) {
                    lists.put(target, choices.before(target.ref()));
                    choices.asked(target.ref());
                }
                choices.trying(true);
                boolean changed;
                try {
                    changed = changeOne(targets, blocked, at, cites) || changeSeveral(targets, blocked, at, cites);
                } finally {
                    choices.trying(false);
                }
                for (Target target : targets) {
                    String now = currentText(target.ref());
                    if (before.get(target).equals(now == null ? "" : now)) {
                        choices.notAsked(target.ref(), lists.get(target));
                    }
                }
                if (!changed) {
                    repairRounds--; // the limit is on repairs that are made
                    session.jumpToIndex(at);
                    if (atEndOfForm) {
                        unvisited(mark);
                    }
                    return false;
                }
                choices.repaired();
                before.forEach((target, old) -> {
                    String now = currentText(target.ref());
                    if (now != null && !now.equals(old)) {
                        repairs.add(new Repair(number, name, blocked.toString(true), target.ref().getNameLast(),
                                target.ref().toString(true), old, now));
                        session.jumpToIndex(target.index());
                        FormEntryPrompt prompt = session.getModel().getQuestionPrompt();
                        visiting(prompt, target.ref(), true);
                        handled(target.ref(), minimumSeconds(prompt));
                        filled.add(prompt, target.ref());
                        String key = target.ref().genericize().toString(false);
                        if (injection.recorded != null && injection.recorded.containsKey(key)) {
                            injection.recorded.put(key, now); // a revisit repeats the answer as changed
                        }
                    }
                });
                filled.met.remove(blocked.toString(true));
                for (int i = 0; i < MAX_CONSTRAINT_PASSES; i++) {
                    forgetIrrelevant();
                    if (!pass((prompt, ref) -> !ref.equals(blocked) && again(prompt, ref), until)) {
                        break;
                    }
                }
                session.jumpToIndex(at);
                filled.met.put(blocked.toString(true), blocked);
                FormDef def = session.getModel().getForm();
                TreeElement node = def.getMainInstance().resolveReference(blocked);
                if (node != null && node.isRelevant()
                        && (node.getValue() == null || !def.evaluateConstraint(blocked, node.getValue()))) {
                    clear(blocked);
                    visiting(session.getModel().getQuestionPrompt(), blocked, true);
                    ask(session.getModel().getQuestionPrompt());
                }
                return true;
            } finally {
                choices.resume();
                repairing--;
                if (outermost) {
                    filled = null;
                }
            }
        }

        /** Whether {@code ref} is in the same instance as {@code blocked} of each repeat they share. */
        private static boolean sameInstances(TreeReference ref, TreeReference blocked) {
            for (int i = 0; i < Math.min(ref.size(), blocked.size()) - 1; i++) {
                if (!ref.getName(i).equals(blocked.getName(i))) {
                    return true;
                }
                if (ref.getMultiplicity(i) != blocked.getMultiplicity(i)) {
                    return false;
                }
            }
            return true;
        }

        /** Whether a repair can change the current question. */
        private boolean changeable(FormEntryPrompt prompt, TreeReference ref, boolean deduced) {
            QuestionKind kind = kind(prompt);
            String name = ref.getNameLast();
            if (kind == null || automatic(prompt) || leftAlone(name) || corrected.contains(ref.toString(true))
                    || injection.replay != null && injection.replay.containsKey(ref.genericize().toString(false))
                    || fixedByGuide(ref)) {
                return false;
            }
            switch (kind) {
                case IMAGE, AUDIO, VIDEO, FILE:
                    return false;
                default:
                    break;
            }
            if (deduced) {
                FieldOverride override = effectiveOverride(name, ref.toString(true), ref).override();
                return override == null || override.value().isEmpty() && override.expression().isEmpty();
            }
            return true;
        }

        /** Gives the first question that can the first answer that unblocks; false, with nothing changed, if none can. */
        private boolean changeOne(List<Target> targets, TreeReference blocked, FormIndex at, Cited cites) {
            FormDef def = session.getModel().getForm();
            for (Target target : targets) {
                IAnswerData original = def.getMainInstance().resolveReference(target.ref()).getValue();
                session.jumpToIndex(target.index());
                FormEntryPrompt prompt = session.getModel().getQuestionPrompt();
                Set<String> tried = new HashSet<>();
                for (List<String> answers : List.of(draws(prompt, target.ref(), REPAIR_DRAWS),
                        typed(kind(prompt), values(cites, blocked)), searched(target, prompt))) {
                    for (String text : answers) {
                        if (tried.add(text) && change(target, prompt, text) && unblocked(blocked, at, cites)) {
                            return true;
                        }
                    }
                }
                def.setValue(original, target.ref(), true);
            }
            return false;
        }

        /** Looks for new answers to several questions together; false, with nothing changed, when it finds none. */
        private boolean changeSeveral(List<Target> all, TreeReference blocked, FormIndex at, Cited cites) {
            if (all.size() < 2) {
                return false;
            }
            FormDef def = session.getModel().getForm();
            List<Target> targets = all.subList(0, Math.min(JOINT_QUESTIONS, all.size()));
            List<IAnswerData> originals = new ArrayList<>();
            List<FormEntryPrompt> prompts = new ArrayList<>();
            for (Target target : targets) {
                originals.add(def.getMainInstance().resolveReference(target.ref()).getValue());
                session.jumpToIndex(target.index());
                prompts.add(session.getModel().getQuestionPrompt());
            }
            for (int round = 0; round < JOINT_ROUNDS; round++) {
                for (int i = 0; i < targets.size(); i++) {
                    session.jumpToIndex(targets.get(i).index());
                    for (String text : draws(prompts.get(i), targets.get(i).ref(), 1)) {
                        change(targets.get(i), prompts.get(i), text);
                    }
                }
                if (unblocked(blocked, at, cites)) {
                    return true;
                }
                for (int i = 0; i < targets.size(); i++) {
                    IAnswerData drawn = def.getMainInstance().resolveReference(targets.get(i).ref()).getValue();
                    for (String text : new java.util.LinkedHashSet<>(typed(kind(prompts.get(i)), values(cites, blocked)))) {
                        if (change(targets.get(i), prompts.get(i), text) && unblocked(blocked, at, cites)) {
                            return true;
                        }
                    }
                    def.setValue(drawn, targets.get(i).ref(), true);
                }
            }
            for (int i = 0; i < targets.size(); i++) {
                def.setValue(originals.get(i), targets.get(i).ref(), true);
            }
            return false;
        }

        /** Answers drawn as usual for the current question. */
        private List<String> draws(FormEntryPrompt prompt, TreeReference ref, int count) {
            String name = ref.getNameLast();
            String path = ref.toString(true);
            QuestionKind kind = kind(prompt);
            Prepared prepared = prepare(prompt, ref, name, path, kind, false);
            FieldOverride override = nearHousehold(effectiveOverride(name, path, ref).override(), kind);
            List<String> texts = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                String text = generator.generate(prepared.question(), clock.now().toLocalDate(), repairDraws, override);
                if (text != null) {
                    texts.add(text);
                }
            }
            return texts;
        }

        /** The first level of the generator's search values, in a random order. */
        private List<String> searched(Target target, FormEntryPrompt prompt) {
            session.jumpToIndex(target.index());
            TreeReference ref = target.ref();
            Question question = prepare(prompt, ref, ref.getNameLast(), ref.toString(true), kind(prompt), false).question();
            List<List<String>> levels = generator.searchValues(question, clock.now().toLocalDate());
            List<String> first = new ArrayList<>(levels.isEmpty() ? List.of() : levels.get(0));
            for (int i = first.size() - 1; i > 0; i--) {
                Collections.swap(first, i, repairDraws.nextInt(i + 1));
            }
            return first;
        }

        /** The values now held by the fields that the blocked question depends on. */
        private List<String> values(Cited cites, TreeReference blocked) {
            FormDef def = session.getModel().getForm();
            List<String> values = new ArrayList<>();
            for (TreeReference field : cites.fields()) {
                List<TreeReference> nodes = new EvaluationContext(def.getMainInstance())
                        .expandReference(field.contextualize(blocked));
                for (TreeReference node : nodes == null ? List.<TreeReference>of() : nodes) {
                    String value = currentText(node);
                    if (value != null && !value.isEmpty()) {
                        values.add(value.matches("-?\\d+\\.0+") ? value.substring(0, value.indexOf('.')) : value);
                    }
                }
            }
            return values;
        }

        /** Gives a question another answer that its own constraint accepts; false, with nothing changed, otherwise. */
        private boolean change(Target target, FormEntryPrompt prompt, String text) {
            FormDef def = session.getModel().getForm();
            TreeReference ref = target.ref();
            QuestionKind kind = kind(prompt);
            TreeElement node = def.getMainInstance().resolveReference(ref);
            IAnswerData original = node.getValue();
            String before = currentText(ref);
            if (!another(kind, ranking(prompt, kind), before == null ? "" : before, text)) {
                return false;
            }
            List<String> loaded = prepare(prompt, ref, ref.getNameLast(), ref.toString(true), kind, false).loaded();
            IAnswerData data;
            try {
                data = loaded == null ? convert(prompt, text) : convertLoaded(kind, text, loaded);
            } catch (RuntimeException e) {
                return false; // the value of a field of another type
            }
            if (data == null || !def.evaluateConstraint(ref, data)) {
                return false;
            }
            def.setValue(data, ref, true);
            if (!def.evaluateConstraint(ref, data)) { // through a calculation of its own answer
                def.setValue(original, ref, true);
                return false;
            }
            return true;
        }

        /** Whether the blocked question is no longer relevant or accepts an answer. */
        private boolean unblocked(TreeReference blocked, FormIndex at, Cited cites) {
            FormDef def = session.getModel().getForm();
            TreeElement node = def.getMainInstance().resolveReference(blocked);
            if (node == null || !node.isRelevant()) {
                return true;
            }
            if (!node.isEnabled()) {
                return !blocks(blocked); // a note
            }
            if (!cites.self()) {
                return def.evaluateConstraint(blocked, new StringData("x"));
            }
            if (node.getValue() != null && def.evaluateConstraint(blocked, node.getValue())) {
                return true;
            }
            FormIndex current = session.getModel().getFormIndex();
            session.jumpToIndex(at);
            try {
                FormEntryPrompt prompt = session.getModel().getQuestionPrompt();
                QuestionKind kind = kind(prompt);
                Prepared prepared = prepare(prompt, blocked, blocked.getNameLast(), blocked.toString(true), kind, false);
                List<String> texts = new ArrayList<>(draws(prompt, blocked, BLOCKER_DRAWS));
                if (!ranking(prompt, kind)) {
                    texts.addAll(typed(kind, prepared.question().hints().candidates()));
                }
                texts.addAll(typed(kind, values(cites, blocked)));
                for (String text : new java.util.LinkedHashSet<>(texts)) {
                    IAnswerData data;
                    try {
                        data = prepared.loaded() == null ? convert(prompt, text)
                                : convertLoaded(kind, text, prepared.loaded());
                    } catch (RuntimeException e) {
                        continue;
                    }
                    if (data != null && def.evaluateConstraint(blocked, data)) {
                        return true;
                    }
                }
                return false;
            } finally {
                session.jumpToIndex(current);
            }
        }

        /**
         * Goes over the form from its beginning, or until the index {@code until} when it is not null, new
         * repeat instances included; true when it changed something.
         */
        private boolean pass(Handler handler, FormIndex until) {
            session.jumpToIndex(FormIndex.createBeginningOfFormIndex());
            boolean changed = false;
            int steps = 0;
            String failedAt = null;
            while (true) {
                int event;
                try {
                    event = step(++steps);
                } catch (RuntimeException e) {
                    TreeReference at = formError(e, session.getModel().getFormIndex().getReference());
                    String point = at == null ? "" : at.toString(true);
                    if (point.equals(failedAt)) {
                        return changed; // the rest of the form cannot be reached
                    }
                    failedAt = point;
                    continue;
                }
                failedAt = null;
                if (event == FormEntryController.EVENT_END_OF_FORM) {
                    return changed;
                }
                if (until != null && session.getModel().getFormIndex().compareTo(until) >= 0) {
                    return changed;
                }
                TreeReference ref = session.getModel().getFormIndex().getReference();
                try {
                    if (event == FormEntryController.EVENT_QUESTION) {
                        changed |= handler.handle(session.getModel().getQuestionPrompt(), ref);
                    } else if (event == FormEntryController.EVENT_PROMPT_NEW_REPEAT) {
                        newRepeatPrompt();
                    }
                } catch (RuntimeException e) {
                    formError(e, ref);
                    if (event == FormEntryController.EVENT_QUESTION) {
                        clearAfterError(ref);
                    }
                }
            }
        }

        /** Whether the enumerator cannot answer the question: read-only, or computed when it is reached. */
        private static boolean automatic(FormEntryPrompt prompt) {
            return prompt.isReadOnly() || TreeElement.getAttribute(prompt.getBindAttributes(),
                    FormLoader.CTOSIM_NS, FormLoader.CALCULATE_HERE) != null;
        }

        /** Whether an answer is a select's and all its values are among the choices now offered. */
        private boolean offers(FormEntryPrompt prompt, TreeReference ref, QuestionKind kind, String value) {
            if (kind != QuestionKind.SELECT_ONE && kind != QuestionKind.SELECT_MULTIPLE) {
                return false;
            }
            List<String> choices = prepare(prompt, ref, ref.getNameLast(), ref.toString(true), kind, false)
                    .question().choices();
            if (ranking(prompt, kind)) {
                return Ranking.complete(value, choices);
            }
            return choices.containsAll(kind == QuestionKind.SELECT_ONE ? List.of(value)
                    : List.of(value.trim().split("\\s+")));
        }

        /** Whether the question's first answer is still offered, when it was, and meets its constraint. */
        private boolean stands(FormEntryPrompt prompt, TreeReference ref, boolean wasOffered) {
            QuestionKind kind = kind(prompt);
            String before = currentText(ref);
            if (automatic(prompt) || kind == null) {
                return true;
            }
            if (before == null || before.isEmpty() || wasOffered && !leftInPlace(prompt, kind)
                    && !offers(prompt, ref, kind, before)) {
                return false; // the enumerator sees that nothing is selected
            }
            FormDef def = session.getModel().getForm();
            return def.evaluateConstraint(ref, def.getMainInstance().resolveReference(ref).getValue());
        }

        /** Whether nobody comes back to a select that no longer offers its answer (Amendment 19): not in a repair. */
        private boolean leftInPlace(FormEntryPrompt prompt, QuestionKind kind) {
            return repairing == 0 && !ranking(prompt, kind);
        }

        /** Gives the corrected answer; false, with a warning when it was impossible, when nothing changed. */
        private boolean correct(FormEntryPrompt prompt, TreeReference ref, Correction correction) {
            String name = ref.getNameLast();
            String path = ref.toString(true);
            QuestionKind kind = kind(prompt);
            String before = currentText(ref);
            if (before == null || before.isEmpty()) {
                return false; // emptied by another correction
            }
            boolean ranking = ranking(prompt, kind);
            if (correction.value() != null) {
                if (sameAnswer(kind, ranking, before, correction.value())) {
                    return false;
                }
                boolean possible = !ranking || Ranking.complete(correction.value(),
                        prepare(prompt, ref, name, path, kind, false).question().choices());
                if (possible && answerWith(prompt, ref, name, path, correction.value())) {
                    return true;
                }
                warn("field '" + name + "' (" + path + "): the corrected value '" + correction.value()
                        + "' is not accepted by this question; the first answer was kept");
                return false;
            }
            Prepared prepared = prepare(prompt, ref, name, path, kind, false);
            List<String> loaded = prepared.loaded();
            FieldOverride override = nearHousehold(effectiveOverride(name, path, ref).override(), kind);
            SplittableRandom random = correctionDraws(correction, 52);
            for (int attempt = 1; attempt <= CORRECTION_ATTEMPTS; attempt++) {
                String text = generator.generate(prepared.question(), clock.now().toLocalDate(), random, override);
                if (text != null && another(kind, ranking, before, text) && answer(prompt, kind, loaded, text)) {
                    if (another(kind, ranking, before, currentText(ref))) {
                        handled(ref, minimumSeconds(prompt));
                        return true;
                    }
                    answer(prompt, kind, loaded, before);
                }
            }
            // Without an override only: the constraint's own values could be ones the configuration excludes.
            if (override == null && (tryCandidates(prompt, prepared.question(), kind, loaded)
                    || search(prompt, prepared.question(), kind, loaded, ref))) {
                if (another(kind, ranking, before, currentText(ref))) {
                    handled(ref, minimumSeconds(prompt));
                    return true;
                }
                answer(prompt, kind, loaded, before);
            }
            warn("field '" + name + "' (" + path + "): no other answer was found for its correction;"
                    + " the first answer was kept");
            return false;
        }

        /** Whether {@code text} is an answer other than {@code before}, without any special value. */
        private boolean another(QuestionKind kind, boolean ranking, String before, String text) {
            if (text == null || text.isBlank() || sameAnswer(kind, ranking, before, text)) {
                return false;
            }
            if (ranking) {
                return true; // special choices are ranked like the others
            }
            for (String value : kind == QuestionKind.SELECT_MULTIPLE ? text.trim().split("\\s+") : new String[] {text}) {
                if (config.specialValues().contains(value) || config.dontKnowCodes().contains(value)
                        || config.refuseCodes().contains(value)) {
                    return false;
                }
            }
            return true;
        }

        /** Whether the question ranks its choices with SurveyCTO's plug-in (spec 07, Amendment 13). */
        private static boolean ranking(FormEntryPrompt prompt, QuestionKind kind) {
            return kind == QuestionKind.SELECT_MULTIPLE && Ranking.is(prompt.getQuestion().getAppearanceAttr());
        }

        private SplittableRandom correctionDraws(Correction correction, long stream) {
            return new SplittableRandom(correctionSeed(config.seed(), number, correction.field(), stream));
        }

        /** Whether the final instance still holds what a fault or an outlier wrote. */
        private boolean holds(Change change) {
            if (change.path().startsWith("#")) { // a repeat with fewer instances
                TreeElement parent = session.getModel().getForm().getMainInstance().getRoot();
                return change.value().equals(Integer.toString(relevantInstances(parent, change.path().substring(1))));
            }
            TreeElement element = element(change.path());
            return element != null && element.isRelevant() && change.value().equals(currentText(element.getRef()));
        }

        private int relevantInstances(TreeElement parent, String path) {
            int count = 0;
            for (int i = 0; i < parent.getNumChildren(); i++) {
                TreeElement child = parent.getChildAt(i);
                if (child.getMult() == TreeReference.INDEX_TEMPLATE || !child.isRelevant()) {
                    continue;
                }
                String at = child.getRef().toString(true);
                if (at.substring(0, at.lastIndexOf('[') < at.lastIndexOf('/') ? at.length() : at.lastIndexOf('['))
                        .equals(path)) {
                    count++;
                } else if (path.startsWith(at + "/")) {
                    count += relevantInstances(child, path);
                }
            }
            return count;
        }

        /** The element whose reference is written {@code path}, or null. */
        private TreeElement element(String path) {
            TreeElement at = session.getModel().getForm().getMainInstance().getRoot();
            while (at != null && !at.getRef().toString(true).equals(path)) {
                TreeElement next = null;
                for (int i = 0; i < at.getNumChildren() && next == null; i++) {
                    TreeElement child = at.getChildAt(i);
                    String written = child.getRef().toString(true);
                    if (child.getMult() != TreeReference.INDEX_TEMPLATE
                            && (path.equals(written) || path.startsWith(written + "/"))) {
                        next = child;
                    }
                }
                at = next;
            }
            return at;
        }

        private String here() {
            return session.getModel().getFormIndex().getReference().toString(true);
        }

        private int step(int steps) {
            if (steps > MAX_STEPS) {
                TreeReference at = session.getModel().getFormIndex().getReference();
                throw new WalkLimitException("submission " + number + ": stopped after " + MAX_STEPS
                        + " navigation steps at " + (at == null ? "the beginning of the form" : at.toString(true)));
            }
            return session.stepToNextEvent();
        }

        // --- Form errors (Amendment 10) -------------------------------------------------

        /**
         * Records an error the engine raised while evaluating the form's expressions at {@code at},
         * the question being handled; rethrows any other error. Returns {@code at}.
         */
        private TreeReference formError(RuntimeException e, TreeReference at) {
            if (!fromEngine(e)) {
                throw e;
            }
            String message = String.valueOf(e.getMessage()).replaceAll("\\R", " ");
            String name = at == null ? "" : at.getNameLast();
            String path = at == null ? "" : at.toString(true);
            java.util.regex.Matcher failing = FAILING_FIELD.matcher(message);
            String source = engineSource(e);
            if (failing.find()) {
                name = failing.group(1);
                path = failing.group(2);
            } else if (source != null) {
                java.util.regex.Matcher m = SOURCE_PATH.matcher(source);
                if (m.find() && (at == null || !genericPath(at).equals(m.group(1)))) {
                    path = m.group(1);
                    name = path.substring(path.lastIndexOf('/') + 1);
                }
            }
            errors.add(new FormError(number, name, path, message));
            warn("field '" + name + "' (" + path + "): the form has an error that would block an enumerator ("
                    + message + "); left blank");
            return at;
        }

        /** Leaves the question blank after a form error; clearing it may raise the same error again. */
        private void clearAfterError(TreeReference ref) {
            try {
                clear(ref);
            } catch (RuntimeException e) {
                if (!fromEngine(e)) {
                    throw e;
                }
            }
        }

        // --- Questions ----------------------------------------------------------------

        private void question(FormEntryPrompt prompt) {
            TreeReference ref = session.getModel().getFormIndex().getReference();
            choices.asked(ref);
            preselected(prompt, ref);
            answerQuestion(prompt, ref);
            QuestionKind kind = kind(prompt);
            if (isSelect(kind) && !automatic(prompt) && !choices.examined(ref)
                    && displayed(prompt, ref, violationPath(ref)).isEmpty()) {
                choices.empty(ref, prompt.isRequired()); // a default was kept: the choices were not read
            }
        }

        /** The path of the question whose pre-filled values were all removed, since it does not offer them. */
        private String emptied;

        /** Removes from a value that the question had before anyone came to it the choices it does not offer. */
        private void preselected(FormEntryPrompt prompt, TreeReference ref) {
            emptied = null;
            if (automatic(prompt) || !isSelect(kind(prompt))) {
                return;
            }
            List<String> gone = choices.notOffered(ref);
            if (!gone.isEmpty()) {
                choices.prefilled(ref, gone);
                remove(ref, gone);
                emptied = currentText(ref) == null ? ref.toString(true) : null;
            }
        }

        private static boolean isSelect(QuestionKind kind) {
            return kind == QuestionKind.SELECT_ONE || kind == QuestionKind.SELECT_MULTIPLE;
        }

        private void answerQuestion(FormEntryPrompt prompt, TreeReference ref) {
            display(prompt, ref);
            visiting(prompt, ref, filled != null);
            String key = identification(prompt, ref);
            if (key != null && injection.replay != null && injection.replay.containsKey(key)
                    && replay(prompt, ref, injection.replay.get(key))) {
                return;
            }
            ask(prompt);
            if (key != null && injection.recorded != null) {
                String value = currentText(ref);
                injection.recorded.put(key, value == null ? "" : value);
            }
            VisitPlan visits = config.visits().orElse(null);
            if (visits != null && visit != null && ref.getNameLast().equals(visits.field())
                    && currentText(ref) != null && !currentText(ref).isEmpty()) {
                availabilityAnswered = true;
            }
        }

        /**
         * The path of a question that identifies the household (spec 13, Amendment 7): answered before
         * the availability question, outside repeats, of a kind repeated at a revisit; null otherwise.
         */
        private String identification(FormEntryPrompt prompt, TreeReference ref) {
            if (visit == null || config.visits().isEmpty() || availabilityAnswered
                    || injection.replay == null && injection.recorded == null || prompt.isReadOnly()
                    || TreeElement.getAttribute(prompt.getBindAttributes(), FormLoader.CTOSIM_NS,
                            FormLoader.CALCULATE_HERE) != null
                    || leftAlone(ref.getNameLast())) {
                return null;
            }
            QuestionKind kind = kind(prompt);
            if (kind == null || NOT_REPEATED.contains(kind)) {
                return null;
            }
            TreeElement element = session.getModel().getForm().getMainInstance().resolveReference(ref);
            for (org.javarosa.core.model.instance.AbstractTreeElement e = element; e != null; e = e.getParent()) {
                if (e.isRepeatable()) {
                    return null;
                }
            }
            return ref.genericize().toString(false);
        }

        /** Gives the first visit's answer again; false, with a warning, when the engine does not accept it. */
        private boolean replay(FormEntryPrompt prompt, TreeReference ref, String value) {
            if (value.isEmpty()) {
                clear(ref);
                handled(ref, minimumSeconds(prompt));
                return true;
            }
            String name = ref.getNameLast();
            String path = ref.toString(true);
            if (answerWith(prompt, ref, name, path, value)) {
                return true;
            }
            warn("field '" + name + "' (" + path + "): the answer '" + value
                    + "' of the household's first visit is not accepted by this question; answered as usual");
            return false;
        }

        private void ask(FormEntryPrompt prompt) {
            TreeReference ref = session.getModel().getFormIndex().getReference();
            String name = ref.getNameLast();
            String path = ref.toString(true);
            // The prompt's own copy of the node's bind attributes: resolving the node again would
            // scan its siblings, which is slow in large repeats.
            TreeElement here = TreeElement.getAttribute(prompt.getBindAttributes(),
                    FormLoader.CTOSIM_NS, FormLoader.CALCULATE_HERE);
            if (here != null) {
                FormDef def = session.getModel().getForm();
                try {
                    calculate(def, def.getMainInstance().resolveReference(ref), ref, here.getAttributeValue());
                } catch (RuntimeException e) {
                    warn("field '" + name + "' (" + path + "): its calculate_here expression could not be evaluated ("
                            + e.getMessage() + "); value kept");
                }
                return;
            }
            if (prompt.isReadOnly()) {
                if (blocks(prompt, ref)) {
                    repair(ref, false);
                }
                return;
            }
            boolean again = Prefilled.reach(session.getModel().getForm(), ref);
            Consent consent = config.consent().orElse(null);
            if (consent != null && consent.fields().contains(name) && giveConsent(prompt, ref, name, path, consent)) {
                return;
            }
            VisitPlan visits = config.visits().orElse(null);
            if (visits != null && visit != null && (name.equals(visits.field()) || name.equals(visits.number()))
                    && giveVisit(prompt, ref, name, path, visits)) {
                return;
            }
            if (isEnumerator(name)) {
                boolean number = kind(prompt) != QuestionKind.SELECT_ONE && kind(prompt) != QuestionKind.SELECT_MULTIPLE;
                if (enumeratorLists.contains(name)
                        ? giveList(prompt, ref, name, path) : givePerson(prompt, ref, name, path, number ? enumerator : place + shift + 1)) {
                    return;
                }
                warn("field '" + name + "' (" + path + "): no answer that stands for enumerator " + enumerator
                        + " is accepted by this question; answered as usual");
            }
            if (injection.guide != null && guided(prompt, ref, name, path, injection.guide)) {
                return;
            }
            String given = injection.answers().get(name);
            if (given != null && give(prompt, ref, name, path, given)) {
                return;
            }
            if (visit != null && visit.id() != null && config.id().isPresent() && config.id().get().equals(name)
                    && giveId(prompt, ref, name, path)) {
                return;
            }
            if (history != null && config.id().isPresent() && config.id().get().equals(name)
                    && giveUnusedId(prompt, ref, name, path)) {
                return;
            }
            if (history != null && history.uppers.containsKey(name) && steer(prompt, ref, name, path)) {
                return;
            }
            boolean overridden = config.field(name).isPresent() && !again; // it keeps its answer (Amendment 25)
            if (!overridden && path.equals(emptied) && !prompt.isRequired()) {
                handled(ref, minimumSeconds(prompt)); // nothing is selected, and the enumerator goes on
                return;
            }
            // The value of a select is read from the instance: the engine drops those that its own list
            // does not hold, such as a value loaded by search().
            IAnswerData held = isSelect(kind(prompt))
                    ? session.getModel().getForm().getMainInstance().resolveReference(ref).getValue()
                    : prompt.getAnswerValue();
            if (held != null && !overridden && session.getModel().getForm().evaluateConstraint(ref, held)) {
                return; // keep a default or a value set by a calculation or an action
            }
            QuestionKind kind = kind(prompt);
            if (kind == null) {
                warn("field '" + name + "' (" + path + ") uses a control that cannot be simulated; left unanswered");
                return;
            }
            Prepared prepared = prepare(prompt, ref, name, path, kind, true);
            Question question = prepared.question();
            List<String> loaded = prepared.loaded();
            boolean required = question.required();
            double minimum = minimumSeconds(prompt);
            Effective effective = effectiveOverride(name, path, ref);
            FieldOverride override = nearHousehold(effective.override(), kind);
            if (effective.blank()) {
                clear(ref); // an expression whose value is empty leaves the question blank
                if (injection != Injection.NONE && !leftAlone(name) && specify(prompt, ref, kind, loaded, null)) {
                    answered++;
                }
                handled(ref, minimum);
                return;
            }

            for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
                String text = generator.generate(question, clock.now().toLocalDate(), answers, override);
                if (text == null) {
                    clear(ref);
                    if (injection != Injection.NONE && !leftAlone(name) && specify(prompt, ref, kind, loaded, null)) {
                        answered++;
                    }
                    handled(ref, minimum);
                    return;
                }
                IAnswerData data = loaded == null ? convert(prompt, text) : convertLoaded(kind, text, loaded);
                if (data == null) {
                    clear(ref);
                    warn("field '" + name + "' (" + path + "): the value '" + text + "' cannot be given to this question; left blank");
                    warnIfRequired(required, name, path);
                    handled(ref, minimum);
                    return;
                }
                if (give(data)) {
                    answered++;
                    adjust(prompt, ref, name, kind, question, loaded);
                    handled(ref, minimum);
                    return;
                }
            }
            if (tryCandidates(prompt, question, kind, loaded) || search(prompt, question, kind, loaded, ref)) {
                answered++;
                adjust(prompt, ref, name, kind, question, loaded);
                handled(ref, minimum);
                return;
            }
            clear(ref);
            if (repair(ref, false)) {
                return;
            }
            warn("field '" + name + "' (" + path + "): its constraint could not be satisfied after "
                    + MAX_ATTEMPTS + " attempts; left blank");
            recordUnsatisfied(ref, name, path, false);
            warnIfRequired(required, name, path);
            handled(ref, minimum);
        }

        /** Answers the visit's survey id (spec 13); false, with a warning, when the engine does not accept it. */
        private boolean giveId(FormEntryPrompt prompt, TreeReference ref, String name, String path) {
            if (answerWith(prompt, ref, name, path, visit.id())) {
                return true;
            }
            warn("field '" + name + "' (" + path + "): the survey id '" + visit.id()
                    + "' is not accepted by this question; answered as usual");
            return false;
        }

        /** Answers a consent question (spec 07, Amendment 11); false, with a warning, when it is not accepted. */
        private boolean giveConsent(FormEntryPrompt prompt, TreeReference ref, String name, String path, Consent consent) {
            boolean refusing = !consents(config, number) || injection.refuse;
            String last = consent.fields().get(consent.fields().size() - 1);
            String value = refusing && name.equals(last) ? consent.no() : consent.yes();
            if (answerWith(prompt, ref, name, path, value)) {
                return true;
            }
            warn("field '" + name + "' (" + path + "): the consent value '" + value
                    + "' is not accepted by this question; answered as usual");
            return false;
        }

        /**
         * Answers the availability or visit number question of a visit (spec 13, Amendment 5); false, with
         * a warning, when the engine does not accept the answer or no value fits a failed visit.
         */
        private boolean giveVisit(FormEntryPrompt prompt, TreeReference ref, String name, String path, VisitPlan visits) {
            if (!name.equals(visits.field())) {
                String value = Integer.toString(visit.attempt());
                if (answerWith(prompt, ref, name, path, value)) {
                    return true;
                }
                warn("field '" + name + "' (" + path + "): the visit number '" + value
                        + "' is not accepted by this question; answered as usual");
                return false;
            }
            String value = visits.available();
            if (!visit.found()) {
                QuestionKind kind = kind(prompt);
                List<String> offered = new ArrayList<>();
                if (kind != null) {
                    offered.addAll(new java.util.LinkedHashSet<>(
                            prepare(prompt, ref, name, path, kind, false).question().choices()));
                }
                offered.remove(visits.available());
                offered.removeAll(config.specialValues());
                offered.removeAll(config.dontKnowCodes());
                offered.removeAll(config.refuseCodes());
                offered.removeAll(config.otherCodes());
                offered.remove("");
                List<String> restricted = new ArrayList<>(offered);
                if (injection.notFinal) { // a household found later never gets a final reason (Amendment 6)
                    restricted.removeAll(visits.finalValues());
                }
                if (!restricted.isEmpty()) {
                    offered = restricted;
                }
                if (offered.isEmpty()) {
                    warn("field '" + name + "' (" + path + "): no value other than the available value '"
                            + visits.available() + "' is offered for a failed visit; answered as usual");
                    return false;
                }
                value = offered.get(new SplittableRandom(seed(config.seed(), number, 42)).nextInt(offered.size()));
            }
            if (answerWith(prompt, ref, name, path, value)) {
                return true;
            }
            warn("field '" + name + "' (" + path + "): the availability value '" + value
                    + "' is not accepted by this question; answered as usual");
            return false;
        }

        /** Answers an injected problem's given value (spec 14); false, with a warning, when it is not accepted. */
        private boolean give(FormEntryPrompt prompt, TreeReference ref, String name, String path, String value) {
            if (answerWith(prompt, ref, name, path, value)) {
                return true;
            }
            warn("field '" + name + "' (" + path + "): the value '" + value
                    + "' of the interview repeated is not accepted by this question; answered as usual");
            return false;
        }

        // --- Back-checks (spec 15) --------------------------------------------------------

        private boolean fixedByGuide(TreeReference ref) {
            if (isEnumerator(ref.getNameLast())) {
                return true;
            }
            Hint hint = injection.guide == null ? null : injection.guide.at(ref);
            return hint != null && hint.fixed();
        }

        /** Answers a question from the interview checked; false when it is answered as usual. */
        private boolean guided(FormEntryPrompt prompt, TreeReference ref, String name, String path, Guide guide) {
            Hint hint = guide.at(ref);
            QuestionKind kind = kind(prompt);
            if (hint == null || kind == null) {
                return false;
            }
            if (hint.kind() == HintKind.PERSON) {
                return givePerson(prompt, ref, name, path, Integer.parseInt(hint.value()));
            }
            if (hint.kind() != HintKind.SAME && differently(prompt, ref, name, path, kind, hint)) {
                answered++;
                if (hint.kind() == HintKind.CLOSE) {
                    guide.differs(ref);
                }
                handled(ref, minimumSeconds(prompt));
                return true;
            }
            return answerWith(prompt, ref, name, path, hint.value());
        }

        /**
         * Whether the question holds the enumerator, or filters the list of enumerators without having
         * a rule of its own (spec 07, Amendment 16).
         */
        private boolean isEnumerator(String name) {
            return config.enumeratorQuestion().isPresent() && (config.enumeratorQuestion().get().equals(name)
                    || enumeratorLists.contains(name) && !hasOwnRule(name));
        }

        /**
         * Answers a question that filters the list of enumerators: they are dealt out over its choices,
         * and those with the same choice are then told apart by the next questions.
         */
        private boolean giveList(FormEntryPrompt prompt, TreeReference ref, String name, String path) {
            QuestionKind kind = kind(prompt);
            if (kind == null) {
                return false;
            }
            int[] before = places.computeIfAbsent(ref.genericize().toString(false), k -> new int[] {place, shift});
            int offered = ordinaryChoices(kind, prepare(prompt, ref, name, path, kind, true).question()).size();
            if (offered == 0 || !givePerson(prompt, ref, name, path, before[0] + before[1] + 1)) {
                return false;
            }
            place = before[0] / offered;
            shift = before[1] + (before[0] + before[1]) % offered;
            return true;
        }

        /** Gives the answer that stands for a person: a choice of their own, or their number. */
        private boolean givePerson(FormEntryPrompt prompt, TreeReference ref, String name, String path, int person) {
            QuestionKind kind = kind(prompt);
            if (kind == null) {
                return false;
            }
            String value = Integer.toString(person);
            if (kind == QuestionKind.SELECT_ONE || kind == QuestionKind.SELECT_MULTIPLE) {
                List<String> offered = ordinaryChoices(kind, prepare(prompt, ref, name, path, kind, true).question());
                if (offered.isEmpty()) {
                    return false;
                }
                value = offered.get((person - 1) % offered.size());
            }
            return answerWith(prompt, ref, name, path, value);
        }

        private List<String> ordinaryChoices(QuestionKind kind, Question question) {
            List<String> choices = new ArrayList<>(new java.util.LinkedHashSet<>(question.choices()));
            choices.removeIf(c -> c.isEmpty() || coded(kind, c));
            return choices;
        }

        /** Whether an answer holds a special value or a "don't know" or "refused" code. */
        private boolean coded(QuestionKind kind, String text) {
            List<String> codes = new ArrayList<>(config.specialValues());
            codes.addAll(config.dontKnowCodes());
            codes.addAll(config.refuseCodes());
            for (String value : kind == QuestionKind.SELECT_MULTIPLE ? text.trim().split("\\s+") : new String[] {text}) {
                if (codes.stream().anyMatch(code -> same(kind, code, value))) {
                    return true;
                }
            }
            return false;
        }

        /** Gives another answer than the interview's; false, with the question blank, when none is found. */
        private boolean differently(FormEntryPrompt prompt, TreeReference ref, String name, String path,
                                    QuestionKind kind, Hint hint) {
            Prepared prepared = prepare(prompt, ref, name, path, kind, true);
            String before = hint.value();
            SplittableRandom random = hint.random();
            if (hint.kind() == HintKind.CLOSE && closely(prompt, ref, kind, prepared.loaded(), before, random)) {
                return true;
            }
            boolean ranking = ranking(prompt, kind);
            List<String> choices = ordinaryChoices(kind, prepared.question());
            shuffle(choices, random);
            if (kind == QuestionKind.SELECT_MULTIPLE && !ranking && !coded(kind, before)) { // one choice more or less
                List<String> ticked = List.of(before.trim().split("\\s+"));
                for (String choice : choices) {
                    List<String> changed = new ArrayList<>(ticked);
                    if (!changed.remove(choice)) {
                        changed.add(choice);
                    }
                    if (tryOther(prompt, ref, kind, false, prepared.loaded(), before, String.join(" ", changed))) {
                        return true;
                    }
                }
            }
            FieldOverride override = nearHousehold(effectiveOverride(name, path, ref).override(), kind);
            for (int attempt = 1; attempt <= OTHER_DRAWS; attempt++) {
                String text = generator.generate(prepared.question(), clock.now().toLocalDate(), random, override);
                if (tryOther(prompt, ref, kind, ranking, prepared.loaded(), before, text)) {
                    return true;
                }
            }
            if (!ranking) {
                for (String choice : choices) {
                    if (tryOther(prompt, ref, kind, false, prepared.loaded(), before, choice)) {
                        return true;
                    }
                }
            }
            if (override == null && (tryCandidates(prompt, prepared.question(), kind, prepared.loaded())
                    || search(prompt, prepared.question(), kind, prepared.loaded(), ref))) {
                String found = currentText(ref);
                if (another(kind, ranking, before, found) && !coded(kind, found)) {
                    return true;
                }
            }
            clear(ref);
            return false;
        }

        /** Gives a number at most 25 % away from the interview's, or 1 when that is more. */
        private boolean closely(FormEntryPrompt prompt, TreeReference ref, QuestionKind kind, List<String> loaded,
                                String before, SplittableRandom random) {
            if (kind != QuestionKind.INTEGER && kind != QuestionKind.DECIMAL || coded(kind, before)) {
                return false;
            }
            java.math.BigDecimal number;
            try {
                number = new java.math.BigDecimal(before.trim());
            } catch (NumberFormatException e) {
                return false;
            }
            if (number.precision() - (long) number.scale() > 15) {
                return false;
            }
            int scale = kind == QuestionKind.INTEGER ? 0 : Math.min(3, Math.max(1, number.stripTrailingZeros().scale()));
            java.math.BigDecimal reach = number.abs().divide(java.math.BigDecimal.valueOf(4)).max(java.math.BigDecimal.ONE);
            java.math.BigDecimal lowest = number.subtract(reach);
            if (number.signum() >= 0) {
                lowest = lowest.max(java.math.BigDecimal.ZERO);
            }
            long low = lowest.setScale(scale, java.math.RoundingMode.CEILING).unscaledValue().longValueExact();
            long high = number.add(reach).setScale(scale, java.math.RoundingMode.FLOOR).unscaledValue().longValueExact();
            if (kind == QuestionKind.INTEGER) {
                low = Math.max(low, -AnswerGenerator.LARGEST_INTEGER);
                high = Math.min(high, AnswerGenerator.LARGEST_INTEGER);
                if (low > high) {
                    return false;
                }
            }
            for (int attempt = 1; attempt <= OTHER_DRAWS; attempt++) {
                if (tryOther(prompt, ref, kind, false, loaded, before,
                        java.math.BigDecimal.valueOf(random.nextLong(low, high + 1), scale).toPlainString())) {
                    return true;
                }
            }
            long at = number.setScale(scale, java.math.RoundingMode.HALF_UP).unscaledValue().longValueExact();
            for (long step = 0; step <= CLOSEST; step++) { // few values are accepted: the closest first
                for (long value : new long[] {at - step, at + step}) {
                    if (value >= low && value <= high && tryOther(prompt, ref, kind, false, loaded, before,
                            java.math.BigDecimal.valueOf(value, scale).toPlainString())) {
                        return true;
                    }
                }
            }
            return false;
        }

        private boolean tryOther(FormEntryPrompt prompt, TreeReference ref, QuestionKind kind, boolean ranking,
                                 List<String> loaded, String before, String text) {
            if (!another(kind, ranking, before, text) || !ranking && coded(kind, text)
                    || !answer(prompt, kind, loaded, text)) {
                return false;
            }
            if (another(kind, ranking, before, currentText(ref))) {
                return true;
            }
            clear(ref);
            return false;
        }

        private static void shuffle(List<String> values, SplittableRandom random) {
            for (int i = values.size() - 1; i > 0; i--) {
                Collections.swap(values, i, random.nextInt(i + 1));
            }
        }

        private boolean answerWith(FormEntryPrompt prompt, TreeReference ref, String name, String path, String value) {
            QuestionKind kind = kind(prompt);
            IAnswerData data = null;
            if (kind != null) {
                List<String> loaded = prepare(prompt, ref, name, path, kind, false).loaded();
                data = loaded == null ? convert(prompt, value) : convertLoaded(kind, value, loaded);
            }
            if (data != null && give(data)) {
                answered++;
                handled(ref, minimumSeconds(prompt));
                return true;
            }
            return false;
        }

        /**
         * Answers the id question with an offered choice no earlier submission of the plan received,
         * or any offered choice when all were (spec 13, Amendment 2); false when it offers none.
         */
        private boolean giveUnusedId(FormEntryPrompt prompt, TreeReference ref, String name, String path) {
            QuestionKind kind = kind(prompt);
            if (kind != QuestionKind.SELECT_ONE) {
                return false;
            }
            Prepared prepared = prepare(prompt, ref, name, path, kind, true);
            List<String> offered = new ArrayList<>(new java.util.LinkedHashSet<>(prepared.question().choices()));
            offered.removeAll(config.specialValues());
            offered.remove("");
            if (offered.isEmpty()) {
                return false;
            }
            List<String> unused = new ArrayList<>(offered);
            unused.removeAll(history.received);
            boolean reused = unused.isEmpty();
            List<String> pool = reused ? offered : unused;
            String value = pool.get(new SplittableRandom(seed(config.seed(), number, 14)).nextInt(pool.size()));
            IAnswerData data = prepared.loaded() == null ? convert(prompt, value) : convertLoaded(kind, value, prepared.loaded());
            if (data == null || !give(data)) {
                return false;
            }
            history.received.add(value);
            if (reused) {
                history.reused++;
            }
            answered++;
            handled(ref, minimumSeconds(prompt));
            return true;
        }

        /**
         * Answers an upper question of the id's cascade with a viable choice (spec 13, Amendment 3);
         * false when it is not steered: an override that fixes it, a rule that applies, or no viable choice.
         */
        private boolean steer(FormEntryPrompt prompt, TreeReference ref, String name, String path) {
            QuestionKind kind = kind(prompt);
            FieldOverride override = config.field(name).orElse(null);
            if (kind != QuestionKind.SELECT_ONE || (override != null && (override.value().isPresent()
                    || !override.texts().isEmpty() || override.expression().isPresent()))) {
                return false;
            }
            if (override != null) {
                for (OverrideRule rule : override.rules()) {
                    Object value = configExpression(rule.condition(), name, path, ref);
                    if (value != null && truth(value)) {
                        return false;
                    }
                }
            }
            Prepared prepared = prepare(prompt, ref, name, path, kind, true);
            List<String> viable = new ArrayList<>();
            for (String choice : new java.util.LinkedHashSet<>(prepared.question().choices())) {
                if (!choice.isEmpty() && viable(name, choice, ref)) {
                    viable.add(choice);
                }
            }
            if (viable.isEmpty()) {
                return false;
            }
            Route route = injection.route;
            if (route != null && history.levels.contains(name) && !route.decided) {
                route.decided = true;
                route.plan = decide(name, prepared.question().choices(), ref, route);
            }
            String planned = route == null || route.plan == null ? null : route.plan.get(name);
            SplittableRandom random = new SplittableRandom(seed(config.seed(), number, 15));
            String value = null;
            double total = 0;
            if (planned != null && viable.contains(planned)) {
                value = planned;
            } else if (override != null) {
                for (String c : viable) {
                    total += override.weights().getOrDefault(c, 0.0);
                }
            }
            if (value != null) {
                // the place of the day, a move or a trip
            } else if (total > 0) {
                double target = random.nextDouble() * total;
                for (String c : viable) {
                    double w = override.weights().getOrDefault(c, 0.0);
                    if (w > 0) {
                        value = c;
                        target -= w;
                        if (target < 0) {
                            break;
                        }
                    }
                }
            } else {
                value = viable.get(random.nextInt(viable.size()));
            }
            IAnswerData data = prepared.loaded() == null ? convert(prompt, value) : convertLoaded(kind, value, prepared.loaded());
            if (data == null || !give(data)) {
                return false;
            }
            answered++;
            handled(ref, minimumSeconds(prompt));
            return true;
        }

        /**
         * The place to answer, decided at its first question {@code top}, which offers {@code offered}: the
         * place of the day while its village is viable; when it is not, the nearest candidate; for a trip, a
         * far candidate. Null when the place is drawn as usual (spec 13 and 14, Amendment 4).
         */
        private Map<String, String> decide(String top, List<String> offered, TreeReference ref, Route route) {
            List<String> levels = history.levels.subList(history.levels.indexOf(top), history.levels.size());
            String village = levels.get(levels.size() - 1);
            VillageMap villages = history.villages;
            if (route.travelFrom != null) {
                List<Map<String, String>> far = new ArrayList<>();
                for (Map<String, String> candidate : candidates(levels, offered, ref)) {
                    double[] at = villages == null ? null : villages.of(candidate.get(village));
                    if (at != null && Fieldwork.distance(at[0], at[1], route.travelFrom[0], route.travelFrom[1])
                            >= route.travelMetres) {
                        far.add(candidate);
                    }
                }
                if (far.isEmpty()) {
                    route.noCandidate = true;
                    return null;
                }
                return far.get(new SplittableRandom(seed(config.seed(), number, 33)).nextInt(far.size()));
            }
            if (route.place == null) {
                return null;
            }
            if (stillViable(levels, offered, route.place, ref)) {
                return route.place;
            }
            route.moved = true;
            double[] origin = villages == null ? null : villages.of(route.place.get(village));
            if (origin == null) {
                return null;
            }
            Map<String, String> nearest = null;
            double best = Double.POSITIVE_INFINITY;
            for (Map<String, String> candidate : candidates(levels, offered, ref)) {
                double[] at = villages.of(candidate.get(village));
                if (at != null) {
                    double d = Fieldwork.distance(origin[0], origin[1], at[0], at[1]);
                    if (d < best) {
                        best = d;
                        nearest = candidate;
                    }
                }
            }
            return nearest;
        }

        /** Whether each answer of {@code place} is offered given those above it, and its village is viable. */
        private boolean stillViable(List<String> levels, List<String> offered, Map<String, String> place,
                                    TreeReference ref) {
            Map<String, String> substituted = new HashMap<>();
            List<String> choices = offered;
            for (String level : levels) {
                String answer = place.get(level);
                if (answer == null || !choices.contains(answer)) {
                    return false;
                }
                Upper upper = history.uppers.get(level);
                substituted.put(upper.reference().strip(), answer);
                SearchChoices.Result below = below(upper, substituted, ref);
                if (below == null) {
                    return false;
                }
                choices = below.choices();
            }
            return free(choices);
        }

        /** Every place reachable from the offered choices of {@code levels.get(0)} whose village is viable, in order. */
        private List<Map<String, String>> candidates(List<String> levels, List<String> offered, TreeReference ref) {
            List<Map<String, String>> out = new ArrayList<>();
            candidates(levels, 0, offered, new HashMap<>(), new java.util.LinkedHashMap<>(), ref, out);
            return out;
        }

        private void candidates(List<String> levels, int i, List<String> offered, Map<String, String> substituted,
                                Map<String, String> chosen, TreeReference ref, List<Map<String, String>> out) {
            Upper upper = history.uppers.get(levels.get(i));
            for (String choice : new java.util.LinkedHashSet<>(offered)) {
                if (choice.isEmpty()) {
                    continue;
                }
                Map<String, String> more = new HashMap<>(substituted);
                more.put(upper.reference().strip(), choice);
                SearchChoices.Result below = below(upper, more, ref);
                if (below == null) {
                    continue;
                }
                Map<String, String> place = new java.util.LinkedHashMap<>(chosen);
                place.put(levels.get(i), choice);
                if (i == levels.size() - 1) {
                    if (free(below.choices())) {
                        out.add(place);
                    }
                } else {
                    candidates(levels, i + 1, below.choices(), more, place, ref, out);
                }
            }
        }

        /** The choices of the question below {@code upper}, with the answers {@code substituted} by reference. */
        private SearchChoices.Result below(Upper upper, Map<String, String> substituted, TreeReference ref) {
            return SearchChoices.load(upper.appearance(), upper.formChoices(),
                    expression -> substituted.containsKey(expression.strip()) ? substituted.get(expression.strip())
                            : evaluate(expression, ref),
                    form.attachments());
        }

        /** Whether the id question's choices hold an id, other than a special value, not yet received. */
        private boolean free(List<String> ids) {
            for (String c : ids) {
                if (!c.isEmpty() && !config.specialValues().contains(c) && !history.received.contains(c)) {
                    return true;
                }
            }
            return false;
        }

        /** Whether the upper question {@code name} answered {@code choice} still leads to an id not yet received. */
        private boolean viable(String name, String choice, TreeReference ref) {
            Upper upper = history.uppers.get(name);
            SearchChoices.Result below = SearchChoices.load(upper.appearance(), upper.formChoices(),
                    expression -> expression.strip().equals(upper.reference().strip()) ? choice : evaluate(expression, ref),
                    form.attachments());
            if (below == null) {
                return false;
            }
            for (String c : new java.util.LinkedHashSet<>(below.choices())) {
                if (c.isEmpty() || config.specialValues().contains(c)) {
                    continue;
                }
                if (upper.belowIsId() ? !history.received.contains(c) : viable(upper.below(), c, ref)) {
                    return true;
                }
            }
            return false;
        }

        /** GPS answers of a visit are drawn around its household, unless the field has its own area (spec 13). */
        private FieldOverride nearHousehold(FieldOverride override, QuestionKind kind) {
            if (kind != QuestionKind.GEOPOINT && kind != QuestionKind.GEOTRACE && kind != QuestionKind.GEOSHAPE) {
                return override;
            }
            if (injection.keepLocations()) {
                override = FieldOverride.withoutMissing(override);
            }
            if (household == null || override != null && override.area().isPresent()) {
                return override;
            }
            return FieldOverride.withArea(override, household);
        }

        /** The generator's question for the current prompt, with its search() choices when it has any. */
        private record Prepared(Question question, List<String> loaded) { }

        private Prepared prepare(FormEntryPrompt prompt, TreeReference ref, String name, String path, QuestionKind kind,
                                 boolean report) {
            List<String> choices = new ArrayList<>();
            if (isSelect(kind)) {
                // Reading the choices makes the engine drop an answer that they do not hold: not here.
                TreeElement node = session.getModel().getForm().getMainInstance().resolveReference(ref);
                IAnswerData answer = node.getValue();
                List<SelectChoice> read;
                try {
                    read = this.choices.current(ref);
                    if (read == null) {
                        read = prompt.getSelectChoices();
                    }
                } finally {
                    if (node.getValue() != answer) {
                        node.setValue(answer);
                    }
                }
                for (SelectChoice choice : read == null ? List.<SelectChoice>of() : read) {
                    choices.add(choice.getValue());
                }
            }
            String appearance = prompt.getQuestion().getAppearanceAttr();
            // Choices loaded from an attached file by search() (spec 07, Amendment 3).
            List<String> loaded = null;
            if (isSelect(kind)) {
                SearchChoices.Result search = search(prompt.getQuestion(), ref);
                if (search != null) {
                    if (search.warning() != null && report) {
                        warn("field '" + name + "' (" + path + "): " + search.warning() + "; only its static choices are offered");
                    }
                    choices = search.choices();
                    loaded = choices;
                }
            }
            if (isSelect(kind) && !prompt.isReadOnly()) {
                this.choices.examine(ref, choices.isEmpty(), prompt.isRequired());
            }
            Question question = new Question(name, kind, choices, appearance == null ? "" : appearance,
                    prompt.isRequired(), ConstraintHints.forCurrentQuestion(session));
            return new Prepared(question, loaded);
        }

        // --- Constraints at the end of the form (Amendment 5) ---------------------------

        /**
         * Like SurveyCTO Collect when a form is finalised: every question that holds a value must
         * satisfy its constraint on the final instance. A question that does not is answered again;
         * after a few passes, or when no answer is accepted, it is cleared.
         */
        private void enforceConstraints() {
            for (int pass = 1; pass <= MAX_CONSTRAINT_PASSES; pass++) {
                if (!constraintPass(false)) {
                    return;
                }
            }
            while (constraintPass(true)) {
                // each pass clears at least one value, so this ends
            }
        }

        /** One pass over the questions in form order; true when it changed a value. */
        private boolean constraintPass(boolean clearOnly) {
            session.jumpToIndex(FormIndex.createBeginningOfFormIndex());
            boolean changed = false;
            int steps = 0;
            String failedAt = null;
            while (true) {
                int event;
                try {
                    event = step(++steps);
                } catch (RuntimeException e) {
                    TreeReference at = formError(e, session.getModel().getFormIndex().getReference());
                    String point = at == null ? "" : at.toString(true);
                    if (point.equals(failedAt)) {
                        return changed; // the rest of the form cannot be reached
                    }
                    failedAt = point;
                    continue;
                }
                failedAt = null;
                if (event == FormEntryController.EVENT_END_OF_FORM) {
                    break;
                }
                if (event != FormEntryController.EVENT_QUESTION) {
                    continue;
                }
                TreeReference ref = session.getModel().getFormIndex().getReference();
                try {
                    changed |= recheck(ref, clearOnly);
                } catch (RuntimeException e) {
                    formError(e, ref);
                    clearAfterError(ref);
                    changed = true;
                }
            }
            return changed;
        }

        /** Re-checks the constraint of the current question; true when it changed its value. */
        private boolean recheck(TreeReference ref, boolean clearOnly) {
            FormEntryPrompt prompt = session.getModel().getQuestionPrompt();
            // The value is read from the instance: the prompt drops a select value that its
            // filtered choice list does not hold, such as a value loaded by search().
            TreeElement node = session.getModel().getForm().getMainInstance().resolveReference(ref);
            IAnswerData value = node == null ? null : node.getValue();
            QuestionKind kind = kind(prompt);
            if (prompt.isReadOnly() || value == null || kind == null
                    || TreeElement.getAttribute(prompt.getBindAttributes(), FormLoader.CTOSIM_NS,
                    FormLoader.CALCULATE_HERE) != null) {
                return false;
            }
            if (session.getModel().getForm().evaluateConstraint(ref, value)) {
                return false;
            }
            String name = ref.getNameLast();
            String path = ref.toString(true);
            if (clearOnly || !answerAgain(prompt, ref, name, path, kind)) {
                if (!clearOnly && repair(ref, true)) {
                    return true;
                }
                clear(ref);
                warn("field '" + name + "' (" + path + "): its constraint does not hold at the end of the form; left blank");
                recordUnsatisfied(ref, name, path, true);
                warnIfRequired(prompt.isRequired(), name, path);
            }
            return true;
        }

        /** Asks the generator again for the current question; true when the engine accepted an answer. */
        private boolean answerAgain(FormEntryPrompt prompt, TreeReference ref, String name, String path, QuestionKind kind) {
            Prepared prepared = prepare(prompt, ref, name, path, kind, false);
            FieldOverride override = effectiveOverride(name, path, ref).override();
            for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
                String text = generator.generate(prepared.question(), clock.now().toLocalDate(), answers, override);
                IAnswerData data = text == null ? null
                        : prepared.loaded() == null ? convert(prompt, text) : convertLoaded(kind, text, prepared.loaded());
                if (data != null && give(data)) {
                    return true;
                }
            }
            return tryCandidates(prompt, prepared.question(), kind, prepared.loaded())
                    || search(prompt, prepared.question(), kind, prepared.loaded(), ref);
        }

        /**
         * Tries, level by level, the constraint's string literals (text questions) and the
         * generator's search values; answers one the constraint accepts, drawn uniformly among the
         * accepted values of the first level that has any (spec 07, Amendment 6).
         */
        private boolean search(FormEntryPrompt prompt, Question question, QuestionKind kind, List<String> loaded,
                               TreeReference ref) {
            List<List<String>> levels = new ArrayList<>();
            if (kind == QuestionKind.TEXT || kind == QuestionKind.BARCODE) {
                levels.add(ConstraintHints.stringLiterals(session));
            }
            levels.addAll(generator.searchValues(question, clock.now().toLocalDate()));
            FormDef def = session.getModel().getForm();
            for (List<String> level : levels) {
                List<IAnswerData> accepted = new ArrayList<>();
                for (String value : level) {
                    IAnswerData data = loaded == null ? convert(prompt, value) : convertLoaded(kind, value, loaded);
                    if (data != null && def.evaluateConstraint(ref, data)) {
                        accepted.add(data);
                    }
                }
                if (!accepted.isEmpty()) {
                    IAnswerData chosen = accepted.get(answers.nextInt(accepted.size()));
                    if (give(chosen)) {
                        return true;
                    }
                }
            }
            return false;
        }

        /** The values that an enumerator can type (Amendment 26). */
        private static List<String> typed(QuestionKind kind, Collection<String> values) {
            return values.stream().filter(value -> AnswerGenerator.typeable(kind, value)).toList();
        }

        /** The constraint's candidate values, in order, until the engine accepts one (spec 09, Amendment 2). */
        private boolean tryCandidates(FormEntryPrompt prompt, Question question, QuestionKind kind, List<String> loaded) {
            if (kind == QuestionKind.SELECT_MULTIPLE && Ranking.is(question.appearance())) {
                return false; // a candidate would leave choices out of the ranking
            }
            for (String candidate : typed(kind, question.hints().candidates())) {
                IAnswerData data = loaded == null ? convert(prompt, candidate) : convertLoaded(kind, candidate, loaded);
                if (data != null && give(data)) {
                    return true;
                }
            }
            return false;
        }

        // --- Rules, expressions and profiles (spec 07, Amendment 7) ---------------------

        private String drawProfile(SplittableRandom random) {
            Map<String, Double> profiles = config.profiles();
            if (profiles.isEmpty()) {
                return "";
            }
            double total = profiles.values().stream().mapToDouble(Double::doubleValue).sum();
            double target = random.nextDouble() * total;
            String last = "";
            for (Map.Entry<String, Double> entry : profiles.entrySet()) {
                if (entry.getValue() > 0) {
                    last = entry.getKey();
                    target -= entry.getValue();
                    if (target < 0) {
                        return entry.getKey();
                    }
                }
            }
            return last;
        }

        /** A question's override as it applies, and whether its expression asks for a blank answer. */
        private record Effective(FieldOverride override, boolean blank) { }

        /**
         * The question's override once its first applicable rule is merged in and its expression
         * evaluated (an expression's value becomes a fixed value; an empty value, a blank answer).
         */
        private Effective effectiveOverride(String name, String path, TreeReference ref) {
            FieldOverride override = config.field(name).orElse(null);
            if (override == null) {
                return new Effective(countRange(null, ref), false);
            }
            FieldOverride base = override;
            OverrideRule applied = null;
            for (OverrideRule rule : base.rules()) {
                Object value = configExpression(rule.condition(), name, path, ref);
                if (value != null && truth(value)) {
                    applied = rule;
                    break;
                }
            }
            override = applied != null ? base.with(applied.override()) : base.withoutRules();
            if (override.expression().isPresent()) {
                Object value = configExpression(override.expression().get(), name, path, ref);
                if (value == null) { // the expression is absent: the other settings apply
                    return new Effective(applied != null ? base.with(applied.override().withoutExpression())
                            : base.withoutRules().withoutExpression(), false);
                }
                String text = XPathFuncExpr.toString(XPathFuncExpr.unpack(value));
                return new Effective(override.fixedTo(text), text.isEmpty());
            }
            return new Effective(countRange(override, ref), false);
        }

        /** A count question without a configured range draws from the repeats range (Amendment 9). */
        private FieldOverride countRange(FieldOverride override, TreeReference ref) {
            if ((override != null && override.range().isPresent())
                    || !countQuestions.contains(ref.genericize().toString(false))) {
                return override;
            }
            return FieldOverride.withRange(override, new NumericRange(config.repeatMin(), config.repeatMax()));
        }

        /** XPath boolean(): a node-set is true when it is not empty. */
        private static boolean truth(Object value) {
            return value instanceof org.javarosa.xpath.XPathNodeset nodes ? nodes.size() > 0
                    : XPathFuncExpr.toBoolean(XPathFuncExpr.unpack(value));
        }

        /** An XPath string literal for {@code s}, whatever quotes it holds. */
        private static String literal(String s) {
            if (!s.contains("'")) {
                return "'" + s + "'";
            }
            if (!s.contains("\"")) {
                return "\"" + s + "\"";
            }
            StringBuilder concat = new StringBuilder("concat(''");
            for (String part : s.split("'", -1)) {
                concat.append(", '").append(part).append("'");
                concat.append(", \"'\"");
            }
            concat.setLength(concat.length() - ", \"'\"".length());
            return concat.append(")").toString();
        }

        /** Function names of an expression that neither the engine nor the form's session provides. */
        private void unknownFunctions(org.javarosa.xpath.expr.XPathExpression e, EvaluationContext ec, Set<String> out) {
            if (e instanceof org.javarosa.xpath.expr.XPathFuncExpr f) {
                String fn = f.id.toString();
                if (!SurveyCtoFunctions.ENGINE_BUILT_INS.contains(fn) && !ec.getFunctionHandlers().containsKey(fn)) {
                    out.add(fn);
                }
                for (org.javarosa.xpath.expr.XPathExpression a : f.args) {
                    unknownFunctions(a, ec, out);
                }
            } else if (e instanceof org.javarosa.xpath.expr.XPathBinaryOpExpr b) {
                unknownFunctions(b.a, ec, out);
                unknownFunctions(b.b, ec, out);
            } else if (e instanceof org.javarosa.xpath.expr.XPathUnaryOpExpr u) {
                unknownFunctions(u.a, ec, out);
            } else if (e instanceof org.javarosa.xpath.expr.XPathPathExpr p) {
                if (p.filtExpr != null) {
                    unknownFunctions(p.filtExpr, ec, out);
                }
                for (org.javarosa.xpath.expr.XPathStep step : p.steps) {
                    if (step.predicates != null) {
                        for (org.javarosa.xpath.expr.XPathExpression pred : step.predicates) {
                            unknownFunctions(pred, ec, out);
                        }
                    }
                }
            } else if (e instanceof org.javarosa.xpath.expr.XPathFilterExpr f) {
                unknownFunctions(f.x, ec, out);
            }
        }

        /** A configuration expression evaluated for the question; null (with a warning) when it cannot be. */
        private Object configExpression(String expression, String name, String path, TreeReference ref) {
            StringBuilder resolved = new StringBuilder();
            java.util.regex.Matcher m = REFERENCE.matcher(expression);
            while (m.find()) {
                String field = paths.get(m.group(1));
                if (field == null) {
                    warn("field '" + name + "' (" + path + "): the configuration expression '" + expression
                            + "' names an unknown field '" + m.group(1) + "'");
                    return null;
                }
                m.appendReplacement(resolved, java.util.regex.Matcher.quoteReplacement(" " + field + " "));
            }
            m.appendTail(resolved);
            String text = resolved.toString().replaceAll("\\bprofile\\(\\s*\\)",
                    java.util.regex.Matcher.quoteReplacement(literal(profile)));
            text = EngineExpressions.rewriteExpression(text, new int[] {1_000_000, 1_000_000}, genericPath(ref));
            try {
                FormDef def = session.getModel().getForm();
                EvaluationContext ec = new EvaluationContext(def.getEvaluationContext(), ref);
                org.javarosa.xpath.expr.XPathExpression parsed = XPathParseTool.parseXPath(text);
                Set<String> unknown = new java.util.TreeSet<>();
                unknownFunctions(parsed, ec, unknown);
                if (!unknown.isEmpty()) {
                    throw new IllegalArgumentException("unknown function " + String.join(", ", unknown));
                }
                Object value = parsed.eval(def.getMainInstance(), ec);
                return value instanceof org.javarosa.xpath.XPathNodeset ? value : XPathFuncExpr.unpack(value);
            } catch (XPathSyntaxException | RuntimeException e) {
                warn("field '" + name + "' (" + path + "): the configuration expression '" + expression
                        + "' cannot be evaluated (" + e.getMessage() + ")");
                return null;
            }
        }

        /** The string value of {@code expression} evaluated for the node at {@code ref}. */
        private String evaluate(String expression, TreeReference ref) {
            FormDef def = session.getModel().getForm();
            XPathExpression parsed;
            try {
                parsed = XPathParseTool.parseXPath(EngineExpressions.everywhere(expression));
            } catch (XPathSyntaxException e) {
                throw new IllegalArgumentException("'" + expression + "' does not parse", e);
            }
            Object value = parsed.eval(def.getMainInstance(), new EvaluationContext(def.getEvaluationContext(), ref));
            return XPathFuncExpr.toString(XPathFuncExpr.unpack(value));
        }

        /** Recomputes, in document order, every relevant field whose calculation calls duration() or phone-call-log(). */
        private void refreshDurations(FormDef def, TreeElement element) {
            Map<String, String> calculations = form.durationCalculations();
            if (calculations.isEmpty() || element.getMult() == TreeReference.INDEX_TEMPLATE) {
                return;
            }
            String expression = calculations.get(genericPath(element.getRef()));
            if (expression != null && element.isRelevant()) {
                calculate(def, element, element.getRef(), expression);
            }
            for (int i = 0; i < element.getNumChildren(); i++) {
                refreshDurations(def, element.getChildAt(i));
            }
        }

        private void warnIfRequired(boolean required, String name, String path) {
            if (required) {
                warn("field '" + name + "' (" + path + ") is required but has no value");
            }
        }

        private void clear(TreeReference ref) {
            session.getModel().getForm().setValue(null, ref, true);
        }

        /** Answers the current question; false when the engine refuses the answer. */
        private boolean give(IAnswerData data) {
            return choices.giving(session.getModel().getFormIndex().getReference(), data,
                    () -> session.answerQuestion(data, true) == FormEntryController.ANSWER_OK);
        }

        /**
         * After a question was answered or left blank: a speed violation may be recorded when it has a
         * minimum time, and the clock advances, by at least that minimum.
         */
        private void handled(TreeReference ref, double minimum) {
            boolean violated = minimum > 0
                    && violationDraws.nextDouble() < Math.min(1, config.speedViolationRate() * injection.violationFactor);
            if (violated) {
                violations.add(violationPath(ref));
            }
            long seconds = MIN_SECONDS + timing.nextInt(MAX_SECONDS - MIN_SECONDS + 1);
            if (injection.timeFactor() != 1) { // an abnormal duration (spec 14)
                seconds = Math.max(1, (long) Math.floor(seconds * injection.timeFactor() + 0.5));
            }
            if (minimum > 0) {
                seconds = Math.max(seconds, (long) Math.ceil(minimum));
            }
            clock.advance(Duration.ofSeconds(seconds));
            screen += seconds;
            if (trail != null) {
                trail.time(seconds, minimum, violated);
            }
            if (injection.pausedAt == null && screen >= injection.pauseAt) { // false while pauseAt is NaN
                injection.pausedAt = clock.now();
                clock.pause(injection.pauseLength);
                if (trail != null) {
                    trail.pause(injection.pauseLength);
                }
            }
        }

        /** Sets the speed-violation count and list fields from the violations recorded. */
        private void reportSpeedViolations(FormDef def, TreeElement element) {
            if (element.getMult() == TreeReference.INDEX_TEMPLATE) {
                return;
            }
            String report = element.getBindAttributeValue(FormLoader.CTOSIM_NS, SPEED_VIOLATIONS);
            if (("count".equals(report) || "list".equals(report)) && element.isRelevant()) {
                String value = violations.isEmpty() ? null
                        : "count".equals(report) ? String.valueOf(violations.size()) : String.join(",", violations);
                def.setValue(value == null ? null : new StringData(value), element.getRef(), true);
            }
            for (int i = 0; i < element.getNumChildren(); i++) {
                reportSpeedViolations(def, element.getChildAt(i));
            }
        }

        // --- Repeats ------------------------------------------------------------------

        private void newRepeatPrompt() {
            TreeReference ref = session.getModel().getFormIndex().getReference();
            int existing = ref.getMultiplicity(ref.size() - 1);
            String name = ref.getNameLast();
            String key = ref.getParentRef().toString(true) + "/" + name;
            int target = repeatTargets.computeIfAbsent(key, k -> {
                int same = injection.guide == null ? -1 : injection.guide.instances(ref.getParentRef(), name);
                return same >= 0 ? same : fewer(name, drawRepeatCount(name));
            });
            if (existing < target) {
                session.newRepeat();
            }
        }

        /** A faulty enumerator may declare fewer instances of a repeat it controls (skipModules). */
        private int fewer(String repeatName, int count) {
            if (!injection.skipModules) {
                return count;
            }
            SplittableRandom random = new SplittableRandom(seed(config.seed(), number, 30 + adjusted++));
            if (random.nextDouble() >= ROSTER_PROBABILITY || count <= 1) {
                return count;
            }
            int fewer = 1 + random.nextInt(count - 1);
            injection.changes.add(new Change("skipModules", repeatName, Integer.toString(fewer), Integer.toString(count),
                    "#" + session.getModel().getFormIndex().getReference().getParentRef().toString(true) + "/" + repeatName));
            return fewer;
        }

        // --- Faults and outliers (spec 14, Amendment 1) ------------------------------------

        /** Kinds of question answered as usual at a revisit (spec 13, Amendment 7). */
        private static final Set<QuestionKind> NOT_REPEATED = java.util.EnumSet.of(QuestionKind.DATE,
                QuestionKind.TIME, QuestionKind.DATETIME, QuestionKind.GEOPOINT, QuestionKind.GEOTRACE,
                QuestionKind.GEOSHAPE, QuestionKind.IMAGE, QuestionKind.AUDIO, QuestionKind.VIDEO, QuestionKind.FILE);

        /** Applies the faults and the outlier to an answer just given by the walker. */
        private void adjust(FormEntryPrompt prompt, TreeReference ref, String name, QuestionKind kind, Question question,
                            List<String> loaded) {
            if (injection == Injection.NONE || leftAlone(name)) {
                return;
            }
            String usual = currentText(ref);
            if (specify(prompt, ref, kind, loaded, usual)) {
                return; // written by the fault other, out of reach of the code faults
            }
            String a = usual;
            if (a == null || a.isEmpty()) {
                return;
            }
            long questionSeed = seed(config.seed(), number, 30 + adjusted++);
            SplittableRandom random = new SplittableRandom(questionSeed);
            boolean count = countQuestions.contains(ref.genericize().toString(false));
            boolean numeric = kind == QuestionKind.INTEGER || kind == QuestionKind.DECIMAL;
            if (numeric && !count && firstInstance(ref)) {
                if (injection.collectEligible && accepted(prompt, kind, loaded, name, question, a) != null) {
                    injection.eligible.add(name);
                }
                if (name.equals(injection.outlierField) && !outlierDone) {
                    outlierDone = true;
                    if (outlier(prompt, kind, loaded, name, question, a)) {
                        return;
                    }
                }
            }
            if (injection.skipModules && count && shorten(prompt, kind, loaded, name, question, a, random)) {
                return;
            }
            Extender extender = kind == QuestionKind.SELECT_ONE ? extenders.get(ref.genericize().toString(false)) : null;
            if (injection.skipModules && injection.shortenRosters && extender != null
                    && stopRoster(prompt, ref, kind, loaded, name, question, a, random, extender)) {
                return;
            }
            if (injection.skipModules && kind == QuestionKind.SELECT_ONE
                    && skip(prompt, ref, kind, loaded, name, question, a, random)) {
                return;
            }
            // repeat counts and the answers that extend a roster are left to skipModules; a range is a slider
            boolean controls = count || extender != null || prompt.getControlType() == Constants.CONTROL_RANGE
                    || countControllers.contains(ref.genericize().toString(false))
                    || ranking(prompt, kind); // the plug-in cannot leave a choice out (spec 07, Amendment 13)
            boolean replaced = injection.dontKnow && !controls
                    && code(prompt, kind, loaded, name, question, a, random, config.dontKnowCodes(), "dontKnow");
            if (injection.refuseAnswers && !controls && !replaced) {
                // drawn apart from dontKnow's draws (spec 14, Amendment 6)
                replaced = code(prompt, kind, loaded, name, question, a, new SplittableRandom(seed(questionSeed, 0, 1)),
                        config.refuseCodes(), "refuse");
            }
            if (injection.other && !controls && !replaced
                    && (kind == QuestionKind.SELECT_ONE || kind == QuestionKind.SELECT_MULTIPLE)) {
                other(prompt, ref, kind, loaded, name, question, a, new SplittableRandom(seed(questionSeed, 0, 2)));
            }
        }

        /**
         * A faulty enumerator ticks "Other" instead of a real choice, and will type that choice's label in
         * the specify question (spec 14, Amendment 8).
         */
        private void other(FormEntryPrompt prompt, TreeReference ref, QuestionKind kind, List<String> loaded,
                           String name, Question question, String a, SplittableRandom random) {
            List<TreeReference> specifies = specifyQuestions.get(ref.genericize().toString(false));
            if (specifies == null || random.nextDouble() >= OTHER_PROBABILITY) {
                return;
            }
            List<String> selected = List.of(a.trim().split("\\s+"));
            List<String> real = new ArrayList<>();
            for (String value : selected) {
                if (config.otherCodes().contains(value)) {
                    return;
                }
                if (!config.dontKnowCodes().contains(value) && !config.refuseCodes().contains(value)) {
                    real.add(value);
                }
            }
            if (real.isEmpty()) {
                return;
            }
            String replaced = real.get(random.nextInt(real.size()));
            List<String> offered = new ArrayList<>(new java.util.LinkedHashSet<>(question.choices()));
            FormDef def = session.getModel().getForm();
            IAnswerData original = def.getMainInstance().resolveReference(ref).getValue();
            Map<String, String> candidates = new LinkedHashMap<>(); // new answer -> its specify question
            for (String code : offered) {
                if (!config.otherCodes().contains(code)) {
                    continue;
                }
                String answer = code;
                if (kind == QuestionKind.SELECT_MULTIPLE) {
                    List<String> values = new ArrayList<>();
                    for (String c : offered) {
                        if (c.equals(code) || !c.equals(replaced) && selected.contains(c)) {
                            values.add(c);
                        }
                    }
                    answer = String.join(" ", values);
                }
                IAnswerData data = loaded == null ? convert(prompt, answer) : convertLoaded(kind, answer, loaded);
                if (data == null) {
                    continue;
                }
                def.setValue(data, ref, true);
                for (TreeReference specify : specifies) {
                    TreeReference at = specify.contextualize(ref);
                    for (int i = 0; i < at.size(); i++) {
                        if (at.getMultiplicity(i) == TreeReference.INDEX_UNBOUND) {
                            at.setMultiplicity(i, 0);
                        }
                    }
                    TreeElement element = def.getMainInstance().resolveReference(at);
                    if (element != null && element.isRelevant()) {
                        candidates.put(answer, element.getRef().toString(true));
                        break;
                    }
                }
            }
            def.setValue(original, ref, true);
            String label = label(prompt, replaced, ref);
            String plain = label == null ? "" : plain(label);
            if (candidates.isEmpty() || plain.isEmpty()) {
                return;
            }
            List<String> answers = new ArrayList<>(candidates.keySet());
            String answer = answers.get(random.nextInt(answers.size()));
            String typed = random.nextBoolean() ? typo(plain, random) : plain;
            if (!answer(prompt, kind, loaded, answer)) {
                answer(prompt, kind, loaded, a);
                return;
            }
            injection.changes.add(new Change("other", name, stored(), a, here()));
            specifyTexts.put(candidates.get(answer), typed.equals(plain) ? List.of(plain) : List.of(typed, plain));
        }

        /** The label of a choice of the current select question in the form's default language, or null. */
        private String label(FormEntryPrompt prompt, String value, TreeReference ref) {
            List<SelectChoice> choices = prompt.getSelectChoices();
            if (choices != null) {
                for (SelectChoice choice : choices) {
                    if (value.equals(choice.getValue())) {
                        if (language == null || choice.getTextID() == null) {
                            return prompt.getSelectChoiceText(choice);
                        }
                        FormDef def = session.getModel().getForm(); // the language changes no answer
                        String text = def.getLocalizer().getText(choice.getTextID(), def.getLocalizer().getDefaultLocale());
                        return text == null ? null : def.fillTemplateString(text, ref);
                    }
                }
            }
            return null;
        }

        /**
         * Writes the text the fault other typed for this specify question, or else gives back the usual
         * answer; false when there is no such text or the engine accepts none of them.
         */
        private boolean specify(FormEntryPrompt prompt, TreeReference ref, QuestionKind kind, List<String> loaded,
                                String usual) {
            List<String> texts = specifyTexts.remove(ref.toString(true));
            if (texts == null) {
                return false;
            }
            for (String text : texts) {
                if (answer(prompt, kind, loaded, text)) {
                    return true;
                }
            }
            if (usual != null && !usual.isEmpty()) {
                answer(prompt, kind, loaded, usual);
            } else {
                clear(ref);
            }
            return false;
        }

        /** The survey id, the upper questions of its cascade and answers given by a reinterview. */
        private boolean leftAlone(String name) {
            return isEnumerator(name) || hasOwnRule(name);
        }

        /** Whether the plan or the configuration decides the question's answer. */
        private boolean hasOwnRule(String name) {
            return config.id().isPresent() && config.id().get().equals(name)
                    || config.consent().isPresent() && config.consent().get().fields().contains(name)
                    || config.visits().isPresent() && (name.equals(config.visits().get().field())
                            || name.equals(config.visits().get().number()))
                    || history != null && history.uppers.containsKey(name)
                    || injection.answers().containsKey(name);
        }

        /** The answer at {@code ref} as the instance writes it (a decimal 34 is written 34.0). */
        private String currentText(TreeReference ref) {
            TreeElement element = session.getModel().getForm().getMainInstance().resolveReference(ref);
            IAnswerData value = element == null ? null : element.getValue();
            Object written = value == null ? null : new org.javarosa.xform.util.XFormAnswerDataSerializer()
                    .serializeAnswerData(value);
            return written == null ? null : written.toString();
        }

        /** The current question's answer as the instance writes it. */
        private String stored() {
            return currentText(session.getModel().getFormIndex().getReference());
        }

        private static boolean firstInstance(TreeReference ref) {
            for (int i = 0; i < ref.size(); i++) {
                if (ref.getMultiplicity(i) > 0) {
                    return false;
                }
            }
            return true;
        }

        /** Answers the current question with {@code text}; false when the engine refuses it. */
        private boolean answer(FormEntryPrompt prompt, QuestionKind kind, List<String> loaded, String text) {
            IAnswerData data = loaded == null ? convert(prompt, text) : convertLoaded(kind, text, loaded);
            return data != null && give(data);
        }

        /** Gives an outlier value the engine accepts; false, with the usual answer back, when there is none. */
        private boolean outlier(FormEntryPrompt prompt, QuestionKind kind, List<String> loaded, String name,
                                Question question, String a) {
            String value = accepted(prompt, kind, loaded, name, question, a);
            if (value != null && answer(prompt, kind, loaded, value)) {
                injection.changes.add(new Change("outlier", name, stored(), a, here()));
                return true;
            }
            answer(prompt, kind, loaded, a);
            injection.outlierRefused = true;
            return false;
        }

        /**
         * A value of the question's outlier interval that the engine accepts now, drawn from the seed and
         * the submission number; null when it accepts none. The usual answer {@code a} is given back.
         */
        private String accepted(FormEntryPrompt prompt, QuestionKind kind, List<String> loaded, String name,
                                Question question, String a) {
            double[] interval = outlierInterval(name, kind, question);
            if (interval == null) {
                return null;
            }
            SplittableRandom random = new SplittableRandom(seed(config.seed(), number, 24));
            String found = null;
            for (int attempt = 0; attempt < OUTLIER_ATTEMPTS && found == null; attempt++) {
                String value = outlierValue(kind, interval[0] + random.nextDouble() * (interval[1] - interval[0]));
                if (answer(prompt, kind, loaded, value)) {
                    found = value;
                }
            }
            if (found == null) { // a constraint that depends on other answers: look over the whole interval
                List<String> accepted = new ArrayList<>();
                for (int k = 0; k <= OUTLIER_GRID; k++) {
                    String value = outlierValue(kind, interval[0] + k * (interval[1] - interval[0]) / OUTLIER_GRID);
                    if (!accepted.contains(value) && answer(prompt, kind, loaded, value)) {
                        accepted.add(value);
                    }
                }
                found = accepted.isEmpty() ? null : accepted.get(random.nextInt(accepted.size()));
            }
            answer(prompt, kind, loaded, a);
            return found;
        }

        private static String outlierValue(QuestionKind kind, double x) {
            return kind == QuestionKind.INTEGER ? Long.toString(Math.round(x)) : AnswerGenerator.formatDecimal(x);
        }

        /**
         * Where an outlier value is drawn for a question (spec 14, Amendment 1), as [low, high]; null
         * when the question is not eligible.
         */
        private double[] outlierInterval(String name, QuestionKind kind, Question question) {
            FieldOverride o = config.field(name).orElse(null);
            if (o != null && (o.value().isPresent() || o.expression().isPresent() || !o.rules().isEmpty())) {
                return null;
            }
            boolean integer = kind == QuestionKind.INTEGER;
            NumericRange base = o != null && o.range().orElse(null) instanceof NumericRange r ? r
                    : integer ? config.integerRange() : config.decimalRange();
            NumericRange drawing = AnswerGenerator.hinted(base, question.hints(), integer);
            Distribution d = o == null ? null : o.distribution().orElse(null);
            double upper;
            double lower;
            double median;
            if (d == null) {
                double w = drawing.max() - drawing.min();
                if (!(w > 0)) {
                    return null;
                }
                upper = drawing.min() + 1.5 * w; // Q3 + 1.5 IQR is above mean + 3 sd for a uniform
                lower = drawing.max() - 1.5 * w;
                median = (drawing.min() + drawing.max()) / 2;
            } else if (!(d.sd() > 0)) {
                return null;
            } else if (d.kind().equals("lognormal")) {
                double s = Math.sqrt(Math.log(1 + (d.sd() * d.sd()) / (d.mean() * d.mean())));
                double mu = Math.log(d.mean()) - s * s / 2;
                double q1 = Math.exp(mu - QUARTILE_Z * s);
                double q3 = Math.exp(mu + QUARTILE_Z * s);
                upper = Math.max(q3 + 1.5 * (q3 - q1), d.mean() + 3 * d.sd());
                lower = Math.min(q1 - 1.5 * (q3 - q1), d.mean() - 3 * d.sd());
                median = Math.exp(mu);
            } else {
                upper = d.mean() + 3 * d.sd(); // above Q3 + 1.5 IQR for a normal distribution
                lower = d.mean() - 3 * d.sd();
                median = d.mean();
            }
            ConstraintHints hints = question.hints();
            double low = AnswerGenerator.lowest(hints, integer);
            double high = AnswerGenerator.highest(hints, integer);
            double[] up = within(upper, upper + (upper - median), low, high, integer);
            return up != null ? up : within(lower - (median - lower), lower, low, high, integer);
        }

        private static double[] within(double from, double to, double low, double high, boolean integer) {
            double a = Math.max(from, low);
            double b = Math.min(to, high);
            if (integer) {
                a = Math.ceil(a);
                b = Math.floor(b);
            }
            return a <= b ? new double[] {a, b} : null;
        }

        /** A faulty enumerator declares fewer instances in a count question (skipModules). */
        private boolean shorten(FormEntryPrompt prompt, QuestionKind kind, List<String> loaded, String name,
                                Question question, String a, SplittableRandom random) {
            if (random.nextDouble() >= ROSTER_PROBABILITY) {
                return false;
            }
            long count;
            try {
                count = Long.parseLong(a.strip());
            } catch (NumberFormatException e) {
                return false;
            }
            long low = 1;
            if (question.hints().lower() != null) {
                low = Math.max(1, (long) AnswerGenerator.closedLower(question.hints().lower(), true));
            }
            if (count <= low) {
                return false;
            }
            String fewer = Long.toString(low + random.nextLong(count - low));
            if (answer(prompt, kind, loaded, fewer)) {
                injection.changes.add(new Change("skipModules", name, stored(), a, here()));
                return true;
            }
            answer(prompt, kind, loaded, a);
            return false;
        }

        /** A faulty enumerator answers a filter question so that the modules it opened stay closed. */
        private boolean skip(FormEntryPrompt prompt, TreeReference ref, QuestionKind kind, List<String> loaded,
                             String name, Question question, String a, SplittableRandom random) {
            double u = random.nextDouble();
            List<String> offered = new ArrayList<>(new java.util.LinkedHashSet<>(question.choices()));
            offered.remove("");
            if (offered.size() < 2 || modules.isEmpty()) {
                return false;
            }
            FormDef def = session.getModel().getForm();
            IAnswerData original = def.getMainInstance().resolveReference(ref).getValue();
            Map<String, Set<Integer>> relevant = new HashMap<>();
            for (String c : offered) {
                IAnswerData data = loaded == null ? convert(prompt, c) : convertLoaded(kind, c, loaded);
                if (data == null) {
                    continue;
                }
                def.setValue(data, ref, true);
                relevant.put(c, relevantModules(def, ref));
            }
            def.setValue(original, ref, true);
            Set<Integer> controlled = new HashSet<>();
            for (int m = 0; m < modules.size(); m++) {
                boolean on = false;
                boolean off = false;
                for (Set<Integer> r : relevant.values()) {
                    on |= r.contains(m);
                    off |= !r.contains(m);
                }
                if (on && off) {
                    controlled.add(m);
                }
            }
            Set<Integer> opened = new HashSet<>(relevant.getOrDefault(a, Set.of()));
            opened.retainAll(controlled);
            if (opened.isEmpty() || u >= SKIP_PROBABILITY) {
                return false;
            }
            List<String> closing = new ArrayList<>();
            for (String c : offered) {
                if (relevant.containsKey(c) && !config.specialValues().contains(c)
                        && java.util.Collections.disjoint(relevant.get(c), opened)) {
                    closing.add(c);
                }
            }
            if (closing.isEmpty()) {
                return false;
            }
            String c = closing.get(random.nextInt(closing.size()));
            if (answer(prompt, kind, loaded, c)) {
                injection.changes.add(new Change("skipModules", name, stored(), a, here()));
                return true;
            }
            answer(prompt, kind, loaded, a);
            return false;
        }

        /**
         * A faulty enumerator answers an "add another" question so that the roster stops growing (spec 14,
         * Amendment 2); true when the answer was replaced.
         */
        private boolean stopRoster(FormEntryPrompt prompt, TreeReference ref, QuestionKind kind, List<String> loaded,
                                   String name, Question question, String a, SplittableRandom random, Extender extender) {
            double u = random.nextDouble();
            List<String> offered = new ArrayList<>(new java.util.LinkedHashSet<>(question.choices()));
            offered.remove("");
            FormDef def = session.getModel().getForm();
            IAnswerData original = def.getMainInstance().resolveReference(ref).getValue();
            Map<String, Double> counts = new LinkedHashMap<>();
            for (String c : offered) {
                IAnswerData data = loaded == null ? convert(prompt, c) : convertLoaded(kind, c, loaded);
                if (data == null) {
                    continue;
                }
                def.setValue(data, ref, true);
                Double n = number(def, extender.count().contextualize(ref));
                if (n != null) {
                    counts.put(c, n);
                }
            }
            def.setValue(original, ref, true);
            if (!counts.containsKey(a) || u >= ROSTER_PROBABILITY) {
                return false;
            }
            double fewest = Double.POSITIVE_INFINITY;
            for (Map.Entry<String, Double> e : counts.entrySet()) {
                if (!config.specialValues().contains(e.getKey())) {
                    fewest = Math.min(fewest, e.getValue());
                }
            }
            if (!(counts.get(a) > fewest)) {
                return false;
            }
            List<String> stopping = new ArrayList<>();
            for (Map.Entry<String, Double> e : counts.entrySet()) {
                if (!config.specialValues().contains(e.getKey()) && e.getValue() == fewest) {
                    stopping.add(e.getKey());
                }
            }
            if (answer(prompt, kind, loaded, stopping.get(random.nextInt(stopping.size())))) {
                injection.shortened.add(extender.repeat());
                return true;
            }
            answer(prompt, kind, loaded, a);
            return false;
        }

        /** The number held by a node now, or null. */
        private static Double number(FormDef def, TreeReference at) {
            for (int i = 0; i < at.size(); i++) {
                if (at.getMultiplicity(i) == TreeReference.INDEX_UNBOUND) {
                    at.setMultiplicity(i, 0);
                }
            }
            TreeElement element = def.getMainInstance().resolveReference(at);
            IAnswerData value = element == null ? null : element.getValue();
            if (value == null) {
                return null;
            }
            try {
                return Double.parseDouble(value.uncast().getString().strip());
            } catch (NumberFormatException e) {
                return null;
            }
        }

        /** The indices of the modules that are relevant now, in the context of {@code ref}. */
        private Set<Integer> relevantModules(FormDef def, TreeReference ref) {
            Set<Integer> relevant = new HashSet<>();
            for (int m = 0; m < modules.size(); m++) {
                Module module = modules.get(m);
                TreeReference at = module.ref().contextualize(ref);
                for (int i = 0; i < at.size(); i++) {
                    if (at.getMultiplicity(i) == TreeReference.INDEX_UNBOUND) {
                        at.setMultiplicity(i, 0);
                    }
                }
                TreeElement element = def.getMainInstance().resolveReference(at);
                boolean on;
                if (element != null) {
                    on = element.isRelevant();
                } else if (module.repeat()) {
                    try {
                        on = def.isRepeatRelevant(at);
                    } catch (RuntimeException e) {
                        on = false;
                    }
                } else {
                    on = false;
                }
                if (on) {
                    relevant.add(m);
                }
            }
            return relevant;
        }

        /**
         * A faulty enumerator answers with one of the team's codes (dontKnow or refuse) where the form allows one;
         * true when the answer changed.
         */
        private boolean code(FormEntryPrompt prompt, QuestionKind kind, List<String> loaded, String name,
                             Question question, String a, SplittableRandom random, List<String> teamCodes,
                             String problem) {
            if (random.nextDouble() >= DONT_KNOW_PROBABILITY) {
                return false;
            }
            List<String> codes = new ArrayList<>();
            if (kind == QuestionKind.SELECT_ONE || kind == QuestionKind.SELECT_MULTIPLE) {
                for (String c : new java.util.LinkedHashSet<>(question.choices())) {
                    if (teamCodes.contains(c)) {
                        codes.add(c);
                    }
                }
            } else if (kind == QuestionKind.TEXT) {
                codes.addAll(new java.util.LinkedHashSet<>(teamCodes));
            } else if (kind == QuestionKind.INTEGER || kind == QuestionKind.DECIMAL) {
                for (String v : teamCodes) {
                    try {
                        Double.parseDouble(v);
                        codes.add(v);
                    } catch (NumberFormatException e) {
                        // not a number
                    }
                }
            }
            for (int i = codes.size() - 1; i > 0; i--) {
                java.util.Collections.swap(codes, i, random.nextInt(i + 1));
            }
            for (String code : codes) {
                if (answer(prompt, kind, loaded, code)) {
                    String given = stored();
                    if (!same(kind, given, a)) {
                        injection.changes.add(new Change(problem, name, given, a, here()));
                        return true;
                    }
                    return false;
                }
            }
            answer(prompt, kind, loaded, a);
            return false;
        }

        /** Numeric answers are compared as numbers, others as exact strings. */
        private int drawRepeatCount(String repeatName) {
            int min = config.repeatMin();
            int max = config.repeatMax();
            FieldRange range = config.field(repeatName).flatMap(FieldOverride::range).orElse(null);
            if (range instanceof NumericRange r) {
                min = (int) Math.ceil(r.min());
                max = (int) Math.floor(r.max());
            }
            return max <= min ? Math.max(min, 0) : min + repeats.nextInt(max - min + 1);
        }

        /** Records a question left blank because no answer met its constraint (spec 07, Amendment 8). */
        private void recordUnsatisfied(TreeReference ref, String name, String path, boolean atEndOfForm) {
            FormDef def = session.getModel().getForm();
            TreeElement node = def.getMainInstance().resolveReference(ref);
            if (node == null || node.getConstraint() == null
                    || !(node.getConstraint().constraint instanceof XPathConditional conditional)) {
                return;
            }
            List<TreeReference> mentioned = new ArrayList<>();
            collectReferences(conditional.getExpr(), mentioned, false);
            TreeReference self = ref.genericize();
            Map<String, String> references = new LinkedHashMap<>();
            for (TreeReference mention : mentioned) {
                TreeReference absolute;
                try {
                    absolute = mention.isAbsolute() ? mention : mention.anchor(ref);
                } catch (RuntimeException e) {
                    continue; // a reference the engine cannot place
                }
                if (absolute == null || absolute.getInstanceName() != null || absolute.genericize().equals(self)
                        || references.containsKey(absolute.getNameLast())) {
                    continue; // a secondary instance, the question itself, or a field already listed
                }
                List<String> values = held(absolute, ref);
                if (values == null) {
                    continue;
                }
                references.put(absolute.getNameLast(), String.join(" ", values));
            }
            unsatisfied.add(new UnsatisfiedConstraint(number, name, path,
                    form.expressions().unmetConstraint(ref.genericize().toString(false)), atEndOfForm,
                    Collections.unmodifiableMap(references)));
        }

        private void warn(String message) {
            warnings.add("submission " + number + ": " + message);
        }
    }

    // --- Engine types -----------------------------------------------------------------

    /** Evaluates {@code expression} at {@code ref} as the engine evaluates a calculate, and stores the result. */
    static void calculate(FormDef def, TreeElement node, TreeReference ref, String expression) {
        XPathExpression parsed;
        try {
            parsed = XPathParseTool.parseXPath(expression);
        } catch (XPathSyntaxException e) {
            throw new IllegalStateException("the expression does not parse: " + e.getMessage(), e);
        }
        EvaluationContext context = new EvaluationContext(def.getEvaluationContext(), ref);
        Object result = parsed.eval(def.getMainInstance(), context);
        def.setValue(IAnswerData.wrapData(result, node.getDataType()), ref, true);
    }

    /** The minimum time of a question, from its bind; NaN when it has none or it cannot be read. */
    static double minimumSeconds(FormEntryPrompt prompt) {
        TreeElement attribute = TreeElement.getAttribute(prompt.getBindAttributes(), FormLoader.CTOSIM_NS, MINIMUM_SECONDS);
        if (attribute == null) {
            return Double.NaN;
        }
        try {
            double value = Double.parseDouble(attribute.getAttributeValue());
            return Double.isFinite(value) ? value : Double.NaN;
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    /** A question as SurveyCTO lists it among speed violations: main[1]/member[2]/member_name. */
    static String violationPath(TreeReference ref) {
        StringBuilder path = new StringBuilder();
        for (int i = 1; i < ref.size(); i++) {
            if (i > 1) {
                path.append('/');
            }
            path.append(ref.getName(i));
            if (i < ref.size() - 1) {
                path.append('[').append(Math.max(ref.getMultiplicity(i), 0) + 1).append(']');
            }
        }
        return path.toString();
    }

    /** A reference as a path without positions: /data/member/age. */
    static String genericPath(TreeReference ref) {
        return ref.toString(false).replaceAll("\\[[^\\]]*\\]", "");
    }

    /** Whether two answers to a question of that kind are the same. */
    static boolean sameAnswer(QuestionKind kind, boolean ranking, String before, String text) {
        if (ranking) {
            return Ranking.values(before).equals(Ranking.values(text));
        }
        return kind == QuestionKind.SELECT_MULTIPLE
                ? Set.of(before.trim().split("\\s+")).equals(new java.util.HashSet<>(List.of(text.trim().split("\\s+"))))
                : same(kind, before, text);
    }

    private static boolean same(QuestionKind kind, String given, String a) {
        if (kind == QuestionKind.INTEGER || kind == QuestionKind.DECIMAL) {
            try {
                return Double.parseDouble(given) == Double.parseDouble(a);
            } catch (NumberFormatException e) {
                return given.equals(a);
            }
        }
        return given.equals(a);
    }

    /** The generator's kind for a question, or null when its control cannot be simulated. */
    static QuestionKind kind(FormEntryPrompt prompt) {
        return kind(prompt.getControlType(), prompt.getDataType());
    }

    static QuestionKind kind(int controlType, int dataType) {
        switch (controlType) {
            case Constants.CONTROL_SELECT_ONE:
                return QuestionKind.SELECT_ONE;
            case Constants.CONTROL_SELECT_MULTI:
                return QuestionKind.SELECT_MULTIPLE;
            case Constants.CONTROL_TRIGGER:
                return QuestionKind.ACKNOWLEDGE;
            case Constants.CONTROL_IMAGE_CHOOSE:
                return QuestionKind.IMAGE;
            case Constants.CONTROL_AUDIO_CAPTURE:
                return QuestionKind.AUDIO;
            case Constants.CONTROL_VIDEO_CAPTURE:
                return QuestionKind.VIDEO;
            case Constants.CONTROL_FILE_CAPTURE:
            case Constants.CONTROL_UPLOAD:
                return QuestionKind.FILE;
            case Constants.CONTROL_RANK:
            case Constants.CONTROL_OSM_CAPTURE:
                return null;
            default:
                break;
        }
        switch (dataType) {
            case Constants.DATATYPE_TEXT:
                return QuestionKind.TEXT;
            case Constants.DATATYPE_INTEGER:
            case Constants.DATATYPE_LONG:
                return QuestionKind.INTEGER;
            case Constants.DATATYPE_DECIMAL:
                return QuestionKind.DECIMAL;
            case Constants.DATATYPE_DATE:
                return QuestionKind.DATE;
            case Constants.DATATYPE_TIME:
                return QuestionKind.TIME;
            case Constants.DATATYPE_DATE_TIME:
                return QuestionKind.DATETIME;
            case Constants.DATATYPE_GEOPOINT:
                return QuestionKind.GEOPOINT;
            case Constants.DATATYPE_GEOTRACE:
                return QuestionKind.GEOTRACE;
            case Constants.DATATYPE_GEOSHAPE:
                return QuestionKind.GEOSHAPE;
            case Constants.DATATYPE_BARCODE:
                return QuestionKind.BARCODE;
            default:
                return null;
        }
    }

    /** The engine answer for the generator's text, or null when it cannot be converted. */
    static IAnswerData convert(FormEntryPrompt prompt, String text) {
        int control = prompt.getControlType();
        if (control == Constants.CONTROL_SELECT_ONE) {
            SelectChoice choice = offered(prompt, text);
            return choice == null ? null : new SelectOneData(choice.selection());
        }
        if (control == Constants.CONTROL_SELECT_MULTI) {
            List<Selection> selections = new ArrayList<>();
            for (String value : text.split(" ")) {
                if (value.isEmpty()) {
                    continue;
                }
                SelectChoice choice = offered(prompt, value);
                if (choice == null) {
                    return null;
                }
                selections.add(choice.selection());
            }
            return selections.isEmpty() ? null : new SelectMultiData(selections);
        }
        IAnswerData template = AnswerDataFactory.templateByDataType(prompt.getDataType());
        if (template == null) {
            return new StringData(text);
        }
        try {
            return template.cast(new UncastData(text));
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * The answer to a question whose choices were loaded by search(): the engine's own choice list
     * holds only the placeholder, so the chosen values are stored as they are.
     */
    static IAnswerData convertLoaded(QuestionKind kind, String text, List<String> choices) {
        List<Selection> selections = new ArrayList<>();
        for (String value : text.split(" ")) {
            if (value.isEmpty()) {
                continue;
            }
            if (!choices.contains(value)) {
                return null;
            }
            selections.add(new Selection(value));
        }
        if (selections.isEmpty() || kind == QuestionKind.SELECT_ONE && selections.size() > 1) {
            return null;
        }
        return kind == QuestionKind.SELECT_ONE ? new SelectOneData(selections.get(0)) : new SelectMultiData(selections);
    }

    private static SelectChoice offered(FormEntryPrompt prompt, String value) {
        List<SelectChoice> choices = prompt.getSelectChoices();
        if (choices != null) {
            for (SelectChoice choice : choices) {
                if (choice.getValue().equals(value)) {
                    return choice;
                }
            }
        }
        return null;
    }
}
