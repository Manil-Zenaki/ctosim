package ctosim;

import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;

/** Settings of a simulation run, read from an optional JSON file. See specs/04-simulation-config.md. */
public final class SimulationConfig {

    static final int MAX_SUBMISSIONS = 1_000_000;
    static final int MAX_ENUMERATORS = 10_000;
    static final int MAX_INTERVIEWS_PER_DAY = 1_000;
    static final int DEFAULT_INTERVIEWS_PER_DAY = 4;
    static final double DEFAULT_OTHER_RATE = 0.03;
    static final double DEFAULT_GO_BACK_RATE = 0.05;

    static final List<String> DEFAULT_SPECIAL_VALUES = List.of(
            "-99", "-98", "-97", "-96", "-88", "-77", "-999", "-888", "-777", "97", "98", "99", "999");

    private final long seed;
    private final int submissions;
    private final LocalDateTime start;
    private final int fieldworkDays;
    private final double missingRate;
    private final double specialRate;
    private final List<String> specialValues;
    private final int repeatMin;
    private final int repeatMax;
    private final NumericRange integerRange;
    private final NumericRange decimalRange;
    private final SortedSet<String> overriddenFields;
    private final Map<String, FieldOverride> fields;
    private final ZoneId timeZone;
    private final int enumerators;
    private final double speedViolationRate;
    private final Map<String, Double> profiles;
    private final Area area;
    private final Map<String, List<String>> textPools;
    private final String id;
    private final int interviewsPerDay;
    private final ProblemRates problems;
    private final Consent consent;
    private final Villages villages;
    private final List<String> dontKnowCodes;
    private final List<String> refuseCodes;
    private final List<String> otherCodes;
    private final double otherRate;
    private final FormUpdate formUpdate;
    private final VisitPlan visits;
    private final List<Correction> corrections;
    private final List<RepairRule> repairs;
    private final boolean exportNotes;
    private final String enumeratorQuestion;
    private final BackCheckPlan backCheck;
    private final boolean textAudits;
    private final double goBackRate;
    private final String language;

    SimulationConfig(long seed, int submissions, LocalDateTime start, int fieldworkDays, double missingRate,
                     double specialRate, List<String> specialValues, int repeatMin, int repeatMax,
                     NumericRange integerRange, NumericRange decimalRange, Map<String, FieldOverride> fields,
                     ZoneId timeZone, int enumerators, double speedViolationRate) {
        this(seed, submissions, start, fieldworkDays, missingRate, specialRate, specialValues, repeatMin, repeatMax,
                integerRange, decimalRange, fields, timeZone, enumerators, speedViolationRate, Map.of(), null, Map.of());
    }

    SimulationConfig(long seed, int submissions, LocalDateTime start, int fieldworkDays, double missingRate,
                     double specialRate, List<String> specialValues, int repeatMin, int repeatMax,
                     NumericRange integerRange, NumericRange decimalRange, Map<String, FieldOverride> fields,
                     ZoneId timeZone, int enumerators, double speedViolationRate,
                     Map<String, Double> profiles, Area area, Map<String, List<String>> textPools) {
        this(seed, submissions, start, fieldworkDays, missingRate, specialRate, specialValues, repeatMin, repeatMax,
                integerRange, decimalRange, fields, timeZone, enumerators, speedViolationRate, profiles, area, textPools,
                null, DEFAULT_INTERVIEWS_PER_DAY);
    }

    SimulationConfig(long seed, int submissions, LocalDateTime start, int fieldworkDays, double missingRate,
                     double specialRate, List<String> specialValues, int repeatMin, int repeatMax,
                     NumericRange integerRange, NumericRange decimalRange, Map<String, FieldOverride> fields,
                     ZoneId timeZone, int enumerators, double speedViolationRate,
                     Map<String, Double> profiles, Area area, Map<String, List<String>> textPools, String id,
                     int interviewsPerDay) {
        this(seed, submissions, start, fieldworkDays, missingRate, specialRate, specialValues, repeatMin, repeatMax,
                integerRange, decimalRange, fields, timeZone, enumerators, speedViolationRate, profiles, area, textPools,
                id, interviewsPerDay, null);
    }

    SimulationConfig(long seed, int submissions, LocalDateTime start, int fieldworkDays, double missingRate,
                     double specialRate, List<String> specialValues, int repeatMin, int repeatMax,
                     NumericRange integerRange, NumericRange decimalRange, Map<String, FieldOverride> fields,
                     ZoneId timeZone, int enumerators, double speedViolationRate,
                     Map<String, Double> profiles, Area area, Map<String, List<String>> textPools, String id,
                     int interviewsPerDay, ProblemRates problems) {
        this(seed, submissions, start, fieldworkDays, missingRate, specialRate, specialValues, repeatMin, repeatMax,
                integerRange, decimalRange, fields, timeZone, enumerators, speedViolationRate, profiles, area, textPools,
                id, interviewsPerDay, problems, null);
    }

    SimulationConfig(long seed, int submissions, LocalDateTime start, int fieldworkDays, double missingRate,
                     double specialRate, List<String> specialValues, int repeatMin, int repeatMax,
                     NumericRange integerRange, NumericRange decimalRange, Map<String, FieldOverride> fields,
                     ZoneId timeZone, int enumerators, double speedViolationRate,
                     Map<String, Double> profiles, Area area, Map<String, List<String>> textPools, String id,
                     int interviewsPerDay, ProblemRates problems, Consent consent) {
        this(seed, submissions, start, fieldworkDays, missingRate, specialRate, specialValues, repeatMin, repeatMax,
                integerRange, decimalRange, fields, timeZone, enumerators, speedViolationRate, profiles, area, textPools,
                id, interviewsPerDay, problems, consent, null);
    }

    SimulationConfig(long seed, int submissions, LocalDateTime start, int fieldworkDays, double missingRate,
                     double specialRate, List<String> specialValues, int repeatMin, int repeatMax,
                     NumericRange integerRange, NumericRange decimalRange, Map<String, FieldOverride> fields,
                     ZoneId timeZone, int enumerators, double speedViolationRate,
                     Map<String, Double> profiles, Area area, Map<String, List<String>> textPools, String id,
                     int interviewsPerDay, ProblemRates problems, Consent consent, Villages villages) {
        this(seed, submissions, start, fieldworkDays, missingRate, specialRate, specialValues, repeatMin, repeatMax,
                integerRange, decimalRange, fields, timeZone, enumerators, speedViolationRate, profiles, area, textPools,
                id, interviewsPerDay, problems, consent, villages, List.of(), List.of());
    }

    SimulationConfig(long seed, int submissions, LocalDateTime start, int fieldworkDays, double missingRate,
                     double specialRate, List<String> specialValues, int repeatMin, int repeatMax,
                     NumericRange integerRange, NumericRange decimalRange, Map<String, FieldOverride> fields,
                     ZoneId timeZone, int enumerators, double speedViolationRate,
                     Map<String, Double> profiles, Area area, Map<String, List<String>> textPools, String id,
                     int interviewsPerDay, ProblemRates problems, Consent consent, Villages villages,
                     List<String> dontKnowCodes, List<String> refuseCodes) {
        this(seed, submissions, start, fieldworkDays, missingRate, specialRate, specialValues, repeatMin, repeatMax,
                integerRange, decimalRange, fields, timeZone, enumerators, speedViolationRate, profiles, area, textPools,
                id, interviewsPerDay, problems, consent, villages, dontKnowCodes, refuseCodes, List.of(), DEFAULT_OTHER_RATE);
    }

    SimulationConfig(long seed, int submissions, LocalDateTime start, int fieldworkDays, double missingRate,
                     double specialRate, List<String> specialValues, int repeatMin, int repeatMax,
                     NumericRange integerRange, NumericRange decimalRange, Map<String, FieldOverride> fields,
                     ZoneId timeZone, int enumerators, double speedViolationRate,
                     Map<String, Double> profiles, Area area, Map<String, List<String>> textPools, String id,
                     int interviewsPerDay, ProblemRates problems, Consent consent, Villages villages,
                     List<String> dontKnowCodes, List<String> refuseCodes, List<String> otherCodes, double otherRate) {
        this(seed, submissions, start, fieldworkDays, missingRate, specialRate, specialValues, repeatMin, repeatMax,
                integerRange, decimalRange, fields, timeZone, enumerators, speedViolationRate, profiles, area, textPools,
                id, interviewsPerDay, problems, consent, villages, dontKnowCodes, refuseCodes, otherCodes, otherRate, null);
    }

    SimulationConfig(long seed, int submissions, LocalDateTime start, int fieldworkDays, double missingRate,
                     double specialRate, List<String> specialValues, int repeatMin, int repeatMax,
                     NumericRange integerRange, NumericRange decimalRange, Map<String, FieldOverride> fields,
                     ZoneId timeZone, int enumerators, double speedViolationRate,
                     Map<String, Double> profiles, Area area, Map<String, List<String>> textPools, String id,
                     int interviewsPerDay, ProblemRates problems, Consent consent, Villages villages,
                     List<String> dontKnowCodes, List<String> refuseCodes, List<String> otherCodes, double otherRate,
                     FormUpdate formUpdate) {
        this(seed, submissions, start, fieldworkDays, missingRate, specialRate, specialValues, repeatMin, repeatMax,
                integerRange, decimalRange, fields, timeZone, enumerators, speedViolationRate, profiles, area, textPools,
                id, interviewsPerDay, problems, consent, villages, dontKnowCodes, refuseCodes, otherCodes, otherRate,
                formUpdate, null);
    }

    SimulationConfig(long seed, int submissions, LocalDateTime start, int fieldworkDays, double missingRate,
                     double specialRate, List<String> specialValues, int repeatMin, int repeatMax,
                     NumericRange integerRange, NumericRange decimalRange, Map<String, FieldOverride> fields,
                     ZoneId timeZone, int enumerators, double speedViolationRate,
                     Map<String, Double> profiles, Area area, Map<String, List<String>> textPools, String id,
                     int interviewsPerDay, ProblemRates problems, Consent consent, Villages villages,
                     List<String> dontKnowCodes, List<String> refuseCodes, List<String> otherCodes, double otherRate,
                     FormUpdate formUpdate, VisitPlan visits) {
        this(seed, submissions, start, fieldworkDays, missingRate, specialRate, specialValues, repeatMin, repeatMax,
                integerRange, decimalRange, fields, timeZone, enumerators, speedViolationRate, profiles, area, textPools,
                id, interviewsPerDay, problems, consent, villages, dontKnowCodes, refuseCodes, otherCodes, otherRate,
                formUpdate, visits, List.of(), List.of(), false, null, null, false, DEFAULT_GO_BACK_RATE, null);
    }

    SimulationConfig(long seed, int submissions, LocalDateTime start, int fieldworkDays, double missingRate,
                     double specialRate, List<String> specialValues, int repeatMin, int repeatMax,
                     NumericRange integerRange, NumericRange decimalRange, Map<String, FieldOverride> fields,
                     ZoneId timeZone, int enumerators, double speedViolationRate,
                     Map<String, Double> profiles, Area area, Map<String, List<String>> textPools, String id,
                     int interviewsPerDay, ProblemRates problems, Consent consent, Villages villages,
                     List<String> dontKnowCodes, List<String> refuseCodes, List<String> otherCodes, double otherRate,
                     FormUpdate formUpdate, VisitPlan visits, List<Correction> corrections, List<RepairRule> repairs,
                     boolean exportNotes, BackCheckPlan backCheck, String enumeratorQuestion, boolean textAudits,
                     double goBackRate, String language) {
        this.language = language;
        this.textAudits = textAudits;
        this.goBackRate = goBackRate;
        this.backCheck = backCheck;
        this.exportNotes = exportNotes;
        this.enumeratorQuestion = enumeratorQuestion;
        this.repairs = List.copyOf(repairs);
        this.corrections = List.copyOf(corrections);
        this.visits = visits;
        this.formUpdate = formUpdate;
        this.otherCodes = List.copyOf(otherCodes);
        this.otherRate = otherRate;
        this.dontKnowCodes = List.copyOf(dontKnowCodes);
        this.refuseCodes = List.copyOf(refuseCodes);
        this.villages = villages;
        this.consent = consent;
        this.problems = problems;
        this.id = id;
        this.interviewsPerDay = interviewsPerDay;
        this.profiles = Collections.unmodifiableMap(new java.util.LinkedHashMap<>(profiles));
        this.area = area;
        java.util.Map<String, List<String>> pools = new java.util.LinkedHashMap<>();
        textPools.forEach((k, v) -> pools.put(k, List.copyOf(v)));
        this.textPools = Collections.unmodifiableMap(pools);
        this.seed = seed;
        this.submissions = submissions;
        this.start = start;
        this.fieldworkDays = fieldworkDays;
        this.missingRate = missingRate;
        this.specialRate = specialRate;
        this.specialValues = List.copyOf(specialValues);
        this.repeatMin = repeatMin;
        this.repeatMax = repeatMax;
        this.integerRange = integerRange;
        this.decimalRange = decimalRange;
        this.fields = Collections.unmodifiableMap(new TreeMap<>(fields));
        this.overriddenFields = Collections.unmodifiableSortedSet(new TreeSet<>(fields.keySet()));
        this.timeZone = timeZone;
        this.enumerators = enumerators;
        this.speedViolationRate = speedViolationRate;
    }

    public static SimulationConfig defaults() {
        return new SimulationConfig(1, 100, LocalDateTime.of(2026, 1, 5, 8, 0, 0), 30, 0.05, 0.02,
                DEFAULT_SPECIAL_VALUES, 1, 3, new NumericRange(0, 100), new NumericRange(0, 1000), Map.of(),
                ZoneId.of("UTC"), 5, 0.1);
    }

    public static SimulationConfig parse(String json, String sourceName) throws ConfigException {
        Objects.requireNonNull(json, "json");
        Objects.requireNonNull(sourceName, "sourceName");
        return ConfigParser.parse(json, sourceName);
    }

    public static SimulationConfig load(Path path) throws ConfigException {
        Objects.requireNonNull(path, "path");
        String source = path.toString();
        byte[] bytes;
        try {
            bytes = Files.readAllBytes(path);
        } catch (IOException e) {
            throw new ConfigException(source + ": the file cannot be read (" + e + ")", e);
        }
        String json;
        try {
            json = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException e) {
            throw new ConfigException(source + ": the file is not valid UTF-8 text", e);
        }
        return ConfigParser.parse(json, source);
    }

    public long seed() {
        return seed;
    }

    public int submissions() {
        return submissions;
    }

    public LocalDateTime start() {
        return start;
    }

    public int fieldworkDays() {
        return fieldworkDays;
    }

    public double missingRate() {
        return missingRate;
    }

    public double specialRate() {
        return specialRate;
    }

    public List<String> specialValues() {
        return specialValues;
    }

    public int repeatMin() {
        return repeatMin;
    }

    public int repeatMax() {
        return repeatMax;
    }

    public NumericRange integerRange() {
        return integerRange;
    }

    public NumericRange decimalRange() {
        return decimalRange;
    }

    public Optional<FieldOverride> field(String name) {
        return Optional.ofNullable(fields.get(name));
    }

    public SortedSet<String> overriddenFields() {
        return overriddenFields;
    }

    /** The simulated devices' time zone. See specs/04-simulation-config.md, Amendment 1. */
    public ZoneId timeZone() {
        return timeZone;
    }

    /** The number of simulated enumerators. See specs/04-simulation-config.md, Amendment 1. */
    public int enumerators() {
        return enumerators;
    }

    /** Probability of a speed violation on a field with a minimum time. See specs/04, Amendment 2. */
    /** Profile weights in file order; empty when not set (spec 04, Amendment 3). */
    public java.util.Map<String, Double> profiles() {
        return profiles;
    }

    public java.util.Optional<Area> area() {
        return java.util.Optional.ofNullable(area);
    }

    /** Most interviews an enumerator does in a day. See specs/04-simulation-config.md, Amendment 5. */
    public int interviewsPerDay() {
        return interviewsPerDay;
    }

    /** The question holding the survey id. See specs/04-simulation-config.md, Amendment 4. */
    public java.util.Optional<String> id() {
        return java.util.Optional.ofNullable(id);
    }

    /** This configuration with {@code id} as its survey id question (spec 10, Amendment 4). */
    /**
     * The settings of the back-check's own walks (spec 15): everyone consents, no problem nor correction
     * applies, and the back-checkers are the enumerators.
     */
    SimulationConfig forBackCheck(long seed, int backcheckers) {
        return new SimulationConfig(seed, submissions, start, fieldworkDays, missingRate, specialRate,
                specialValues, repeatMin, repeatMax, integerRange, decimalRange, fields,
                timeZone, backcheckers, speedViolationRate, profiles, area, textPools, null, interviewsPerDay, null,
                consent == null ? null : new Consent(consent.fields(), 1, consent.yes(), consent.no()), villages,
                dontKnowCodes, refuseCodes, otherCodes, otherRate, null, visits, List.of(), repairs, exportNotes, null, null,
                textAudits, goBackRate, language);
    }

    SimulationConfig withId(String id) {
        return new SimulationConfig(seed, submissions, start, fieldworkDays, missingRate, specialRate,
                specialValues, repeatMin, repeatMax, integerRange, decimalRange, fields,
                timeZone, enumerators, speedViolationRate, profiles, area, textPools, id, interviewsPerDay, problems, consent, villages,
                dontKnowCodes, refuseCodes, otherCodes, otherRate, formUpdate, visits, corrections, repairs, exportNotes, backCheck,
                enumeratorQuestion, textAudits, goBackRate, language);
    }

    /** The form's consent questions; empty when the configuration names none. See Amendment 8. */
    public java.util.Optional<Consent> consent() {
        return java.util.Optional.ofNullable(consent);
    }

    /** The coordinate columns of the preloaded village list; empty when none are named. See Amendment 10. */
    public java.util.Optional<Villages> villages() {
        return java.util.Optional.ofNullable(villages);
    }

    /** The team's "don't know" codes; empty when none are named. See Amendments 11 and 12. */
    public java.util.List<String> dontKnowCodes() {
        return dontKnowCodes;
    }

    /** The team's "refused to answer" codes; empty when none are named. See Amendment 12. */
    public java.util.List<String> refuseCodes() {
        return refuseCodes;
    }

    /** The team's "other" codes; empty when none are named. See Amendment 13. */
    public java.util.List<String> otherCodes() {
        return otherCodes;
    }

    /** The probability that an ordinary select answer includes an "other" choice. See Amendment 13. */
    public double otherRate() {
        return otherRate;
    }

    /** The day a new version of the form is deployed; empty when none is named. See Amendment 14. */
    public java.util.Optional<FormUpdate> formUpdate() {
        return java.util.Optional.ofNullable(formUpdate);
    }

    /** The form's availability question and the rates of failed visits; empty when none is named. See Amendment 15. */
    public java.util.Optional<VisitPlan> visits() {
        return java.util.Optional.ofNullable(visits);
    }

    /** How the back-check is simulated; empty when the configuration does not say. See Amendment 21. */
    public java.util.Optional<BackCheckPlan> backCheck() {
        return java.util.Optional.ofNullable(backCheck);
    }

    /** Whether the display of notes is recorded and exported. See Amendment 20. */
    public boolean exportNotes() {
        return exportNotes;
    }

    /** The question that holds the enumerator. See specs/04-simulation-config.md, Amendment 22. */
    public java.util.Optional<String> enumeratorQuestion() {
        return java.util.Optional.ofNullable(enumeratorQuestion);
    }

    /** Whether text audits are written. See specs/16-text-audits.md. */
    public boolean textAudits() {
        return textAudits;
    }

    /** The probability, at each screen, that the enumerator goes back. See specs/16-text-audits.md. */
    public double goBackRate() {
        return goBackRate;
    }

    /** This configuration with another value of {@link #textAudits()}. */
    public SimulationConfig withTextAudits(boolean textAudits) {
        return new SimulationConfig(seed, submissions, start, fieldworkDays, missingRate, specialRate,
                specialValues, repeatMin, repeatMax, integerRange, decimalRange, fields,
                timeZone, enumerators, speedViolationRate, profiles, area, textPools, id, interviewsPerDay, problems, consent, villages,
                dontKnowCodes, refuseCodes, otherCodes, otherRate, formUpdate, visits, corrections, repairs, exportNotes, backCheck,
                enumeratorQuestion, textAudits, goBackRate, language);
    }

    /** The language of the interviews; empty for the form's default. See specs/04-simulation-config.md, Amendment 23. */
    public java.util.Optional<String> language() {
        return java.util.Optional.ofNullable(language);
    }

    /** This configuration with another {@link #language()}. */
    public SimulationConfig withLanguage(String language) {
        if (language.isEmpty() || ConfigParser.EDGE_SPACE.matcher(language).find()) {
            throw new IllegalArgumentException("a language must not be empty, nor start or end with white space: \""
                    + language + "\"");
        }
        return new SimulationConfig(seed, submissions, start, fieldworkDays, missingRate, specialRate,
                specialValues, repeatMin, repeatMax, integerRange, decimalRange, fields,
                timeZone, enumerators, speedViolationRate, profiles, area, textPools, id, interviewsPerDay, problems, consent, villages,
                dontKnowCodes, refuseCodes, otherCodes, otherRate, formUpdate, visits, corrections, repairs, exportNotes, backCheck,
                enumeratorQuestion, textAudits, goBackRate, language);
    }

    /** This configuration with another value of {@link #exportNotes()}. */
    public SimulationConfig withExportNotes(boolean exportNotes) {
        return new SimulationConfig(seed, submissions, start, fieldworkDays, missingRate, specialRate,
                specialValues, repeatMin, repeatMax, integerRange, decimalRange, fields,
                timeZone, enumerators, speedViolationRate, profiles, area, textPools, id, interviewsPerDay, problems, consent, villages,
                dontKnowCodes, refuseCodes, otherCodes, otherRate, formUpdate, visits, corrections, repairs, exportNotes, backCheck,
                enumeratorQuestion, textAudits, goBackRate, language);
    }

    /** What to change when a question is blocked, in file order. See Amendment 19. */
    public java.util.List<RepairRule> repairs() {
        return repairs;
    }

    /** The questions whose answer is corrected after the interview, in file order. See Amendment 17. */
    public java.util.List<Correction> corrections() {
        return corrections;
    }

    /** The rates of injected problems; empty when none are asked for. See Amendment 6. */
    public java.util.Optional<ProblemRates> problems() {
        return java.util.Optional.ofNullable(problems);
    }

    /** This configuration with {@code problems} as its problem rates (null: none). See Amendment 6. */
    public SimulationConfig withProblems(ProblemRates problems) {
        return new SimulationConfig(seed, submissions, start, fieldworkDays, missingRate, specialRate,
                specialValues, repeatMin, repeatMax, integerRange, decimalRange, fields,
                timeZone, enumerators, speedViolationRate, profiles, area, textPools, id, interviewsPerDay, problems, consent, villages,
                dontKnowCodes, refuseCodes, otherCodes, otherRate, formUpdate, visits, corrections, repairs, exportNotes, backCheck,
                enumeratorQuestion, textAudits, goBackRate, language);
    }

    /** Text pools in file order; empty when not set. */
    public java.util.Map<String, java.util.List<String>> textPools() {
        return textPools;
    }

    public double speedViolationRate() {
        return speedViolationRate;
    }

    /** This configuration with {@code override} for a field it does not name (spec 10, Amendment 2). */
    SimulationConfig withFieldIfAbsent(String name, FieldOverride override) {
        if (fields.containsKey(name)) {
            return this;
        }
        Map<String, FieldOverride> more = new java.util.LinkedHashMap<>(fields);
        more.put(name, override);
        return new SimulationConfig(seed, submissions, start, fieldworkDays, missingRate, specialRate,
                specialValues, repeatMin, repeatMax, integerRange, decimalRange, more,
                timeZone, enumerators, speedViolationRate, profiles, area, textPools, id, interviewsPerDay, problems, consent, villages,
                dontKnowCodes, refuseCodes, otherCodes, otherRate, formUpdate, visits, corrections, repairs, exportNotes, backCheck,
                enumeratorQuestion, textAudits, goBackRate, language);
    }

    public SimulationConfig withSeed(long seed) {
        return new SimulationConfig(seed, submissions, start, fieldworkDays, missingRate, specialRate,
                specialValues, repeatMin, repeatMax, integerRange, decimalRange, fields,
                timeZone, enumerators, speedViolationRate, profiles, area, textPools, id, interviewsPerDay, problems, consent, villages,
                dontKnowCodes, refuseCodes, otherCodes, otherRate, formUpdate, visits, corrections, repairs, exportNotes, backCheck,
                enumeratorQuestion, textAudits, goBackRate, language);
    }

    public SimulationConfig withSubmissions(int submissions) {
        if (submissions < 1 || submissions > MAX_SUBMISSIONS) {
            throw new IllegalArgumentException("submissions must be between 1 and " + MAX_SUBMISSIONS + ": " + submissions);
        }
        return new SimulationConfig(seed, submissions, start, fieldworkDays, missingRate, specialRate,
                specialValues, repeatMin, repeatMax, integerRange, decimalRange, fields,
                timeZone, enumerators, speedViolationRate, profiles, area, textPools, id, interviewsPerDay, problems, consent, villages,
                dontKnowCodes, refuseCodes, otherCodes, otherRate, formUpdate, visits, corrections, repairs, exportNotes, backCheck,
                enumeratorQuestion, textAudits, goBackRate, language);
    }
}
