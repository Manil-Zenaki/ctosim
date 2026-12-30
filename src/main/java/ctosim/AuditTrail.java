package ctosim;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import org.javarosa.core.model.FormIndex;
import org.javarosa.core.model.instance.TreeReference;
import org.javarosa.form.api.FormEntryPrompt;

/**
 * What the enumerator sees during one interview, and the text audit it gives. The walker tells the
 * questions and notes it comes to and the seconds it gives them; {@link #events} turns them into
 * visits of screens. See specs/16-text-audits.md.
 */
final class AuditTrail {

    /** How far an enumerator goes back, in screens. */
    private static final int FARTHEST = 3;
    /** The time of a screen under which nobody goes back from it. */
    private static final long SHORTEST_TO_LEAVE = 6000;
    /** The longest opening and end of a form. */
    private static final long LONGEST_EDGE = 40_000;
    /** The usual time of a note, and the largest share of a question's time that its notes take. */
    private static final double NOTE = 3500;
    private static final double NOTES_SHARE = 0.4;
    /** The largest share of a screen's time that the opening or the end of the form takes. */
    private static final double EDGE_SHARE = 0.2;
    /** The shortest visit when going back. */
    private static final long GLIMPSE = 100;

    /** A field shown, with the choices it offers; {@code prompt}: to read a select's choices again, or null. */
    record Field(FormIndex index, TreeReference ref, String path, FormEntryPrompt prompt, List<String> values,
                 List<String> labels) { }

    private sealed interface Item permits Step, End, Pause, Reopening { }

    private record Pause(long millis) implements Item { }

    /** The end of the form is reached: coming back to the last screen is another visit of it. */
    private record End() implements Item { }

    private record Reopening(long closed, long opening) implements Item { }

    /** A question or a note that the enumerator comes to. */
    private static final class Step implements Item {
        final String screen;
        /** The field, after the others of its screen when the enumerator comes back to it. */
        final List<Field> fields;
        /** The screens to which the enumerator goes back from here, the nearest first; empty for none. */
        final List<List<Field>> earlier;
        long seconds;
        double minimum;
        boolean violated;

        Step(String screen, List<Field> fields, List<List<Field>> earlier) {
            this.screen = screen;
            this.fields = fields;
            this.earlier = earlier;
        }
    }

    private record Known(String screen, Field field) { }

    private final double goBackRate;
    private final SplittableRandom draws;
    private final List<Item> items = new ArrayList<>();
    /** The fields met so far, in form order. */
    private final TreeMap<FormIndex, Known> known = new TreeMap<>((a, b) -> a.compareTo(b));
    private boolean reopened;

    AuditTrail(double goBackRate, long seed) {
        this.goBackRate = goBackRate;
        this.draws = new SplittableRandom(seed);
    }

    // --- What the walker tells -------------------------------------------------------------

    /**
     * The enumerator comes to {@code field}, on {@code screen}: for the first time in the course of the
     * form, or, when {@code again}, because of a repair or a correction. {@code shown} tells which
     * fields are relevant, and {@code now} gives a field with the choices it offers at this moment.
     */
    void visit(String screen, Field field, boolean again, Predicate<TreeReference> shown, UnaryOperator<Field> now) {
        List<List<Field>> earlier = List.of();
        if (draws.nextDouble() < goBackRate && !reopened) {
            earlier = earlier(screen, field.index(), shown, now);
        }
        List<Field> fields = new ArrayList<>();
        if (again) {
            for (Known other : known.values()) {
                if (other.screen().equals(screen) && !other.field().path().equals(field.path())
                        && shown.test(other.field().ref())) {
                    fields.add(now.apply(other.field()));
                }
            }
        }
        fields.add(field);
        items.add(new Step(screen, fields, earlier));
        known.put(field.index(), new Known(screen, field));
    }

    private List<List<Field>> earlier(String screen, FormIndex from, Predicate<TreeReference> shown,
                                      UnaryOperator<Field> now) {
        List<List<Field>> screens = new ArrayList<>();
        String at = null;
        for (Known other : known.headMap(from, false).descendingMap().values()) {
            if (other.screen().equals(screen) || !shown.test(other.field().ref())) {
                continue;
            }
            if (!other.screen().equals(at)) {
                if (screens.size() == FARTHEST) {
                    break;
                }
                at = other.screen();
                screens.add(new ArrayList<>());
            }
            screens.get(screens.size() - 1).add(0, now.apply(other.field()));
        }
        return screens;
    }

    /** The question last visited takes {@code seconds}; its minimum time may be violated. */
    void time(long seconds, double minimum, boolean violated) {
        for (int i = items.size() - 1; i >= 0; i--) {
            if (items.get(i) instanceof Step step) {
                step.seconds += seconds;
                step.minimum = Math.max(step.minimum, minimum);
                step.violated |= violated;
                return;
            }
        }
    }

    void pause(Duration length) {
        items.add(new Pause(length.toMillis()));
    }

    /**
     * The enumerator reached the end of the form, and is sent back. In a reopened form they are still
     * on the note that the correction made appear.
     */
    void end() {
        if (!reopened) {
            items.add(new End());
        }
    }

    /** The finalised form is opened again after {@code closed}; finding the question takes {@code seconds}. */
    void reopen(Duration closed, long seconds) {
        items.add(new Reopening(closed.toMillis(), seconds * 1000));
        reopened = true;
    }

    /** Where the trail stands, for {@link #forget}. */
    int mark() {
        return items.size();
    }

    /** Forgets what came after {@code mark}. */
    void forget(int mark) {
        items.subList(mark, items.size()).clear();
    }

    // --- The events ------------------------------------------------------------------------

    /** One visit of a screen in the interview, before anyone goes back: a slice of the form time. */
    private static final class Screen {
        final String key;
        final Map<String, Field> fields = new LinkedHashMap<>();
        final List<Long> pauses = new ArrayList<>();
        List<List<Field>> earlier = List.of();
        long seconds;
        double minimum;
        boolean violated;
        /** The bounds of its duration. */
        long least = 1;
        long most = Long.MAX_VALUE;
        long duration;
        /** The time given by the walker, whatever the opening and the end of the form take from it. */
        long given;

        Screen(String key) {
            this.key = key;
        }

        /** The path of the only field shown, or null. */
        String alone() {
            return fields.size() == 1 ? fields.keySet().iterator().next() : null;
        }

        long spare() {
            return Math.max(0, duration - least);
        }

        long room() {
            return Math.max(0, most - duration);
        }

        void add(long millis) {
            duration += millis;
            given += millis;
        }
    }

    /** What happens between the opening of the form and its finalisation. */
    private static final class Session {
        final long closed;
        final Screen opening = new Screen("");
        final Screen closing = new Screen("");
        final List<Screen> screens = new ArrayList<>();

        /** {@code opening}: how long the opening takes, or a negative number when it is not prescribed. */
        Session(long closed, long opening) {
            this.closed = closed;
            this.opening.least = Math.max(0, opening);
            this.opening.most = opening < 0 ? LONGEST_EDGE : opening;
            this.opening.duration = Math.max(0, opening);
            this.closing.least = 0;
            this.closing.most = LONGEST_EDGE;
        }
    }

    /** The events of the interview so far, which began at {@code start}; the draws are those of {@code seed}. */
    List<AuditEvent> events(LocalDateTime start, long seed) {
        SplittableRandom random = new SplittableRandom(seed);
        List<Session> sessions = sessions();
        Set<String> violated = new HashSet<>();
        Map<String, Long> minimums = new HashMap<>(); // of the questions alone on their screen
        Map<String, Integer> times = new HashMap<>(); // how often they are visited
        for (Session session : sessions) {
            for (Screen screen : session.screens) {
                if (screen.alone() != null) {
                    times.merge(screen.alone(), 1, Integer::sum);
                    minimums.merge(screen.alone(), (long) Math.ceil(screen.minimum * 1000), Math::max);
                    if (screen.violated) {
                        violated.add(screen.alone());
                    }
                }
            }
        }
        long offset = random.nextInt(1000); // of the clock, within a second
        long first = offset;
        for (Session session : sessions) {
            for (Screen screen : session.screens) {
                if (violated.contains(screen.alone())) {
                    screen.most = Math.max(1, (minimums.get(screen.alone()) - 1) / times.get(screen.alone()));
                } else if (screen.alone() != null && screen.minimum > 0) {
                    screen.least = minimums.get(screen.alone());
                }
            }
            offset = share(session, offset, random);
            if (session.screens.isEmpty()) {
                continue;
            }
            edges(session, random);
            hurry(session, random);
            wait(session);
        }
        return write(start, first, sessions, random);
    }

    private List<Session> sessions() {
        List<Session> sessions = new ArrayList<>();
        Session session = new Session(0, -1);
        sessions.add(session);
        Screen at = null;
        for (Item item : items) {
            if (item instanceof Reopening reopening) {
                session = new Session(reopening.closed(), reopening.opening());
                sessions.add(session);
                at = null;
            } else if (item instanceof End) {
                at = null;
            } else if (item instanceof Pause pause) {
                at.pauses.add(pause.millis()); // it comes after the last field of the screen
            } else if (item instanceof Step step) {
                if (at == null || !at.key.equals(step.screen)) {
                    at = new Screen(step.screen);
                    session.screens.add(at);
                }
                for (Field field : step.fields) {
                    at.fields.put(field.path(), field);
                }
                at.earlier = step.earlier;
                at.seconds += step.seconds;
                at.minimum = Math.max(at.minimum, step.minimum);
                at.violated |= step.violated;
            }
        }
        return sessions;
    }

    /**
     * Gives each screen its time: the walker's, of which the screens without any time before it (after
     * it, at the end) take a part. Returns how far in a second the last one ends.
     */
    private static long share(Session session, long offset, SplittableRandom random) {
        List<Screen> timed = session.screens.stream().filter(s -> s.seconds > 0).toList();
        if (timed.isEmpty()) {
            session.screens.clear();
            return offset;
        }
        Screen last = timed.get(timed.size() - 1);
        int from = 0;
        for (Screen screen : timed) {
            int to = from + 1;
            while (screen == last ? to < session.screens.size() : session.screens.get(to - 1) != screen) {
                to++;
            }
            long whole = screen.seconds * 1000;
            long next = random.nextInt(1000);
            if (whole + next - offset < Math.max(1000, screen.least)) {
                next = offset + random.nextLong(1000 - offset);
            }
            screen.duration = whole + next - offset;
            screen.given = whole;
            offset = next;
            int others = to - from - 1;
            double usual = others == 0 ? 0 : Math.min(NOTE, NOTES_SHARE / 1.5 * screen.duration / others);
            for (int i = from; i < to; i++) {
                Screen other = session.screens.get(i);
                if (other != screen) {
                    other.add(Math.max(1, (long) (usual * (0.5 + random.nextDouble()))));
                    screen.add(-other.duration);
                }
            }
            from = to;
        }
        return offset;
    }

    /** The opening and the end of the form take their time from the first and the last screen. */
    private static void edges(Session session, SplittableRandom random) {
        if (session.opening.most == LONGEST_EDGE) {
            edge(session.opening, session.screens.get(0), random.nextLong(300, 3001));
        }
        edge(session.closing, session.screens.get(session.screens.size() - 1), random.nextLong(1000, 15_001));
    }

    private static void edge(Screen edge, Screen from, long usual) {
        long millis = Math.min(usual, Math.min(from.spare(), (long) (EDGE_SHARE * from.duration)));
        edge.duration += millis;
        from.duration -= millis;
    }

    /** Questions whose minimum time is violated are left earlier, for the benefit of their neighbours. */
    private static void hurry(Session session, SplittableRandom random) {
        List<Screen> screens = session.screens;
        for (int i = 0; i < screens.size(); i++) {
            Screen screen = screens.get(i);
            if (screen.most == Long.MAX_VALUE) {
                continue;
            }
            long over = screen.duration - Math.max(1, (long) (screen.most * (0.6 + 0.37 * random.nextDouble())));
            Screen other = over <= 0 ? null : nearest(screens, i);
            if (other != null) {
                other.add(over);
                screen.add(-over);
                continue;
            }
            // all are too short, or notes: as much as each can take
            List<Screen> takers = new ArrayList<>(screens);
            takers.add(session.closing);
            takers.add(session.opening);
            for (Screen taker : takers) {
                long millis = Math.min(screen.duration - screen.most, taker.room());
                if (millis > 0 && taker != screen && (taker.most != Long.MAX_VALUE)) {
                    taker.add(millis);
                    screen.add(-millis);
                }
            }
            if (screen.duration > screen.most) {
                session.closing.add(screen.duration - screen.most);
                screen.add(screen.most - screen.duration);
            }
        }
    }

    /** The nearest screen, the next ones first, to which the walker gave time and whose time has no limit. */
    private static Screen nearest(List<Screen> screens, int from) {
        for (int distance = 1; distance < screens.size(); distance++) {
            for (int at : new int[] {from + distance, from - distance}) {
                if (at >= 0 && at < screens.size() && screens.get(at).seconds > 0
                        && screens.get(at).most == Long.MAX_VALUE) {
                    return screens.get(at);
                }
            }
        }
        return null;
    }

    /** Questions that notes left with less than their minimum time get it back from their neighbours. */
    private static void wait(Session session) {
        List<Screen> givers = new ArrayList<>();
        givers.add(session.opening);
        givers.addAll(session.screens);
        givers.add(session.closing);
        for (int i = 1; i < givers.size() - 1; i++) {
            Screen screen = givers.get(i);
            for (int distance = 1; distance < givers.size() && screen.duration < screen.least; distance++) {
                for (int at : new int[] {i - distance, i + distance}) {
                    if (at >= 0 && at < givers.size()) {
                        long millis = Math.min(screen.least - screen.duration, givers.get(at).spare());
                        if (millis > 0) {
                            givers.get(at).add(-millis);
                            screen.add(millis);
                        }
                    }
                }
            }
        }
    }

    /** The events themselves, in time order. */
    private static final class Log {
        final LocalDateTime start;
        final List<AuditEvent> events = new ArrayList<>();
        long formTime;
        long closed;

        Log(LocalDateTime start, long formTime) {
            this.start = start;
            this.formTime = formTime;
        }

        void add(AuditEvent.Type type) {
            events.add(new AuditEvent(type, at(), formTime, "", 0, List.of(), List.of()));
        }

        void visit(Iterable<Field> fields, long duration) {
            for (Field field : fields) {
                events.add(new AuditEvent(AuditEvent.Type.VISIT, at(), formTime, field.path(), duration,
                        field.values(), field.labels()));
            }
            formTime += duration;
        }

        private LocalDateTime at() {
            return start.plus(Duration.ofMillis(formTime + closed));
        }
    }

    private static List<AuditEvent> write(LocalDateTime start, long first, List<Session> sessions,
                                          SplittableRandom random) {
        Map<String, Long> room = new HashMap<>(); // what questions whose minimum is violated can still take
        for (Session session : sessions) {
            for (Screen screen : session.screens) {
                if (screen.most != Long.MAX_VALUE) {
                    room.merge(screen.alone(), screen.most - screen.duration, Long::sum);
                }
            }
        }
        Log log = new Log(start, first);
        for (Session session : sessions) {
            if (session == sessions.get(0)) {
                log.add(AuditEvent.Type.START);
            } else {
                log.closed += session.closed;
                log.add(AuditEvent.Type.REOPEN);
            }
            log.formTime += session.opening.duration;
            for (Screen screen : session.screens) {
                visits(log, screen, room, random);
                for (long pause : screen.pauses) {
                    log.add(AuditEvent.Type.EXIT);
                    log.closed += pause;
                    log.add(AuditEvent.Type.REOPEN);
                }
            }
            log.formTime += session.closing.duration;
            log.add(AuditEvent.Type.EXIT);
            log.add(AuditEvent.Type.FINALIZE);
        }
        return lastChoices(log.events);
    }

    /** As in real files, every visit of a field has the choices of its last display (spec 16, Amendment 1). */
    private static List<AuditEvent> lastChoices(List<AuditEvent> events) {
        Map<String, AuditEvent> last = new HashMap<>();
        events.stream().filter(e -> e.type() == AuditEvent.Type.VISIT).forEach(e -> last.put(e.field(), e));
        List<AuditEvent> result = new ArrayList<>(events);
        result.replaceAll(e -> e.type() != AuditEvent.Type.VISIT ? e : new AuditEvent(e.type(), e.at(), e.formTime(),
                e.field(), e.duration(), last.get(e.field()).choiceValues(), last.get(e.field()).choiceLabels()));
        return result;
    }

    /** Visits a screen, and maybe earlier ones before leaving it. */
    private static void visits(Log log, Screen screen, Map<String, Long> room, SplittableRandom random) {
        List<Field> fields = new ArrayList<>(screen.fields.values());
        fields.sort((a, b) -> a.index().compareTo(b.index()));
        List<List<Field>> back = new ArrayList<>(); // the screens visited in between
        long away = 0;
        if (!screen.earlier.isEmpty() && screen.given >= SHORTEST_TO_LEAVE) {
            int depth = 1 + random.nextInt(FARTHEST);
            depth = Math.min(depth, screen.earlier.size());
            for (int i = 0; i < depth; i++) {
                Long left = limited(screen.earlier.get(i), room);
                if (left != null && left < 2 * GLIMPSE) {
                    depth = i;
                }
            }
            away = (long) ((Math.min(screen.duration, screen.given) - screen.least) * (0.3 + 0.3 * random.nextDouble()));
            while (depth > 0 && away / (2 * depth - 1) < GLIMPSE) {
                depth--;
            }
            for (int i = 0; i < depth; i++) {
                back.add(screen.earlier.get(i));
            }
            for (int i = depth - 2; i >= 0; i--) {
                back.add(screen.earlier.get(i));
            }
        }
        if (back.isEmpty()) {
            log.visit(fields, screen.duration);
            return;
        }
        double[] weights = random.doubles(back.size(), 0.5, 1.5).toArray();
        double total = java.util.stream.DoubleStream.of(weights).sum();
        long[] durations = new long[back.size()];
        long left = screen.duration;
        for (int i = 0; i < durations.length; i++) {
            durations[i] = Math.max(1, (long) (away * weights[i] / total));
            Long most = limited(back.get(i), room);
            if (most != null) {
                durations[i] = Math.max(1, Math.min(durations[i], most / 2));
                room.put(back.get(i).get(0).path(), most - durations[i]);
            }
            left -= durations[i];
        }
        long before = Math.max(1, (long) (left * (0.3 + 0.4 * random.nextDouble())));
        log.visit(fields, before);
        for (int i = 0; i < durations.length; i++) {
            log.visit(back.get(i), durations[i]);
        }
        log.visit(fields, left - before);
    }

    private static Long limited(List<Field> screen, Map<String, Long> room) {
        return screen.size() == 1 ? room.get(screen.get(0).path()) : null;
    }
}
