package ctosim;

import java.io.IOException;
import java.io.StringReader;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.javarosa.core.model.Constants;
import org.javarosa.core.model.FormDef;
import org.javarosa.core.model.GroupDef;
import org.javarosa.core.model.IFormElement;
import org.javarosa.core.model.ItemsetBinding;
import org.javarosa.core.model.QuestionDef;
import org.javarosa.core.model.SelectChoice;
import org.javarosa.core.model.condition.EvaluationContext;
import org.javarosa.core.model.instance.AbstractTreeElement;
import org.javarosa.core.model.instance.TreeElement;
import org.javarosa.core.model.instance.TreeReference;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

/** Writes submissions as SurveyCTO wide and long exports. See specs/08-surveycto-exporter.md. */
public final class SurveyCtoExporter {

    private static final Pattern SERVER_NAME = Pattern.compile("[A-Za-z0-9-]+");
    private static final String DATE = "(\\d{4})-(\\d{2})-(\\d{2})";
    private static final String TIME = "(\\d{2}):(\\d{2})(?::(\\d{2})(?:\\.\\d+)?)?(?:Z|[+-]\\d{2}(?::?\\d{2})?)?";
    private static final Pattern DATE_VALUE = Pattern.compile(DATE);
    private static final Pattern TIME_VALUE = Pattern.compile(TIME);
    private static final Pattern DATETIME_VALUE = Pattern.compile(DATE + "T" + TIME);
    private static final String[] MONTHS = {
        "Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"};
    private static final String[] GEOPOINT_PARTS = {"-Latitude", "-Longitude", "-Altitude", "-Accuracy"};

    private static final Pattern DECIMAL_NUMBER = Pattern.compile("[+-]?([0-9]+\\.?[0-9]*|\\.[0-9]+)([eE][+-]?[0-9]+)?");
    private static final int MAX_EXPONENT = 400;

    private enum Kind { GROUP, NOTE, REPEAT, DATE, TIME, DATETIME, SELECT_MULTIPLE, GEOPOINT, MEDIA, TEXT_AUDIT, AUDIO_AUDIT,
        CONVERSATION, DECIMAL, OTHER }

    /** A field giving columns, or a repeat group, placed in its container's item list. */
    private interface Item { }

    /** {@code choices}: the values of a select_multiple, or null when search() loads them (Amendment 5). */
    private record Column(String name, Kind kind, List<String> rel, List<String> choices, String xpath) implements Item { }

    private static final class Repeat implements Item {
        final String name;
        final List<String> rel;
        final String path;
        final boolean counted;
        final Count count;
        final List<Item> items = new ArrayList<>();

        Repeat(String name, List<String> rel, Count count) {
            this.name = name;
            this.rel = rel;
            this.path = String.join("-", rel);
            this.counted = count != null;
            this.count = count;
        }
    }

    /**
     * The field that holds the count of a repeat: {@code up} levels above the
     * instance (or root) that the repeat is in, then the steps {@code down}, null when the field is
     * inside a repeat that is not around it.
     */
    private record Count(int up, List<String> down) { }

    /**
     * {@code notes}: the notes' records by xpath followed by the suffix of their repeat instances.
     * {@code open}: the seconds between start and end. {@code loaded}: for each select_multiple with
     * search(), by xpath, the values it holds in the submissions exported together.
     */
    private record Parsed(Element root, String id, String instanceName, Map<String, NoteDisplay> notes, int number,
                          long open, Map<String, List<String>> loaded) { }

    private final String formId;
    private final String title;
    private final String version;
    private final String serverName;
    private final String rootName;
    /** Whether the form has meta/instanceName (an instance_name setting): it then gets a column. */
    private final boolean hasInstanceName;
    private final List<Item> rootItems = new ArrayList<>();
    private final List<Repeat> repeats = new ArrayList<>();
    /** The text audits whose files the columns name, or null: they hold URLs then (spec 16). */
    private final TextAudit audit;
    /** Whether the notes have columns (Amendment 4). */
    private final boolean notes;
    /** For each note by xpath, the positions of the repeats among its steps. */
    private final Map<String, List<Integer>> noteRepeats = new HashMap<>();
    private final AudioAudits recordings;
    private final Map<String, String> periods = new HashMap<>(); // of the sensor streams, by xpath

    public SurveyCtoExporter(FieldCatalog catalog, LoadedForm form, String serverName) {
        this(catalog, form, serverName, false);
    }

    /** With {@code notes}, two more columns for each note. See specs/08-surveycto-exporter.md, Amendment 4. */
    public SurveyCtoExporter(FieldCatalog catalog, LoadedForm form, String serverName, boolean notes) {
        Objects.requireNonNull(catalog, "catalog");
        Objects.requireNonNull(form, "form");
        Objects.requireNonNull(serverName, "serverName");
        if (!SERVER_NAME.matcher(serverName).matches()) {
            throw new IllegalArgumentException("invalid server name: " + serverName);
        }
        if (!catalog.formId().equals(form.formId())) {
            throw new IllegalArgumentException("catalog form id " + catalog.formId()
                    + " differs from the form's id " + form.formId());
        }
        this.formId = catalog.formId();
        this.title = catalog.title();
        this.version = catalog.version();
        this.serverName = serverName;
        this.notes = notes;
        this.audit = null;
        this.recordings = new AudioAudits(catalog.fields());
        catalog.fields().forEach(f -> periods.put(f.xpath(), period(f.appearance())));

        FormDef def = form.newEntryController().getModel().getForm();
        this.rootName = def.getMainInstance().getRoot().getName();
        TreeElement meta = def.getMainInstance().getRoot().getChild("meta", 0);
        this.hasInstanceName = meta != null && meta.getChild("instanceName", 0) != null;
        Map<String, String> counted = new HashMap<>(); // the repeats with a count, and the field that holds it
        Map<String, List<String>> choices = new HashMap<>();
        scanForm(def, def.getChildren(), counted, choices);
        buildLayout(catalog.fields(), counted, choices);
    }

    /** This exporter with the paths of text audits in their columns. See specs/16-text-audits.md. */
    public SurveyCtoExporter withTextAudit(TextAudit audit) {
        return new SurveyCtoExporter(this, Objects.requireNonNull(audit, "audit"));
    }

    private SurveyCtoExporter(SurveyCtoExporter other, TextAudit audit) {
        this.formId = other.formId;
        this.title = other.title;
        this.version = other.version;
        this.serverName = other.serverName;
        this.rootName = other.rootName;
        this.hasInstanceName = other.hasInstanceName;
        this.notes = other.notes;
        this.rootItems.addAll(other.rootItems);
        this.repeats.addAll(other.repeats);
        this.noteRepeats.putAll(other.noteRepeats);
        this.audit = audit;
        this.recordings = other.recordings;
    }

    public String wideFileName() {
        return fileTitle() + "_WIDE.csv";
    }

    public String wide(List<Submission> submissions) {
        List<Parsed> parsed = parseAll(submissions);
        Map<Repeat, Integer> maxima = maxima(parsed);
        List<String> header = wideHeader(maxima, loaded(parsed));

        List<List<String>> rows = new ArrayList<>();
        rows.add(header);
        for (int i = 0; i < parsed.size(); i++) {
            Parsed p = parsed.get(i);
            List<String> row = new ArrayList<>();
            row.add(formatDateTime(submissions.get(i).submitted()));
            wideCells(rootItems, p.root(), "", p, maxima, row);
            row.addAll(metadataCells(p));
            rows.add(row);
        }
        return csv(rows);
    }

    /** The columns of {@link #wide}. */
    List<String> wideHeader(List<Submission> submissions) {
        List<Parsed> parsed = parseAll(submissions);
        return wideHeader(maxima(parsed), loaded(parsed));
    }

    private Map<Repeat, Integer> maxima(List<Parsed> parsed) {
        Map<Repeat, Integer> maxima = new HashMap<>();
        for (Parsed p : parsed) {
            findMaxima(rootItems, p.root(), maxima);
        }
        return maxima;
    }

    /** The values of the questions with search(), which the submissions exported together share. */
    private static Map<String, List<String>> loaded(List<Parsed> parsed) {
        return parsed.isEmpty() ? Map.of() : parsed.get(0).loaded();
    }

    private List<String> wideHeader(Map<Repeat, Integer> maxima, Map<String, List<String>> loaded) {
        List<String> header = new ArrayList<>();
        header.add("SubmissionDate");
        wideHeader(rootItems, "", maxima, loaded, header);
        header.addAll(metadataHeader());
        return header;
    }

    public Map<String, String> longFiles(List<Submission> submissions) {
        List<Parsed> parsed = parseAll(submissions);
        List<String> mainHeader = new ArrayList<>();
        mainHeader.add("SubmissionDate");
        longHeader(rootItems, loaded(parsed), mainHeader);
        mainHeader.addAll(metadataHeader());
        List<List<String>> mainRows = new ArrayList<>();
        mainRows.add(mainHeader);

        Map<Repeat, List<List<String>>> repeatRows = new LinkedHashMap<>();
        for (Repeat r : repeats) {
            List<String> header = new ArrayList<>();
            longHeader(r.items, loaded(parsed), header);
            header.addAll(List.of("PARENT_KEY", "KEY", "SET-OF-" + r.name));
            List<List<String>> rows = new ArrayList<>();
            rows.add(header);
            repeatRows.put(r, rows);
        }

        for (int i = 0; i < parsed.size(); i++) {
            Parsed p = parsed.get(i);
            List<String> row = new ArrayList<>();
            row.add(formatDateTime(submissions.get(i).submitted()));
            longCells(rootItems, p.root(), "", p.id(), p, row);
            row.addAll(metadataCells(p));
            mainRows.add(row);
            collectInstances(rootItems, p.root(), "", p.id(), p, repeatRows);
        }

        Map<String, String> files = new LinkedHashMap<>();
        files.put(fileTitle() + ".csv", csv(mainRows));
        for (Map.Entry<Repeat, List<List<String>>> e : repeatRows.entrySet()) {
            files.put(fileTitle() + "-" + e.getKey().path + ".csv", csv(e.getValue()));
        }
        return Collections.unmodifiableMap(files);
    }

    public void writeAll(List<Submission> submissions, Path directory) throws IOException {
        Objects.requireNonNull(directory, "directory");
        String wide = wide(submissions);
        Map<String, String> longFiles = longFiles(submissions);
        Files.createDirectories(directory);
        Files.writeString(directory.resolve(wideFileName()), wide, StandardCharsets.UTF_8);
        for (Map.Entry<String, String> e : longFiles.entrySet()) {
            Files.writeString(directory.resolve(e.getKey()), e.getValue(), StandardCharsets.UTF_8);
        }
    }

    // ---- form and catalog ----

    private static void scanForm(FormDef def, List<IFormElement> elements, Map<String, String> counted,
                                 Map<String, List<String>> choices) {
        if (elements == null) {
            return;
        }
        for (IFormElement element : elements) {
            if (element instanceof GroupDef group) {
                if (group.getRepeat() && group.getCountReference() != null && group.getBind() != null) {
                    counted.put(path(group.getBind().getReference()), countPath(group));
                }
                scanForm(def, group.getChildren(), counted, choices);
            } else if (element instanceof QuestionDef question
                    && question.getControlType() == Constants.CONTROL_SELECT_MULTI
                    && question.getBind() != null) {
                String appearance = question.getAppearanceAttr();
                choices.put(path(question.getBind().getReference()),
                        appearance != null && SearchChoices.searchArguments(appearance) != null
                                ? null : choiceValues(def, question));
            }
        }
    }

    /** The path of the field that holds the count of a repeat. */
    private static String countPath(GroupDef group) {
        TreeReference count = (TreeReference) group.getCountReference().getReference();
        return path(count.isAbsolute() ? count : count.anchor((TreeReference) group.getBind().getReference()));
    }

    /** Where the count at {@code path} is, seen from an instance of {@code container}, or from the root when null. */
    private Count count(String path, String container, Set<String> repeatXpaths) {
        if (path == null) {
            return null;
        }
        List<String> from = container == null ? List.of(rootName) : steps(container);
        List<String> to = steps(path);
        int common = 0;
        while (common < from.size() && common < to.size() && from.get(common).equals(to.get(common))) {
            common++;
        }
        StringBuilder at = new StringBuilder();
        for (int i = 0; i < to.size(); i++) {
            if (repeatXpaths.contains(at.append('/').append(to.get(i)).toString()) && i >= common) {
                return new Count(0, null);
            }
        }
        return new Count(from.size() - common, List.copyOf(to.subList(common, to.size())));
    }

    private static String path(Object reference) {
        String text = reference instanceof TreeReference ref ? ref.toString(false) : String.valueOf(reference);
        return text.replaceAll("\\[[^\\]]*\\]", "");
    }

    /** All choice values of a select, in form order, without choice filters, duplicates removed. */
    static List<String> choiceValues(FormDef def, QuestionDef question) {
        Set<String> values = new LinkedHashSet<>();
        ItemsetBinding itemset = question.getDynamicChoices();
        if (itemset == null) {
            List<SelectChoice> items = question.getChoices();
            if (items != null) {
                for (SelectChoice choice : items) {
                    values.add(choice.getValue());
                }
            }
        } else if (itemset.nodesetRef != null && itemset.valueRef != null) {
            EvaluationContext context = def.getEvaluationContext();
            // The value reference carries the choice filter's predicate: follow its steps below
            // each item instead of resolving it.
            int depth = itemset.nodesetRef.size();
            for (TreeReference item : context.expandReference(itemset.nodesetRef.removePredicates())) {
                AbstractTreeElement<?> node = context.resolveReference(item);
                for (int i = depth; node != null && i < itemset.valueRef.size(); i++) {
                    node = node.getChild(itemset.valueRef.getName(i), 0);
                }
                values.add(node == null || node.getValue() == null ? "" : node.getValue().uncast().getString());
            }
        }
        return List.copyOf(values);
    }

    private void buildLayout(List<FieldInfo> fields, Map<String, String> counted, Map<String, List<String>> choices) {
        Map<String, Repeat> repeatsByXpath = new LinkedHashMap<>();
        List<Map.Entry<String, Item>> placed = new ArrayList<>();
        for (FieldInfo field : fields) {
            if (kind(field.type()) == Kind.REPEAT) {
                repeatsByXpath.put(field.xpath(), null);
            }
        }
        for (FieldInfo field : fields) {
            Kind kind = kind(field.type());
            if (kind == Kind.GROUP || kind == Kind.NOTE && !notes) {
                continue;
            }
            if (kind == Kind.NOTE) {
                noteRepeats.put(field.xpath(), repeatSteps(field.xpath(), repeatsByXpath.keySet()));
            }
            String container = container(field.xpath(), repeatsByXpath.keySet());
            List<String> rel = relativeSteps(field.xpath(), container);
            Item item;
            if (kind == Kind.REPEAT) {
                Repeat repeat = new Repeat(field.name(), rel,
                        count(counted.get(field.xpath()), container, repeatsByXpath.keySet()));
                repeatsByXpath.put(field.xpath(), repeat);
                repeats.add(repeat);
                item = repeat;
            } else {
                List<String> values = kind == Kind.SELECT_MULTIPLE
                        ? choices.getOrDefault(field.xpath(), List.of()) : List.of(); // null: loaded by search()
                item = new Column(field.name(), kind, rel, values, field.xpath());
            }
            placed.add(new java.util.AbstractMap.SimpleEntry<>(container, item));
        }
        // Repeats are created in the first pass over the catalog, so items are placed afterwards.
        for (Map.Entry<String, Item> entry : placed) {
            if (entry.getKey() == null) {
                rootItems.add(entry.getValue());
            } else {
                repeatsByXpath.get(entry.getKey()).items.add(entry.getValue());
            }
        }
    }

    /** The xpath of the innermost catalog repeat strictly containing {@code xpath}, or null. */
    private static String container(String xpath, Set<String> repeatXpaths) {
        String best = null;
        for (String candidate : repeatXpaths) {
            if (xpath.startsWith(candidate + "/") && (best == null || candidate.length() > best.length())) {
                best = candidate;
            }
        }
        return best;
    }

    /** The positions, among the steps of {@code xpath}, of the repeats around it. */
    private static List<Integer> repeatSteps(String xpath, Set<String> repeatXpaths) {
        List<Integer> positions = new ArrayList<>();
        StringBuilder path = new StringBuilder();
        List<String> steps = steps(xpath);
        for (int i = 0; i < steps.size() - 1; i++) {
            if (repeatXpaths.contains(path.append('/').append(steps.get(i)).toString())) {
                positions.add(i);
            }
        }
        return positions;
    }

    /** The records of a submission's notes, by xpath followed by "_k" for each repeat instance around them. */
    private Map<String, NoteDisplay> notesOf(Submission submission) {
        Map<String, NoteDisplay> found = new HashMap<>();
        if (!notes) {
            return found;
        }
        for (NoteDisplay note : submission.notes()) {
            List<Integer> positions = noteRepeats.get(note.path().replaceAll("\\[\\d+]", ""));
            if (positions != null) {
                List<String> steps = steps(note.path());
                StringBuilder key = new StringBuilder(note.path().replaceAll("\\[\\d+]", ""));
                for (int position : positions) {
                    String step = steps.get(position);
                    int bracket = step.indexOf('[');
                    key.append('_').append(bracket < 0 ? "1" : step.substring(bracket + 1, step.length() - 1));
                }
                found.put(key.toString(), note);
            }
        }
        return found;
    }

    private static List<String> relativeSteps(String xpath, String container) {
        List<String> steps = steps(xpath);
        int skip = container == null ? 1 : steps(container).size();
        return List.copyOf(steps.subList(Math.min(skip, steps.size()), steps.size()));
    }

    private static List<String> steps(String xpath) {
        List<String> steps = new ArrayList<>();
        for (String step : xpath.split("/")) {
            if (!step.isEmpty()) {
                steps.add(step);
            }
        }
        return steps;
    }

    private static Kind kind(String type) {
        String[] words = type.trim().toLowerCase(Locale.ROOT).split("\\s+");
        String first = words[0];
        String second = words.length > 1 ? words[1] : "";
        if (first.equals("begin_group") || first.equals("begin") && second.equals("group")) {
            return Kind.GROUP;
        }
        if (first.equals("begin_repeat") || first.equals("begin") && second.equals("repeat")) {
            return Kind.REPEAT;
        }
        if (first.equals("text") && second.equals("audit")) {
            return Kind.TEXT_AUDIT;
        }
        if (first.equals("audio") && second.equals("audit")) {
            return Kind.AUDIO_AUDIT;
        }
        if (first.equals("sensor_stream") && second.equals("conversation")) {
            return Kind.CONVERSATION;
        }
        return switch (first) {
            case "note" -> Kind.NOTE;
            case "date", "today" -> Kind.DATE;
            case "time" -> Kind.TIME;
            case "datetime", "start", "end" -> Kind.DATETIME;
            case "select_multiple" -> Kind.SELECT_MULTIPLE;
            case "geopoint" -> Kind.GEOPOINT;
            case "decimal" -> Kind.DECIMAL;
            case "image", "audio", "video", "file", "comments" -> Kind.MEDIA;
            default -> Kind.OTHER;
        };
    }

    // ---- submissions ----

    private List<Parsed> parseAll(List<Submission> submissions) {
        Objects.requireNonNull(submissions, "submissions");
        List<Parsed> parsed = new ArrayList<>();
        Map<String, List<String>> loaded = new HashMap<>();
        for (Submission submission : submissions) {
            Objects.requireNonNull(submission, "submission");
            parsed.add(parse(submission, loaded));
        }
        Map<String, Set<String>> held = new HashMap<>();
        for (Parsed p : parsed) {
            findLoaded(rootItems, p.root(), held);
        }
        held.forEach((xpath, values) -> loaded.put(xpath, values.stream().sorted(VALUES).toList()));
        return parsed;
    }

    /** Integers first, in ascending order, then the other values. */
    private static final Comparator<String> VALUES = Comparator
            .comparing((String value) -> !value.matches("-?\\d+"))
            .thenComparing(value -> value.matches("-?\\d+") ? new BigInteger(value) : BigInteger.ZERO)
            .thenComparing(Comparator.naturalOrder());

    /** Adds the values that the select_multiple questions with search() hold. */
    private static void findLoaded(List<Item> items, Element context, Map<String, Set<String>> held) {
        for (Item item : items) {
            if (item instanceof Column c && c.kind() == Kind.SELECT_MULTIPLE && c.choices() == null) {
                Element element = resolve(context, c.rel());
                if (element != null) {
                    held.computeIfAbsent(c.xpath(), x -> new HashSet<>()).addAll(items(element.getTextContent()));
                }
            } else if (item instanceof Repeat r) {
                List<Element> instances = instances(context, r);
                if (instances != null) {
                    instances.forEach(instance -> findLoaded(r.items, instance, held));
                }
            }
        }
    }

    private static List<String> values(Column c, Map<String, List<String>> loaded) {
        return c.choices() != null ? c.choices() : loaded.getOrDefault(c.xpath(), List.of());
    }

    private Parsed parse(Submission submission, Map<String, List<String>> loaded) {
        Element root = root(submission);
        if (!localName(root).equals(rootName)) {
            throw invalid(submission, "the root element is " + localName(root) + ", not " + rootName);
        }
        if (!root.hasAttribute("id") || !root.getAttribute("id").equals(formId)) {
            throw invalid(submission, "the root element's id is not " + formId);
        }
        Element meta = child(root, "meta");
        Element instanceName = meta == null ? null : child(meta, "instanceName");
        // SurveyCTO drops the trailing spaces of instance names.
        return new Parsed(root, instanceId(submission, root),
                instanceName == null ? "" : withoutEndSpaces(instanceName.getTextContent()), notesOf(submission),
                submission.number(), Duration.between(submission.start(), submission.end()).toSeconds(), loaded);
    }

    /** The root element of a submission's instance. */
    static Element root(Submission submission) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            DocumentBuilder builder = factory.newDocumentBuilder();
            builder.setErrorHandler(null);
            return builder.parse(new InputSource(new StringReader(submission.instanceXml()))).getDocumentElement();
        } catch (ParserConfigurationException | SAXException | IOException e) {
            throw invalid(submission, "the instance is not well-formed XML (" + e.getMessage() + ")");
        }
    }

    static String instanceId(Submission submission, Element root) {
        Element meta = child(root, "meta");
        Element instanceId = meta == null ? null : child(meta, "instanceID");
        if (instanceId == null) {
            throw invalid(submission, "the instance has no meta/instanceID element");
        }
        return instanceId.getTextContent();
    }

    private static IllegalArgumentException invalid(Submission submission, String reason) {
        return new IllegalArgumentException("submission " + submission.number() + ": " + reason);
    }

    private static String localName(Node node) {
        return node.getLocalName() != null ? node.getLocalName() : node.getNodeName();
    }

    private static Element child(Element parent, String name) {
        for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element e && localName(e).equals(name)) {
                return e;
            }
        }
        return null;
    }

    private static Element resolve(Element context, List<String> rel) {
        Element current = context;
        for (int i = 0; current != null && i < rel.size(); i++) {
            current = child(current, rel.get(i));
        }
        return current;
    }

    /** The instances of {@code repeat} in {@code context}, or null when their containing element is absent. */
    private static List<Element> instances(Element context, Repeat repeat) {
        if (context == null) {
            return null;
        }
        Element parent = resolve(context, repeat.rel.subList(0, repeat.rel.size() - 1));
        if (parent == null) {
            return null;
        }
        String name = repeat.rel.get(repeat.rel.size() - 1);
        List<Element> result = new ArrayList<>();
        for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element e && localName(e).equals(name)) {
                result.add(e);
            }
        }
        return result;
    }

    // ---- layouts ----

    private static void findMaxima(List<Item> items, Element context, Map<Repeat, Integer> maxima) {
        for (Item item : items) {
            if (item instanceof Repeat r) {
                List<Element> list = instances(context, r);
                int size = list == null ? 0 : list.size();
                maxima.merge(r, size, Math::max);
                if (list != null) {
                    for (Element instance : list) {
                        findMaxima(r.items, instance, maxima);
                    }
                }
            }
        }
    }

    private static void wideHeader(List<Item> items, String suffix, Map<Repeat, Integer> maxima,
                                   Map<String, List<String>> loaded, List<String> out) {
        for (Item item : items) {
            if (item instanceof Column c) {
                for (String name : columnNames(c, loaded)) {
                    out.add(name + suffix);
                }
            } else if (item instanceof Repeat r) {
                if (r.counted) {
                    out.add(r.name + "_count" + suffix);
                }
                for (int k = 1; k <= maxima.getOrDefault(r, 0); k++) {
                    wideHeader(r.items, suffix + "_" + k, maxima, loaded, out);
                }
            }
        }
    }

    private void wideCells(List<Item> items, Element context, String suffix, Parsed p,
                           Map<Repeat, Integer> maxima, List<String> out) {
        for (Item item : items) {
            if (item instanceof Column c) {
                out.addAll(cells(c, context, suffix, p));
            } else if (item instanceof Repeat r) {
                List<Element> list = instances(context, r);
                if (r.counted) {
                    out.add(count(r, context, list));
                }
                for (int k = 1; k <= maxima.getOrDefault(r, 0); k++) {
                    Element instance = list != null && k <= list.size() ? list.get(k - 1) : null;
                    wideCells(r.items, instance, suffix + "_" + k, p, maxima, out);
                }
            }
        }
    }

    private static void longHeader(List<Item> items, Map<String, List<String>> loaded, List<String> out) {
        for (Item item : items) {
            if (item instanceof Column c) {
                out.addAll(columnNames(c, loaded));
            } else if (item instanceof Repeat r) {
                if (r.counted) {
                    out.add(r.name + "_count");
                }
                out.add("SET-OF-" + r.name);
            }
        }
    }

    private void longCells(List<Item> items, Element context, String suffix, String key, Parsed p,
                           List<String> out) {
        for (Item item : items) {
            if (item instanceof Column c) {
                out.addAll(cells(c, context, suffix, p));
            } else if (item instanceof Repeat r) {
                List<Element> list = instances(context, r);
                if (r.counted) {
                    out.add(count(r, context, list));
                }
                out.add(list == null || list.isEmpty() ? "" : key + "/" + r.path);
            }
        }
    }

    private void collectInstances(List<Item> items, Element context, String suffix, String key, Parsed p,
                                  Map<Repeat, List<List<String>>> rows) {
        for (Item item : items) {
            if (item instanceof Repeat r) {
                List<Element> list = instances(context, r);
                if (list == null) {
                    continue;
                }
                for (int k = 1; k <= list.size(); k++) {
                    Element instance = list.get(k - 1);
                    String instanceKey = key + "/" + r.path + "[" + k + "]";
                    List<String> row = new ArrayList<>();
                    longCells(r.items, instance, suffix + "_" + k, instanceKey, p, row);
                    row.addAll(List.of(key, instanceKey, key + "/" + r.path));
                    rows.get(r).add(row);
                    collectInstances(r.items, instance, suffix + "_" + k, instanceKey, p, rows);
                }
            }
        }
    }

    private static List<String> columnNames(Column c, Map<String, List<String>> loaded) {
        List<String> names = new ArrayList<>();
        switch (c.kind()) {
            case SELECT_MULTIPLE -> {
                names.add(c.name());
                for (String value : values(c, loaded)) {
                    names.add(c.name() + "_" + value.replace('-', '_'));
                }
            }
            case GEOPOINT -> {
                for (String part : GEOPOINT_PARTS) {
                    names.add(c.name() + part);
                }
            }
            case NOTE -> {
                names.add(c.name() + "__shown");
                names.add(c.name() + "__final");
            }
            default -> names.add(c.name());
        }
        return names;
    }

    // ---- cell values ----

    private List<String> cells(Column c, Element context, String suffix, Parsed p) {
        if (c.kind() == Kind.NOTE) {
            NoteDisplay note = p.notes().get(c.xpath() + suffix);
            return note == null ? List.of("", "") : List.of(note.shown() ? "1" : "0", note.atEnd() ? "1" : "0");
        }
        Element element = context == null ? null : resolve(context, c.rel());
        String stored = element == null ? "" : withoutEndSpaces(element.getTextContent());
        switch (c.kind()) {
            case SELECT_MULTIPLE -> {
                List<String> cells = new ArrayList<>();
                cells.add(stored);
                Set<String> selected = new HashSet<>(items(stored));
                // A relevant question left blank keeps its element: its dummies are 0, not empty.
                for (String value : values(c, p.loaded())) {
                    cells.add(element == null ? "" : selected.contains(value) ? "1" : "0");
                }
                return cells;
            }
            case GEOPOINT -> {
                List<String> parts = items(stored);
                List<String> cells = new ArrayList<>();
                for (int i = 0; i < GEOPOINT_PARTS.length; i++) {
                    cells.add(i < parts.size() ? parts.get(i) : "");
                }
                return cells;
            }
            case DATE -> {
                return List.of(formatDate(stored));
            }
            case TIME -> {
                return List.of(formatTime(stored));
            }
            case DATETIME -> {
                return List.of(formatDateTimeValue(stored));
            }
            case MEDIA -> {
                return List.of(stored.isEmpty() ? "" : attachmentUrl(p.id(), stored));
            }
            case TEXT_AUDIT -> {
                String file = "TA_" + uuid(p.id()) + ".csv";
                if (audit != null) {
                    return List.of(audit.has(p.number(), p.root()) ? "media\\" + file : "");
                }
                return List.of(element == null ? "" : attachmentUrl(p.id(), file));
            }
            case AUDIO_AUDIT -> {
                String file = element == null ? null : recordings.file(c.xpath(), uuid(p.id()), p.open(),
                        name -> hasField(p.root(), name));
                return List.of(file == null ? "" : attachmentUrl(p.id(), file));
            }
            case CONVERSATION -> { // Amendment 6
                return List.of(element == null ? "" : attachmentUrl(p.id(),
                        "CV_" + uuid(p.id()) + "_PERIOD_" + periods.get(c.xpath()) + ".csv"));
            }
            case DECIMAL -> {
                return List.of(formatDecimal(stored));
            }
            default -> {
                return List.of(stored);
            }
        }
    }

    /** {@code text} without the spaces (U+0020 only) at its end, which SurveyCTO does not export (Amendment 7). */
    private static String withoutEndSpaces(String text) {
        int end = text.length();
        while (end > 0 && text.charAt(end - 1) == ' ') {
            end--;
        }
        return text.substring(0, end);
    }

    /** A whole number without decimal part or exponent, anything else as it is (Amendment 7). */
    private static String formatDecimal(String stored) {
        if (!DECIMAL_NUMBER.matcher(stored).matches()) {
            return stored;
        }
        try {
            BigDecimal number = new BigDecimal(stored).stripTrailingZeros();
            // An exponent that no stored number can have must not give a text of millions of digits.
            return number.scale() > 0 || number.scale() < -MAX_EXPONENT ? stored : number.toPlainString();
        } catch (ArithmeticException | NumberFormatException e) {
            return stored;
        }
    }

    /** The setting period of a sensor stream, 1 when it is not a whole number. */
    private static String period(String appearance) {
        for (String setting : appearance.split(";")) {
            String[] parts = setting.split("=", 2);
            if (parts.length == 2 && parts[0].strip().equals("period") && parts[1].strip().matches("[0-9]+")) {
                return new BigInteger(parts[1].strip()).toString();
            }
        }
        return "1";
    }

    /** Whether an element of that name is below {@code parent}. */
    private static boolean hasField(Element parent, String name) {
        for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element e && (localName(e).equals(name) || hasField(e, name))) {
                return true;
            }
        }
        return false;
    }

    static boolean isAudioAudit(String type) {
        return kind(type) == Kind.AUDIO_AUDIT;
    }

    /** The count of a repeat whose instances in {@code context} are {@code list} (Amendment 5). */
    private static String count(Repeat r, Element context, List<Element> list) {
        if (list == null) {
            return "";
        }
        if (r.count.down() != null) {
            Node from = context;
            for (int i = 0; i < r.count.up() && from != null; i++) {
                from = from.getParentNode();
            }
            Element field = from instanceof Element e ? resolve(e, r.count.down()) : null;
            String text = field == null ? "" : field.getTextContent().strip();
            if (text.matches("\\d+(\\.0*)?")) {
                return new BigInteger(text.replaceAll("\\..*", "")).toString();
            }
        }
        return String.valueOf(list.size());
    }

    /** An instance ID without its prefix. */
    static String uuid(String id) {
        return id.startsWith("uuid:") ? id.substring(5) : id;
    }

    /** The metadata columns that end every row of the wide and main long files. */
    private List<String> metadataHeader() {
        return hasInstanceName ? List.of("instanceID", "instanceName", "formdef_version", "KEY")
                : List.of("instanceID", "formdef_version", "KEY");
    }

    private List<String> metadataCells(Parsed p) {
        String formdef = p.root().hasAttribute("version") ? p.root().getAttribute("version") // spec 08, A3
                : version == null ? "" : version;
        return hasInstanceName ? List.of(p.id(), p.instanceName(), formdef, p.id()) : List.of(p.id(), formdef, p.id());
    }

    private static List<String> items(String value) {
        List<String> items = new ArrayList<>();
        for (String item : value.split(" ")) {
            if (!item.isEmpty()) {
                items.add(item);
            }
        }
        return items;
    }

    private String attachmentUrl(String instanceId, String file) {
        return "https://" + serverName + ".surveycto.com/view/submission-attachment/?uuid="
                + URLEncoder.encode(instanceId, StandardCharsets.UTF_8)
                + "&file=" + URLEncoder.encode(file, StandardCharsets.UTF_8);
    }

    private static String formatDate(String stored) {
        Matcher m = DATE_VALUE.matcher(stored);
        if (!m.matches()) {
            return stored;
        }
        LocalDate date = date(m, 1);
        return date == null ? stored : formatDate(date);
    }

    private static String formatTime(String stored) {
        Matcher m = TIME_VALUE.matcher(stored);
        if (!m.matches()) {
            return stored;
        }
        LocalTime time = time(m, 1);
        return time == null ? stored : formatTime(time);
    }

    static String formatDateTimeValue(String stored) {
        Matcher m = DATETIME_VALUE.matcher(stored);
        if (!m.matches()) {
            return stored;
        }
        LocalDate date = date(m, 1);
        LocalTime time = time(m, 4);
        return date == null || time == null ? stored : formatDate(date) + " " + formatTime(time);
    }

    private static LocalDate date(Matcher m, int group) {
        try {
            return LocalDate.of(Integer.parseInt(m.group(group)), Integer.parseInt(m.group(group + 1)),
                    Integer.parseInt(m.group(group + 2)));
        } catch (DateTimeException e) {
            return null;
        }
    }

    private static LocalTime time(Matcher m, int group) {
        try {
            String seconds = m.group(group + 2);
            return LocalTime.of(Integer.parseInt(m.group(group)), Integer.parseInt(m.group(group + 1)),
                    seconds == null ? 0 : Integer.parseInt(seconds));
        } catch (DateTimeException e) {
            return null;
        }
    }

    private static String formatDateTime(LocalDateTime value) {
        return formatDate(value.toLocalDate()) + " " + formatTime(value.toLocalTime());
    }

    private static String formatDate(LocalDate date) {
        return MONTHS[date.getMonthValue() - 1] + " " + date.getDayOfMonth() + ", " + date.getYear();
    }

    private static String formatTime(LocalTime time) {
        int hour = time.getHour() % 12 == 0 ? 12 : time.getHour() % 12;
        return String.format(Locale.ROOT, "%d:%02d:%02d %s", hour, time.getMinute(), time.getSecond(),
                time.getHour() < 12 ? "AM" : "PM");
    }

    // ---- CSV ----

    private String fileTitle() {
        return title.replaceAll("[\\\\/:*?\"<>|]", "_");
    }

    static String csv(List<List<String>> rows) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < rows.size(); i++) {
            if (i > 0) {
                out.append('\n');
            }
            List<String> row = rows.get(i);
            for (int j = 0; j < row.size(); j++) {
                if (j > 0) {
                    out.append(',');
                }
                out.append(quote(row.get(j)));
            }
        }
        return out.toString();
    }

    private static String quote(String cell) {
        if (cell.indexOf(',') < 0 && cell.indexOf('"') < 0 && cell.indexOf('\r') < 0 && cell.indexOf('\n') < 0) {
            return cell;
        }
        return '"' + cell.replace("\"", "\"\"") + '"';
    }
}
