package ctosim;

import com.fasterxml.jackson.core.JsonLocation;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Reads and validates the JSON of a simulation configuration (spec 04). */
final class ConfigParser {

    private static final int MAX_BACK_CHECK_DAYS = 365;
    private static final int MAX_BACK_CHECKERS = 10_000;

    private static final ObjectMapper MAPPER = JsonMapper.builder()
            .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .enable(DeserializationFeature.USE_BIG_INTEGER_FOR_INTS)
            .build();

    private static final DateTimeFormatter START = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm[:ss]")
            .withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("uuuu-MM-dd")
            .withResolverStyle(ResolverStyle.STRICT);

    private static final Set<String> TOP_KEYS = Set.of("seed", "submissions", "start", "fieldworkDays",
            "missingRate", "specialRate", "specialValues", "repeats", "integerRange", "decimalRange", "fields", "timeZone",
            "enumerators", "speedViolationRate", "profiles", "area", "textPools", "id", "interviewsPerDay", "problems", "consent",
            "villages", "dontKnowCodes", "refuseCodes", "otherCodes", "otherRate", "formUpdate", "visits",
            "corrections", "repairs", "exportNotes", "backcheck", "enumeratorQuestion",
            "textAudits", "goBackRate", "language");
    private static final Set<String> MIN_MAX = Set.of("min", "max");
    private static final Set<String> OVERRIDE_KEYS = Set.of("value", "min", "max", "weights", "texts", "missingRate",
            "distribution", "expr", "area", "when");
    private static final Set<String> RULE_KEYS = Set.of("if", "value", "min", "max", "weights", "texts", "missingRate",
            "distribution", "expr", "area");
    private static final Set<String> AREA_KEYS = Set.of("minLatitude", "maxLatitude", "minLongitude", "maxLongitude");
    private static final Set<String> MEAN_SD = Set.of("mean", "sd");
    private static final List<String> PROBLEM_KEYS = List.of("resent", "reinterview", "shortDuration",
            "longDuration", "offHours", "overlap", "travel");
    private static final Set<String> POOLS = Set.of("firstName", "lastName", "place", "comment");

    private final String source;

    private ConfigParser(String source) {
        this.source = source;
    }

    static SimulationConfig parse(String json, String source) throws ConfigException {
        return new ConfigParser(source).read(json.startsWith("﻿") ? json.substring(1) : json);
    }

    private SimulationConfig read(String json) throws ConfigException {
        JsonNode root;
        try {
            root = MAPPER.readTree(json);
        } catch (JsonProcessingException e) {
            JsonLocation where = e.getLocation();
            String line = where == null ? "" : " at line " + where.getLineNr();
            throw new ConfigException(source + ": invalid JSON" + line + " (" + e.getOriginalMessage() + ")", e);
        }
        if (root == null || root.isMissingNode() || !root.isObject()) {
            throw new ConfigException(source + ": the configuration must be a single JSON object");
        }
        checkKeys(root, "", TOP_KEYS);

        SimulationConfig d = SimulationConfig.defaults();
        long seed = root.has("seed") ? integer(root.get("seed"), "seed").longValueExact() : d.seed();
        int submissions = root.has("submissions")
                ? boundedInt(root.get("submissions"), "submissions", 1, SimulationConfig.MAX_SUBMISSIONS) : d.submissions();
        LocalDateTime start = root.has("start") ? dateTime(root.get("start"), "start") : d.start();
        int days = root.has("fieldworkDays") ? boundedInt(root.get("fieldworkDays"), "fieldworkDays", 1, 3650) : d.fieldworkDays();
        double missing = root.has("missingRate") ? rate(root.get("missingRate"), "missingRate") : d.missingRate();
        double special = root.has("specialRate") ? rate(root.get("specialRate"), "specialRate") : d.specialRate();
        List<String> specialValues = root.has("specialValues")
                ? specialValues(root.get("specialValues")) : d.specialValues();

        int repeatMin = d.repeatMin();
        int repeatMax = d.repeatMax();
        if (root.has("repeats")) {
            JsonNode repeats = object(root.get("repeats"), "repeats");
            checkKeys(repeats, "repeats", MIN_MAX);
            requireBoth(repeats, "repeats");
            repeatMin = boundedInt(repeats.get("min"), "repeats.min", 0, 1000);
            repeatMax = boundedInt(repeats.get("max"), "repeats.max", 0, 1000);
            if (repeatMin > repeatMax) {
                throw error("repeats", "min (" + repeatMin + ") must not be greater than max (" + repeatMax + ")");
            }
        }
        NumericRange integerRange = root.has("integerRange") ? numericRange(root.get("integerRange"), "integerRange") : d.integerRange();
        NumericRange decimalRange = root.has("decimalRange") ? numericRange(root.get("decimalRange"), "decimalRange") : d.decimalRange();
        Map<String, FieldOverride> fields = root.has("fields") ? fields(root.get("fields")) : Map.of();

        ZoneId timeZone = root.has("timeZone") ? zone(root.get("timeZone")) : d.timeZone();
        int enumerators = root.has("enumerators")
                ? boundedInt(root.get("enumerators"), "enumerators", 1, SimulationConfig.MAX_ENUMERATORS) : d.enumerators();

        double speedViolations = root.has("speedViolationRate")
                ? rate(root.get("speedViolationRate"), "speedViolationRate") : d.speedViolationRate();

        Map<String, Double> profiles = root.has("profiles") ? profiles(root.get("profiles")) : Map.of();
        Area area = root.has("area") ? area(root.get("area"), "area") : null;
        Map<String, List<String>> pools = root.has("textPools") ? textPools(root.get("textPools")) : Map.of();
        String id = root.has("id") ? name(root.get("id"), "id") : null;
        int interviewsPerDay = root.has("interviewsPerDay")
                ? boundedInt(root.get("interviewsPerDay"), "interviewsPerDay", 1, SimulationConfig.MAX_INTERVIEWS_PER_DAY)
                : d.interviewsPerDay();

        List<String> dontKnowCodes = root.has("dontKnowCodes")
                ? teamCodes(root.get("dontKnowCodes"), "dontKnowCodes") : List.of();
        List<String> refuseCodes = root.has("refuseCodes")
                ? teamCodes(root.get("refuseCodes"), "refuseCodes") : List.of();
        for (int i = 0; i < refuseCodes.size(); i++) {
            if (dontKnowCodes.contains(refuseCodes.get(i))) {
                throw error("refuseCodes[" + i + "]", "\"" + refuseCodes.get(i)
                        + "\" is also a \"don't know\" code; a code cannot mean both");
            }
        }
        List<String> otherCodes = root.has("otherCodes")
                ? teamCodes(root.get("otherCodes"), "otherCodes") : List.of();
        for (int i = 0; i < otherCodes.size(); i++) {
            String code = otherCodes.get(i);
            if (dontKnowCodes.contains(code) || refuseCodes.contains(code)) {
                throw error("otherCodes[" + i + "]", "\"" + code + "\" is also a "
                        + (dontKnowCodes.contains(code) ? "\"don't know\"" : "\"refused\"") + " code; a code cannot mean both");
            }
        }
        String enumeratorQuestion = root.has("enumeratorQuestion")
                ? questionName(root.get("enumeratorQuestion"), "enumeratorQuestion") : null;
        if (enumeratorQuestion != null && enumeratorQuestion.equals(id)) {
            throw error("enumeratorQuestion", "\"" + id + "\" is also the survey id (id)");
        }
        double otherRate = root.has("otherRate") ? rate(root.get("otherRate"), "otherRate") : d.otherRate();
        return new SimulationConfig(seed, submissions, start, days, missing, special, specialValues,
                repeatMin, repeatMax, integerRange, decimalRange, fields, timeZone, enumerators, speedViolations,
                profiles, area, pools, id, interviewsPerDay,
                root.has("problems") ? problems(root.get("problems")) : null,
                root.has("consent") ? consent(root.get("consent")) : null,
                root.has("villages") ? villages(root.get("villages")) : null,
                dontKnowCodes, refuseCodes, otherCodes, otherRate,
                root.has("formUpdate") ? formUpdate(root.get("formUpdate")) : null,
                root.has("visits") ? visits(root.get("visits")) : null,
                root.has("corrections") ? corrections(root.get("corrections")) : List.of(),
                root.has("repairs") ? repairs(root.get("repairs")) : List.of(),
                root.has("exportNotes") && flag(root.get("exportNotes"), "exportNotes"),
                root.has("backcheck") ? backCheck(root.get("backcheck")) : null, enumeratorQuestion,
                root.has("textAudits") && flag(root.get("textAudits"), "textAudits"),
                root.has("goBackRate") ? rate(root.get("goBackRate"), "goBackRate") : d.goBackRate(),
                root.has("language") ? name(root.get("language"), "language") : null);
    }

    private boolean flag(JsonNode node, String path) throws ConfigException {
        if (!node.isBoolean()) {
            throw error(path, "must be true or false" + found(node));
        }
        return node.booleanValue();
    }

    /** The form's availability question and the rates of failed visits (spec 04, Amendment 15). */
    private VisitPlan visits(JsonNode node) throws ConfigException {
        JsonNode visits = object(node, "visits");
        checkKeys(visits, "visits", Set.of("field", "available", "number", "revisitRate", "unreachedRate",
                "maxVisits", "final"));
        if (!visits.has("field")) {
            throw error("visits", "needs \"field\", the availability question");
        }
        String field = questionName(visits.get("field"), "visits.field");
        String available = "1";
        if (visits.has("available")) {
            available = string(visits.get("available"), "visits.available");
            if (available.isEmpty()) {
                throw error("visits.available", "must not be empty");
            }
        }
        String number = null;
        if (visits.has("number")) {
            number = questionName(visits.get("number"), "visits.number");
            if (number.equals(field)) {
                throw error("visits", "the availability and visit number questions must differ, not both '"
                        + field + "'");
            }
        }
        double revisit = visits.has("revisitRate") ? rate(visits.get("revisitRate"), "visits.revisitRate") : 0.1;
        double unreached = visits.has("unreachedRate")
                ? rate(visits.get("unreachedRate"), "visits.unreachedRate") : 0.025;
        BigDecimal sum = (visits.has("revisitRate") ? visits.get("revisitRate").decimalValue() : new BigDecimal("0.1"))
                .add(visits.has("unreachedRate") ? visits.get("unreachedRate").decimalValue() : new BigDecimal("0.025"));
        if (sum.compareTo(BigDecimal.ONE) > 0) {
            throw error("visits", "revisitRate plus unreachedRate must be at most 1, not " + sum.toPlainString());
        }
        int max = visits.has("maxVisits") ? boundedInt(visits.get("maxVisits"), "visits.maxVisits", 2, 10) : 3;
        List<String> finals = List.of();
        if (visits.has("final")) { // spec 04, Amendment 16
            finals = List.copyOf(codes(visits.get("final"), "visits.final"));
            for (int i = 0; i < finals.size(); i++) {
                if (finals.get(i).equals(available)) {
                    throw error("visits.final[" + i + "]", "must differ from the available value \"" + available + "\"");
                }
            }
        }
        return new VisitPlan(field, available, number, revisit, unreached, max, finals);
    }

    /** A question name, following the name rule of {@code id}. */
    private String questionName(JsonNode node, String path) throws ConfigException {
        String name = string(node, path);
        if (name.isEmpty()) {
            throw error(path, "must not be empty");
        }
        if (EDGE_SPACE.matcher(name).find()) {
            throw error(path, "must not start or end with white space: \"" + name + "\"");
        }
        return name;
    }

    /** How the back-check is simulated (spec 04, Amendment 21); absent keys take their defaults. */
    private BackCheckPlan backCheck(JsonNode node) throws ConfigException {
        JsonNode plan = object(node, "backcheck");
        checkKeys(plan, "backcheck", Set.of("share", "minDays", "maxDays", "backcheckers", "type1", "type2", "type3",
                "rates", "match", "same", "own", "backchecker"));
        BackCheckPlan d = BackCheckPlan.defaults();
        double share = plan.has("share") ? rate(plan.get("share"), "backcheck.share") : d.share();
        if (share == 0) {
            throw error("backcheck.share", "must be above 0");
        }
        int minDays = plan.has("minDays") ? boundedInt(plan.get("minDays"), "backcheck.minDays", 0, MAX_BACK_CHECK_DAYS)
                : d.minDays();
        int maxDays = plan.has("maxDays") ? boundedInt(plan.get("maxDays"), "backcheck.maxDays", 0, MAX_BACK_CHECK_DAYS)
                : d.maxDays();
        if (minDays > maxDays) {
            throw error(plan.has("minDays") ? "backcheck.minDays" : "backcheck.maxDays",
                    "minDays (" + minDays + ") must not be above maxDays (" + maxDays + ")");
        }
        int backcheckers = plan.has("backcheckers")
                ? boundedInt(plan.get("backcheckers"), "backcheck.backcheckers", 1, MAX_BACK_CHECKERS) : d.backcheckers();
        Map<String, String> named = new HashMap<>(); // the first key naming each question
        List<String> type1 = questionList(plan, "type1", named, true);
        List<String> type2 = questionList(plan, "type2", named, true);
        List<String> type3 = questionList(plan, "type3", named, true);
        JsonNode rates = plan.has("rates") ? object(plan.get("rates"), "backcheck.rates") : null;
        double[] rate = {d.rate1(), d.rate2(), d.rate3()};
        if (rates != null) {
            checkKeys(rates, "backcheck.rates", Set.of("type1", "type2", "type3"));
            for (int i = 0; i < rate.length; i++) {
                String key = "type" + (i + 1);
                if (rates.has(key)) {
                    rate[i] = rate(rates.get(key), "backcheck.rates." + key);
                }
            }
        }
        Map<String, String> match = new LinkedHashMap<>();
        if (plan.has("match")) {
            JsonNode pairs = object(plan.get("match"), "backcheck.match");
            for (Iterator<String> it = pairs.fieldNames(); it.hasNext(); ) {
                String key = it.next();
                if (key.isEmpty() || EDGE_SPACE.matcher(key).find()) {
                    throw error("backcheck.match", "has a key that is empty or starts or ends with white space: \""
                            + key + "\"");
                }
                match.put(key, questionName(pairs.get(key), "backcheck.match." + key));
                named.putIfAbsent(key, "match");
            }
        }
        List<String> same = questionList(plan, "same", named, false);
        List<String> own = questionList(plan, "own", named, true);
        String backchecker = null;
        if (plan.has("backchecker")) {
            backchecker = questionName(plan.get("backchecker"), "backcheck.backchecker");
            if (named.containsKey(backchecker)) {
                throw error("backcheck.backchecker", "\"" + backchecker + "\" is also in " + named.get(backchecker));
            }
        }
        return new BackCheckPlan(share, minDays, maxDays, backcheckers, type1, type2, type3, rate[0], rate[1], rate[2],
                Collections.unmodifiableMap(match), same, own, Optional.ofNullable(backchecker));
    }

    /** A list of questions of the back-check; with {@code exclusive}, none can be in a key read before. */
    private List<String> questionList(JsonNode plan, String key, Map<String, String> named, boolean exclusive)
            throws ConfigException {
        if (!plan.has(key)) {
            return List.of();
        }
        JsonNode list = plan.get(key);
        if (!list.isArray()) {
            throw error("backcheck." + key, "must be an array of question names" + found(list));
        }
        List<String> names = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            String path = "backcheck." + key + "[" + i + "]";
            String name = questionName(list.get(i), path);
            if (names.contains(name)) {
                throw error(path, "names the question \"" + name + "\" twice");
            }
            if (exclusive && named.containsKey(name)) {
                throw error(path, "\"" + name + "\" is also in " + named.get(name));
            }
            names.add(name);
        }
        for (String name : names) {
            named.putIfAbsent(name, key);
        }
        return List.copyOf(names);
    }

    /** The questions whose answer is corrected after the interview (spec 04, Amendment 17). */
    private List<Correction> corrections(JsonNode node) throws ConfigException {
        if (!node.isArray()) {
            throw error("corrections", "must be an array of objects, one per question corrected");
        }
        List<Correction> corrections = new ArrayList<>();
        Set<String> names = new HashSet<>();
        for (int i = 0; i < node.size(); i++) {
            String path = "corrections[" + i + "]";
            JsonNode correction = object(node.get(i), path);
            checkKeys(correction, path, Set.of("field", "value", "rate", "instance", "if"));
            if (!correction.has("field")) {
                throw error(path, "needs \"field\", the question corrected");
            }
            String field = questionName(correction.get("field"), path + ".field");
            if (!names.add(field)) {
                throw error(path + ".field", "names the field '" + field + "' twice");
            }
            String value = null;
            if (correction.has("value")) {
                value = string(correction.get("value"), path + ".value");
                if (value.isEmpty()) {
                    throw error(path + ".value", "must not be empty");
                }
            }
            double rate = correction.has("rate") ? rate(correction.get("rate"), path + ".rate") : Correction.DEFAULT_RATE;
            List<Integer> instance = correction.has("instance")
                    ? instance(correction.get("instance"), path + ".instance") : List.of();
            String condition = null;
            if (correction.has("if")) {
                expression(correction.get("if"), path + ".if");
                condition = correction.get("if").textValue();
            }
            corrections.add(new Correction(field, value, rate, instance, condition));
        }
        return corrections;
    }

    /** What to change when a question is blocked (spec 04, Amendment 19). */
    private List<RepairRule> repairs(JsonNode node) throws ConfigException {
        if (!node.isArray()) {
            throw error("repairs", "must be an array of objects, one per blocked question");
        }
        List<RepairRule> rules = new ArrayList<>();
        Set<String> blockers = new HashSet<>();
        for (int i = 0; i < node.size(); i++) {
            String path = "repairs[" + i + "]";
            JsonNode rule = object(node.get(i), path);
            checkKeys(rule, path, Set.of("blocker", "fix"));
            if (!rule.has("blocker")) {
                throw error(path, "needs \"blocker\", the blocked question, or \"*\" for any other");
            }
            boolean any = rule.get("blocker").isTextual() && rule.get("blocker").textValue().equals("*");
            String blocker = any ? "*" : questionName(rule.get("blocker"), path + ".blocker");
            if (!blockers.add(blocker)) {
                throw error(path + ".blocker", "names '" + blocker + "' twice");
            }
            List<String> fix = new ArrayList<>();
            if (rule.has("fix")) {
                JsonNode names = rule.get("fix");
                if (any) {
                    throw error(path + ".fix", "is not allowed with the blocker \"*\"");
                }
                if (!names.isArray() || names.size() == 0) {
                    throw error(path + ".fix", "must be a non-empty array of question names" + found(names));
                }
                for (int j = 0; j < names.size(); j++) {
                    String name = questionName(names.get(j), path + ".fix[" + j + "]");
                    if (name.equals(blocker)) {
                        throw error(path + ".fix[" + j + "]", "must differ from the blocked question '" + blocker + "'");
                    }
                    if (fix.contains(name)) {
                        throw error(path + ".fix[" + j + "]", "names '" + name + "' twice");
                    }
                    fix.add(name);
                }
            }
            rules.add(new RepairRule(blocker, List.copyOf(fix)));
        }
        return rules;
    }

    /** The position of a repeat instance, or its positions in nested repeats (spec 04, Amendment 18). */
    private List<Integer> instance(JsonNode node, String path) throws ConfigException {
        if (!node.isArray()) {
            return List.of(boundedInt(node, path, 1, Integer.MAX_VALUE));
        }
        if (node.size() == 0) {
            throw error(path, "must not be empty: give one position per repeat, from the outermost");
        }
        List<Integer> positions = new ArrayList<>();
        for (int i = 0; i < node.size(); i++) {
            positions.add(boundedInt(node.get(i), path + "[" + i + "]", 1, Integer.MAX_VALUE));
        }
        return List.copyOf(positions);
    }

    /** The day a new version of the form is deployed (spec 04, Amendment 14). */
    private FormUpdate formUpdate(JsonNode node) throws ConfigException {
        JsonNode update = object(node, "formUpdate");
        checkKeys(update, "formUpdate", Set.of("date", "previousVersion"));
        if (!update.has("date")) {
            throw error("formUpdate", "needs \"date\", the first day of the new version");
        }
        LocalDate date = date(update.get("date"), "formUpdate.date");
        String previous = null;
        if (update.has("previousVersion")) {
            previous = string(update.get("previousVersion"), "formUpdate.previousVersion");
            if (previous.isEmpty()) {
                throw error("formUpdate.previousVersion", "must not be empty");
            }
        }
        return new FormUpdate(date, previous);
    }

    /** The coordinate columns of the preloaded village list (spec 04, Amendment 10). */
    private Villages villages(JsonNode node) throws ConfigException {
        JsonNode villages = object(node, "villages");
        checkKeys(villages, "villages", Set.of("latitude", "longitude"));
        String[] columns = new String[2];
        String[] keys = {"latitude", "longitude"};
        for (int i = 0; i < 2; i++) {
            String path = "villages." + keys[i];
            if (!villages.has(keys[i])) {
                throw error("villages", "needs \"" + keys[i] + "\", the name of the column holding " + keys[i] + "s");
            }
            String name = string(villages.get(keys[i]), path);
            if (name.isEmpty()) {
                throw error(path, "must not be empty");
            }
            if (EDGE_SPACE.matcher(name).find()) {
                throw error(path, "must not start or end with white space: \"" + name + "\"");
            }
            columns[i] = name;
        }
        if (columns[0].equals(columns[1])) {
            throw error("villages", "the latitude and longitude columns must differ, not both '" + columns[0] + "'");
        }
        return new Villages(columns[0], columns[1]);
    }

    /** The form's consent questions (spec 04, Amendment 8). */
    private Consent consent(JsonNode node) throws ConfigException {
        JsonNode consent = object(node, "consent");
        checkKeys(consent, "consent", Set.of("fields", "rate", "yes", "no"));
        if (!consent.has("fields")) {
            throw error("consent", "needs \"fields\", the consent questions");
        }
        JsonNode list = consent.get("fields");
        if (!list.isArray() || list.size() == 0) {
            throw error("consent.fields", "must be a non-empty array of question names");
        }
        List<String> fields = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            String path = "consent.fields[" + i + "]";
            String name = string(list.get(i), path);
            if (name.isEmpty()) {
                throw error(path, "must not be empty");
            }
            if (EDGE_SPACE.matcher(name).find()) {
                throw error(path, "must not start or end with white space: \"" + name + "\"");
            }
            if (fields.contains(name)) {
                throw error(path, "names the field '" + name + "' twice");
            }
            fields.add(name);
        }
        double rate = consent.has("rate") ? rate(consent.get("rate"), "consent.rate") : Consent.DEFAULT_RATE;
        String yes = consent.has("yes") ? string(consent.get("yes"), "consent.yes") : Consent.DEFAULT_YES;
        String no = consent.has("no") ? string(consent.get("no"), "consent.no") : Consent.DEFAULT_NO;
        if (yes.isEmpty()) {
            throw error("consent.yes", "must not be empty");
        }
        if (no.isEmpty()) {
            throw error("consent.no", "must not be empty");
        }
        if (yes.equals(no)) {
            throw error("consent", "the consenting and refusing values must differ, not both '" + yes + "'");
        }
        return new Consent(fields, rate, yes, no);
    }

    /** The rates of injected problems (spec 04, Amendment 6); absent keys take their defaults. */
    private ProblemRates problems(JsonNode node) throws ConfigException {
        JsonNode problems = object(node, "problems");
        Set<String> keys = new HashSet<>(PROBLEM_KEYS);
        keys.add("outliers");
        keys.add("leftOpen");
        keys.add("faults");
        checkKeys(problems, "problems", keys);
        ProblemRates d = ProblemRates.defaults();
        double[] rates = {d.resent(), d.reinterview(), d.shortDuration(), d.longDuration(), d.offHours(),
                d.overlap(), d.travel()};
        for (int i = 0; i < rates.length; i++) {
            String key = PROBLEM_KEYS.get(i);
            if (problems.has(key)) {
                rates[i] = rate(problems.get(key), "problems." + key);
            }
        }
        double outliers = problems.has("outliers") ? rate(problems.get("outliers"), "problems.outliers") : d.outliers();
        List<String> faults = problems.has("faults") ? faults(problems.get("faults")) : d.faults();
        double leftOpen = problems.has("leftOpen") ? rate(problems.get("leftOpen"), "problems.leftOpen") : d.leftOpen();
        return new ProblemRates(rates[0], rates[1], rates[2], rates[3], rates[4], rates[5], rates[6], leftOpen, outliers,
                faults);
    }

    /** The faults of faulty enumerators (spec 04, Amendment 7): distinct known names, in file order. */
    private List<String> faults(JsonNode node) throws ConfigException {
        if (!node.isArray()) {
            throw error("problems.faults", "must be an array of fault names");
        }
        List<String> faults = new ArrayList<>();
        for (int i = 0; i < node.size(); i++) {
            String path = "problems.faults[" + i + "]";
            String name = string(node.get(i), path);
            if (!ProblemRates.FAULTS.contains(name)) {
                throw error(path, "must be one of " + String.join(", ", ProblemRates.FAULTS) + ", not '" + name + "'");
            }
            if (faults.contains(name)) {
                throw error(path, "names the fault '" + name + "' twice");
            }
            faults.add(name);
        }
        return faults;
    }

    // --- Sections -------------------------------------------------------------------

    /** The survey id question or the language (spec 04, A4 and A23): a name without white space at its edges. */
    private String name(JsonNode node, String path) throws ConfigException {
        String name = string(node, path);
        if (name.isEmpty()) {
            throw error(path, "must not be empty");
        }
        if (EDGE_SPACE.matcher(name).find()) {
            throw error(path, "must not start or end with white space: \"" + name + "\"");
        }
        return name;
    }

    static final java.util.regex.Pattern EDGE_SPACE = java.util.regex.Pattern.compile("^[ \t\r\n\f]|[ \t\r\n\f]$");

    private ZoneId zone(JsonNode node) throws ConfigException {
        String id = string(node, "timeZone");
        try {
            return ZoneId.of(id);
        } catch (DateTimeException e) {
            throw error("timeZone", "\"" + id + "\" is not a time-zone ID (" + e.getMessage() + ")");
        }
    }

    /** The team's "don't know" or "refused" codes (spec 04, Amendments 11 and 12). */
    private List<String> teamCodes(JsonNode node, String key) throws ConfigException {
        List<String> codes = codes(node, key);
        if (codes.isEmpty()) {
            throw error(key, "must name at least one code");
        }
        return codes;
    }

    private List<String> specialValues(JsonNode node) throws ConfigException {
        return codes(node, "specialValues");
    }

    private List<String> codes(JsonNode node, String key) throws ConfigException {
        if (!node.isArray()) {
            throw error(key, "must be an array of strings" + found(node));
        }
        List<String> values = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < node.size(); i++) {
            String path = key + "[" + i + "]";
            String value = string(node.get(i), path);
            if (value.isEmpty()) {
                throw error(path, "must not be an empty string");
            }
            if (!seen.add(value)) {
                throw error(path, "repeats the value \"" + value + "\"");
            }
            values.add(value);
        }
        return values;
    }

    private NumericRange numericRange(JsonNode node, String path) throws ConfigException {
        JsonNode range = object(node, path);
        checkKeys(range, path, MIN_MAX);
        requireBoth(range, path);
        double min = number(range.get("min"), path + ".min");
        double max = number(range.get("max"), path + ".max");
        if (min > max) {
            throw error(path, "min (" + min + ") must not be greater than max (" + max + ")");
        }
        return new NumericRange(min, max);
    }

    private Map<String, FieldOverride> fields(JsonNode node) throws ConfigException {
        JsonNode fields = object(node, "fields");
        Map<String, FieldOverride> result = new LinkedHashMap<>();
        for (Iterator<Map.Entry<String, JsonNode>> it = fields.fields(); it.hasNext(); ) {
            Map.Entry<String, JsonNode> entry = it.next();
            String name = entry.getKey();
            if (name.isEmpty()) {
                throw error("fields", "a field name must not be empty");
            }
            if (!name.equals(name.strip()) || !name.equals(name.trim())) {
                throw error("fields", "the field name \"" + name + "\" must not start or end with white space");
            }
            result.put(name, override(entry.getValue(), "fields." + name));
        }
        return result;
    }

    private FieldOverride override(JsonNode node, String path) throws ConfigException {
        return override(node, path, false);
    }

    /** An override, or a rule's settings when {@code rule} (then "if" is required and "when" not allowed). */
    private FieldOverride override(JsonNode node, String path, boolean rule) throws ConfigException {
        JsonNode o = object(node, path);
        checkKeys(o, path, rule ? RULE_KEYS : OVERRIDE_KEYS);
        if (o.size() == 0 || rule && o.size() == 1 && o.has("if")) {
            throw error(path, "must set at least one of value, expr, min/max, weights, texts, distribution, area"
                    + (rule ? "" : ", when") + " or missingRate");
        }
        boolean hasValue = o.has("value");
        if (hasValue && (o.has("min") || o.has("max") || o.has("weights") || o.has("texts") || o.has("expr")
                || o.has("distribution"))) {
            throw error(path, "value cannot be combined with expr, min/max, weights, texts or distribution");
        }
        if (o.has("expr") && (o.has("min") || o.has("max") || o.has("weights") || o.has("texts") || o.has("distribution"))) {
            throw error(path, "expr cannot be combined with value, min/max, weights, texts or distribution");
        }
        if (o.has("distribution") && (o.has("weights") || o.has("texts"))) {
            throw error(path, "distribution cannot be combined with value, weights or texts");
        }
        String value = hasValue ? fixedValue(o.get("value"), path + ".value") : null;
        FieldRange range = (o.has("min") || o.has("max")) ? fieldRange(o, path) : null;
        Map<String, Double> weights = o.has("weights") ? weights(o.get("weights"), path + ".weights") : Map.of();
        List<String> texts = o.has("texts") ? texts(o.get("texts"), path + ".texts") : List.of();
        Double missingRate = o.has("missingRate") ? rate(o.get("missingRate"), path + ".missingRate") : null;
        Distribution distribution = o.has("distribution") ? distribution(o.get("distribution"), path + ".distribution") : null;
        if (distribution != null && range instanceof DateRange) {
            throw error(path, "distribution can only be combined with numeric min/max");
        }
        String expr = o.has("expr") ? expression(o.get("expr"), path + ".expr") : null;
        Area area = o.has("area") ? area(o.get("area"), path + ".area") : null;
        List<OverrideRule> rules = new ArrayList<>();
        if (rule) {
            expression(o.get("if"), path + ".if");
        } else if (o.has("when")) {
            JsonNode when = o.get("when");
            if (!when.isArray() || when.size() == 0) {
                throw error(path + ".when", "must be a non-empty array of rules" + found(when));
            }
            for (int i = 0; i < when.size(); i++) {
                String rulePath = path + ".when[" + i + "]";
                JsonNode r = object(when.get(i), rulePath);
                if (!r.has("if")) {
                    throw error(rulePath, "must have an \"if\" condition");
                }
                rules.add(new OverrideRule(r.get("if").textValue(), override(r, rulePath, true)));
            }
        }
        return new FieldOverride(value, range, weights, texts, missingRate, distribution, expr, area, rules);
    }

    private Distribution distribution(JsonNode node, String path) throws ConfigException {
        JsonNode o = object(node, path);
        checkKeys(o, path, Set.of("normal", "lognormal"));
        if (o.size() != 1) {
            throw error(path, "must have exactly one of normal or lognormal");
        }
        String kind = o.has("normal") ? "normal" : "lognormal";
        String p = path + "." + kind;
        JsonNode params = object(o.get(kind), p);
        checkKeys(params, p, MEAN_SD);
        if (!params.has("mean") || !params.has("sd")) {
            throw error(p, "must have both mean and sd");
        }
        double mean = number(params.get("mean"), p + ".mean");
        double sd = number(params.get("sd"), p + ".sd");
        if (sd < 0) {
            throw error(p + ".sd", "must not be negative (" + sd + ")");
        }
        if (kind.equals("lognormal") && !(mean > 0)) {
            throw error(p + ".mean", "must be greater than 0 for a lognormal distribution (" + mean + ")");
        }
        return new Distribution(kind, mean, sd);
    }

    private Area area(JsonNode node, String path) throws ConfigException {
        JsonNode o = object(node, path);
        checkKeys(o, path, AREA_KEYS);
        for (String key : List.of("minLatitude", "maxLatitude", "minLongitude", "maxLongitude")) {
            if (!o.has(key)) {
                throw error(path, "must have " + key);
            }
        }
        double minLat = coordinate(o.get("minLatitude"), path + ".minLatitude", 90);
        double maxLat = coordinate(o.get("maxLatitude"), path + ".maxLatitude", 90);
        double minLon = coordinate(o.get("minLongitude"), path + ".minLongitude", 180);
        double maxLon = coordinate(o.get("maxLongitude"), path + ".maxLongitude", 180);
        if (minLat > maxLat) {
            throw error(path, "minLatitude (" + minLat + ") must not be greater than maxLatitude (" + maxLat + ")");
        }
        if (minLon > maxLon) {
            throw error(path, "minLongitude (" + minLon + ") must not be greater than maxLongitude (" + maxLon + ")");
        }
        return new Area(minLat, maxLat, minLon, maxLon);
    }

    private double coordinate(JsonNode node, String path, double limit) throws ConfigException {
        double value = number(node, path);
        if (!(value >= -limit && value <= limit)) {
            throw error(path, "must be between " + (int) -limit + " and " + (int) limit + ", not " + value);
        }
        return value;
    }

    private Map<String, Double> profiles(JsonNode node) throws ConfigException {
        JsonNode o = object(node, "profiles");
        if (o.size() == 0) {
            throw error("profiles", "must list at least one profile");
        }
        Map<String, Double> profiles = new LinkedHashMap<>();
        boolean positive = false;
        for (Iterator<Map.Entry<String, JsonNode>> it = o.fields(); it.hasNext(); ) {
            Map.Entry<String, JsonNode> entry = it.next();
            String name = entry.getKey();
            if (name.isEmpty() || !name.equals(name.strip())) {
                throw error("profiles", "the profile name \"" + name + "\" must be non-empty, without leading or trailing white space");
            }
            double weight = number(entry.getValue(), "profiles." + name);
            if (weight < 0) {
                throw error("profiles." + name, "a weight must not be negative (" + weight + ")");
            }
            positive |= weight > 0;
            profiles.put(name, weight);
        }
        if (!positive) {
            throw error("profiles", "at least one weight must be greater than 0");
        }
        return profiles;
    }

    private Map<String, List<String>> textPools(JsonNode node) throws ConfigException {
        JsonNode o = object(node, "textPools");
        checkKeys(o, "textPools", POOLS);
        Map<String, List<String>> pools = new LinkedHashMap<>();
        for (Iterator<Map.Entry<String, JsonNode>> it = o.fields(); it.hasNext(); ) {
            Map.Entry<String, JsonNode> entry = it.next();
            String path = "textPools." + entry.getKey();
            List<String> texts = texts(entry.getValue(), path);
            for (int i = 0; i < texts.size(); i++) {
                if (texts.get(i).isEmpty()) {
                    throw error(path + "[" + i + "]", "must not be an empty string");
                }
            }
            pools.put(entry.getKey(), texts);
        }
        return pools;
    }

    /** An XPath expression of the configuration: a non-empty string that parses once ${x} are paths. */
    private String expression(JsonNode node, String path) throws ConfigException {
        String text = string(node, path);
        if (text.isBlank()) {
            throw error(path, "must not be empty");
        }
        try {
            org.javarosa.xpath.XPathParseTool.parseXPath(text.replaceAll("\\$\\{([^}]*)\\}", "/data/$1"));
        } catch (org.javarosa.xpath.parser.XPathSyntaxException | RuntimeException e) {
            throw error(path, "is not a valid expression (" + e.getMessage() + ")");
        }
        return text;
    }

    private FieldRange fieldRange(JsonNode o, String path) throws ConfigException {
        requireBoth(o, path);
        JsonNode min = o.get("min");
        JsonNode max = o.get("max");
        for (String bound : List.of("min", "max")) {
            JsonNode b = o.get(bound);
            if (!b.isNumber() && !b.isTextual()) {
                throw error(path + "." + bound, "must be a number or a date (YYYY-MM-DD)" + found(b));
            }
        }
        if (min.isNumber() && max.isNumber()) {
            double lo = number(min, path + ".min");
            double hi = number(max, path + ".max");
            if (lo > hi) {
                throw error(path, "min (" + lo + ") must not be greater than max (" + hi + ")");
            }
            return new NumericRange(lo, hi);
        }
        if (min.isTextual() && max.isTextual()) {
            LocalDate lo = date(min, path + ".min");
            LocalDate hi = date(max, path + ".max");
            if (lo.isAfter(hi)) {
                throw error(path, "min (" + lo + ") must not be after max (" + hi + ")");
            }
            return new DateRange(lo, hi);
        }
        throw error(path, "min and max must both be numbers or both be dates (YYYY-MM-DD)");
    }

    private Map<String, Double> weights(JsonNode node, String path) throws ConfigException {
        JsonNode o = object(node, path);
        if (o.size() == 0) {
            throw error(path, "must list at least one choice");
        }
        Map<String, Double> weights = new LinkedHashMap<>();
        boolean positive = false;
        for (Iterator<Map.Entry<String, JsonNode>> it = o.fields(); it.hasNext(); ) {
            Map.Entry<String, JsonNode> entry = it.next();
            String entryPath = path + "." + entry.getKey();
            double weight = number(entry.getValue(), entryPath);
            if (weight < 0) {
                throw error(entryPath, "a weight must not be negative (" + weight + ")");
            }
            positive |= weight > 0;
            weights.put(entry.getKey(), weight);
        }
        if (!positive) {
            throw error(path, "at least one weight must be greater than 0");
        }
        return weights;
    }

    private List<String> texts(JsonNode node, String path) throws ConfigException {
        if (!node.isArray()) {
            throw error(path, "must be an array of strings" + found(node));
        }
        if (node.size() == 0) {
            throw error(path, "must contain at least one text");
        }
        List<String> texts = new ArrayList<>(node.size());
        for (int i = 0; i < node.size(); i++) {
            texts.add(string(node.get(i), path + "[" + i + "]"));
        }
        return texts;
    }

    // --- Values ---------------------------------------------------------------------

    private String fixedValue(JsonNode node, String path) throws ConfigException {
        if (node.isTextual()) {
            return node.textValue();
        }
        if (node.isNumber()) {
            BigDecimal exact = node.decimalValue();
            if (isWhole(exact)) {
                return exact.toBigIntegerExact().toString();
            }
            return Double.toString(exact.doubleValue());
        }
        throw error(path, "must be a string or a number" + found(node));
    }

    private BigDecimal integer(JsonNode node, String path) throws ConfigException {
        if (node == null || !node.isNumber()) {
            throw error(path, "must be an integer" + found(node));
        }
        // Jackson reads a number too large for a BigDecimal-free parse (1e400) as an infinite double.
        if (node.isDouble() && !Double.isFinite(node.doubleValue())) {
            throw error(path, "is out of range (" + node.asText() + ")");
        }
        BigDecimal exact = node.decimalValue();
        if (!isWhole(exact)) {
            throw error(path, "must be an integer, not " + exact.toPlainString());
        }
        try {
            BigDecimal whole = exact.setScale(0);
            whole.longValueExact();
            return whole;
        } catch (ArithmeticException e) {
            throw error(path, "is out of range (" + exact.toPlainString() + ")");
        }
    }

    private int boundedInt(JsonNode node, String path, int min, int max) throws ConfigException {
        BigDecimal value = integer(node, path);
        if (value.compareTo(BigDecimal.valueOf(min)) < 0 || value.compareTo(BigDecimal.valueOf(max)) > 0) {
            throw error(path, "must be between " + min + " and " + max + ", not " + value.toPlainString());
        }
        return value.intValueExact();
    }

    private double number(JsonNode node, String path) throws ConfigException {
        if (node == null || !node.isNumber()) {
            throw error(path, "must be a number" + found(node));
        }
        if ((node.isDouble() || node.isFloat()) && !Double.isFinite(node.doubleValue())) {
            throw error(path, "must be a finite number, not " + node.asText());
        }
        return node.decimalValue().doubleValue();
    }

    private double rate(JsonNode node, String path) throws ConfigException {
        double rate = number(node, path);
        if (!(rate >= 0 && rate <= 1)) {
            throw error(path, "must be between 0 and 1, not " + rate);
        }
        return rate;
    }

    private String string(JsonNode node, String path) throws ConfigException {
        if (node == null || !node.isTextual()) {
            throw error(path, "must be a string" + found(node));
        }
        return node.textValue();
    }

    private LocalDateTime dateTime(JsonNode node, String path) throws ConfigException {
        String text = string(node, path);
        try {
            return LocalDateTime.parse(text, START);
        } catch (DateTimeParseException e) {
            throw error(path, "must be a local date-time YYYY-MM-DDTHH:MM[:SS], not \"" + text + "\"");
        }
    }

    private LocalDate date(JsonNode node, String path) throws ConfigException {
        String text = string(node, path);
        try {
            return LocalDate.parse(text, DATE);
        } catch (DateTimeParseException e) {
            throw error(path, "must be a date YYYY-MM-DD, not \"" + text + "\"");
        }
    }

    private JsonNode object(JsonNode node, String path) throws ConfigException {
        if (node == null || !node.isObject()) {
            throw error(path, "must be a JSON object" + found(node));
        }
        return node;
    }

    // --- Helpers --------------------------------------------------------------------

    private void checkKeys(JsonNode object, String path, Set<String> allowed) throws ConfigException {
        for (Iterator<String> it = object.fieldNames(); it.hasNext(); ) {
            String key = it.next();
            if (!allowed.contains(key)) {
                throw error(path.isEmpty() ? key : path + "." + key, "is not a known setting");
            }
        }
    }

    private void requireBoth(JsonNode object, String path) throws ConfigException {
        for (String key : List.of("min", "max")) {
            if (!object.has(key)) {
                throw error(path + "." + key, "is missing (min and max must be given together)");
            }
        }
    }

    private static boolean isWhole(BigDecimal value) {
        return value.signum() == 0 || value.stripTrailingZeros().scale() <= 0;
    }

    private static String found(JsonNode node) {
        if (node == null) {
            return "";
        }
        return node.isNull() ? ", not null" : ", not " + node.getNodeType().toString().toLowerCase();
    }

    private ConfigException error(String path, String reason) {
        return new ConfigException(source + ": " + path + " " + reason);
    }
}
