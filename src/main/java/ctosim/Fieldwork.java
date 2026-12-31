package ctosim;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import org.javarosa.core.model.Constants;
import org.javarosa.core.model.FormDef;
import org.javarosa.core.model.IFormElement;
import org.javarosa.core.model.QuestionDef;
import org.javarosa.core.model.instance.TreeElement;
import org.javarosa.core.model.instance.TreeReference;

/** Simulates all submissions as planned fieldwork. See specs/13-fieldwork-plan.md. */
public final class Fieldwork {

    /** Length of a working day, from the time of day of the configuration's start. */
    static final int WORK_MINUTES = 540;
    static final int FIRST_START_MINUTES = 60;
    static final int MIN_GAP_MINUTES = 10;
    static final int MAX_GAP_MINUTES = 40;
    /** Distance from the village within which interviews take place; a little under the spec's 1.5 km. */
    static final double VILLAGE_METRES = 1_450;
    /** Above this number of possible ids, distinct ids are drawn one by one instead of shuffling them all. */
    private static final long SHUFFLE_LIMIT = 1_000_000;

    private final SimulationConfig config;
    private final FormWalker walker;
    private final List<String> configWarnings;
    /** The id question, or null when the configuration names none or the form has no element of that name. */
    private final String idField;
    private final QuestionDef idQuestion;
    private final int idType;
    private List<Visit> visits = List.of();
    private List<String> warnings = List.of();
    private List<InjectedProblem> problems = List.of();
    /** The form's start, duration() and location fields, by generic path in document order (spec 14). */
    private final List<String> startPaths;
    private final List<String> durationPaths;
    private final List<String> locationPaths;
    /** The generic paths of the instance's elements, in document order. */
    private final List<String> instanceOrder;
    private final boolean hasLocation;

    public Fieldwork(LoadedForm form, SimulationConfig config) {
        this.config = java.util.Objects.requireNonNull(config, "config");
        this.walker = new FormWalker(java.util.Objects.requireNonNull(form, "form"), config);
        List<String> configured = new ArrayList<>(walker.configWarnings());
        FormDef def = form.newEntryController().getModel().getForm();
        Set<String> names = new HashSet<>();
        collectNames(def.getMainInstance().getRoot(), names);
        String name = config.id().orElse(null);
        if (name != null && !names.contains(name)) {
            configured.add("configuration: the survey id '" + name + "' does not name any element of form '"
                    + form.formId() + "'");
            name = null;
        }
        this.idField = name;
        this.idQuestion = name == null ? null : question(def, name);
        this.idType = idQuestion == null ? Constants.DATATYPE_NULL : dataType(def, idQuestion);
        this.definition = def;
        this.form = form;
        if (idAtQuestion()) {
            cascade(template);
            if (!template.levels.isEmpty() && !steered(template.levels.get(template.levels.size() - 1))) {
                template.levels.clear(); // a village fixed by the configuration: no place of the day
            }
        }
        VisitPlan plan = config.visits().orElse(null);
        boolean visitsOn = false;
        if (plan != null) { // spec 13, Amendment 5
            visitsOn = names.contains(plan.field());
            if (!visitsOn) {
                configured.add("configuration: visits: the availability question '" + plan.field()
                        + "' does not name any element of form '" + form.formId() + "'; no visit fails");
            }
            if (plan.number() != null && !names.contains(plan.number())) {
                configured.add("configuration: visits: the visit number question '" + plan.number()
                        + "' does not name any element of form '" + form.formId() + "'");
            }
        }
        this.visitsOn = visitsOn;
        if (config.villages().isPresent() && template.levels.isEmpty()) {
            configured.add("configuration: villages: the form has no village question (a select_one loaded by"
                    + " search() that filters the survey id's choices) whose answer the plan chooses; no village"
                    + " is located");
        }
        this.corrections = corrections(def, configured);
        Set<String> order = new LinkedHashSet<>();
        instancePaths(def.getMainInstance().getRoot(), order);
        this.instanceOrder = List.copyOf(order);
        this.startPaths = startPaths(form, order);
        this.durationPaths = durationPaths(form, order);
        this.locationPaths = locationPaths(def, order);
        this.hasLocation = !locationPaths.isEmpty();
        this.configWarnings = List.copyOf(configured);
    }

    private final FormDef definition;
    private final LoadedForm form;
    /** The questions corrected after the interview, without those the form does not allow (spec 13, Amendment 8). */
    private final List<Correction> corrections;
    /** Whether visits can fail: the configuration names an availability question the form holds. */
    private final boolean visitsOn;
    /** The number of possible survey ids, or -1 when the plan gives none (checked against the households). */
    private long idCount = -1;
    /** Each enumerator's village of the day when its first interview of that day is a revisit. */
    private double[][] villageOverride = new double[0][];
    private int[] villageOverrideDay = new int[0];
    /** The id's cascade, found once; each plan starts from a copy. */
    private final FormWalker.IdHistory template = new FormWalker.IdHistory();
    /** The village question's appearance and choices, set by {@link #cascade}. */
    private String villageAppearance;
    private String villagePath;
    private List<String> villageChoices = List.of();

    /** Whether the plan chooses the answers of the upper question {@code name} (spec 13, Amendment 3). */
    private boolean steered(String name) {
        FieldOverride override = config.field(name).orElse(null);
        if (override == null) {
            return true;
        }
        if (override.value().isPresent() || !override.texts().isEmpty() || override.expression().isPresent()) {
            return false;
        }
        for (OverrideRule rule : override.rules()) {
            String condition = rule.condition();
            if (condition.contains("/") || condition.contains("$") || condition.contains(".")) {
                continue; // depends on the answers: decided at each interview
            }
            try {
                Object value = org.javarosa.xpath.XPathParseTool.parseXPath(condition).eval(
                        definition.getMainInstance(), new org.javarosa.core.model.condition.EvaluationContext(
                                definition.getEvaluationContext(), definition.getMainInstance().getRoot().getRef()));
                if (org.javarosa.xpath.expr.XPathFuncExpr.toBoolean(
                        org.javarosa.xpath.expr.XPathFuncExpr.unpack(value))) {
                    return false;
                }
            } catch (Exception e) {
                // an expression that cannot be evaluated here does not disable the plan's choice
            }
        }
        return true;
    }

    /** Whether a trip can be seen: in location answers, or in located villages (spec 14, Amendment 4). */
    private boolean canTravel() {
        return hasLocation || config.villages().isPresent() && !template.levels.isEmpty();
    }

    public List<String> configWarnings() {
        return configWarnings;
    }

    public List<Submission> walkAll() {
        int n = config.submissions();
        int e = config.enumerators();
        int days = config.fieldworkDays();
        long quota = config.interviewsPerDay(); // spec 13, Amendment 1
        List<String> planWarnings = new ArrayList<>();
        boolean atQuestion = idAtQuestion();
        List<String> ids = atQuestion ? null : surveyIds(n, planWarnings);
        FormWalker.IdHistory history = atQuestion ? template.copy() : null;
        VillageMap villages = null;
        if (history != null && !history.levels.isEmpty() && config.villages().isPresent()) {
            villages = new VillageMap(villageAppearance, villageChoices, config.villages().get(), form.attachments());
        }
        if (history != null) {
            history.villages = villages;
        }
        boolean routed = history != null && !history.levels.isEmpty();
        String villageField = routed ? history.levels.get(history.levels.size() - 1) : null;
        @SuppressWarnings("unchecked")
        Map<String, String>[] place = new Map[e + 1]; // each enumerator's place of the day (spec 13, A4)
        int[] placeDay = new int[e + 1];
        Versions versions = versions(); // spec 14, Amendment 9
        Problems plan = config.problems().map(rates -> new Problems(rates, n, e, versions)).orElse(null);
        if (plan == null && versions.warning != null) {
            planWarnings.add(versions.warning);
        }

        LocalDateTime[] lastEnd = new LocalDateTime[e + 1];
        int[] day = new int[e + 1];
        long[] today = new long[e + 1];
        Submission[] last = new Submission[e + 1];
        Visit[] lastVisit = new Visit[e + 1];
        boolean[] dayOver = new boolean[e + 1]; // after an off-hours interview or a trip (spec 14)
        int lastDay = 0;
        List<Submission> submissions = new ArrayList<>(n);
        List<Visit> planned = new ArrayList<>(n);
        List<InjectedProblem> injected = new ArrayList<>();
        List<Integer> movedOutliers = new ArrayList<>(); // outlier targets whose outlier could not be placed yet
        Map<Integer, OpenForm> open = new HashMap<>(); // by enumerator: a form left open, waiting for its interview
        Map<Integer, Walked> correctable = new java.util.TreeMap<>(); // submissions with a correction due (spec 13, A8)
        Set<Integer> resentOriginals = new HashSet<>();
        Set<Integer> copies = new HashSet<>(); // resent copies, which take no place in the plan
        VisitPlan visitPlan = visitsOn ? config.visits().get() : null; // spec 13, Amendment 5
        @SuppressWarnings("unchecked")
        List<Household>[] waiting = new List[e + 1];
        for (int i = 1; i <= e; i++) {
            waiting[i] = new ArrayList<>();
        }
        int[] newHouseholdDay = new int[e + 1];
        java.util.Arrays.fill(newHouseholdDay, -1);
        boolean[] previousRevisit = new boolean[e + 1];
        villageOverride = new double[e + 1][];
        villageOverrideDay = new int[e + 1];
        int revisits = 0;
        for (int number = 1; number <= n; number++) {
            int enumerator = (number - 1) % e + 1;
            SplittableRandom minutes = new SplittableRandom(FormWalker.seed(config.seed(), number, 10));
            int first = minutes.nextInt(FIRST_START_MINUTES + 1);
            int gap = MIN_GAP_MINUTES + minutes.nextInt(MAX_GAP_MINUTES - MIN_GAP_MINUTES + 1);
            String problem = plan == null ? null : plan.problemOf(number);
            // a target finds a fresh household at its first visit, even when its problem falls back (spec 14, Amendment 10)
            boolean targeted = plan != null && plan.targets.containsKey(number);

            Integer original = null;
            if (RESENT.equals(problem) || REINTERVIEW.equals(problem)) {
                java.util.function.IntPredicate preferred = null;
                if (REINTERVIEW.equals(problem) && routed && place[enumerator] != null
                        && placeDay[enumerator] == day[enumerator] && sameDay(lastEnd[enumerator], gap,
                        dayOver[enumerator], today[enumerator], quota, day[enumerator])) {
                    String village = place[enumerator].get(villageField);
                    preferred = m -> submissions.get(m - 1) != null
                            && village.equals(value(submissions.get(m - 1).instanceXml(), villageField));
                }
                original = plan.original(number, problem, preferred, m -> planned.get(m - 1).found());
                if (original == null) {
                    problem = null;
                }
            }
            if (RESENT.equals(problem)) {
                Submission copy = resend(submissions.get(original - 1), planned.get(original - 1), number);
                copies.add(number);
                resentOriginals.add(original);
                submissions.add(copy);
                planned.add(planned.get(original - 1));
                injected.add(resentRecord(copy, planned.get(original - 1), submissions.get(original - 1)));
                continue;
            }
            String originalId = null;
            if (REINTERVIEW.equals(problem)) {
                originalId = idField == null ? null : value(submissions.get(original - 1).instanceXml(), idField);
                if (originalId == null) {
                    plan.warn(problem, "problems: reinterview: the original " + original + " of submission " + number
                            + " has no survey id '" + idField + "'; walked as an ordinary interview");
                    problem = null;
                }
            }

            LocalDateTime start = null;
            double[] point = null;
            double[] travelFrom = null;
            boolean ordinary = false;
            Household revisit = null;
            if (OFFHOURS.equals(problem) || OVERLAP.equals(problem) || TRAVEL.equals(problem)) {
                Submission previous = last[enumerator];
                String why = previous == null ? "its enumerator has no interview before it" : null;
                if (why == null && OFFHOURS.equals(problem)) {
                    LocalDateTime evening = dayStart(day[enumerator]).plusMinutes(WORK_MINUTES)
                            .plusMinutes(120 + new SplittableRandom(FormWalker.seed(config.seed(), number, 17)).nextInt(121));
                    LocalDateTime earliest = lastEnd[enumerator].plusMinutes(MIN_GAP_MINUTES);
                    LocalDateTime candidate = evening.isBefore(earliest) ? earliest : evening;
                    LocalDateTime nextWork = dayStart(day[enumerator] + 1);
                    if (!candidate.isBefore(nextWork) && !candidate.isAfter(nextWork.plusMinutes(WORK_MINUTES))) {
                        why = "it would start within the next day's working hours";
                    } else {
                        start = candidate;
                        point = household(number, village(enumerator, day[enumerator]));
                    }
                } else if (why == null && OVERLAP.equals(problem)) {
                    long length = java.time.Duration.between(previous.start(), previous.end()).getSeconds();
                    if (length < OVERLAP_SECONDS) {
                        why = "the previous interview lasts less than five minutes";
                    } else {
                        long offset = new SplittableRandom(FormWalker.seed(config.seed(), number, 18))
                                .nextLong(length - OVERLAP_SECONDS + 1);
                        start = previous.start().plusSeconds(offset);
                        point = household(number, village(enumerator, day[enumerator]));
                    }
                } else if (why == null && TRAVEL.equals(problem)) {
                    LocalDateTime candidate = lastEnd[enumerator].plusMinutes(gap);
                    if (candidate.isAfter(dayStart(day[enumerator]).plusMinutes(WORK_MINUTES))) {
                        why = "it would start after the end of work";
                    } else if (villages != null) { // through the villages (spec 14, Amendment 4)
                        travelFrom = villages.of(value(previous.instanceXml(), villageField));
                        if (travelFrom == null) {
                            why = "the previous interview's village is not located";
                        } else {
                            start = candidate;
                            point = household(number, village(enumerator, day[enumerator]));
                        }
                    } else {
                        point = farAway(number, lastVisit[enumerator], Math.max(20_000, 2_000.0 * gap));
                        if (point == null) {
                            why = "no point of the area is far enough from the previous interview";
                        } else {
                            start = candidate;
                        }
                    }
                }
                if (why != null) {
                    plan.warn(problem, "problems: " + problem + ": submission " + number + " was walked as an ordinary"
                            + " interview: " + why);
                    problem = null;
                }
            }
            OpenForm pending = open.get(enumerator);
            if (pending != null && pending.englobed() == number) { // done while a form is left open (spec 14, A3)
                LocalDateTime candidate = pending.pausedAt().plusMinutes(gap);
                if (!candidate.isAfter(dayStart(pending.day()).plusMinutes(WORK_MINUTES))) {
                    day[enumerator] = pending.day();
                    start = candidate;
                } else { // the form stays open overnight
                    int next = pending.day() + 1;
                    while (dayStart(next).plusMinutes(first).isBefore(pending.pausedAt().plusMinutes(MIN_GAP_MINUTES))) {
                        next++;
                    }
                    day[enumerator] = next;
                    today[enumerator] = 0;
                    start = dayStart(next).plusMinutes(first);
                }
                point = household(number, village(enumerator, day[enumerator]));
            }
            if (start == null) { // an ordinary visit (spec 13)
                if (lastEnd[enumerator] == null) {
                    day[enumerator] = 0;
                    start = dayStart(0).plusMinutes(first);
                } else {
                    LocalDateTime candidate = lastEnd[enumerator].plusMinutes(gap);
                    if (!dayOver[enumerator] && today[enumerator] < quota
                            && !candidate.isAfter(dayStart(day[enumerator]).plusMinutes(WORK_MINUTES))) {
                        start = candidate;
                    } else {
                        int next = day[enumerator] + 1;
                        LocalDateTime earliest = lastEnd[enumerator].plusMinutes(MIN_GAP_MINUTES);
                        while (dayStart(next).plusMinutes(first).isBefore(earliest)) {
                            next++; // an interview so long that it runs into the next day's work
                        }
                        day[enumerator] = next;
                        today[enumerator] = 0;
                        dayOver[enumerator] = false;
                        start = dayStart(next).plusMinutes(first);
                    }
                }
                ordinary = true;
                while (true) {
                    revisit = visitPlan != null && !targeted && newHouseholdDay[enumerator] != day[enumerator]
                            ? nextWaiting(waiting[enumerator], day[enumerator]) : null;
                    point = revisit != null ? revisit.point : household(number, village(enumerator, day[enumerator]));
                    if (today[enumerator] > 0 && lastVisit[enumerator] != null
                            && (revisit != null || previousRevisit[enumerator])) { // a trip (spec 13, Amendment 5)
                        long trip = tripMinutes(lastVisit[enumerator].latitude(), lastVisit[enumerator].longitude(), point);
                        LocalDateTime later = start.plusMinutes(trip);
                        if (later.isAfter(dayStart(day[enumerator]).plusMinutes(WORK_MINUTES))) {
                            int next = day[enumerator] + 1;
                            LocalDateTime earliest = lastEnd[enumerator].plusMinutes(MIN_GAP_MINUTES);
                            while (dayStart(next).plusMinutes(first).isBefore(earliest)) {
                                next++;
                            }
                            day[enumerator] = next;
                            today[enumerator] = 0;
                            dayOver[enumerator] = false;
                            start = dayStart(next).plusMinutes(first);
                            continue;
                        }
                        start = later;
                    }
                    break;
                }
                if (revisit != null) {
                    ordinary = false;
                    if (today[enumerator] == 0) { // the household's place is the village of the day
                        villageOverride[enumerator] = revisit.point;
                        villageOverrideDay[enumerator] = day[enumerator];
                    }
                }
            }

            String id = ids == null ? null : ids.get(revisit != null ? 0 : number - revisits - 1);
            Map<String, String> givenAnswers = Map.of();
            Household household = null;
            if (revisit != null) {
                id = revisit.id;
                givenAnswers = revisit.given;
                household = revisit;
            } else if (visitPlan != null) { // the first visit of a new household
                household = !targeted ? outcome(number, visitPlan) : new Household(1, 0);
            }
            if (REINTERVIEW.equals(problem)) {
                id = originalId;
                if (history != null) {
                    Map<String, String> uppers = new HashMap<>();
                    for (String upper : history.uppers.keySet()) {
                        String v = value(submissions.get(original - 1).instanceXml(), upper);
                        if (v != null) {
                            uppers.put(upper, v);
                        }
                    }
                    givenAnswers = uppers;
                }
            }
            double factor = 1;
            if (SHORT.equals(problem) || LONG.equals(problem)) {
                double u = new SplittableRandom(FormWalker.seed(config.seed(), number, 20)).nextDouble();
                factor = SHORT.equals(problem) ? 0.15 + 0.15 * u : 3 + 3 * u;
            }
            Set<String> faults = plan == null ? Set.of() : plan.faultsOf(enumerator);
            boolean fast = faults.contains(TOO_FAST);
            int attempt = household == null ? 1 : household.done + 1;
            boolean found = household == null || attempt > household.failures;
            Visit visit = new Visit(enumerator, start, point[0], point[1], id, attempt, found);
            FormWalker.IdHistory before = history == null ? null : history.copy();
            Map<String, String> given = givenAnswers;
            FormWalker.Injection injection = new FormWalker.Injection(factor * (fast ? FAST_FACTOR : 1),
                    TRAVEL.equals(problem), given);
            injection.violationFactor = fast ? FAST_VIOLATIONS : 1;
            injection.skipModules = faults.contains(SKIP_MODULES);
            injection.dontKnow = faults.contains(DONT_KNOW);
            injection.refuseAnswers = faults.contains(REFUSE);
            injection.other = faults.contains(OTHER);
            // a household found later never gets a final reason (spec 13, Amendment 6)
            injection.notFinal = household != null && household.failures < household.planned;
            injection.replay = revisit != null ? revisit.replay : null; // its identification (Amendment 7)
            if (faults.contains(FAKE_REFUSAL) && FormWalker.consents(config, number)) {
                double r = config.consent().get().rate();
                double p = r <= 0 ? 0 : Math.min(1, (1 - r) / r);
                injection.refuse = new SplittableRandom(FormWalker.seed(config.seed(), number, 28)).nextDouble() < p;
            }
            boolean firstOfDay = !routed || place[enumerator] == null || placeDay[enumerator] != day[enumerator];
            if (routed) {
                injection.route = new FormWalker.Route(firstOfDay ? null : place[enumerator], travelFrom,
                        travelFrom == null ? 0 : Math.max(20_000, 2_000.0 * gap));
            }
            if (villages != null && revisit == null) { // where the walk takes the enumerator decides when and where it starts
                FormWalker.Injection probe = injection.with(injection.timeFactor());
                Submission walked = walker.walk(number, visit, copy(before), probe);
                if (TRAVEL.equals(problem) && probe.route.noCandidate) {
                    plan.warn(problem, "problems: travel: submission " + number + " was walked as an ordinary"
                            + " interview: no located village is far enough from the previous interview's");
                    problem = null;
                    injection = new FormWalker.Injection(injection.timeFactor(), false, given);
                    copySettings(injection, probe);
                    injection.route = new FormWalker.Route(firstOfDay ? null : place[enumerator], null, 0);
                    probe = injection.with(injection.timeFactor());
                    walked = walker.walk(number, visit, copy(before), probe);
                }
                double[] from = firstOfDay ? null : villages.of(place[enumerator].get(villageField));
                double[] to = villages.of(value(walked.instanceXml(), villageField));
                if (ordinary && probe.route.moved && from != null && to != null) { // the time of a move
                    long travel = (long) Math.ceil(2 * distance(from[0], from[1], to[0], to[1]) / 1000);
                    LocalDateTime later = start.plusMinutes(travel);
                    if (!later.isAfter(dayStart(day[enumerator]).plusMinutes(WORK_MINUTES))) {
                        start = later;
                    } else { // too late: the first interview of the next day, in a new place
                        int next = day[enumerator] + 1;
                        LocalDateTime earliest = lastEnd[enumerator].plusMinutes(MIN_GAP_MINUTES);
                        while (dayStart(next).plusMinutes(first).isBefore(earliest)) {
                            next++;
                        }
                        day[enumerator] = next;
                        today[enumerator] = 0;
                        dayOver[enumerator] = false;
                        start = dayStart(next).plusMinutes(first);
                        firstOfDay = true;
                        Household waited = visitPlan != null && !targeted
                                ? nextWaiting(waiting[enumerator], day[enumerator]) : null;
                        if (waited != null) { // on its new day, the enumerator revisits first (spec 13, A5)
                            revisit = waited;
                            household = waited;
                            ordinary = false;
                            id = waited.id;
                            attempt = waited.done + 1;
                            found = attempt > waited.failures;
                            villageOverride[enumerator] = waited.point;
                            villageOverrideDay[enumerator] = day[enumerator];
                            injection = injection.withAnswers(waited.given);
                            injection.notFinal = waited.failures < waited.planned;
                            injection.replay = waited.replay;
                            injection.route = new FormWalker.Route(null, null, 0);
                            to = null;
                        } else {
                            injection.route = new FormWalker.Route(null, null, 0);
                            probe = injection.with(injection.timeFactor());
                            walked = walker.walk(number, new Visit(enumerator, start, point[0], point[1], id, attempt,
                                    found), copy(before), probe);
                            to = villages.of(value(walked.instanceXml(), villageField));
                        }
                    }
                }
                if (revisit != null) {
                    point = revisit.point;
                } else if (to != null) {
                    point = nearVillage(number, to);
                } else {
                    point = household(number, village(enumerator, day[enumerator]));
                }
                visit = new Visit(enumerator, start, point[0], point[1], id, attempt, found);
            }
            if (OUTLIER.equals(problem) || problem == null && !movedOutliers.isEmpty()) {
                String field = outlierField(number, visit, before, injection);
                if (field != null) {
                    injection.outlierField = field;
                    if (problem == null) { // an outlier moved here from an earlier target
                        movedOutliers.remove(0);
                        plan.reserve(number, OUTLIER);
                    }
                } else if (OUTLIER.equals(problem)) {
                    movedOutliers.add(number);
                }
            }
            if (LEFT_OPEN.equals(problem)) {
                Submission plain = walker.walk(number, visit, copy(before), injection.with(injection.timeFactor()));
                double f = 0.2 + 0.6 * new SplittableRandom(FormWalker.seed(config.seed(), number, 31)).nextDouble();
                injection.pauseAt = f * seconds(plain);
                FormWalker.Injection probe = injection.with(injection.timeFactor());
                walker.walk(number, visit, copy(before), probe);
                LocalDateTime pausedAt = probe.pausedAt != null ? probe.pausedAt : plain.end();
                int englobed = englobed(number, e, n, plan);
                if (englobed > 0) { // finished after that interview, below
                    open.put(enumerator, new OpenForm(number, visit, injection, before, pausedAt, day[enumerator],
                            englobed, factor, fast));
                    submissions.add(null);
                    planned.add(visit);
                    continue;
                }
                LocalDateTime resume = dayStart(day[enumerator] + 1).plusMinutes(new SplittableRandom(
                        FormWalker.seed(config.seed(), number, 32)).nextInt(FIRST_START_MINUTES + 1));
                injection.pauseLength = java.time.Duration.between(pausedAt, resume.isAfter(pausedAt) ? resume : pausedAt);
            }
            if (household != null && revisit == null) { // its identification, repeated at revisits (A7)
                injection.recorded = new java.util.LinkedHashMap<>();
            }
            Submission s = walker.walk(number, visit, history, injection);
            if (household != null && revisit == null) {
                household.replay = injection.recorded;
            }
            submissions.add(s);
            planned.add(visit);
            List<Correction> due = due(number);
            if (!due.isEmpty()) {
                correctable.put(number, new Walked(visit, injection, before, factor, fast, due));
            }
            if (routed && !TRAVEL.equals(problem) && !((REINTERVIEW.equals(problem) || revisit != null) && !firstOfDay)) {
                Map<String, String> answers = new java.util.LinkedHashMap<>();
                for (String level : history.levels) {
                    String answer = value(s.instanceXml(), level);
                    if (answer == null) {
                        answers = null;
                        break;
                    }
                    answers.put(level, answer);
                }
                place[enumerator] = answers;
                placeDay[enumerator] = day[enumerator];
            }

            if (REINTERVIEW.equals(problem)) {
                if (originalId.equals(value(s.instanceXml(), idField))) {
                    injected.add(record(s, visit, problem, idField, originalId, "",
                            key(submissions.get(original - 1))));
                } else {
                    plan.warn(problem, "problems: reinterview: submission " + number + " does not accept the survey id '"
                            + originalId + "' of submission " + original + "; it carries no problem");
                }
            } else if (factor != 1) {
                FormWalker.Injection without = injection.with(fast ? FAST_FACTOR : 1);
                Submission clean = walker.walk(number, visit, copy(before), without);
                injected.addAll(durationRecords(s, clean, visit, problem));
            } else if (OFFHOURS.equals(problem)) {
                injected.addAll(startRecords(s, visit, problem, ""));
            } else if (OVERLAP.equals(problem)) {
                injected.addAll(startRecords(s, visit, problem, key(last[enumerator])));
            } else if (TRAVEL.equals(problem)) {
                injected.addAll(travelRecords(s, visit, key(last[enumerator]), travelFrom == null ? null
                        : new String[] {villagePath, value(last[enumerator].instanceXml(), villageField)}));
            } else if (LEFT_OPEN.equals(problem)) {
                injected.addAll(startRecords(s, visit, problem, ""));
            }
            injected.addAll(answerRecords(number, s, visit, injection, before, factor, fast));

            if (OVERLAP.equals(problem)) {
                lastEnd[enumerator] = s.end().isAfter(lastEnd[enumerator]) ? s.end() : lastEnd[enumerator];
            } else {
                lastEnd[enumerator] = s.end();
            }
            if (OFFHOURS.equals(problem) || TRAVEL.equals(problem)) {
                dayOver[enumerator] = true;
            }
            if (LEFT_OPEN.equals(problem)) { // finished the next morning
                day[enumerator]++;
                today[enumerator] = 0;
            }
            last[enumerator] = s;
            lastVisit[enumerator] = visit;
            today[enumerator]++;
            if (household != null) { // the household's visits (spec 13, Amendment 5)
                if (revisit == null) {
                    household.point = new double[] {visit.latitude(), visit.longitude()};
                    // the plan's id, or the id given at the question; none otherwise (a text id without a pool)
                    household.id = visit.id() != null ? visit.id()
                            : history != null && idField != null ? value(s.instanceXml(), idField) : null;
                    if (history != null) {
                        Map<String, String> uppers = new HashMap<>();
                        for (String upper : history.uppers.keySet()) {
                            String v = value(s.instanceXml(), upper);
                            if (v != null) {
                                uppers.put(upper, v);
                            }
                        }
                        household.given = uppers;
                    }
                    if (!targeted) {
                        newHouseholdDay[enumerator] = day[enumerator];
                    }
                } else {
                    revisits++;
                    waiting[enumerator].remove(household);
                }
                household.done++;
                household.lastNumber = number;
                household.lastDay = day[enumerator];
                // an unreached household given a final reason is not visited again (spec 13, Amendment 6)
                boolean ended = !found && household.failures == household.planned
                        && visitPlan.finalValues().contains(value(s.instanceXml(), visitPlan.field()));
                if (!found && !ended && household.done < household.planned) {
                    waiting[enumerator].add(household);
                }
            }
            previousRevisit[enumerator] = revisit != null;
            OpenForm form = open.get(enumerator);
            if (form != null && form.englobed() == number) { // the form left open is finished now
                open.remove(enumerator);
                LocalDateTime resume = s.end().plusMinutes(MIN_GAP_MINUTES + new SplittableRandom(FormWalker.seed(
                        config.seed(), form.number(), 32)).nextInt(MAX_GAP_MINUTES - MIN_GAP_MINUTES + 1));
                form.injection().pauseLength = java.time.Duration.between(form.pausedAt(), resume);
                Submission a = walker.walk(form.number(), form.visit(), history, form.injection());
                submissions.set(form.number() - 1, a);
                injected.addAll(startRecords(a, form.visit(), LEFT_OPEN, key(s)));
                injected.addAll(answerRecords(form.number(), a, form.visit(), form.injection(), form.before(),
                        form.factor(), form.fast()));
                lastEnd[enumerator] = a.end();
                last[enumerator] = a;
                lastVisit[enumerator] = form.visit();
                today[enumerator]++;
            }
            lastDay = Math.max(lastDay, day[enumerator]);
        }
        if (idCount >= 0 && idCount < n - revisits) {
            planWarnings.add(0, "fieldwork: the survey id '" + idField + "' has only " + idCount + " possible values for "
                    + (n - revisits) + " households; some ids are used twice");
        }
        if (lastDay + 1 > days) {
            planWarnings.add(0, "fieldwork: the interviews took " + (lastDay + 1) + " days, more than fieldworkDays ("
                    + days + "); the enumerators could not do them in time");
        }
        if (history != null && history.reused > 0) {
            planWarnings.add("fieldwork: " + history.reused + " submissions got a survey id '" + idField
                    + "' that an earlier submission had received; the offered choices ran out");
        }
        if (plan != null) {
            for (int from : movedOutliers) {
                plan.warn(OUTLIER, "problems: outlier: the outlier drawn for submission " + from + " found no question"
                        + " whose constraint accepts it, there or in a later submission; it was not injected");
            }
            plan.smallSamples(planned, copies);
            planWarnings.addAll(plan.warnings());
        }
        if (villages != null) {
            planWarnings.addAll(villages.warnings());
        }
        int stillWaiting = 0;
        for (int i = 1; i <= e; i++) {
            stillWaiting += waiting[i].size();
        }
        if (stillWaiting > 0) {
            planWarnings.add("fieldwork: " + stillWaiting + " households were still waiting for a revisit when the"
                    + " simulation ended");
        }
        correctable.keySet().removeAll(resentOriginals);
        for (InjectedProblem p : injected) {
            if (!FAULT_RECORDS.contains(p.problem())) {
                correctable.remove(p.submission());
            }
        }
        reopen(correctable, submissions, planned, copies, injected, planWarnings);
        if (versions.previous != null) {
            for (int i = 0; i < submissions.size(); i++) {
                Submission s = submissions.get(i);
                Visit visit = planned.get(i);
                boolean after = !s.start().toLocalDate().isBefore(versions.date);
                boolean outdated = after && plan != null && plan.faultsOf(visit.enumerator()).contains(OUTDATED_VERSION);
                String version = after && !outdated ? versions.current : versions.previous;
                submissions.set(i, withVersion(s, version));
                if (outdated && !copies.contains(s.number())) {
                    injected.add(record(submissions.get(i), visit, OUTDATED_VERSION, "formdef_version",
                            versions.previous, versions.current, ""));
                }
            }
        }
        this.visits = Collections.unmodifiableList(planned);
        this.warnings = List.copyOf(planWarnings);
        injected.sort(java.util.Comparator.comparingInt(InjectedProblem::submission)
                .thenComparingInt(p -> RECORD_ORDER.indexOf(p.problem()))); // stable within a problem
        this.problems = List.copyOf(injected);
        return Collections.unmodifiableList(submissions);
    }

    // --- Answers corrected after the interview (spec 13, Amendment 8) -------------------

    /** What it takes to walk a submission of the plan again. */
    private record Walked(Visit visit, FormWalker.Injection injection, FormWalker.IdHistory before, double factor,
                          boolean fast, List<Correction> due) { }

    /** The configuration's corrections of questions the form lets correct; the others get a warning. */
    private List<Correction> corrections(FormDef def, List<String> configured) {
        List<Correction> kept = new ArrayList<>();
        for (Correction correction : config.corrections()) {
            String field = correction.field();
            String why = null;
            if (form.expressions().undisplayed(field) && !correctable(def, def, field)) {
                continue; // never displayed: what the configuration says of it has no effect (spec 07, Amendment 26)
            }
            if (!correctable(def, def, field)) {
                why = "names no question whose answer can be corrected in form '" + form.formId() + "'";
            } else if (field.equals(idField)) {
                why = "is the survey id";
            } else if (idAtQuestion() && template.uppers.containsKey(field)) {
                why = "is a question that the survey id depends on";
            } else if (config.consent().isPresent() && config.consent().get().fields().contains(field)) {
                why = "is a consent question";
            } else if (config.visits().isPresent() && (field.equals(config.visits().get().field())
                    || field.equals(config.visits().get().number()))) {
                why = "is the availability or the visit number question";
            } else if (!correction.instance().isEmpty()) {
                int repeats = repeatsAround(def, field, 0);
                if (repeats != correction.instance().size()) {
                    why = "is in " + repeats + " repeats, but \"instance\" gives " + correction.instance().size()
                            + " positions";
                }
            }
            if (why == null) {
                kept.add(correction);
            } else {
                configured.add("configuration: corrections: '" + field + "' " + why + "; it is not corrected");
            }
        }
        return List.copyOf(kept);
    }

    /** Whether a question of that name can be answered again: neither read-only, computed nor a media file. */
    static boolean correctable(FormDef def, IFormElement element, String name) {
        if (element instanceof QuestionDef q && q.getBind() != null
                && name.equals(((TreeReference) q.getBind().getReference()).getNameLast())) {
            switch (q.getControlType()) {
                case Constants.CONTROL_IMAGE_CHOOSE, Constants.CONTROL_AUDIO_CAPTURE, Constants.CONTROL_VIDEO_CAPTURE,
                        Constants.CONTROL_FILE_CAPTURE, Constants.CONTROL_UPLOAD, Constants.CONTROL_RANK,
                        Constants.CONTROL_OSM_CAPTURE:
                    return false;
                default:
                    break;
            }
            TreeElement node = def.getMainInstance().getTemplatePath(
                    ((TreeReference) q.getBind().getReference()).genericize());
            return node != null && node.isEnabled()
                    && node.getBindAttributeValue(FormLoader.CTOSIM_NS, FormLoader.CALCULATE_HERE) == null;
        }
        if (element.getChildren() != null) {
            for (IFormElement child : element.getChildren()) {
                if (correctable(def, child, name)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** The number of repeats around the question of that name, or -1 when there is none. */
    private static int repeatsAround(IFormElement element, String name, int depth) {
        if (element instanceof QuestionDef q && q.getBind() != null
                && name.equals(((TreeReference) q.getBind().getReference()).getNameLast())) {
            return depth;
        }
        int inside = element instanceof org.javarosa.core.model.GroupDef g && g.getRepeat() ? depth + 1 : depth;
        if (element.getChildren() != null) {
            for (IFormElement child : element.getChildren()) {
                int found = repeatsAround(child, name, inside);
                if (found >= 0) {
                    return found;
                }
            }
        }
        return -1;
    }

    /** The corrections drawn for a submission. */
    private List<Correction> due(int number) {
        List<Correction> due = new ArrayList<>();
        for (Correction correction : corrections) {
            if (new SplittableRandom(FormWalker.correctionSeed(config.seed(), number, correction.field(), 50))
                    .nextDouble() < correction.rate()) {
                due.add(correction);
            }
        }
        return due;
    }

    /** A form opened again: the walk that did it and what it gave. */
    private record Reopened(Submission submission, FormWalker.Injection injection) { }

    private Reopened reopen(int number, Walked walked, java.time.Duration delay, int seconds) {
        FormWalker.Injection injection = walked.injection().with(walked.injection().timeFactor());
        injection.reopening = new FormWalker.Reopening(walked.due(), delay, seconds);
        return new Reopened(walker.walk(number, walked.visit(), copy(walked.before()), injection), injection);
    }

    /**
     * Opens the drawn forms again on the day they were finalised: right away when nothing else is under
     * way, otherwise in the evening, one after the other.
     */
    private void reopen(Map<Integer, Walked> correctable, List<Submission> submissions, List<Visit> planned,
                        Set<Integer> copies, List<InjectedProblem> injected, List<String> planWarnings) {
        if (correctable.isEmpty()) {
            return;
        }
        Map<Integer, List<Submission>> byEnumerator = new HashMap<>();
        for (int i = 0; i < submissions.size(); i++) {
            if (!copies.contains(i + 1)) {
                byEnumerator.computeIfAbsent(planned.get(i).enumerator(), k -> new ArrayList<>()).add(submissions.get(i));
            }
        }
        Map<String, LocalDateTime> busyUntil = new HashMap<>(); // by enumerator and day: the last form opened again
        List<Integer> evening = new ArrayList<>();
        Map<Integer, Reopened> done = new java.util.TreeMap<>();
        Map<String, Set<Integer>> unmatched = new HashMap<>(); // submissions without the instance or condition, by question
        for (Map.Entry<Integer, Walked> entry : correctable.entrySet()) {
            int number = entry.getKey();
            Walked walked = entry.getValue();
            Submission first = submissions.get(number - 1);
            SplittableRandom random = moments(number);
            if (!random.nextBoolean()) {
                evening.add(number);
                continue;
            }
            Reopened now = reopen(number, walked, java.time.Duration.ofMinutes(1 + random.nextInt(5)), openingSeconds(number));
            for (String field : now.injection().unmatched) {
                unmatched.computeIfAbsent(field, k -> new HashSet<>()).add(number);
            }
            LocalDateTime end = now.submission().end();
            boolean free = end.toLocalDate().equals(first.end().toLocalDate());
            for (Submission other : byEnumerator.get(walked.visit().enumerator())) {
                free &= other.number() == number || !other.start().isBefore(end) || !other.end().isAfter(first.end());
            }
            if (!now.injection().reopened) {
                done.put(number, now);
            } else if (free) {
                done.put(number, now);
                busyUntil.merge(day(walked, first), end, (a, b) -> a.isAfter(b) ? a : b);
            } else {
                evening.add(number);
            }
        }
        Set<String> begun = new HashSet<>();
        int late = 0;
        for (int number : evening) {
            Walked walked = correctable.get(number);
            Submission first = submissions.get(number - 1);
            String day = day(walked, first);
            SplittableRandom random = new SplittableRandom(FormWalker.seed(config.seed(), number, 54));
            int wait = 5 + random.nextInt(56);
            int next = 1 + random.nextInt(5);
            LocalDateTime busy = busyUntil.get(day);
            LocalDateTime at;
            if (begun.contains(day)) {
                at = busy.plusMinutes(next);
            } else {
                LocalDateTime latest = first.end();
                for (Submission other : byEnumerator.get(walked.visit().enumerator())) {
                    if (other.end().toLocalDate().equals(first.end().toLocalDate()) && other.end().isAfter(latest)) {
                        latest = other.end();
                    }
                }
                at = latest.plusMinutes(wait);
                if (busy != null && !at.isAfter(busy)) { // the last form of the day was opened again at once
                    long minutes = java.time.Duration.between(latest, busy).toMinutes() + 1;
                    at = latest.plusMinutes(minutes);
                }
            }
            Reopened then = reopen(number, walked, java.time.Duration.between(first.end(), at), openingSeconds(number));
            for (String field : then.injection().unmatched) {
                unmatched.computeIfAbsent(field, k -> new HashSet<>()).add(number);
            }
            if (!then.injection().reopened) {
                done.put(number, then);
            } else if (then.submission().end().toLocalDate().equals(first.end().toLocalDate())) {
                done.put(number, then);
                begun.add(day);
                busyUntil.put(day, then.submission().end());
            } else {
                late++;
            }
        }
        for (Map.Entry<Integer, Reopened> entry : done.entrySet()) {
            int number = entry.getKey();
            Reopened reopened = entry.getValue();
            Walked walked = correctable.get(number);
            submissions.set(number - 1, reopened.submission());
            if (reopened.injection().reopened && injected.removeIf(p -> p.submission() == number)) {
                injected.addAll(answerRecords(number, reopened.submission(), walked.visit(), reopened.injection(),
                        walked.before(), walked.factor(), walked.fast()));
            }
        }
        for (Correction correction : corrections) { // spec 13, Amendment 9
            int number = unmatched.getOrDefault(correction.field(), Set.of()).size();
            if (number > 0) {
                planWarnings.add("fieldwork: corrections: '" + correction.field() + "' was not corrected in " + number
                        + " of the submissions drawn: " + (correction.condition() == null ? "no answer at the instance named"
                        : correction.instance().isEmpty() ? "no answer met the condition"
                        : "no answer at the instance named met the condition"));
            }
        }
        if (late > 0) {
            planWarnings.add("fieldwork: " + late + " submissions with an answer to correct were not opened again:"
                    + " they could not be finalised again on the same day");
        }
    }

    private SplittableRandom moments(int number) {
        return new SplittableRandom(FormWalker.seed(config.seed(), number, 53));
    }

    /** The time to open a form again and find the question. */
    private int openingSeconds(int number) {
        return 30 + new SplittableRandom(FormWalker.seed(config.seed(), number, 55)).nextInt(151);
    }

    private static String day(Walked walked, Submission first) {
        return walked.visit().enumerator() + " " + first.end().toLocalDate();
    }

    public List<Visit> visits() {
        return visits;
    }

    public List<String> warnings() {
        return warnings;
    }

    /** The problems injected by the last {@code walkAll()}. See specs/14-injected-problems.md. */
    public List<InjectedProblem> problems() {
        return problems;
    }


    // --- When and where -------------------------------------------------------------

    private LocalDateTime dayStart(int day) {
        return config.start().plusDays(day);
    }

    /** The village of an enumerator on a day: uniform in the area, or in spec 05's rectangle. */
    private double[] village(int enumerator, int day) {
        if (enumerator < villageOverride.length && villageOverride[enumerator] != null
                && villageOverrideDay[enumerator] == day) {
            return villageOverride[enumerator];
        }
        SplittableRandom random = new SplittableRandom(FormWalker.seed(config.seed(), (long) enumerator << 32 | day, 11));
        Area area = area();
        return new double[] {
            area.minLatitude() + random.nextDouble() * (area.maxLatitude() - area.minLatitude()),
            area.minLongitude() + random.nextDouble() * (area.maxLongitude() - area.minLongitude())};
    }

    /** A household of the plan and its visits (spec 13, Amendment 5). */
    private static final class Household {
        /** Visits planned, and how many of them fail before the household is found. */
        final int planned;
        final int failures;
        int done;
        int lastNumber;
        int lastDay;
        double[] point;
        String id;
        Map<String, String> given = Map.of();
        /** The first visit's answers before the availability question, by path (spec 13, Amendment 7). */
        Map<String, String> replay = Map.of();

        Household(int planned, int failures) {
            this.planned = planned;
            this.failures = failures;
        }
    }

    /** A new household's outcome, drawn from the seed and its first visit's number. */
    private Household outcome(int number, VisitPlan plan) {
        SplittableRandom random = new SplittableRandom(FormWalker.seed(config.seed(), number, 41));
        double u = random.nextDouble();
        if (u < plan.unreachedRate()) {
            return new Household(plan.maxVisits(), plan.maxVisits());
        }
        if (u < plan.unreachedRate() + plan.revisitRate()) {
            int k = 1 + random.nextInt(plan.maxVisits() - 1);
            return new Household(k + 1, k);
        }
        return new Household(1, 0);
    }

    /** The household waiting longest from a day before {@code day}, or null. */
    private static Household nextWaiting(List<Household> waiting, int day) {
        Household next = null;
        for (Household h : waiting) {
            if (h.lastDay < day && (next == null || h.lastNumber < next.lastNumber)) {
                next = h;
            }
        }
        return next;
    }

    /** Two minutes per kilometre, rounded up, when the two points are more than 3 km apart; 0 otherwise. */
    private static long tripMinutes(double lat, double lon, double[] to) {
        double metres = distance(lat, lon, to[0], to[1]);
        return metres > 3_000 ? (long) Math.ceil(2 * metres / 1000) : 0;
    }

    /** A point within {@link #VILLAGE_METRES} of the village and within the area. */
    private double[] household(int number, double[] village) {
        SplittableRandom random = new SplittableRandom(FormWalker.seed(config.seed(), number, 12));
        double distance = VILLAGE_METRES * Math.sqrt(random.nextDouble());
        double bearing = random.nextDouble() * 2 * Math.PI;
        double dLat = Math.toDegrees(distance * Math.cos(bearing) / FormWalker.EARTH_RADIUS_METRES);
        double cos = Math.max(Math.cos(Math.toRadians(village[0])), 1e-6);
        double dLon = Math.toDegrees(distance * Math.sin(bearing) / FormWalker.EARTH_RADIUS_METRES) / cos;
        Area area = area();
        // Moving a coordinate into the area brings the point closer to the village, which is inside it.
        double lat = clamp(village[0] + dLat, area.minLatitude(), area.maxLatitude());
        double lon = clamp(village[1] + dLon, area.minLongitude(), area.maxLongitude());
        return new double[] {lat, lon};
    }

    /** Whether an enumerator's next ordinary interview is on the same day as its previous one (spec 13, "When"). */
    private boolean sameDay(LocalDateTime lastEnd, int gap, boolean dayOver, long today, long quota, int day) {
        return lastEnd != null && !dayOver && today < quota
                && !lastEnd.plusMinutes(gap).isAfter(dayStart(day).plusMinutes(WORK_MINUTES));
    }

    /** A point within {@link #VILLAGE_METRES} of a located village's coordinates (spec 13, Amendment 4). */
    private double[] nearVillage(int number, double[] village) {
        SplittableRandom random = new SplittableRandom(FormWalker.seed(config.seed(), number, 12));
        double distance = VILLAGE_METRES * Math.sqrt(random.nextDouble());
        double bearing = random.nextDouble() * 2 * Math.PI;
        double dLat = Math.toDegrees(distance * Math.cos(bearing) / FormWalker.EARTH_RADIUS_METRES);
        double cos = Math.max(Math.cos(Math.toRadians(village[0])), 1e-6);
        double dLon = Math.toDegrees(distance * Math.sin(bearing) / FormWalker.EARTH_RADIUS_METRES) / cos;
        double lat = clamp(village[0] + dLat, -90, 90);
        double lon = village[1] + dLon;
        lon = ((lon + 180) % 360 + 360) % 360 - 180;
        return new double[] {lat, lon};
    }

    /** Copies the fault settings of {@code from} to {@code to}. */
    private static void copySettings(FormWalker.Injection to, FormWalker.Injection from) {
        to.violationFactor = from.violationFactor;
        to.skipModules = from.skipModules;
        to.dontKnow = from.dontKnow;
        to.refuse = from.refuse;
    }

    private Area area() {
        return config.area().orElse(new Area(-1, 1, -1, 1));
    }

    private static double clamp(double x, double min, double max) {
        return Math.max(min, Math.min(max, x));
    }

    // --- Survey ids -----------------------------------------------------------------

    /** The id of each submission, in number order; null when there is no id question or no possible value. */
    private List<String> surveyIds(int n, List<String> planWarnings) {
        idCount = -1;
        if (idField == null) {
            return null;
        }
        List<String> values = possibleValues();
        long count = values == null ? integerCount() : values.size();
        if (count == 0) {
            planWarnings.add("fieldwork: the survey id '" + idField + "' has no possible values; its answers are"
                    + " drawn as usual and may repeat");
            return null;
        }
        SplittableRandom random = new SplittableRandom(FormWalker.seed(config.seed(), 0, 13));
        List<String> order;
        if (values != null) {
            order = shuffled(values, random);
        } else if (count <= SHUFFLE_LIMIT) {
            List<String> all = new ArrayList<>((int) count);
            for (long k = integerMin(); k <= integerMax(); k++) {
                all.add(Long.toString(k));
            }
            order = shuffled(all, random);
        } else {
            Set<Long> seen = new HashSet<>();
            order = new ArrayList<>(n);
            while (order.size() < n) {
                long k = integerMin() + random.nextLong(count);
                if (seen.add(k)) {
                    order.add(Long.toString(k));
                }
            }
        }
        idCount = count; // compared with the number of households after the plan (spec 13, Amendment 5)
        List<String> ids = new ArrayList<>(n);
        for (int k = 0; k < n; k++) {
            ids.add(order.get(k % order.size()));
        }
        return ids;
    }

    /**
     * True when the id is a select_one loaded by search() whose filter depends on the answers, and
     * its override has no value or texts: it is then given at the question (spec 13, Amendment 2).
     */
    private boolean idAtQuestion() {
        if (idQuestion == null || idQuestion.getControlType() != Constants.CONTROL_SELECT_ONE) {
            return false;
        }
        FieldOverride override = config.field(idField).orElse(null);
        if (override != null && (override.value().isPresent() || !override.texts().isEmpty())) {
            return false;
        }
        String appearance = idQuestion.getAppearanceAttr();
        List<String> args = appearance == null ? null : SearchChoices.searchArguments(appearance);
        if (args == null) {
            return false;
        }
        return (args.size() >= 4 && !isLiteral(args.get(3))) || (args.size() >= 6 && !isLiteral(args.get(5)));
    }

    /** Finds the upper questions of the id's cascade (spec 13, Amendment 3). */
    private void cascade(FormWalker.IdHistory history) {
        QuestionDef below = idQuestion;
        Set<String> seen = new HashSet<>();
        while (below != null) {
            String belowName = ((TreeReference) below.getBind().getReference()).getNameLast();
            if (!seen.add(belowName)) {
                return; // a cycle
            }
            List<String> args = SearchChoices.searchArguments(below.getAppearanceAttr() == null ? "" : below.getAppearanceAttr());
            if (args == null) {
                return;
            }
            QuestionDef upper = null;
            String reference = null;
            for (int position : new int[] {3, 5}) {
                if (args.size() > position && upper == null) {
                    upper = searchSelect(args.get(position), below);
                    reference = args.get(position);
                }
            }
            if (upper == null) {
                return;
            }
            String upperName = ((TreeReference) upper.getBind().getReference()).getNameLast();
            if (history.levels.contains(upperName)) {
                return;
            }
            if (history.levels.isEmpty()) {
                villagePath = ((TreeReference) upper.getBind().getReference()).genericize().toString(false);
                villageAppearance = upper.getAppearanceAttr();
                villageChoices = SurveyCtoExporter.choiceValues(definition, upper);
            }
            history.levels.add(0, upperName);
            history.uppers.put(upperName, new FormWalker.Upper(belowName, below == idQuestion, below.getAppearanceAttr(),
                    SurveyCtoExporter.choiceValues(definition, below), reference));
            below = upper;
        }
    }

    /** The select_one loaded by search() that {@code arg} names by a single reference, or null. */
    private QuestionDef searchSelect(String arg, QuestionDef context) {
        org.javarosa.xpath.expr.XPathExpression parsed;
        try {
            parsed = org.javarosa.xpath.XPathParseTool.parseXPath(arg);
        } catch (org.javarosa.xpath.parser.XPathSyntaxException e) {
            return null;
        }
        if (!(parsed instanceof org.javarosa.xpath.expr.XPathPathExpr path)
                || path.init_context == org.javarosa.xpath.expr.XPathPathExpr.INIT_CONTEXT_EXPR) {
            return null;
        }
        TreeReference ref;
        try {
            ref = path.getReference();
            if (!ref.isAbsolute()) {
                ref = ref.anchor((TreeReference) context.getBind().getReference());
            }
        } catch (RuntimeException e) {
            return null;
        }
        if (ref == null) {
            return null;
        }
        String generic = ref.genericize().toString(false);
        QuestionDef found = questionAt(definition, generic);
        if (found == null || found.getControlType() != Constants.CONTROL_SELECT_ONE || found.getAppearanceAttr() == null
                || SearchChoices.searchArguments(found.getAppearanceAttr()) == null) {
            return null;
        }
        return found;
    }

    private static QuestionDef questionAt(IFormElement element, String generic) {
        if (element instanceof QuestionDef q && q.getBind() != null
                && generic.equals(((TreeReference) q.getBind().getReference()).genericize().toString(false))) {
            return q;
        }
        if (element.getChildren() != null) {
            for (IFormElement child : element.getChildren()) {
                QuestionDef found = questionAt(child, generic);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static boolean isLiteral(String arg) {
        String a = arg.strip();
        return a.length() >= 2 && (a.charAt(0) == '\'' || a.charAt(0) == '"') && a.charAt(a.length() - 1) == a.charAt(0)
                && a.indexOf(a.charAt(0), 1) == a.length() - 1;
    }

    private static List<String> shuffled(List<String> values, SplittableRandom random) {
        List<String> order = new ArrayList<>(values);
        for (int i = order.size() - 1; i > 0; i--) {
            Collections.swap(order, i, random.nextInt(i + 1));
        }
        return order;
    }

    /**
     * The id's possible values when they are listed (value, texts, choices), in their order and
     * without repeats; null when they are the whole numbers of a range (see {@link #integerMin()}).
     */
    private List<String> possibleValues() {
        FieldOverride override = config.field(idField).orElse(null);
        if (override != null && override.value().isPresent()) {
            return distinct(List.of(override.value().get()));
        }
        if (override != null && !override.texts().isEmpty()) {
            return distinct(override.texts());
        }
        boolean integer = idType == Constants.DATATYPE_INTEGER || idType == Constants.DATATYPE_LONG;
        boolean select = idQuestion != null && idQuestion.getControlType() == Constants.CONTROL_SELECT_ONE;
        List<String> searched = select ? searchChoices() : null;
        if (searched != null) { // a range does not count for a search() list (spec 13, Amendment 1)
            searched.removeAll(config.specialValues());
            return distinct(searched);
        }
        if (integer && override != null && override.range().orElse(null) instanceof NumericRange) {
            return null;
        }
        if (select) {
            List<String> choices = new ArrayList<>(SurveyCtoExporter.choiceValues(definition, idQuestion));
            choices.removeAll(config.specialValues());
            return distinct(choices);
        }
        if (integer) {
            return null;
        }
        return List.of();
    }

    /**
     * The choices the id question offers when the form is opened, when they are loaded by search():
     * the file's and the static ones; null when the question has no search() appearance.
     */
    private List<String> searchChoices() {
        String appearance = idQuestion.getAppearanceAttr();
        if (appearance == null) {
            return null;
        }
        FormDef opened = form.newEntryController().getModel().getForm();
        TreeReference ref = (TreeReference) idQuestion.getBind().getReference();
        List<String> formChoices = SurveyCtoExporter.choiceValues(opened, idQuestion);
        SearchChoices.Result result = SearchChoices.load(appearance, formChoices, expression -> {
            try {
                Object value = org.javarosa.xpath.XPathParseTool.parseXPath(expression).eval(opened.getMainInstance(),
                        new org.javarosa.core.model.condition.EvaluationContext(opened.getEvaluationContext(), ref));
                return org.javarosa.xpath.expr.XPathFuncExpr.toString(org.javarosa.xpath.expr.XPathFuncExpr.unpack(value));
            } catch (org.javarosa.xpath.parser.XPathSyntaxException e) {
                throw new IllegalArgumentException("'" + expression + "' does not parse", e);
            }
        }, form.attachments());
        return result == null ? null : new ArrayList<>(result.choices());
    }

    private NumericRange integerRange() {
        FieldOverride override = config.field(idField).orElse(null);
        if (override != null && override.range().orElse(null) instanceof NumericRange r) {
            return r;
        }
        return config.integerRange();
    }

    private long integerMin() {
        return (long) Math.ceil(integerRange().min());
    }

    private long integerMax() {
        return (long) Math.floor(integerRange().max());
    }

    private long integerCount() {
        return Math.max(0, integerMax() - integerMin() + 1);
    }

    private static List<String> distinct(List<String> values) {
        Set<String> kept = new LinkedHashSet<>();
        for (String v : values) {
            if (!v.isEmpty()) {
                kept.add(v);
            }
        }
        return new ArrayList<>(kept);
    }

    // --- The form -------------------------------------------------------------------

    private static void collectNames(TreeElement element, Set<String> names) {
        names.add(element.getName());
        for (int i = 0; i < element.getNumChildren(); i++) {
            collectNames(element.getChildAt(i), names);
        }
    }

    /** The first question of the form, in body order, whose field has this name. */
    private static QuestionDef question(IFormElement element, String name) {
        if (element instanceof QuestionDef q && q.getBind() != null
                && name.equals(((TreeReference) q.getBind().getReference()).getNameLast())) {
            return q;
        }
        if (element.getChildren() != null) {
            for (IFormElement child : element.getChildren()) {
                QuestionDef found = question(child, name);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static int dataType(FormDef def, QuestionDef question) {
        TreeReference ref = ((TreeReference) question.getBind().getReference()).genericize();
        TreeElement template = def.getMainInstance().getTemplatePath(ref);
        return template == null ? Constants.DATATYPE_NULL : template.getDataType();
    }

    // --- Injected problems (spec 14) --------------------------------------------------

    static final String RESENT = "resent";
    static final String REINTERVIEW = "reinterview";
    static final String SHORT = "short";
    static final String LONG = "long";
    static final String OFFHOURS = "offhours";
    static final String OVERLAP = "overlap";
    static final String TRAVEL = "travel";
    static final String OUTLIER = "outlier";
    static final String TOO_FAST = "tooFast";
    static final String SKIP_MODULES = "skipModules";
    static final String DONT_KNOW = "dontKnow";
    static final String FAKE_REFUSAL = "fakeRefusal";
    static final String REFUSE = "refuse";
    static final String OTHER = "other";
    static final String OUTDATED_VERSION = "outdatedVersion";
    static final String LEFT_OPEN = "leftOpen";
    private static final List<String> PROBLEMS = List.of(RESENT, REINTERVIEW, SHORT, LONG, OFFHOURS, OVERLAP, TRAVEL,
            OUTLIER, LEFT_OPEN);
    /** The order of the records of a submission: the table, then the faults. */
    /** The records of faulty enumerators, whose interviews can be corrected (spec 13, Amendment 8). */
    private static final Set<String> FAULT_RECORDS = Set.of("tooFast", "skipModules", "dontKnow", "fakeRefusal",
            "refuse", "other", OUTDATED_VERSION);
    private static final List<String> RECORD_ORDER = List.of(RESENT, REINTERVIEW, SHORT, LONG, OFFHOURS, OVERLAP,
            TRAVEL, OUTLIER, LEFT_OPEN, "tooFast", "skipModules", "dontKnow", "fakeRefusal", "refuse", "other",
            OUTDATED_VERSION);
    /** Where the warnings of faulty enumerators come, between those of travel and of outliers. */
    private static final String FAULTS = "faults";
    private static final List<String> WARNING_ORDER = List.of(RESENT, REINTERVIEW, SHORT, LONG, OFFHOURS, OVERLAP,
            TRAVEL, FAULTS, OUTLIER, LEFT_OPEN);
    private static final double FAST_FACTOR = 0.4;
    private static final double FAST_VIOLATIONS = 3;
    /** Fewer submissions than this and a faulty enumerator cannot be told from the others. */
    private static final int SMALL_SAMPLE = 10;
    private static final long OVERLAP_SECONDS = 300;
    private static final int FAR_ATTEMPTS = 100_000;

    /** The targets of one plan's problems, their originals, and the warnings, problem by problem. */
    private final class Problems {
        private final java.util.Map<Integer, String> targets = new HashMap<>();
        private final Set<Integer> originals = new HashSet<>();
        private final java.util.Map<String, List<String>> warnings = new HashMap<>();
        /** The faults of each faulty enumerator. */
        private final java.util.Map<Integer, Set<String>> faulty = new HashMap<>();

        private final Versions versions;

        Problems(ProblemRates rates, int n, int e, Versions versions) {
            this.versions = versions;
            double[] shares = {rates.resent(), rates.reinterview(), rates.shortDuration(), rates.longDuration(),
                rates.offHours(), rates.overlap(), rates.travel(), rates.outliers(), rates.leftOpen()};
            warnings.put(FAULTS, new ArrayList<>());
            SplittableRandom random = new SplittableRandom(FormWalker.seed(config.seed(), n, 16));
            for (int k = 0; k < PROBLEMS.size(); k++) {
                String problem = PROBLEMS.get(k);
                warnings.put(problem, new ArrayList<>());
                long count = count(shares[k], n);
                if (count == 0) {
                    continue;
                }
                List<Integer> eligible = new ArrayList<>();
                int from = SHORT.equals(problem) || LONG.equals(problem) || OUTLIER.equals(problem)
                        || LEFT_OPEN.equals(problem) ? 1 : e + 1;
                for (int number = from; number <= n; number++) {
                    if (!targets.containsKey(number)) {
                        eligible.add(number);
                    }
                }
                if (count > eligible.size()) {
                    warn(problem, "problems: " + problem + ": " + count + " asked for, " + eligible.size()
                            + " injected; there are not enough submissions");
                    count = eligible.size();
                }
                for (int i = 0; i < count; i++) {
                    int pick = i + random.nextInt(eligible.size() - i);
                    Collections.swap(eligible, i, pick);
                    targets.put(eligible.get(i), problem);
                }
                if (REINTERVIEW.equals(problem) && idField == null) {
                    warn(problem, "problems: reinterview: no survey id is configured, or the form has none;"
                            + " no reinterview was injected");
                }
                if (TRAVEL.equals(problem) && !canTravel()) {
                    warn(problem, "problems: travel: the form has no geopoint, geotrace or geoshape question, and"
                            + " no located villages; no travel problem was injected");
                }
            }
            faulty(rates, e);
        }

        /** Draws the faulty enumerators and gives each its faults (spec 14, Amendment 1). */
        private void faulty(ProblemRates rates, int e) {
            List<String> faults = new ArrayList<>();
            for (String fault : ProblemRates.FAULTS) {
                if (rates.faults().contains(fault)) {
                    faults.add(fault);
                }
            }
            if (faults.contains(DONT_KNOW) && config.dontKnowCodes().isEmpty()) {
                faults.remove(DONT_KNOW);
                warn(FAULTS, "problems: faults: dontKnow needs the team's \"don't know\" codes (dontKnowCodes in the"
                        + " configuration); no dontKnow was injected");
            }
            if (faults.contains(FAKE_REFUSAL) && config.consent().isEmpty()) {
                faults.remove(FAKE_REFUSAL);
                warn(FAULTS, "problems: faults: fakeRefusal needs the form's consent questions (consent in the"
                        + " configuration); no fakeRefusal was injected");
            }
            if (faults.contains(REFUSE) && config.refuseCodes().isEmpty()) {
                faults.remove(REFUSE);
                warn(FAULTS, "problems: faults: refuse needs the team's \"refused\" codes (refuseCodes in the"
                        + " configuration); no refuse was injected");
            }
            if (faults.contains(OTHER) && config.otherCodes().isEmpty()) {
                faults.remove(OTHER);
                warn(FAULTS, "problems: faults: other needs the team's \"other\" codes (otherCodes in the"
                        + " configuration); no other was injected");
            }
            if (versions.previous == null) {
                if (faults.remove(OUTDATED_VERSION)) {
                    warn(FAULTS, "problems: faults: " + (versions.warning == null
                            ? "outdatedVersion needs a form update (formUpdate in the configuration)"
                            : versions.warning) + "; no outdatedVersion was injected");
                } else if (versions.warning != null) {
                    warn(FAULTS, versions.warning);
                }
            }
            if (faults.isEmpty()) {
                return;
            }
            int m = Math.min(faults.size(), e / 2);
            if (m == 0) {
                warn(FAULTS, "problems: faults: no fault was injected: with 1 enumerator, a faulty enumerator could"
                        + " not be compared with others");
                return;
            }
            if (m < faults.size()) {
                warn(FAULTS, "problems: faults: " + faults.size() + " faults are cumulated on " + m
                        + " enumerators, so that at least half of them stay clean; use at least " + 2 * faults.size()
                        + " enumerators for one enumerator per fault");
            }
            List<Integer> all = new ArrayList<>();
            for (int k = 1; k <= e; k++) {
                all.add(k);
            }
            SplittableRandom random = new SplittableRandom(FormWalker.seed(config.seed(), e, 25));
            for (int i = 0; i < m; i++) {
                Collections.swap(all, i, i + random.nextInt(all.size() - i));
            }
            for (int k = 0; k < faults.size(); k++) {
                faulty.computeIfAbsent(all.get(k % m), x -> new java.util.LinkedHashSet<>()).add(faults.get(k));
            }
        }

        /** The problem a submission was drawn for, or null. */
        String targetOf(int number) {
            return targets.get(number);
        }

        /** Makes a submission the target of a problem (an outlier moved to it). */
        void reserve(int number, String problem) {
            targets.put(number, problem);
        }

        Set<String> faultsOf(int enumerator) {
            return faulty.getOrDefault(enumerator, Set.of());
        }

        /** Warns about faulty enumerators with too few submissions to be told from the others. */
        void smallSamples(List<Visit> visits, Set<Integer> copies) {
            java.util.TreeMap<Integer, Integer> counts = new java.util.TreeMap<>();
            for (int enumerator : faulty.keySet()) {
                counts.put(enumerator, 0);
            }
            for (int i = 0; i < visits.size(); i++) {
                if (!copies.contains(i + 1)) {
                    counts.computeIfPresent(visits.get(i).enumerator(), (k, v) -> v + 1);
                }
            }
            counts.forEach((enumerator, count) -> {
                if (count < SMALL_SAMPLE) {
                    warn(FAULTS, "problems: faults: " + FormWalker.username(enumerator, config.enumerators())
                            + " is faulty (" + String.join(", ", faulty.get(enumerator)) + ") but has only " + count
                            + " submissions, too few for checks to tell it from the others");
                }
            });
        }

        String problemOf(int number) {
            String problem = targets.get(number);
            boolean impossible = TRAVEL.equals(problem) && !canTravel() || REINTERVIEW.equals(problem) && idField == null;
            return impossible ? null : problem; // the target stays reserved, walked as an ordinary visit
        }

        /** The original of a duplicate, drawn among earlier submissions that are no target and no original. */
        Integer original(int number, String problem, java.util.function.IntPredicate preferred,
                java.util.function.IntPredicate found) {
            List<Integer> candidates = new ArrayList<>();
            for (int m = 1; m < number; m++) { // only visits that found their household (spec 14, Amendment 10)
                if (!targets.containsKey(m) && !originals.contains(m) && found.test(m)) {
                    candidates.add(m);
                }
            }
            if (preferred != null) { // in the enumerator's village of the day (spec 14, Amendment 4)
                List<Integer> there = candidates.stream().filter(preferred::test).toList();
                if (!there.isEmpty()) {
                    candidates = there;
                }
            }
            if (candidates.isEmpty()) {
                warn(problem, "problems: " + problem + ": submission " + number + " has no earlier submission to repeat;"
                        + " walked as an ordinary interview");
                return null;
            }
            int m = candidates.get(new SplittableRandom(FormWalker.seed(config.seed(), number, 22)).nextInt(candidates.size()));
            originals.add(m);
            return m;
        }

        void warn(String problem, String warning) {
            warnings.get(problem).add(warning);
        }

        List<String> warnings() {
            List<String> all = new ArrayList<>();
            for (String problem : WARNING_ORDER) {
                all.addAll(warnings.get(problem));
            }
            return all;
        }
    }

    /**
     * The versions of a form update (spec 14, Amendment 9): {@code previous} is null when no update is
     * simulated, and {@code warning} then says why when one was asked for.
     */
    private record Versions(java.time.LocalDate date, String previous, String current, String warning) { }

    private Versions versions() {
        FormUpdate update = config.formUpdate().orElse(null);
        if (update == null) {
            return new Versions(null, null, null, null);
        }
        String current = form.version();
        String previous = update.previousVersion();
        String why = null;
        if (current == null) {
            why = "the form has no version";
        } else if (previous == null && !current.matches("[0-9]+")) {
            why = "the form's version '" + current + "' is not a number, and no previousVersion is named";
        } else if (previous == null && new java.math.BigInteger(current).signum() == 0) {
            why = "the form's version is 0, and no previousVersion is named";
        } else {
            if (previous == null) {
                previous = new java.math.BigInteger(current).subtract(java.math.BigInteger.ONE).toString();
            }
            if (previous.equals(current)) {
                why = "the previous version is the form's version '" + current + "'";
            }
        }
        if (why != null) {
            return new Versions(null, null, null, "formUpdate: " + why + "; no form update was simulated");
        }
        return new Versions(update.date(), previous, current, null);
    }

    /** The submission with {@code version} as the version attribute of its instance's root element. */
    private static Submission withVersion(Submission s, String version) {
        String xml = s.instanceXml();
        int open = 0;
        while (true) {
            open = xml.indexOf('<', open);
            char next = xml.charAt(open + 1);
            if (next != '?' && next != '!') {
                break;
            }
            open++;
        }
        int close = xml.indexOf('>', open);
        String tag = xml.substring(open, close);
        String escaped = version.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;")
                .replace(">", "&gt;");
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\sversion=(\"[^\"]*\"|'[^']*')").matcher(tag);
        String replaced;
        if (m.find()) {
            replaced = tag.substring(0, m.start()) + " version=\"" + escaped + "\"" + tag.substring(m.end());
        } else {
            boolean empty = tag.endsWith("/");
            replaced = (empty ? tag.substring(0, tag.length() - 1) : tag) + " version=\"" + escaped + "\""
                    + (empty ? "/" : "");
        }
        if (replaced.equals(tag)) {
            return s;
        }
        return new Submission(s.number(), xml.substring(0, open) + replaced + xml.substring(close), s.start(), s.end(),
                s.submitted(), s.answered(), s.warnings(), s.unsatisfiedConstraints(), s.formErrors(), s.repairs(),
                s.notes(), s.audit(), s.lostAnswers(), s.emptyChoiceLists(), s.blockingNotes());
    }

    /** A problem's count: its rate times N, rounded half up, at least 1 when the rate is above 0. */
    private static long count(double rate, int n) {
        if (rate <= 0) {
            return 0;
        }
        long count = java.math.BigDecimal.valueOf(rate).multiply(java.math.BigDecimal.valueOf(n))
                .setScale(0, java.math.RoundingMode.HALF_UP).longValue();
        return Math.max(1, count);
    }

    /** The original sent again: its instance with the target's own instanceID, uploaded later. */
    private Submission resend(Submission original, Visit originalVisit, int number) {
        String own = value(walker.walk(number, originalVisit).instanceXml(), "instanceID");
        String theirs = value(original.instanceXml(), "instanceID");
        String xml = own == null || theirs == null ? original.instanceXml() : original.instanceXml().replace(theirs, own);
        long later = 1 + new SplittableRandom(FormWalker.seed(config.seed(), number, 21)).nextInt(120);
        return new Submission(number, xml, original.start(), original.end(), original.submitted().plusMinutes(later),
                original.answered(), List.of(), List.of(), List.of(), List.of(), original.notes(), original.audit(),
                List.of(), List.of(), List.of());
    }

    private InjectedProblem resentRecord(Submission copy, Visit visit, Submission original) {
        String id = config.id().orElse(null);
        String value = id == null ? null : value(copy.instanceXml(), id);
        return new InjectedProblem(copy.number(), key(copy), FormWalker.username(visit.enumerator(), config.enumerators()),
                family(RESENT), RESENT, id == null ? "ipacheckdups" : "ipacheckids", id == null ? "" : id,
                value == null ? "" : value, "", key(original), true);
    }

    private InjectedProblem record(Submission s, Visit visit, String problem, String field, String value,
                                   String cleanValue, String related) {
        return new InjectedProblem(s.number(), key(s), FormWalker.username(visit.enumerator(), config.enumerators()),
                family(problem), problem, check(problem), field, value, cleanValue, related,
                !SHORT.equals(problem) && !LONG.equals(problem) && !OUTLIER.equals(problem) && !TOO_FAST.equals(problem)
                        && !SKIP_MODULES.equals(problem) && !DONT_KNOW.equals(problem) && !FAKE_REFUSAL.equals(problem)
                        && !REFUSE.equals(problem) && !OTHER.equals(problem));
    }

    private static String family(String problem) {
        return switch (problem) {
            case RESENT, REINTERVIEW -> "duplicate";
            case SHORT, LONG -> "duration";
            case OFFHOURS, OVERLAP, LEFT_OPEN -> "schedule";
            case OUTLIER -> "outlier";
            case TOO_FAST, SKIP_MODULES, DONT_KNOW, FAKE_REFUSAL, REFUSE, OTHER, OUTDATED_VERSION -> "enumerator";
            default -> "travel";
        };
    }

    private static String check(String problem) {
        return switch (problem) {
            case RESENT, REINTERVIEW -> "ipacheckids";
            case SHORT, LONG, OUTLIER -> "ipacheckoutliers";
            case OFFHOURS -> "ipachecktimeuse";
            case TOO_FAST, SKIP_MODULES, DONT_KNOW, FAKE_REFUSAL, REFUSE -> "ipacheckenumdb";
            case OTHER -> "ipacheckspecify";
            case OUTDATED_VERSION -> "ipacheckversions";
            default -> "custom";
        };
    }

    /** The records of the faults and the outlier of a walked submission (spec 14, Amendments 1 and 2). */
    private List<InjectedProblem> answerRecords(int number, Submission s, Visit visit, FormWalker.Injection injection,
                                                FormWalker.IdHistory before, double factor, boolean fast) {
        List<InjectedProblem> records = new ArrayList<>();
        records.addAll(changes(s, visit, injection, OUTLIER));
        if (fast) {
            FormWalker.Injection without = injection.with(factor);
            without.violationFactor = 1;
            Submission clean = walker.walk(number, visit, copy(before), without);
            records.addAll(durationRecords(s, clean, visit, TOO_FAST));
        }
        records.addAll(changes(s, visit, injection, SKIP_MODULES));
        if (!injection.shortened.isEmpty()) {
            FormWalker.Injection without = injection.with(injection.timeFactor());
            without.shortenRosters = false;
            Submission clean = walker.walk(number, visit, copy(before), without);
            for (String repeat : injection.shortened) {
                records.add(record(s, visit, SKIP_MODULES, repeat, Integer.toString(instances(s, repeat)),
                        Integer.toString(instances(clean, repeat)), ""));
            }
        }
        records.addAll(changes(s, visit, injection, DONT_KNOW));
        Consent consent = config.consent().orElse(null);
        if (injection.refuse && consent != null) {
            String lastField = consent.fields().get(consent.fields().size() - 1);
            if (consent.no().equals(value(s.instanceXml(), lastField))) {
                records.add(record(s, visit, FAKE_REFUSAL, lastField, consent.no(), consent.yes(), ""));
            }
        }
        records.addAll(changes(s, visit, injection, REFUSE));
        records.addAll(changes(s, visit, injection, OTHER));
        return records;
    }

    /**
     * The interview a form left open contains: the enumerator's next submission that is not a resent
     * copy, unless it is the target of a schedule or travel problem; 0 when there is none.
     */
    private static int englobed(int number, int e, int n, Problems plan) {
        for (int m = number + e; m <= n; m += e) {
            String problem = plan.targetOf(m);
            if (RESENT.equals(problem)) {
                continue;
            }
            return problem != null && Set.of(OFFHOURS, OVERLAP, TRAVEL, LEFT_OPEN).contains(problem) ? 0 : m;
        }
        return 0;
    }

    /** A form left open, finished after the interview it contains (spec 14, Amendment 3). */
    private record OpenForm(int number, Visit visit, FormWalker.Injection injection, FormWalker.IdHistory before,
                            LocalDateTime pausedAt, int day, int englobed, double factor, boolean fast) { }

    /** The records of what a walk's faults or outlier changed, for one problem, in walk order. */
    private List<InjectedProblem> changes(Submission s, Visit visit, FormWalker.Injection injection, String problem) {
        List<InjectedProblem> records = new ArrayList<>();
        for (FormWalker.Change change : injection.changes) {
            if (change.problem().equals(problem)) {
                records.add(record(s, visit, problem, change.field(), change.value(), change.clean(), ""));
            }
        }
        return records;
    }

    /**
     * The question that gets the submission's outlier (spec 14, Amendment 2): its eligible questions,
     * tried in a drawn order, until a walk gives one an outlier value; null when none does.
     */
    private String outlierField(int number, Visit visit, FormWalker.IdHistory before, FormWalker.Injection injection) {
        FormWalker.Injection probe = injection.with(injection.timeFactor());
        probe.collectEligible = true;
        walker.walk(number, visit, copy(before), probe);
        List<String> order = new ArrayList<>(new java.util.LinkedHashSet<>(probe.eligible));
        SplittableRandom random = new SplittableRandom(FormWalker.seed(config.seed(), number, 26));
        for (int i = order.size() - 1; i > 0; i--) {
            Collections.swap(order, i, random.nextInt(i + 1));
        }
        for (String field : order) {
            FormWalker.Injection attempt = injection.with(injection.timeFactor());
            attempt.outlierField = field;
            walker.walk(number, visit, copy(before), attempt);
            for (FormWalker.Change change : attempt.changes) {
                if (change.problem().equals(OUTLIER)) {
                    return field;
                }
            }
        }
        return null;
    }

    /** The number of instances of a repeat in a submission. */
    private static int instances(Submission s, String repeat) {
        return parse(s.instanceXml()).getElementsByTagNameNS("*", repeat).getLength();
    }

    private static FormWalker.IdHistory copy(FormWalker.IdHistory history) {
        return history == null ? null : history.copy();
    }

    private List<InjectedProblem> durationRecords(Submission s, Submission clean, Visit visit, String problem) {
        List<InjectedProblem> records = new ArrayList<>();
        for (String path : durationPaths) {
            String value = valueAt(s.instanceXml(), path);
            if (value != null) {
                String cleanValue = valueAt(clean.instanceXml(), path);
                records.add(record(s, visit, problem, lastStep(path), value, cleanValue == null ? "" : cleanValue, ""));
            }
        }
        if (records.isEmpty()) {
            records.add(record(s, visit, problem, "", Long.toString(seconds(s)), Long.toString(seconds(clean)), ""));
        }
        return records;
    }

    private static long seconds(Submission s) {
        return java.time.Duration.between(s.start(), s.end()).getSeconds();
    }

    private List<InjectedProblem> startRecords(Submission s, Visit visit, String problem, String related) {
        List<InjectedProblem> records = new ArrayList<>();
        for (String path : startPaths) {
            String value = valueAt(s.instanceXml(), path);
            records.add(record(s, visit, problem, lastStep(path),
                    value == null ? "" : SurveyCtoExporter.formatDateTimeValue(value), "", related));
        }
        if (records.isEmpty()) {
            records.add(record(s, visit, problem, "",
                    s.start().format(java.time.format.DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss")), "", related));
        }
        return records;
    }

    /**
     * The records of a trip: each location answer and, through the villages, the village answer with the
     * previous interview's ({@code village}: the question's path and that answer), in the form's order.
     */
    private List<InjectedProblem> travelRecords(Submission s, Visit visit, String related, String[] village) {
        List<InjectedProblem> records = new ArrayList<>();
        for (String path : instanceOrder) {
            String clean;
            if (village != null && path.equals(village[0])) {
                clean = village[1] == null ? "" : village[1];
            } else if (locationPaths.contains(path)) {
                clean = "";
            } else {
                continue;
            }
            String value = valueAt(s.instanceXml(), path);
            if (value != null) {
                records.add(record(s, visit, TRAVEL, lastStep(path), value, clean, related));
            }
        }
        return records;
    }

    /** A point of the area at least {@code metres} from the previous visit's point, or null when none is found. */
    private double[] farAway(int number, Visit previous, double metres) {
        SplittableRandom random = new SplittableRandom(FormWalker.seed(config.seed(), number, 19));
        Area area = area();
        for (int attempt = 0; attempt < FAR_ATTEMPTS; attempt++) {
            double lat = area.minLatitude() + random.nextDouble() * (area.maxLatitude() - area.minLatitude());
            double lon = area.minLongitude() + random.nextDouble() * (area.maxLongitude() - area.minLongitude());
            if (distance(lat, lon, previous.latitude(), previous.longitude()) >= metres) {
                return new double[] {lat, lon};
            }
        }
        return null;
    }

    static double distance(double lat1, double lon1, double lat2, double lon2) {
        double p1 = Math.toRadians(lat1);
        double p2 = Math.toRadians(lat2);
        double h = Math.pow(Math.sin((p2 - p1) / 2), 2)
                + Math.cos(p1) * Math.cos(p2) * Math.pow(Math.sin(Math.toRadians(lon2 - lon1) / 2), 2);
        return 2 * FormWalker.EARTH_RADIUS_METRES * Math.asin(Math.min(1, Math.sqrt(h)));
    }

    // --- Values of an instance --------------------------------------------------------

    private static String key(Submission s) {
        String id = value(s.instanceXml(), "instanceID");
        return id == null ? "" : id;
    }

    /** The text of the first element named {@code name} in the instance; null when absent or empty. */
    static String value(String instanceXml, String name) {
        org.w3c.dom.NodeList found = parse(instanceXml).getElementsByTagNameNS("*", name);
        String text = found.getLength() == 0 ? null : found.item(0).getTextContent();
        return text == null || text.isEmpty() ? null : text;
    }

    /** The text at an absolute path of the instance (first element of each step); null when absent or empty. */
    private static String valueAt(String instanceXml, String path) {
        org.w3c.dom.Element at = parse(instanceXml).getDocumentElement();
        List<String> steps = new ArrayList<>(List.of(path.replaceFirst("^/", "").split("/")));
        if (steps.isEmpty() || at == null || !steps.remove(0).equals(at.getLocalName())) {
            return null;
        }
        for (String step : steps) {
            org.w3c.dom.Element next = null;
            for (org.w3c.dom.Node c = at.getFirstChild(); c != null && next == null; c = c.getNextSibling()) {
                if (c instanceof org.w3c.dom.Element el && step.equals(el.getLocalName())) {
                    next = el;
                }
            }
            if (next == null) {
                return null;
            }
            at = next;
        }
        String text = at.getTextContent();
        return text == null || text.isEmpty() ? null : text;
    }

    private static String lastStep(String path) {
        return path.substring(path.lastIndexOf('/') + 1);
    }

    static org.w3c.dom.Document parse(String xml) {
        try {
            javax.xml.parsers.DocumentBuilderFactory factory = javax.xml.parsers.DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            return factory.newDocumentBuilder().parse(new org.xml.sax.InputSource(new java.io.StringReader(xml)));
        } catch (Exception e) {
            throw new IllegalStateException("a submission's instance cannot be read", e);
        }
    }

    // --- The form's start, duration and location fields ------------------------------------

    /** The generic paths of the main instance's elements, in document order. */
    private static void instancePaths(TreeElement element, Set<String> out) {
        out.add(element.getRef().genericize().toString(false));
        for (int i = 0; i < element.getNumChildren(); i++) {
            instancePaths(element.getChildAt(i), out);
        }
    }

    private static List<String> startPaths(LoadedForm form, Set<String> order) {
        Set<String> starts = new HashSet<>();
        try {
            javax.xml.parsers.DocumentBuilderFactory factory = javax.xml.parsers.DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            org.w3c.dom.Document doc = factory.newDocumentBuilder().parse(new java.io.ByteArrayInputStream(form.engineXml()));
            org.w3c.dom.NodeList binds = doc.getElementsByTagNameNS("*", "bind");
            for (int i = 0; i < binds.getLength(); i++) {
                org.w3c.dom.Element bind = (org.w3c.dom.Element) binds.item(i);
                if ("timestamp".equals(bind.getAttributeNS(JAVAROSA_NS, "preload"))
                        && "start".equals(bind.getAttributeNS(JAVAROSA_NS, "preloadParams"))) {
                    starts.add(bind.getAttribute("nodeset").strip());
                }
            }
        } catch (Exception e) {
            throw new IllegalStateException("the form's binds cannot be read", e);
        }
        return inOrder(order, starts);
    }

    private static List<String> durationPaths(LoadedForm form, Set<String> order) {
        Set<String> durations = new HashSet<>();
        form.durationCalculations().forEach((nodeset, calculate) -> {
            String bare = calculate.replaceAll("\\s", "");
            if (bare.equals("duration()") || bare.equals(EngineExpressions.STORE + "(duration())")) {
                durations.add(nodeset);
            }
        });
        return inOrder(order, durations);
    }

    private static List<String> locationPaths(FormDef def, Set<String> order) {
        Set<String> locations = new HashSet<>();
        locations(def.getMainInstance().getRoot(), locations);
        return inOrder(order, locations);
    }

    private static void locations(TreeElement element, Set<String> out) {
        int type = element.getDataType();
        if (type == Constants.DATATYPE_GEOPOINT || type == Constants.DATATYPE_GEOTRACE
                || type == Constants.DATATYPE_GEOSHAPE) {
            out.add(element.getRef().genericize().toString(false));
        }
        for (int i = 0; i < element.getNumChildren(); i++) {
            locations(element.getChildAt(i), out);
        }
    }

    private static List<String> inOrder(Set<String> order, Set<String> wanted) {
        List<String> paths = new ArrayList<>();
        for (String path : order) {
            if (wanted.contains(path)) {
                paths.add(path);
            }
        }
        return List.copyOf(paths);
    }

    private static final String JAVAROSA_NS = "http://openrosa.org/javarosa";
}
