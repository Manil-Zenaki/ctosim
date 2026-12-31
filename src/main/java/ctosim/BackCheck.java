package ctosim;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.TreeMap;
import org.javarosa.core.model.Constants;
import org.javarosa.core.model.FormDef;
import org.javarosa.core.model.GroupDef;
import org.javarosa.core.model.IFormElement;
import org.javarosa.core.model.QuestionDef;
import org.javarosa.core.model.instance.TreeElement;
import org.javarosa.core.model.instance.TreeReference;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/** The simulated back-check of a survey. See specs/15-back-check.md. */
public final class BackCheck {

    /** A question of the back-check form and the main form's question it corresponds to. */
    public record SharedQuestion(String question, String mainQuestion, int type, boolean classified, boolean exact) { }

    /** The back-checks, in number order, and how their answers differ from the interviews'. */
    public record Result(List<Submission> submissions, List<Visit> visits, List<Integer> interviews,
                         List<Difference> differences, List<String> warnings) { }

    /** One answer of a back-check that differs from the interview's. */
    public record Difference(int backCheck, String key, String interviewKey, String id, String enumerator,
                             String backchecker, String variable, String mainVariable, int type,
                             String value, String backCheckValue, String reason) { }

    static final String BLANK = "blank";
    static final String RATE = "rate";
    static final String UNPLANNED = "unplanned";

    private static final List<String> HEADER = List.of("KEY", "main_KEY", "id", "enumerator", "backchecker", "variable",
            "main_variable", "type", "value", "backcheck_value", "reason");
    private static final Set<QuestionKind> COMPARABLE = java.util.EnumSet.of(QuestionKind.TEXT, QuestionKind.INTEGER,
            QuestionKind.DECIMAL, QuestionKind.SELECT_ONE, QuestionKind.SELECT_MULTIPLE, QuestionKind.DATE,
            QuestionKind.TIME, QuestionKind.DATETIME);
    /** The problems that write a false answer: the back-check always contradicts it. */
    private static final Set<String> FALSE_ANSWERS = Set.of("outlier", "skipModules", "dontKnow", "refuse", "other");

    /** A question of a form: its path without the root, and the number of repeats around it. */
    private record Field(String name, String path, int depth, QuestionKind kind, boolean answered, boolean loaded,
                         boolean ranking) { }

    /** The questions, in order, and the repeats of a form, by path without the root. */
    private record Outline(List<Field> questions, Set<String> repeats) {

        Field first(String name) {
            return questions.stream().filter(q -> q.name().equals(name)).findFirst().orElse(null);
        }
    }

    /** A shared question with its place in the two forms. */
    record Link(SharedQuestion shared, Field field, Field main) {

        /** The number of repeats around the back-check's question. */
        int depth() {
            return field.depth();
        }

        /** The positions, in the main form, of the instance at {@code positions} of the back-check. */
        List<Integer> mainPositions(List<Integer> positions) {
            return BackCheck.positions(positions, main.depth());
        }
    }

    private final LoadedForm main;
    private final LoadedForm backCheck;
    private final SimulationConfig config;
    private final BackCheckPlan plan;
    private final Outline mainOutline;
    private final Outline outline;
    private final Field id;
    private final List<Link> links;
    private final Map<String, Link> byPath = new HashMap<>();
    private final List<String> configWarnings;

    public BackCheck(LoadedForm main, LoadedForm backCheck, SimulationConfig config) {
        this.main = Objects.requireNonNull(main, "main");
        this.backCheck = Objects.requireNonNull(backCheck, "backCheck");
        this.config = Objects.requireNonNull(config, "config");
        this.plan = config.backCheck().orElseGet(BackCheckPlan::defaults);
        this.mainOutline = outline(main);
        this.outline = outline(backCheck);
        this.id = config.id().map(mainOutline::first).orElse(null);
        List<Link> found = new ArrayList<>();
        for (Field field : outline.questions()) {
            Link link = link(field);
            if (link != null) {
                found.add(link);
                byPath.put(field.path(), link);
            }
        }
        this.links = List.copyOf(found);
        this.configWarnings = List.copyOf(warningsOfPlan());
    }

    public List<String> configWarnings() {
        return configWarnings;
    }

    public List<SharedQuestion> sharedQuestions() {
        return links.stream().map(Link::shared).toList();
    }

    // --- The questions of the two forms ------------------------------------------------

    private static Outline outline(LoadedForm form) {
        Outline outline = new Outline(new ArrayList<>(), new LinkedHashSet<>());
        FormDef def = form.newEntryController().getModel().getForm();
        outline(def, def, outline);
        return outline;
    }

    private static void outline(FormDef def, IFormElement element, Outline out) {
        if (element instanceof GroupDef group && group.getRepeat() && group.getBind() != null) {
            out.repeats().add(path((TreeReference) group.getBind().getReference()));
        }
        if (element instanceof QuestionDef question && question.getBind() != null) {
            TreeReference ref = ((TreeReference) question.getBind().getReference()).genericize();
            TreeElement node = def.getMainInstance().getTemplatePath(ref);
            String path = path(ref);
            int control = question.getControlType();
            QuestionKind kind = FormWalker.kind(control, node == null ? Constants.DATATYPE_NULL : node.getDataType());
            boolean answered = node != null && node.isEnabled()
                    && node.getBindAttributeValue(FormLoader.CTOSIM_NS, FormLoader.CALCULATE_HERE) == null;
            String appearance = question.getAppearanceAttr();
            boolean select = kind == QuestionKind.SELECT_ONE || kind == QuestionKind.SELECT_MULTIPLE;
            out.questions().add(new Field(ref.getNameLast(), path, depth(path, out.repeats()), kind, answered,
                    select && appearance != null && SearchChoices.searchArguments(appearance) != null,
                    kind == QuestionKind.SELECT_MULTIPLE && Ranking.is(appearance)));
        }
        if (element.getChildren() != null) {
            for (IFormElement child : element.getChildren()) {
                outline(def, child, out);
            }
        }
    }

    /** A reference without its root and positions: {@code /person/age}. */
    private static String path(TreeReference ref) {
        String path = FormWalker.genericPath(ref);
        int below = path.indexOf('/', 1);
        return below < 0 ? "" : path.substring(below);
    }

    private static int depth(String path, Set<String> repeats) {
        return (int) repeats.stream().filter(r -> path.startsWith(r + "/")).count();
    }

    /** The first {@code depth} positions; those that are missing are 1. */
    private static List<Integer> positions(List<Integer> positions, int depth) {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < depth; i++) {
            out.add(i < positions.size() ? positions.get(i) : 1);
        }
        return out;
    }

    private Link link(Field field) {
        String name = field.name();
        if (plan.own().contains(name) || plan.backchecker().filter(name::equals).isPresent()) {
            return null;
        }
        String wanted = plan.match().getOrDefault(name, name);
        Field other = null;
        for (Field candidate : mainOutline.questions()) {
            if (candidate.name().equals(wanted) && (other == null || candidate.path().equals(field.path()))) {
                other = candidate;
            }
        }
        if (other == null || !field.answered() || !other.answered() || field.kind() == null
                || field.kind() != other.kind() || !COMPARABLE.contains(field.kind())) {
            return null;
        }
        int type = plan.type1().contains(name) ? 1 : plan.type2().contains(name) ? 2 : 3;
        boolean classified = type != 3 || plan.type3().contains(name);
        boolean exact = id != null && other.path().equals(id.path()) || plan.same().contains(name) || field.loaded();
        return new Link(new SharedQuestion(name, other.name(), type, classified, exact), field, other);
    }

    private List<String> warningsOfPlan() {
        List<String> warnings = new ArrayList<>();
        Languages.warning(backCheck.newEntryController().getModel().getForm(), backCheck.formId(), config)
                .ifPresent(warnings::add);
        shareable(plan.type1(), "type1", warnings);
        shareable(plan.type2(), "type2", warnings);
        shareable(plan.type3(), "type3", warnings);
        plan.match().forEach((name, target) -> {
            shareable(List.of(name), "match", warnings);
            if (mainOutline.first(target) == null) {
                warnings.add("configuration: backcheck.match: '" + target + "' does not name any question of form '"
                        + main.formId() + "'");
            }
        });
        shareable(plan.same(), "same", warnings);
        for (String name : plan.own()) {
            if (outline.first(name) == null) {
                warnings.add(unknown("own", name));
            }
        }
        plan.backchecker().filter(name -> outline.first(name) == null)
                .ifPresent(name -> warnings.add(unknown("backchecker", name)));
        if (id != null && links.stream().noneMatch(l -> l.main().path().equals(id.path()))) {
            warnings.add("configuration: no question of the back-check corresponds to the survey id '" + id.name()
                    + "'; name it in backcheck.match");
        }
        return warnings;
    }

    private void shareable(List<String> names, String key, List<String> warnings) {
        for (String name : names) {
            if (outline.first(name) == null) {
                warnings.add(unknown(key, name));
            } else if (links.stream().noneMatch(l -> l.field().name().equals(name))) {
                warnings.add("configuration: backcheck." + key + ": '" + name + "' is not shared with form '"
                        + main.formId() + "': it has no question of the same kind to compare it with");
            }
        }
    }

    private String unknown(String key, String name) {
        return "configuration: backcheck." + key + ": '" + name + "' does not name any question of form '"
                + backCheck.formId() + "'";
    }

    /** The shared questions that are compared: neither the survey id nor an unclassified exact question. */
    List<Link> compared() {
        return links.stream().filter(l -> (id == null || !l.main().path().equals(id.path()))
                && (!l.shared().exact() || l.shared().classified())).toList();
    }

    /** The differences that concern compared questions. */
    List<Difference> ofCompared(List<Difference> differences) {
        List<java.util.regex.Pattern> columns = compared().stream().map(l -> java.util.regex.Pattern.compile(
                java.util.regex.Pattern.quote(l.field().name()) + "(_\\d+){" + l.depth() + "}")).toList();
        Map<String, Boolean> known = new HashMap<>();
        return differences.stream().filter(d -> known.computeIfAbsent(d.variable(),
                v -> columns.stream().anyMatch(c -> c.matcher(v).matches()))).toList();
    }

    /** The other questions of the back-check form that are answered, in order. */
    List<String> notCompared() {
        Set<String> compared = new HashSet<>();
        compared().forEach(l -> compared.add(l.field().path()));
        return outline.questions().stream().filter(q -> q.answered() && !compared.contains(q.path()))
                .map(Field::name).toList();
    }

    /** The question of the back-check that holds the survey id, or null. */
    String idQuestion() {
        return links.stream().filter(l -> id != null && l.main().path().equals(id.path()))
                .map(l -> l.field().name()).findFirst().orElse(null);
    }

    // --- The answers of a finished form ------------------------------------------------

    /** The answers of an instance, by path with the positions of repeats: {@code /person[2]/age}. */
    private static final class Answers {
        private final Map<String, String> values = new HashMap<>();
        /** The positions of the instances of each repeat, in order. */
        private final Map<String, List<List<Integer>>> instances = new HashMap<>();

        Answers(String xml, Set<String> repeats) {
            read(Fieldwork.parse(xml).getDocumentElement(), "", "", List.of(), repeats);
        }

        private void read(Element parent, String path, String at, List<Integer> positions, Set<String> repeats) {
            Map<String, Integer> seen = new HashMap<>();
            boolean leaf = true;
            for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
                if (!(node instanceof Element child)) {
                    continue;
                }
                leaf = false;
                String name = child.getLocalName() == null ? child.getNodeName() : child.getLocalName();
                String generic = path + "/" + name;
                if (repeats.contains(generic)) {
                    int position = seen.merge(name, 1, Integer::sum);
                    List<Integer> inside = new ArrayList<>(positions);
                    inside.add(position);
                    instances.computeIfAbsent(generic, k -> new ArrayList<>()).add(List.copyOf(inside));
                    read(child, generic, at + "/" + name + "[" + position + "]", inside, repeats);
                } else {
                    read(child, generic, at + "/" + name, positions, repeats);
                }
            }
            if (leaf) {
                values.put(at, parent.getTextContent());
            }
        }

        /** The answer to a question; "" when it is blank or not relevant. */
        String of(Field field, List<Integer> positions, Set<String> repeats) {
            return values.getOrDefault(placed(field.path(), positions, repeats), "");
        }

        /** The number of instances of a repeat in the given instance of the repeats around it. */
        int count(String repeat, List<Integer> around) {
            return (int) instances.getOrDefault(repeat, List.of()).stream()
                    .filter(p -> p.subList(0, p.size() - 1).equals(around)).count();
        }
    }

    /** {@code path} with the positions of its repeats. */
    private static String placed(String path, List<Integer> positions, Set<String> repeats) {
        StringBuilder generic = new StringBuilder();
        StringBuilder out = new StringBuilder();
        int next = 0;
        for (String name : path.substring(1).split("/")) {
            generic.append('/').append(name);
            out.append('/').append(name);
            if (repeats.contains(generic.toString())) {
                out.append('[').append(positions.get(next++)).append(']');
            }
        }
        return out.toString();
    }

    // --- The back-check ----------------------------------------------------------------

    public Result run(List<Submission> interviews, List<Visit> visits, List<InjectedProblem> problems) {
        Objects.requireNonNull(interviews, "interviews");
        Objects.requireNonNull(visits, "visits");
        Objects.requireNonNull(problems, "problems");
        if (interviews.size() != visits.size()) {
            throw new IllegalArgumentException(interviews.size() + " interviews but " + visits.size() + " visits");
        }
        long base = FormWalker.seed(config.seed(), 0, 70);
        Map<Integer, List<InjectedProblem>> written = new HashMap<>();
        for (InjectedProblem p : problems) {
            written.computeIfAbsent(p.submission(), k -> new ArrayList<>()).add(p);
        }
        String[] ids = new String[interviews.size()];
        List<Integer> selected = select(interviews, visits, written, ids, base);

        int n = selected.size();
        LocalDate[] due = new LocalDate[n];
        List<Integer> order = new ArrayList<>();
        for (int j = 0; j < n; j++) {
            SplittableRandom days = new SplittableRandom(FormWalker.seed(base, j + 1, 72));
            due[j] = interviews.get(selected.get(j)).end().toLocalDate()
                    .plusDays(plan.minDays() + days.nextInt(plan.maxDays() - plan.minDays() + 1));
            order.add(j);
        }
        order.sort(Comparator.<Integer, LocalDate>comparing(j -> due[j])
                .thenComparing(j -> interviews.get(selected.get(j)).end()).thenComparing(j -> j));

        FormWalker walker = new FormWalker(backCheck, config.forBackCheck(base, plan.backcheckers()));
        Submission[] submissions = new Submission[n];
        Visit[] places = new Visit[n];
        Answers[] first = new Answers[n];
        Interview[] guides = new Interview[n];
        Map<Integer, LocalDateTime> free = new HashMap<>(); // the end of each back-checker's last interview
        for (int j : order) {
            Submission interview = interviews.get(selected.get(j));
            Visit visit = visits.get(selected.get(j));
            int person = j % plan.backcheckers() + 1;
            LocalDateTime start = start(due[j], interview.end(), free.get(person),
                    new SplittableRandom(FormWalker.seed(base, j + 1, 73)));
            places[j] = new Visit(person, start, visit.latitude(), visit.longitude(), ids[selected.get(j)]);
            first[j] = new Answers(interview.instanceXml(), mainOutline.repeats());
            guides[j] = new Interview(first[j], written.getOrDefault(interview.number(), List.of()), person,
                    FormWalker.seed(base, j + 1, 74));
            FormWalker.Injection injection = new FormWalker.Injection(1, false, Map.of());
            injection.guide = guides[j];
            submissions[j] = walker.walk(j + 1, places[j], null, injection);
            free.put(person, submissions[j].end());
        }

        List<Integer> numbers = new ArrayList<>();
        List<Difference> differences = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        int late = 0;
        for (int j = 0; j < n; j++) {
            Submission interview = interviews.get(selected.get(j));
            numbers.add(interview.number());
            warnings.addAll(submissions[j].warnings());
            compare(submissions[j], interview, ids[selected.get(j)],
                    FormWalker.username(visits.get(selected.get(j)).enumerator(), config.enumerators()),
                    first[j], guides[j], differences);
            if (places[j].start().toLocalDate().isAfter(interview.end().toLocalDate().plusDays(plan.maxDays()))) {
                late++;
            }
        }
        if (late > 0) {
            warnings.add(late + " back-checks started later than backcheck.maxDays (" + plan.maxDays()
                    + ") allows: the back-checkers had too much to do; set more backcheckers or a smaller share");
        }
        return new Result(List.of(submissions), List.of(places), List.copyOf(numbers), List.copyOf(differences),
                List.copyOf(warnings));
    }

    /** The indices of the interviews checked, in order; fills {@code ids} with the survey ids (null: none). */
    private List<Integer> select(List<Submission> interviews, List<Visit> visits,
                                 Map<Integer, List<InjectedProblem>> problems, String[] ids, long base) {
        Set<String> seen = new HashSet<>();
        Map<Integer, List<Integer>> eligible = new TreeMap<>(); // by enumerator
        for (int i = 0; i < ids.length; i++) {
            Submission s = interviews.get(i);
            boolean usable = visits.get(i).found() && (FormWalker.consents(config, s.number())
                    || problems.getOrDefault(s.number(), List.of()).stream()
                            .anyMatch(p -> p.problem().equals(Fieldwork.FAKE_REFUSAL)));
            if (id != null) {
                String answer = new Answers(s.instanceXml(), mainOutline.repeats())
                        .of(id, positions(List.of(), id.depth()), mainOutline.repeats());
                if (answer.isBlank()) {
                    usable = false;
                } else {
                    ids[i] = answer;
                    usable &= seen.add(answer);
                }
            }
            if (usable) {
                eligible.computeIfAbsent(visits.get(i).enumerator(), k -> new ArrayList<>()).add(i);
            }
        }
        List<Integer> selected = new ArrayList<>();
        eligible.forEach((enumerator, all) -> {
            int wanted = Math.max(1, BigDecimal.valueOf(plan.share()).multiply(BigDecimal.valueOf(all.size()))
                    .setScale(0, RoundingMode.HALF_UP).intValueExact());
            SplittableRandom random = new SplittableRandom(FormWalker.seed(base, enumerator, 71));
            for (int k = 0; k < wanted; k++) {
                Collections.swap(all, k, k + random.nextInt(all.size() - k));
                selected.add(all.get(k));
            }
        });
        selected.sort(null);
        return selected;
    }

    /** When a back-check starts: on its due day, or as soon after as its back-checker is free. */
    private LocalDateTime start(LocalDate due, LocalDateTime interviewEnd, LocalDateTime free, SplittableRandom random) {
        int first = random.nextInt(Fieldwork.FIRST_START_MINUTES + 1);
        int gap = Fieldwork.MIN_GAP_MINUTES
                + random.nextInt(Fieldwork.MAX_GAP_MINUTES - Fieldwork.MIN_GAP_MINUTES + 1);
        LocalDateTime start = opening(due).plusMinutes(first);
        LocalDateTime after = interviewEnd.plusMinutes(Fieldwork.MIN_GAP_MINUTES);
        if (start.isBefore(after)) { // on the day of the interview itself
            start = after.isAfter(closing(due)) ? closing(due) : after;
        }
        if (free == null || !free.plusMinutes(gap).isAfter(start)) {
            return start;
        }
        start = free.plusMinutes(gap);
        LocalDate day = start.toLocalDate();
        if (start.isBefore(opening(day))) {
            return start.isAfter(closing(day.minusDays(1))) ? opening(day).plusMinutes(first) : start;
        }
        return start.isAfter(closing(day)) ? opening(day.plusDays(1)).plusMinutes(first) : start;
    }

    private LocalDateTime opening(LocalDate day) {
        return day.atTime(config.start().toLocalTime());
    }

    private LocalDateTime closing(LocalDate day) {
        return opening(day).plusMinutes(Fieldwork.WORK_MINUTES);
    }

    private static String username(int person, int people) {
        int width = Math.max(2, String.valueOf(people).length());
        return "backchecker" + String.format(Locale.ROOT, "%0" + width + "d", person);
    }

    private static String problem(List<InjectedProblem> problems, String field, String value, boolean refusals) {
        for (InjectedProblem p : problems) {
            if ((FALSE_ANSWERS.contains(p.problem()) || refusals && p.problem().equals(Fieldwork.FAKE_REFUSAL))
                    && field.equals(p.field()) && value.equals(p.value())) {
                return p.problem();
            }
        }
        return null;
    }

    /** What the interview tells the walk of its back-check. */
    private final class Interview implements FormWalker.Guide {
        private final Answers answers;
        private final List<InjectedProblem> problems;
        private final int person;
        private final long seed;
        /** The paths of the answers that differ because the question's rate said so. */
        private final Set<String> drawn = new HashSet<>();

        Interview(Answers answers, List<InjectedProblem> problems, int person, long seed) {
            this.answers = answers;
            this.problems = problems;
            this.person = person;
            this.seed = seed;
        }

        @Override
        public String username() {
            return BackCheck.username(person, plan.backcheckers());
        }

        @Override
        public FormWalker.Hint at(TreeReference ref) {
            if (plan.backchecker().filter(ref.getNameLast()::equals).isPresent()) {
                return new FormWalker.Hint(FormWalker.HintKind.PERSON, Integer.toString(person), true, null);
            }
            Link link = byPath.get(path(ref));
            if (link == null) {
                return null;
            }
            List<Integer> positions = positionsOf(ref);
            String answer = answers.of(link.main(), link.mainPositions(positions), mainOutline.repeats());
            if (answer.isEmpty()) {
                return null;
            }
            if (link.shared().exact()) {
                return new FormWalker.Hint(FormWalker.HintKind.SAME, answer, true, null);
            }
            SplittableRandom random = new SplittableRandom(FormWalker.seed(seed,
                    placed(link.field().path(), positions, outline.repeats()).hashCode(), 1));
            boolean differs = random.nextDouble() < plan.rate(link.shared().type());
            if (problem(problems, link.main().name(), answer, false) != null) {
                return new FormWalker.Hint(FormWalker.HintKind.OTHER, answer, false, random);
            }
            return new FormWalker.Hint(differs ? FormWalker.HintKind.CLOSE : FormWalker.HintKind.SAME, answer, false, random);
        }

        @Override
        public void differs(TreeReference ref) {
            drawn.add(placed(path(ref), positionsOf(ref), outline.repeats()));
        }

        @Override
        public int instances(TreeReference parent, String repeat) {
            String own = path(parent) + "/" + repeat;
            String same = mainOutline.repeats().contains(own) ? own : null;
            for (String candidate : mainOutline.repeats()) {
                if (same == null && candidate.endsWith("/" + repeat)) {
                    same = candidate;
                }
            }
            return same == null ? -1 : answers.count(same,
                    positions(positionsOf(parent), depth(same, mainOutline.repeats())));
        }

        /** The positions, from 1, of the back-check's repeat instances around {@code ref}, itself included. */
        private List<Integer> positionsOf(TreeReference ref) {
            List<Integer> positions = new ArrayList<>();
            StringBuilder path = new StringBuilder();
            for (int i = 1; i < ref.size(); i++) {
                path.append('/').append(ref.getName(i));
                if (outline.repeats().contains(path.toString())) {
                    positions.add(Math.max(ref.getMultiplicity(i), 0) + 1);
                }
            }
            return positions;
        }
    }

    // --- Differences -------------------------------------------------------------------

    private void compare(Submission check, Submission interview, String surveyId, String enumerator, Answers before,
                         Interview guide, List<Difference> out) {
        Answers after = new Answers(check.instanceXml(), outline.repeats());
        String key = Fieldwork.value(check.instanceXml(), "instanceID");
        String interviewKey = Fieldwork.value(interview.instanceXml(), "instanceID");
        for (Link link : links) {
            Field field = link.field();
            String around = null; // the innermost repeat
            for (String repeat : outline.repeats()) {
                if (field.path().startsWith(repeat + "/") && (around == null || repeat.length() > around.length())) {
                    around = repeat;
                }
            }
            List<List<Integer>> cells = around == null ? List.of(List.of())
                    : after.instances.getOrDefault(around, List.of());
            for (List<Integer> positions : cells) {
                List<Integer> mainPositions = link.mainPositions(positions);
                String value = before.of(link.main(), mainPositions, mainOutline.repeats());
                String checked = after.of(field, positions, outline.repeats());
                if (same(field, value, checked)) {
                    continue;
                }
                String problem = problem(guide.problems, link.main().name(), value, true);
                String reason = value.isEmpty() || checked.isEmpty() ? BLANK
                        : problem != null ? problem
                        : guide.drawn.contains(placed(field.path(), positions, outline.repeats())) ? RATE : UNPLANNED;
                out.add(new Difference(check.number(), key, interviewKey, surveyId == null ? "" : surveyId, enumerator,
                        guide.username(), column(field.name(), positions), column(link.main().name(), mainPositions),
                        link.shared().type(), value, checked, reason));
            }
        }
    }

    private static boolean same(Field field, String value, String checked) {
        if (value.isEmpty() || checked.isEmpty()) {
            return value.equals(checked);
        }
        return FormWalker.sameAnswer(field.kind(), field.ranking(), value, checked);
    }

    /** The column of an answer in the wide export: {@code age_2_1}. */
    static String column(String name, List<Integer> positions) {
        StringBuilder column = new StringBuilder(name);
        positions.forEach(p -> column.append('_').append(p));
        return column.toString();
    }

    public static String csv(List<Difference> differences) {
        List<List<String>> rows = new ArrayList<>();
        rows.add(HEADER);
        for (Difference d : differences) {
            rows.add(List.of(d.key(), d.interviewKey(), d.id(), d.enumerator(), d.backchecker(), d.variable(),
                    d.mainVariable(), Integer.toString(d.type()), d.value(), d.backCheckValue(), d.reason()));
        }
        return SurveyCtoExporter.csv(rows);
    }
}
