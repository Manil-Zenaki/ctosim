package ctosim;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.SortedMap;
import java.util.SplittableRandom;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/** The text audit files of a form's submissions. See specs/16-text-audits.md. */
public final class TextAudit {

    private static final Pattern SHARE = Pattern.compile("p=(\\d+(\\.\\d*)?|\\.\\d+)");
    private static final String SEPARATOR = "]|[";
    private static final DateTimeFormatter DEVICE_TIME =
            DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSSxx", Locale.ROOT);

    /** The paths of the form's text audits, step by step, without the root. */
    private final List<List<String>> fields;
    private final boolean eventLog;
    private final boolean choices;
    private final double share;
    private final long seed;
    private final ZoneId zone;

    private TextAudit(List<FieldInfo> audits, SimulationConfig config) {
        List<List<String>> paths = new ArrayList<>();
        for (FieldInfo field : audits) {
            List<String> steps = List.of(field.xpath().replaceFirst("^/", "").split("/"));
            paths.add(steps.subList(1, steps.size()));
        }
        this.fields = paths;
        this.seed = config.seed();
        this.zone = config.timeZone();
        List<String> options = List.of(
                audits.get(0).appearance().replaceAll("\\s+", "").toLowerCase(Locale.ROOT).split(";"));
        this.eventLog = options.contains("eventlog");
        this.choices = options.contains("choices");
        double read = 1;
        for (String option : options) {
            Matcher p = SHARE.matcher(option);
            if (p.matches()) {
                double percentage = Double.parseDouble(p.group(1));
                read = percentage <= 100 ? percentage / 100 : 1;
                break;
            }
        }
        this.share = read;
    }

    /** Empty when text audits are not asked for, or when the form has none. */
    public static Optional<TextAudit> of(FieldCatalog catalog, SimulationConfig config) {
        Objects.requireNonNull(catalog, "catalog");
        Objects.requireNonNull(config, "config");
        List<FieldInfo> audits = catalog.fields().stream()
                .filter(field -> field.type().trim().toLowerCase(Locale.ROOT).matches("text\\s+audit")).toList();
        return config.textAudits() && !audits.isEmpty() ? Optional.of(new TextAudit(audits, config)) : Optional.empty();
    }

    public boolean eventLog() {
        return eventLog;
    }

    public boolean choices() {
        return choices;
    }

    /** The probability that a submission is audited. */
    public double share() {
        return share;
    }

    public String fileName(Submission submission) {
        Objects.requireNonNull(submission, "submission");
        return fileName(submission, SurveyCtoExporter.root(submission));
    }

    private static String fileName(Submission submission, Element root) {
        return "TA_" + SurveyCtoExporter.uuid(SurveyCtoExporter.instanceId(submission, root)) + ".csv";
    }

    /** The files, by name, of the submissions audited. */
    public SortedMap<String, String> files(List<Submission> submissions) {
        Objects.requireNonNull(submissions, "submissions");
        SortedMap<String, String> files = new TreeMap<>();
        for (Submission submission : submissions) {
            Element root = SurveyCtoExporter.root(Objects.requireNonNull(submission, "submission"));
            if (has(submission.number(), root)) {
                files.put(fileName(submission, root), csv(submission));
            }
        }
        return files;
    }

    /** Whether the submission of this number and instance has a file. */
    boolean has(int number, Element root) {
        return new SplittableRandom(FormWalker.seed(seed, number, FormWalker.AUDIT_STREAM + 3)).nextDouble() < share
                && fields.stream().anyMatch(path -> holds(root, path));
    }

    /** Whether an element has a descendant at {@code path}; the engine leaves irrelevant ones out. */
    private static boolean holds(Element parent, List<String> path) {
        if (path.isEmpty()) {
            return true;
        }
        for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element child && path.get(0).equals(child.getLocalName())
                    && holds(child, path.subList(1, path.size()))) {
                return true;
            }
        }
        return false;
    }

    public String csv(Submission submission) {
        Objects.requireNonNull(submission, "submission");
        StringBuilder csv = new StringBuilder();
        List<String> header = eventLog
                ? List.of("Device time", "Form time (ms)", "Field name", "Event", "Duration (ms)")
                : List.of("Field name", "Total duration (seconds)", "First appeared (seconds into survey)");
        line(csv, header, "Choice values", "Choice labels");
        if (eventLog) {
            for (AuditEvent event : submission.audit()) {
                boolean visit = event.type() == AuditEvent.Type.VISIT;
                line(csv, List.of(DEVICE_TIME.format(event.at().atZone(zone)), Long.toString(event.formTime()),
                        event.field(), name(event.type()), visit ? Long.toString(event.duration()) : ""), event);
            }
            return csv.toString();
        }
        Map<String, AuditEvent> first = new LinkedHashMap<>();
        Map<String, Long> total = new LinkedHashMap<>();
        for (AuditEvent event : submission.audit()) {
            if (event.type() == AuditEvent.Type.VISIT) {
                first.putIfAbsent(event.field(), event);
                total.merge(event.field(), event.duration(), Long::sum);
            }
        }
        first.forEach((field, event) ->
                line(csv, List.of(field, seconds(total.get(field)), seconds(event.formTime())), event));
        return csv.toString();
    }

    private static String name(AuditEvent.Type type) {
        return switch (type) {
            case START -> "Start form";
            case VISIT -> "Visit field";
            case EXIT -> "Exit form";
            case REOPEN -> "Reopen form";
            case FINALIZE -> "Finalize form";
        };
    }

    private static String seconds(long millis) {
        return BigDecimal.valueOf(millis, 3).setScale(0, RoundingMode.HALF_UP).toPlainString();
    }

    private void line(StringBuilder csv, List<String> cells, AuditEvent event) {
        line(csv, cells, String.join(SEPARATOR, event.choiceValues()), String.join(SEPARATOR, event.choiceLabels()));
    }

    private void line(StringBuilder csv, List<String> cells, String values, String labels) {
        List<String> all = new ArrayList<>(cells);
        if (choices) {
            all.add(values);
            all.add(labels);
        }
        for (int i = 0; i < all.size(); i++) {
            csv.append(i == 0 ? "\"" : ",\"").append(all.get(i).replace("\"", "\"\"")).append('"');
        }
        csv.append('\n');
    }
}
