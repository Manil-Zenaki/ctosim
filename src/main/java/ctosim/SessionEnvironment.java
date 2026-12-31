package ctosim;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.function.Supplier;
import org.javarosa.core.model.Constants;
import org.javarosa.core.model.FormDef;
import org.javarosa.core.model.IFormElement;
import org.javarosa.core.model.QuestionDef;
import org.javarosa.core.model.condition.EvaluationContext;
import org.javarosa.core.model.condition.IFunctionHandler;
import org.javarosa.core.model.data.DateData;
import org.javarosa.core.model.data.DateTimeData;
import org.javarosa.core.model.data.IAnswerData;
import org.javarosa.core.model.data.StringData;
import org.javarosa.core.model.instance.TreeElement;
import org.javarosa.core.model.instance.TreeReference;
import org.javarosa.core.model.utils.DateUtils;
import org.javarosa.core.model.utils.IPreloadHandler;
import org.javarosa.core.model.utils.QuestionPreloader;
import org.javarosa.core.util.MathUtils;
import org.javarosa.core.util.PropertyUtils;
import org.javarosa.xpath.expr.XPathFuncExpr;
import org.javarosa.xpath.expr.XPathNumericLiteral;

/**
 * Where a session takes the time and randomness that the form's expressions and metadata
 * preloads use (spec 06). The form's own today(), now(), random() and uuid() calls are
 * rewritten to internal functions by {@link EngineExpressions}; this class gives those
 * functions their meaning: native in ordinary sessions, simulated in simulated sessions.
 */
final class SessionEnvironment {

    static final String TODAY = "ctosim-today";
    static final String NOW = "ctosim-now";
    static final String RANDOM = "ctosim-random";
    static final String UUID = "ctosim-uuid";
    static final String VERSION = "ctosim-version";

    private SessionEnvironment() {
    }

    /** Native behaviour, for ordinary sessions: the real clock and the engine's randomness. */
    static void registerNative(FormDef form) {
        EvaluationContext ec = form.getEvaluationContext();
        ec.addFunctionHandler(function(TODAY, () -> DateUtils.roundDate(new Date())));
        ec.addFunctionHandler(function(NOW, Date::new));
        ec.addFunctionHandler(function(RANDOM, () -> MathUtils.getRand().nextDouble()));
        ec.addFunctionHandler(keyed(UUID, (args, e) -> args.length < 2 ? PropertyUtils.genUUID()
                : PropertyUtils.genGUID(length(args[1]))));
    }

    /** The version of the form that the session is filled in with, or null (spec 07, Amendment 27). */
    static void registerVersion(FormDef form, String version) {
        String text = version == null ? "" : version;
        form.getEvaluationContext().addFunctionHandler(function(VERSION, () -> text));
    }

    /**
     * Simulated behaviour: time from {@code clock}, randomness from {@code seed}, device
     * properties (deviceid, username, ...) from {@code properties}.
     */
    static void registerSimulated(FormDef form, SimulatedClock clock, long seed, Map<String, String> properties) {
        Draws draws = new Draws(seed);
        LocalDateTime opened = clock.now();
        EvaluationContext ec = form.getEvaluationContext();
        ec.addFunctionHandler(function(TODAY, () -> toDate(clock.now().toLocalDate().atStartOfDay())));
        ec.addFunctionHandler(function(NOW, () -> toDate(clock.now())));
        ec.addFunctionHandler(keyed(RANDOM, (args, e) -> draws.next("random", args, e).nextDouble()));
        ec.addFunctionHandler(keyed(UUID, (args, e) -> args.length < 2 ? uuid(draws.next("uuid", args, e))
                : code(draws.next("uuid-length", args, e), length(args[1]))));
        // Screen time: pauses do not count (spec 07, Amendment 12).
        Supplier<Long> seconds = () -> Math.floorDiv(
                Duration.between(opened, clock.now()).minus(clock.paused()).toNanos(), 1_000_000_000L);
        ec.addFunctionHandler(function("duration", () -> (double) seconds.get()));
        // Nobody called (spec 07, Amendment 26).
        ec.addFunctionHandler(function("phone-call-log",
                () -> "Form started||0\nForm exited||" + seconds.get()));

        Date today = toDate(opened.toLocalDate().atStartOfDay());
        ec.addFunctionHandler(keyed(EngineExpressions.STORE_TODAY, (args, e) -> {
            Object result = XPathFuncExpr.unpack(args[0]);
            return SurveyCtoFunctionLibrary.stored(result instanceof String text && !text.isBlank() && !isDate(text)
                    ? today : result);
        }));
        ec.addFunctionHandler(new ChoiceNames(form));

        ec.addFunctionHandler(function("device-info", () -> DeviceInfo.of(properties.get("deviceid"))));
        ec.addFunctionHandler(function("username", () -> properties.getOrDefault("username", "")));

        form.getPreloader().addPreloadHandler(new TimestampPreload(clock));
        form.getPreloader().addPreloadHandler(new TodayPreload(clock));
        form.getPreloader().addPreloadHandler(new PropertyPreload(properties));
        form.getPreloader().addPreloadHandler(new UidPreload(draws));
        seedRandomOrders(form, draws);
    }

    /** Choices with randomize=true and no seed: the engine would shuffle them with draws of its own. */
    private static void seedRandomOrders(IFormElement parent, Draws draws) {
        if (parent instanceof QuestionDef question && question.getDynamicChoices() != null
                && question.getDynamicChoices().randomize && question.getDynamicChoices().randomSeedExpr == null) {
            String path = ((TreeReference) question.getBind().getReference()).genericize().toString(false);
            question.getDynamicChoices().randomSeedExpr =
                    new XPathNumericLiteral((double) draws.next("randomize", "", path).nextInt());
        }
        if (parent.getChildren() != null) {
            parent.getChildren().forEach(child -> seedRandomOrders(child, draws));
        }
    }

    /**
     * The session's random values. The engine does not evaluate expressions in the same order
     * every time a form is parsed, so a single sequential generator would hand the same draws
     * to different fields from one session to the next. Each draw is instead derived from the
     * seed, the call site (the number given to the internal call), the node being evaluated
     * and how many draws that call site already made for that node.
     */
    static final class Draws {
        private final long seed;
        private final java.util.Map<String, Integer> counts = new java.util.HashMap<>();

        Draws(long seed) {
            this.seed = seed;
        }

        SplittableRandom next(String kind, String site, String node) {
            String key = kind + '|' + site + '|' + node;
            int n = counts.merge(key, 1, Integer::sum);
            return new SplittableRandom(hash(seed, key + '|' + n));
        }

        SplittableRandom next(String kind, Object[] args, EvaluationContext ec) {
            String site = args.length > 0 ? XPathFuncExpr.toString(
                    XPathFuncExpr.unpack(args[0])) : "";
            TreeReference context = ec.getContextRef();
            return next(kind, site, context == null ? "" : context.toString(true));
        }

        /** 64-bit FNV-1a of the UTF-8 key, mixed with the seed. */
        private static long hash(long seed, String key) {
            long h = 0xcbf29ce484222325L ^ seed;
            for (byte b : key.getBytes(java.nio.charset.StandardCharsets.UTF_8)) {
                h ^= b & 0xff;
                h *= 0x100000001b3L;
            }
            return h;
        }
    }

    /** Whether the engine can store {@code text} in a date field. */
    private static boolean isDate(String text) {
        try {
            return IAnswerData.wrapData(text, Constants.DATATYPE_DATE) != null;
        } catch (RuntimeException e) {
            return false;
        }
    }

    static Date toDate(LocalDateTime local) {
        return Date.from(local.atZone(ZoneId.systemDefault()).toInstant());
    }

    /** A version-4 UUID (variant 10xx) from the session's random sequence. */
    static String uuid(SplittableRandom random) {
        long high = (random.nextLong() & 0xffffffffffff0fffL) | 0x0000000000004000L;
        long low = (random.nextLong() & 0x3fffffffffffffffL) | 0x8000000000000000L;
        return new java.util.UUID(high, low).toString();
    }

    /** The value of uuid(length): digits and capital letters. */
    private static String code(SplittableRandom random, int length) {
        StringBuilder code = new StringBuilder();
        for (int i = 0; i < length; i++) {
            code.append(Character.toUpperCase(Character.forDigit(random.nextInt(36), 36)));
        }
        return code.toString();
    }

    /** The argument of uuid(length), read as the engine does. */
    private static int length(Object argument) {
        return XPathFuncExpr.toInt(argument).intValue();
    }

    private static IFunctionHandler keyed(String name, java.util.function.BiFunction<Object[], EvaluationContext, Object> body) {
        return new IFunctionHandler() {
            @Override
            public String getName() {
                return name;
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
                return body.apply(args, ec);
            }
        };
    }

    private static IFunctionHandler function(String name, Supplier<Object> value) {
        return new IFunctionHandler() {
            @Override
            public String getName() {
                return name;
            }

            @Override
            public List<Class<?>[]> getPrototypes() {
                return List.of();
            }

            @Override
            public boolean rawArgs() {
                return true; // the internal calls carry an ignored numbering argument
            }

            @Override
            public Object eval(Object[] args, EvaluationContext ec) {
                return value.get();
            }
        };
    }

    /** start: the clock when the session opens; end: the clock when the instance is post-processed. */
    private static final class TimestampPreload implements IPreloadHandler {
        private final SimulatedClock clock;

        TimestampPreload(SimulatedClock clock) {
            this.clock = clock;
        }

        @Override
        public String preloadHandled() {
            return "timestamp";
        }

        @Override
        public IAnswerData handlePreload(String params) {
            return "start".equals(params) ? new DateTimeData(toDate(clock.now())) : null;
        }

        @Override
        public boolean handlePostProcess(TreeElement node, String params) {
            if ("end".equals(params)) {
                node.setAnswer(new DateTimeData(toDate(clock.now())));
                return true;
            }
            return false;
        }
    }

    /** A field of type today: the clock's date when the session opens; the engine's own for other dates. */
    private static final class TodayPreload implements IPreloadHandler {
        private final SimulatedClock clock;
        private final QuestionPreloader engine = new QuestionPreloader();

        TodayPreload(SimulatedClock clock) {
            this.clock = clock;
        }

        @Override
        public String preloadHandled() {
            return "date";
        }

        @Override
        public IAnswerData handlePreload(String params) {
            return "today".equals(params) ? new DateData(toDate(clock.now().toLocalDate().atStartOfDay()))
                    : engine.getQuestionPreload(preloadHandled(), params);
        }

        @Override
        public boolean handlePostProcess(TreeElement node, String params) {
            return false;
        }
    }

    /** Metadata fields read from the device (jr:preload="property"): the session's own values. */
    private static final class PropertyPreload implements IPreloadHandler {
        private final Map<String, String> properties;

        PropertyPreload(Map<String, String> properties) {
            this.properties = properties;
        }

        @Override
        public String preloadHandled() {
            return "property";
        }

        @Override
        public IAnswerData handlePreload(String params) {
            String value = properties.get(params);
            return value == null || value.isEmpty() ? null : new StringData(value);
        }

        @Override
        public boolean handlePostProcess(TreeElement node, String params) {
            return false;
        }
    }

    /** instanceID: "uuid:" and an identifier drawn from the session's seed. */
    private static final class UidPreload implements IPreloadHandler {
        private final Draws draws;

        UidPreload(Draws draws) {
            this.draws = draws;
        }

        @Override
        public String preloadHandled() {
            return "uid";
        }

        @Override
        public IAnswerData handlePreload(String params) {
            // The engine does not say which node it is preloading; uid nodes are filled one per
            // instance, so the count kept by Draws tells successive ones apart.
            return new StringData("uuid:" + uuid(draws.next("uid", "preload", String.valueOf(params))));
        }

        @Override
        public boolean handlePostProcess(TreeElement node, String params) {
            return false;
        }
    }
}
