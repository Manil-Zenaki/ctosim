package ctosim;

import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** The ctosim command: XLSForm to simulated SurveyCTO exports. See specs/10-cli.md. */
public final class Cli {

    static final String USAGE = String.join("\n",
            "Usage: ctosim FORM [options]",
            "  FORM                    SurveyCTO XLSForm (.xlsx) or converted XForm (.xml with its .fields.json)",
            "  -c, --config FILE       simulation configuration (JSON)",
            "  -n, --submissions N     number of submissions (1 to 1000000)",
            "  -s, --seed N            seed",
            "  -o, --output DIR        output directory (default: ctosim-out/<FORM name>)",
            "  -m, --media DIR         attached files (default: FORM's directory)",
            "      --server NAME       server name in attachment URLs (default: example)",
            "      --python EXE        Python used to convert an XLSForm (default: $CTOSIM_PYTHON or python)",
            "      --fake-attachments  invent the attached files (preload) the form reads but the media lacks",
            "      --id NAME           question holding the survey id: each submission gets its own value",
            "      --problems          inject fieldwork problems and list them in answer-key.csv",
            "      --export-notes      add columns that tell which notes were displayed, and count them in the report",
            "      --text-audits       write the text audits of a form that has a text audit field, in media/",
            "      --backcheck FORM    also simulate the back-check of the survey with this second form (.xlsx or .xml)",
            "  -h, --help              show this help");

    static final String REPORT = "run-report.txt";
    /** The answer key of injected problems (spec 10, Amendment 5). */
    static final String ANSWER_KEY = "answer-key.csv";
    /** The back-check's differences, and the do-file that compares them with IPA's command. */
    private static final String DIFFERENCES = "differences.csv";
    private static final String DO_FILE = "ipabcstats.do";
    private static final Set<String> SIMULATED_FUNCTIONS = Set.of("duration", "username");
    private static final Set<String> OPTIONS = Set.of("-c", "--config", "-n", "--submissions", "-s", "--seed",
            "-o", "--output", "-m", "--media", "--server", "--python", "--id", "--backcheck");
    /** Where the back-check's files go, in the output directory (spec 10, Amendment 8). */
    static final String BACK_CHECK = "backcheck";
    /** Where the text audits go (spec 16). */
    private static final String MEDIA = "media";
    /** White space that a name must not start or end with (spec 04, Amendment 4). */
    private static final java.util.regex.Pattern EDGE_SPACE = java.util.regex.Pattern.compile("^[ \t\r\n\f]|[ \t\r\n\f]$");
    private static final DateTimeFormatter ISO = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss", Locale.ROOT);

    private Cli() {
    }

    /** A usage problem: exit status 2. */
    private static final class UsageException extends Exception {
        UsageException(String message) {
            super(message);
        }
    }

    /** An input or output problem: exit status 1. */
    private static final class RunException extends Exception {
        RunException(String message) {
            super(message);
        }
    }

    private record Options(Path form, boolean xlsx, Path config, Integer submissions, Long seed, Path output,
                           Path media, String server, String python, boolean fakeAttachments, String id,
                           boolean problems, boolean exportNotes, boolean textAudits, Path backCheck) { }

    /** Where fictitious attached files are written, in the output directory (spec 10, Amendment 2). */
    static final String FAKE_DIRECTORY = "attachments";

    public static int run(String[] args, PrintStream out, PrintStream err) {
        Objects.requireNonNull(args, "args");
        Objects.requireNonNull(out, "out");
        Objects.requireNonNull(err, "err");
        for (String arg : args) {
            Objects.requireNonNull(arg, "argument");
            if (arg.equals("-h") || arg.equals("--help")) {
                out.println(USAGE);
                return 0;
            }
        }
        Options options;
        try {
            options = parse(args);
        } catch (UsageException e) {
            err.println(e.getMessage());
            err.println(USAGE);
            return 2;
        }
        try {
            String[] summary = simulate(options);
            for (String line : summary) {
                out.println(line);
            }
            return 0;
        } catch (RunException e) {
            err.println("ctosim: " + e.getMessage());
            return 1;
        } catch (RuntimeException e) {
            err.println("ctosim: the run failed (" + e.getMessage() + ")");
            return 1;
        }
    }

    public static void main(String[] args) {
        // UTF-8, so that file names with accents reach a calling program intact.
        PrintStream out = new PrintStream(new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8);
        PrintStream err = new PrintStream(new FileOutputStream(FileDescriptor.err), true, StandardCharsets.UTF_8);
        System.exit(run(args, out, err));
    }

    // ---- arguments ----

    private static Options parse(String[] args) throws UsageException {
        String form = null;
        String config = null;
        String submissions = null;
        String seed = null;
        String output = null;
        String media = null;
        String server = "example";
        String python = null;
        boolean fake = false;
        String id = null;
        boolean problems = false;
        boolean exportNotes = false;
        boolean textAudits = false;
        String backCheck = null;
        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            if (arg.equals("--fake-attachments")) {
                fake = true;
                continue;
            }
            if (arg.equals("--export-notes")) {
                if (exportNotes) {
                    throw new UsageException("option --export-notes is given twice");
                }
                exportNotes = true;
                continue;
            }
            if (arg.equals("--text-audits")) {
                if (textAudits) {
                    throw new UsageException("option --text-audits is given twice");
                }
                textAudits = true;
                continue;
            }
            if (arg.equals("--problems")) {
                if (problems) {
                    throw new UsageException("option --problems is given twice");
                }
                problems = true;
                continue;
            }
            if (arg.startsWith("-") && arg.length() > 1) {
                if (!OPTIONS.contains(arg)) {
                    throw new UsageException("unknown option " + arg);
                }
                if (i + 1 >= args.length) {
                    throw new UsageException("option " + arg + " needs a value");
                }
                String value = args[++i];
                switch (arg) {
                    case "-c", "--config" -> config = value;
                    case "-n", "--submissions" -> submissions = value;
                    case "-s", "--seed" -> seed = value;
                    case "-o", "--output" -> output = value;
                    case "-m", "--media" -> media = value;
                    case "--server" -> server = value;
                    case "--python" -> python = value;
                    case "--id" -> {
                        if (id != null) {
                            throw new UsageException("option --id is given twice");
                        }
                        if (value.isEmpty() || EDGE_SPACE.matcher(value).find()) {
                            throw new UsageException("--id must be a question name without white space at its ends, not '"
                                    + value + "'");
                        }
                        id = value;
                    }
                    case "--backcheck" -> {
                        if (backCheck != null) {
                            throw new UsageException("option --backcheck is given twice");
                        }
                        if (!isXlsx(value) && !value.toLowerCase(Locale.ROOT).endsWith(".xml")) {
                            throw new UsageException("--backcheck must be an XLSForm (.xlsx) or an XForm (.xml), not '"
                                    + value + "'");
                        }
                        backCheck = value;
                    }
                    default -> throw new UsageException("unknown option " + arg);
                }
            } else if (form == null) {
                form = arg;
            } else {
                throw new UsageException("only one FORM is allowed (got " + form + " and " + arg + ")");
            }
        }
        if (form == null) {
            throw new UsageException("FORM is missing");
        }
        String lower = form.toLowerCase(Locale.ROOT);
        boolean xlsx = isXlsx(form);
        if (!xlsx && !lower.endsWith(".xml")) {
            throw new UsageException("FORM must be an XLSForm (.xlsx) or an XForm (.xml): " + form);
        }
        Integer n = null;
        if (submissions != null) {
            try {
                n = Integer.parseInt(submissions);
            } catch (NumberFormatException e) {
                n = null;
            }
            if (n == null || n < 1 || n > SimulationConfig.MAX_SUBMISSIONS) {
                throw new UsageException("-n must be an integer from 1 to " + SimulationConfig.MAX_SUBMISSIONS
                        + ", not " + submissions);
            }
        }
        Long s = null;
        if (seed != null) {
            try {
                s = Long.parseLong(seed);
            } catch (NumberFormatException e) {
                throw new UsageException("-s must be an integer, not " + seed);
            }
        }
        Path formPath = Path.of(form);
        String base = formPath.getFileName().toString();
        base = base.substring(0, base.length() - (xlsx ? 5 : 4));
        Path out = output != null ? Path.of(output) : Path.of("ctosim-out", base);
        Path parent = formPath.toAbsolutePath().getParent();
        Path mediaDir = media != null ? Path.of(media) : parent;
        if (python == null) {
            String env = System.getenv("CTOSIM_PYTHON");
            python = env == null || env.isEmpty() ? "python" : env;
        }
        return new Options(formPath, xlsx, config == null ? null : Path.of(config), n, s, out, mediaDir, server, python,
                fake, id, problems, exportNotes, textAudits, backCheck == null ? null : Path.of(backCheck));
    }

    private static boolean isXlsx(String form) {
        return form.toLowerCase(Locale.ROOT).endsWith(".xlsx");
    }

    // ---- the run ----

    private static String[] simulate(Options o) throws RunException {
        SimulationConfig config = SimulationConfig.defaults();
        if (o.config() != null) {
            try {
                config = SimulationConfig.load(o.config());
            } catch (ConfigException e) {
                throw new RunException(e.getMessage());
            }
        }
        if (o.submissions() != null) {
            config = config.withSubmissions(o.submissions());
        }
        if (o.seed() != null) {
            config = config.withSeed(o.seed());
        }
        if (o.id() != null) {
            config = config.withId(o.id());
        }
        if (o.problems() && config.problems().isEmpty()) {
            config = config.withProblems(ProblemRates.defaults()); // spec 10, Amendment 5
        }
        if (o.exportNotes()) {
            config = config.withExportNotes(true); // spec 10, Amendment 7
        }
        if (o.textAudits()) {
            config = config.withTextAudits(true); // spec 16
        }
        if (!Files.isRegularFile(o.form())) {
            throw new RunException(o.form() + ": the form file does not exist");
        }
        try {
            Files.createDirectories(o.output());
        } catch (IOException e) {
            throw new RunException(o.output() + ": the output directory cannot be created (" + e + ")");
        }

        List<String> warnings = new ArrayList<>();
        Source source = source(o, o.form(), o.output(), warnings);
        Path xform = source.xform();
        Path catalogPath = source.catalog();

        LoadedForm form;
        FieldCatalog catalog;
        try {
            form = FormLoader.load(xform, o.media());
        } catch (FormLoadException e) {
            throw new RunException(e.getMessage());
        }
        FakeAttachments fake = null;
        if (o.fakeAttachments()) {
            fake = FakeAttachments.of(form, config.seed(), config.id().orElse(null), config.submissions());
            if (!fake.files().isEmpty()) {
                form = withFakeAttachments(o, xform, fake, true);
                for (Map.Entry<String, List<String>> key : fake.keyAnswers().entrySet()) {
                    config = config.withFieldIfAbsent(key.getKey(), keyOverride(key.getValue()));
                }
            }
        }
        try {
            catalog = FieldCatalog.load(catalogPath);
        } catch (IOException e) {
            throw new RunException(e.getMessage());
        }
        loadingWarnings(form, warnings);
        List<String> backCheckWarnings = new ArrayList<>();
        SecondForm second = o.backCheck() == null ? null
                : secondForm(o, config, fake != null && !fake.files().isEmpty(), backCheckWarnings);
        if (second == null && config.backCheck().isPresent()) {
            backCheckWarnings.add("the configuration has the key backcheck, but the back-check needs its form (--backcheck)");
        }
        Fieldwork fieldwork = new Fieldwork(form, config); // spec 10, Amendment 4
        warnings.addAll(fieldwork.configWarnings());
        List<Submission> submissions = fieldwork.walkAll();
        for (Submission s : submissions) {
            warnings.addAll(s.warnings());
        }
        warnings.addAll(fieldwork.warnings());

        java.util.Optional<TextAudit> audit = TextAudit.of(catalog, config); // spec 16
        if (config.textAudits() && audit.isEmpty()) {
            warnings.add("text audits were asked for, but the form has no text audit field");
        }
        List<String> audits;
        SurveyCtoExporter exporter;
        Map<String, String> longFiles;
        try {
            exporter = exporter(catalog, form, o, config);
            longFiles = exporter.longFiles(submissions);
        } catch (IllegalArgumentException e) {
            throw new RunException(e.getMessage());
        }
        try {
            exporter.writeAll(submissions, o.output());
            audits = writeTextAudits(audit, submissions, o.output());
        } catch (IOException e) {
            throw new RunException(o.output() + ": the exports cannot be written (" + e + ")");
        }

        BackCheckOutput backCheck = null;
        if (second != null) { // spec 10, Amendment 8
            backCheck = backCheck(o, form, catalog, config, second, submissions, fieldwork, exporter, backCheckWarnings);
            backCheckWarnings.replaceAll(w -> "back-check: " + w);
        }
        warnings.addAll(backCheckWarnings);

        List<String> files = new ArrayList<>();
        files.add(exporter.wideFileName());
        files.addAll(longFiles.keySet());
        long problems = -1; // no problems injected
        if (config.problems().isPresent()) { // spec 10, Amendment 5
            Path key = o.output().resolve(ANSWER_KEY);
            try {
                Files.writeString(key, AnswerKey.csv(fieldwork.problems()), StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new RunException(key + ": the answer key cannot be written (" + e + ")");
            }
            files.add(ANSWER_KEY);
            problems = fieldwork.problems().stream().mapToInt(InjectedProblem::submission).distinct().count();
        }
        List<String> fakeNames = new ArrayList<>();
        if (fake != null) {
            for (String name : fake.files().keySet()) {
                fakeNames.add(name + ".csv");
                files.add(FAKE_DIRECTORY + "/" + name + ".csv"); // after the long files (spec 10, Amendment 2)
            }
        }
        if (second != null) {
            for (String name : second.fakeNames()) {
                fakeNames.add(name + ".csv");
                files.add(FAKE_DIRECTORY + "/" + name + ".csv");
            }
        }
        if (o.xlsx()) {
            files.add("form.xml");
            files.add("form.fields.json");
        }
        files.addAll(audits);
        if (backCheck != null) {
            backCheck.files().forEach(name -> files.add(BACK_CHECK + "/" + name));
        }
        files.add(REPORT);
        Map<String, List<UnsatisfiedConstraint>> byQuestion = unsatisfiedByQuestion(submissions);
        List<String> unsatisfied = unsatisfiedSection(byQuestion, catalog, config.submissions());
        Map<String, List<FormError>> byField = formErrorsByField(submissions);
        List<String> formErrors = formErrorsSection(byField, catalog, config.submissions());
        String report = report(o, form, config, files, warnings, fakeNames, formErrors, unsatisfied,
                repairedSection(submissions, catalog, config.submissions()),
                config.exportNotes() ? notesSection(submissions, catalog, config.submissions()) : List.of(), problems,
                backCheck == null ? List.of() : backCheck.section());
        try {
            Files.writeString(o.output().resolve(REPORT), report, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new RunException(o.output().resolve(REPORT) + ": the run report cannot be written (" + e + ")");
        }
        String[] lines = {
            "Simulated " + config.submissions() + " submissions of " + form.formId() + " into " + o.output(),
            warnings.size() + " warnings; see " + REPORT};
        List<String> all = new ArrayList<>(List.of(lines));
        if (backCheck != null) {
            all.add(backCheck.summary());
        }
        if (problems >= 0) {
            all.add(problems + " submissions with an injected problem; see " + ANSWER_KEY);
        }
        if (!unsatisfied.isEmpty()) {
            List<String> fields = new ArrayList<>();
            for (List<UnsatisfiedConstraint> records : byQuestion.values()) {
                fields.add(records.get(0).field());
            }
            all.add(fields.size() + " questions whose constraints could not be satisfied: "
                    + String.join(", ", fields) + "; see " + REPORT);
        }
        if (!fakeNames.isEmpty()) {
            all.add("Fictitious attachments, with invented content: " + String.join(", ", fakeNames)
                    + " (in " + FAKE_DIRECTORY + "/)");
        }
        if (!formErrors.isEmpty()) {
            List<String> fields = new ArrayList<>();
            for (List<FormError> records : byField.values()) {
                fields.add(records.get(0).field());
            }
            all.add("FORM ERRORS: " + fields.size() + " fields of the form have errors that would block an enumerator: "
                    + String.join(", ", fields) + "; see " + REPORT);
        }
        return all.toArray(new String[0]);
    }

    /** An XForm, converted if need be, and its field catalog. */
    private record Source(Path xform, Path catalog) { }

    /** Converts {@code form} into {@code directory} when it is an XLSForm; else finds its catalog beside it. */
    private static Source source(Options o, Path form, Path directory, List<String> warnings) throws RunException {
        if (isXlsx(form.toString())) {
            Path xform = directory.resolve("form.xml");
            warnings.addAll(convert(o, form, xform));
            return new Source(xform, directory.resolve("form.fields.json"));
        }
        String name = form.getFileName().toString();
        Path catalog = form.resolveSibling(name.substring(0, name.length() - 4) + ".fields.json");
        if (!Files.isRegularFile(catalog)) {
            throw new RunException(catalog + ": the field catalog of " + name + " does not exist");
        }
        return new Source(form, catalog);
    }

    private static void loadingWarnings(LoadedForm form, List<String> warnings) {
        for (String name : form.missingAttachments()) {
            warnings.add("attached file " + name + ".csv not found");
        }
        for (String name : form.stubbedFunctions()) {
            if (SIMULATED_FUNCTIONS.contains(name)) {
                continue; // stubs in ordinary sessions only; simulated sessions implement them (spec 06)
            }
            warnings.add("function " + name + "() is not implemented by the simulator; it returns a fixed value");
        }
    }

    // ---- text audits (spec 16) ----

    private static SurveyCtoExporter exporter(FieldCatalog catalog, LoadedForm form, Options o, SimulationConfig config) {
        SurveyCtoExporter exporter = new SurveyCtoExporter(catalog, form, o.server(), config.exportNotes());
        return TextAudit.of(catalog, config).map(exporter::withTextAudit).orElse(exporter);
    }

    /** Writes the text audits below {@code directory}; returns the line of the report for them, if any. */
    private static List<String> writeTextAudits(java.util.Optional<TextAudit> audit, List<Submission> submissions,
                                                Path directory) throws IOException {
        Map<String, String> files = audit.isEmpty() ? Map.of() : audit.get().files(submissions);
        if (files.isEmpty()) {
            return List.of();
        }
        Path media = Files.createDirectories(directory.resolve(MEDIA));
        for (Map.Entry<String, String> file : files.entrySet()) {
            Files.writeString(media.resolve(file.getKey()), file.getValue(), StandardCharsets.UTF_8);
        }
        return List.of(MEDIA + "/TA_*.csv (" + files.size() + " files)");
    }

    // ---- the back-check (spec 10, Amendment 8) ----

    /** The back-check's form, with the configuration that answers it and the files invented for it. */
    private record SecondForm(LoadedForm form, FieldCatalog catalog, SimulationConfig config, List<String> fakeNames) { }

    private record BackCheckOutput(List<String> files, List<String> section, String summary) { }

    /** Converts and loads the back-check's form, before the survey is simulated so that a mistake shows at once. */
    private static SecondForm secondForm(Options o, SimulationConfig config, boolean faked, List<String> warnings)
            throws RunException {
        if (!Files.isRegularFile(o.backCheck())) {
            throw new RunException(o.backCheck() + ": the back-check form file does not exist");
        }
        Path directory = o.output().resolve(BACK_CHECK);
        try {
            Files.createDirectories(directory);
        } catch (IOException e) {
            throw new RunException(directory + ": the output directory cannot be created (" + e + ")");
        }
        Source source = source(o, o.backCheck(), directory, warnings);
        List<String> fakeNames = new ArrayList<>();
        try {
            LoadedForm form = FormLoader.load(source.xform(), faked ? o.output().resolve(FAKE_DIRECTORY) : o.media());
            if (o.fakeAttachments()) {
                FakeAttachments fake = FakeAttachments.of(form, config.seed(), null, config.submissions());
                if (!fake.files().isEmpty()) {
                    form = withFakeAttachments(o, source.xform(), fake, !faked);
                    fakeNames.addAll(fake.files().keySet());
                    for (Map.Entry<String, List<String>> key : fake.keyAnswers().entrySet()) {
                        config = config.withFieldIfAbsent(key.getKey(), keyOverride(key.getValue()));
                    }
                }
            }
            FieldCatalog catalog = FieldCatalog.load(source.catalog());
            loadingWarnings(form, warnings);
            return new SecondForm(form, catalog, config, fakeNames);
        } catch (FormLoadException | IOException e) {
            throw new RunException("back-check: " + e.getMessage());
        }
    }

    /** Simulates the back-check and writes its files. */
    private static BackCheckOutput backCheck(Options o, LoadedForm main, FieldCatalog mainCatalog, SimulationConfig config,
            SecondForm second, List<Submission> interviews, Fieldwork fieldwork, SurveyCtoExporter mainExporter,
            List<String> warnings) throws RunException {
        BackCheck check = new BackCheck(main, second.form(), second.config());
        warnings.addAll(check.configWarnings());
        BackCheck.Result result = check.run(interviews, fieldwork.visits(), fieldwork.problems());
        warnings.addAll(result.warnings());

        List<String> files = new ArrayList<>();
        SurveyCtoExporter exporter;
        BackCheckDoFile.Script script;
        try {
            exporter = exporter(second.catalog(), second.form(), o, second.config());
            files.add(exporter.wideFileName());
            files.addAll(exporter.longFiles(result.submissions()).keySet());
            script = BackCheckDoFile.of(check, config, mainCatalog, second.catalog(), mainExporter.wideFileName(),
                    exporter.wideFileName(), mainExporter.wideHeader(interviews), exporter.wideHeader(result.submissions()));
        } catch (IllegalArgumentException e) {
            throw new RunException("back-check: " + e.getMessage());
        }
        Path directory = o.output().resolve(BACK_CHECK);
        files.add(DIFFERENCES);
        List<String> audits;
        try {
            audits = writeTextAudits(TextAudit.of(second.catalog(), second.config()), result.submissions(), directory);
            exporter.writeAll(result.submissions(), directory);
            Files.writeString(directory.resolve(DIFFERENCES), BackCheck.csv(result.differences()), StandardCharsets.UTF_8);
            if (script.text() != null) {
                Files.writeString(directory.resolve(DO_FILE), script.text(), StandardCharsets.UTF_8);
                files.add(DO_FILE);
            } else {
                warnings.add(DO_FILE + " was not written: " + script.missing());
            }
        } catch (IOException e) {
            throw new RunException(directory + ": the back-check cannot be written (" + e + ")");
        }
        if (isXlsx(o.backCheck().toString())) {
            files.add("form.xml");
            files.add("form.fields.json");
        }
        files.addAll(audits);

        List<BackCheck.SharedQuestion> compared = check.compared().stream().map(BackCheck.Link::shared).toList();
        List<BackCheck.Difference> differences = check.ofCompared(result.differences());
        int checked = result.submissions().size();
        List<String> section = new ArrayList<>();
        section.add("Back-check: " + checked + " of " + interviews.size() + " interviews checked, "
                + second.form().title() + " (" + second.form().formId() + ", version "
                + (second.form().version() == null ? "none" : second.form().version()) + ")");
        section.add("  compared: " + compared.size() + " questions, " + differences.size() + " differences");
        for (int type = 1; type <= 3; type++) {
            int t = type;
            section.add(names("type " + t, compared.stream().filter(q -> q.classified() && q.type() == t)
                    .map(BackCheck.SharedQuestion::question).toList()));
        }
        section.add(names("type 3 because not classified", compared.stream().filter(q -> !q.classified())
                .map(BackCheck.SharedQuestion::question).toList()));
        section.add(names("not compared", check.notCompared()));
        Map<String, Long> reasons = differences.stream().collect(java.util.stream.Collectors.groupingBy(
                BackCheck.Difference::reason, java.util.stream.Collectors.counting()));
        long drawn = reasons.getOrDefault(BackCheck.RATE, 0L);
        long blank = reasons.getOrDefault(BackCheck.BLANK, 0L);
        long unplanned = reasons.getOrDefault(BackCheck.UNPLANNED, 0L);
        section.add("  differences: " + drawn + " drawn, " + (differences.size() - drawn - blank - unplanned)
                + " from injected problems, " + blank + " blank on one side, " + unplanned + " other");
        section.replaceAll(line -> line.replaceAll("\\R", " "));
        return new BackCheckOutput(files, section, "Back-check: " + checked + " interviews checked, "
                + differences.size() + " differences; see " + BACK_CHECK + "/" + DIFFERENCES);
    }

    private static String names(String label, List<String> questions) {
        return "  " + label + " (" + questions.size() + ")" + (questions.isEmpty() ? "" : ": " + String.join(", ", questions));
    }

    /**
     * How a key question is answered: among its keys, or within 1 to N when the keys are row
     * numbers, since texts do not apply to integer questions (spec 10, Amendment 2).
     */
    private static FieldOverride keyOverride(List<String> keys) {
        for (int i = 0; i < keys.size(); i++) {
            if (!keys.get(i).equals(Integer.toString(i + 1))) {
                return FieldOverride.ofTexts(keys);
            }
        }
        return FieldOverride.withRange(null, new NumericRange(1, keys.size()));
    }

    /**
     * Writes the fictitious files and copies of the media directory's CSV files to the output's
     * attachments directory, and loads the form again with it (spec 10, Amendment 2).
     */
    private static LoadedForm withFakeAttachments(Options o, Path xform, FakeAttachments fake, boolean copyMedia)
            throws RunException {
        Path dir = o.output().resolve(FAKE_DIRECTORY);
        try {
            Files.createDirectories(dir);
            if (copyMedia && o.media() != null && Files.isDirectory(o.media())) {
                try (var listing = Files.list(o.media())) {
                    for (Path csv : (Iterable<Path>) listing::iterator) {
                        String name = csv.getFileName().toString();
                        if (Files.isRegularFile(csv) && name.toLowerCase(Locale.ROOT).endsWith(".csv")) {
                            Files.copy(csv, dir.resolve(name), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                        }
                    }
                }
            }
            for (Map.Entry<String, String> file : fake.files().entrySet()) {
                Files.writeString(dir.resolve(file.getKey() + ".csv"), file.getValue(), StandardCharsets.UTF_8);
            }
        } catch (IOException e) {
            throw new RunException(dir + ": the fictitious attachments cannot be written (" + e + ")");
        }
        try {
            return FormLoader.load(xform, dir);
        } catch (FormLoadException e) {
            throw new RunException(e.getMessage());
        }
    }

    /** The form errors of all submissions by field path without repeat indices, in order (spec 10, Amendment 3). */
    private static Map<String, List<FormError>> formErrorsByField(List<Submission> submissions) {
        Map<String, List<FormError>> byField = new java.util.LinkedHashMap<>();
        for (Submission s : submissions) {
            for (FormError e : s.formErrors()) {
                byField.computeIfAbsent(e.path().replaceAll("\\[\\d+]", ""), k -> new ArrayList<>()).add(e);
            }
        }
        return byField;
    }

    /** The "FORM ERRORS" section of the report (spec 10, Amendment 3); empty when there is none. */
    private static List<String> formErrorsSection(Map<String, List<FormError>> byField, FieldCatalog catalog, int n) {
        if (byField.isEmpty()) {
            return List.of();
        }
        Map<String, Integer> rows = rows(catalog);
        List<String> section = new ArrayList<>();
        section.add("FORM ERRORS (an enumerator would be blocked): " + byField.size());
        for (Map.Entry<String, List<FormError>> e : byField.entrySet()) {
            FormError first = e.getValue().get(0);
            Integer row = rows.get(e.getKey());
            section.add("  " + first.field() + (row == null ? "" : ", row " + row) + ": " + first.message());
            java.util.TreeSet<Integer> numbers = new java.util.TreeSet<>();
            for (FormError error : e.getValue()) {
                numbers.add(error.submission());
            }
            section.add("    submissions (" + numbers.size() + " of " + n + "): " + submissionList(numbers));
        }
        section.replaceAll(line -> line.replaceAll("\\R", " "));
        return section;
    }

    private static Map<String, Integer> rows(FieldCatalog catalog) {
        Map<String, Integer> rows = new HashMap<>();
        for (FieldInfo f : catalog.fields()) {
            rows.putIfAbsent(f.xpath(), f.row());
        }
        return rows;
    }

    /** Submission numbers in order, the first twenty then ", ..." (spec 10, Amendment 1). */
    private static String submissionList(java.util.SortedSet<Integer> numbers) {
        StringBuilder list = new StringBuilder();
        int shown = 0;
        for (int number : numbers) {
            if (shown == 20) {
                list.append(", ...");
                break;
            }
            list.append(shown++ == 0 ? "" : ", ").append(number);
        }
        return list.toString();
    }

    /** The unsatisfied constraints of all submissions by question path without repeat indices, in order. */
    private static Map<String, List<UnsatisfiedConstraint>> unsatisfiedByQuestion(List<Submission> submissions) {
        Map<String, List<UnsatisfiedConstraint>> byQuestion = new java.util.LinkedHashMap<>();
        for (Submission s : submissions) {
            for (UnsatisfiedConstraint u : s.unsatisfiedConstraints()) {
                byQuestion.computeIfAbsent(u.path().replaceAll("\\[\\d+]", ""), k -> new ArrayList<>()).add(u);
            }
        }
        return byQuestion;
    }

    /** The "Unsatisfied constraints" section of the report (spec 10, Amendment 1); empty when there is none. */
    private static List<String> unsatisfiedSection(Map<String, List<UnsatisfiedConstraint>> byQuestion,
                                                   FieldCatalog catalog, int n) {
        if (byQuestion.isEmpty()) {
            return List.of();
        }
        Map<String, Integer> rows = rows(catalog);
        List<String> section = new ArrayList<>();
        section.add("Unsatisfied constraints: " + byQuestion.size());
        for (Map.Entry<String, List<UnsatisfiedConstraint>> e : byQuestion.entrySet()) {
            UnsatisfiedConstraint first = e.getValue().get(0);
            Integer row = rows.get(e.getKey());
            section.add("  " + first.field() + (row == null ? "" : ", row " + row) + ": " + first.constraint());
            java.util.TreeSet<Integer> numbers = new java.util.TreeSet<>();
            for (UnsatisfiedConstraint u : e.getValue()) {
                numbers.add(u.submission());
            }
            section.add("    submissions (" + numbers.size() + " of " + n + "): " + submissionList(numbers));
            if (!first.references().isEmpty()) {
                List<String> values = new ArrayList<>();
                first.references().forEach((name, value) -> values.add(name + " = " + (value.isEmpty() ? "(blank)" : value)));
                section.add("    in submission " + first.submission() + ": " + String.join("; ", values));
            }
        }
        section.replaceAll(line -> line.replaceAll("\\R", " "));
        return section;
    }

    /** The "Repaired blocks" section of the report (spec 10, Amendment 6); empty when there is none. */
    private static List<String> repairedSection(List<Submission> submissions, FieldCatalog catalog, int n) {
        Map<String, List<Repair>> byBlocker = new java.util.LinkedHashMap<>();
        for (Submission s : submissions) {
            for (Repair r : s.repairs()) {
                byBlocker.computeIfAbsent(r.blockerPath().replaceAll("\\[\\d+]", ""), k -> new ArrayList<>()).add(r);
            }
        }
        if (byBlocker.isEmpty()) {
            return List.of();
        }
        Map<String, Integer> rows = rows(catalog);
        List<String> section = new ArrayList<>();
        section.add("Repaired blocks: " + byBlocker.size());
        byBlocker.forEach((path, records) -> {
            Integer row = rows.get(path);
            section.add("  " + records.get(0).blocker() + (row == null ? "" : ", row " + row));
            java.util.TreeSet<Integer> numbers = new java.util.TreeSet<>();
            Map<String, List<Repair>> byField = new java.util.LinkedHashMap<>();
            for (Repair r : records) {
                numbers.add(r.submission());
                byField.computeIfAbsent(r.path().replaceAll("\\[\\d+]", ""), k -> new ArrayList<>()).add(r);
            }
            section.add("    submissions (" + numbers.size() + " of " + n + "): " + submissionList(numbers));
            for (List<Repair> changes : byField.values()) {
                Repair first = changes.get(0);
                section.add("    " + first.field() + " changed in "
                        + changes.stream().map(Repair::submission).distinct().count() + " submissions; in submission "
                        + first.submission() + ": " + (first.before().isEmpty() ? "(blank)" : first.before()) + " -> "
                        + (first.after().isEmpty() ? "(blank)" : first.after()));
            }
        });
        section.replaceAll(line -> line.replaceAll("\\R", " "));
        return section;
    }

    /** The "Notes" section of the report (spec 10, Amendment 7); empty when the form has no note. */
    private static List<String> notesSection(List<Submission> submissions, FieldCatalog catalog, int n) {
        List<FieldInfo> notes = new ArrayList<>();
        List<String> repeats = new ArrayList<>();
        for (FieldInfo field : catalog.fields()) {
            String type = field.type().trim().toLowerCase(Locale.ROOT).replaceAll("[\\s_]+", " ");
            if (type.equals("note")) {
                notes.add(field);
            } else if (type.startsWith("begin repeat")) {
                repeats.add(field.xpath() + "/");
            }
        }
        if (notes.isEmpty()) {
            return List.of();
        }
        Map<String, NoteCount> counts = new java.util.HashMap<>();
        for (Submission s : submissions) {
            for (NoteDisplay note : s.notes()) {
                counts.computeIfAbsent(note.path().replaceAll("\\[\\d+]", ""), k -> new NoteCount()).add(s.number(), note);
            }
        }
        List<String> section = new ArrayList<>();
        section.add("Notes: " + notes.size());
        for (FieldInfo note : notes) {
            NoteCount count = counts.getOrDefault(note.xpath(), new NoteCount());
            boolean repeated = repeats.stream().anyMatch(note.xpath()::startsWith);
            section.add("  " + note.name() + ", row " + note.row());
            section.add("    interview: " + shown(count.shown, n, repeated ? count.shownRecords : -1, count.records));
            section.add("    final form: " + shown(count.atEnd, n, repeated ? count.atEndRecords : -1, count.records));
        }
        return section;
    }

    private static String shown(java.util.TreeSet<Integer> numbers, int n, int instances, int records) {
        return "shown in " + numbers.size() + " of " + n + " submissions"
                + (instances < 0 ? "" : " (" + instances + " of " + records + " repeat instances)")
                + (numbers.isEmpty() ? "" : ": " + submissionList(numbers));
    }

    /** The displays of one note over the submissions. */
    private static final class NoteCount {
        final java.util.TreeSet<Integer> shown = new java.util.TreeSet<>();
        final java.util.TreeSet<Integer> atEnd = new java.util.TreeSet<>();
        int records;
        int shownRecords;
        int atEndRecords;

        void add(int submission, NoteDisplay note) {
            records++;
            if (note.shown()) {
                shownRecords++;
                shown.add(submission);
            }
            if (note.atEnd()) {
                atEndRecords++;
                atEnd.add(submission);
            }
        }
    }

    /** Runs the Python converter; returns its warnings. */
    private static List<String> convert(Options o, Path source, Path xform) throws RunException {
        List<String> command = List.of(o.python(), "-m", "ctosim_xlsform", source.toString(), "-o", xform.toString());
        Process process;
        try {
            process = new ProcessBuilder(command).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        } catch (IOException e) {
            throw new RunException("the converter could not be started with Python '" + o.python()
                    + "' (" + e.getMessage() + "); set --python or CTOSIM_PYTHON");
        }
        String stderr;
        int status;
        try (InputStream in = process.getErrorStream()) {
            stderr = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            status = process.waitFor();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RunException("interrupted while converting " + source.getFileName());
        }
        if (status != 0) {
            throw new RunException(source.getFileName() + ": the conversion failed (exit status " + status + ")"
                    + (stderr.isBlank() ? "" : ":\n" + stderr.strip()));
        }
        List<String> warnings = new ArrayList<>();
        for (String line : stderr.split("\\R")) {
            if (!line.isBlank()) {
                warnings.add(line);
            }
        }
        return warnings;
    }

    private static String report(Options o, LoadedForm form, SimulationConfig config, List<String> files,
                                 List<String> warnings, List<String> fakeNames, List<String> formErrors,
                                 List<String> unsatisfied, List<String> repaired, List<String> notes, long problems,
                                 List<String> backCheck) {
        StringBuilder r = new StringBuilder();
        line(r, "ctosim run report");
        line(r, "Form: " + form.title() + " (" + form.formId() + ", version "
                + (form.version() == null ? "none" : form.version()) + ")");
        line(r, "Source: " + o.form().getFileName());
        line(r, "Configuration: " + (o.config() == null ? "defaults" : o.config().getFileName()));
        line(r, "Seed: " + config.seed());
        line(r, "Submissions: " + config.submissions());
        line(r, "Fieldwork: " + ISO.format(config.start()) + " for " + config.fieldworkDays()
                + " days, time zone " + config.timeZone().getId());
        line(r, "Enumerators: " + config.enumerators());
        for (String text : formErrors) {
            line(r, text);
        }
        if (!fakeNames.isEmpty()) {
            line(r, "Fictitious attachments: " + String.join(", ", fakeNames));
        }
        for (String text : unsatisfied) {
            line(r, text);
        }
        for (String text : repaired) {
            line(r, text);
        }
        for (String text : notes) {
            line(r, text);
        }
        if (problems >= 0) {
            line(r, "Problems: " + problems + " injected, listed in " + ANSWER_KEY);
        }
        for (String text : backCheck) {
            line(r, text);
        }
        line(r, "Files:");
        for (String file : files) {
            line(r, "  " + file);
        }
        line(r, "Warnings: " + warnings.size());
        for (String warning : warnings) {
            line(r, "  " + warning.replaceAll("\\R", " "));
        }
        return r.toString();
    }

    private static void line(StringBuilder r, String text) {
        r.append(text).append('\n');
    }
}
