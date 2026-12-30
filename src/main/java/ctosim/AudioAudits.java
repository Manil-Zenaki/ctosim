package ctosim;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The recordings of a form's audio audits. See specs/08-surveycto-exporter.md, Amendment 5. */
final class AudioAudits {

    private static final Pattern SECONDS = Pattern.compile("(\\d{1,9})(?:\\s*-\\s*(\\d{1,9}))?");
    private static final Pattern NUMBER = Pattern.compile("\\d+(\\.\\d*)?|\\.\\d+");
    private static final Pattern NAME = Pattern.compile("[\\p{L}_][\\p{L}\\p{M}\\p{N}_.-]*");

    /**
     * One audit. It starts at the field {@code start}, or between {@code from} and {@code to} seconds
     * when it is null. {@code low} and {@code high}: its part of the draw of a submission, 0 to 100.
     */
    private record Audit(String name, String start, int from, int to, boolean byTime, double low, double high) { }

    private final Map<String, Audit> audits = new HashMap<>(); // by xpath

    AudioAudits(List<FieldInfo> fields) {
        double used = 0;
        for (FieldInfo field : fields) {
            if (!SurveyCtoExporter.isAudioAudit(field.type())) {
                continue;
            }
            double share = 100;
            String start = null;
            int from = 0;
            int to = 0;
            boolean byTime = true;
            for (String setting : field.appearance().split(";")) {
                int equals = setting.indexOf('=');
                if (equals < 0) {
                    continue;
                }
                String value = setting.substring(equals + 1).strip();
                Matcher seconds = SECONDS.matcher(value);
                switch (setting.substring(0, equals).strip()) {
                    case "p" -> {
                        if (NUMBER.matcher(value).matches() && new BigDecimal(value).doubleValue() <= 100) {
                            share = new BigDecimal(value).doubleValue();
                        }
                    }
                    case "s" -> {
                        if (seconds.matches()) {
                            int a = Integer.parseInt(seconds.group(1));
                            int b = seconds.group(2) == null ? a : Integer.parseInt(seconds.group(2));
                            if (a <= b) {
                                from = a;
                                to = b;
                            }
                        } else if (NAME.matcher(value).matches()) {
                            start = value;
                            byTime = false;
                        }
                    }
                    case "d" -> byTime &= seconds.matches() || !NAME.matcher(value).matches();
                    default -> { }
                }
            }
            double low = byTime ? used : 0;
            audits.put(field.xpath(), new Audit(field.name(), start, from, to, byTime, low, low + share));
            used += byTime ? share : 0;
        }
    }

    /**
     * The file of the audit at {@code xpath} in a submission, or null when it has no recording:
     * {@code open} is the time between its start and its end in seconds, {@code relevant} tells
     * whether it has a field of that name.
     */
    String file(String xpath, String uuid, long open, Predicate<String> relevant) {
        Audit audit = audits.get(xpath);
        double draw = random(uuid, audit.byTime() ? "" : xpath).nextDouble() * 100;
        if (draw < audit.low() || draw >= audit.high()) {
            return null;
        }
        String prefix = "AA_" + uuid + (audits.size() == 1 ? "" : "-" + audit.name()) + "_";
        if (audit.start() != null) {
            return relevant.test(audit.start()) ? prefix + audit.start() + ".m4a" : null;
        }
        int second = audit.from() + random(uuid, "start " + xpath).nextInt(audit.to() - audit.from() + 1);
        return second > open ? null : prefix + "AFTER_" + second + "S.m4a";
    }

    private static SplittableRandom random(String uuid, String what) {
        long h = 0xcbf29ce484222325L;
        for (byte b : ("audio audit|" + uuid + "|" + what).getBytes(StandardCharsets.UTF_8)) {
            h = (h ^ (b & 0xff)) * 0x100000001b3L;
        }
        return new SplittableRandom(new SplittableRandom(h).nextLong());
    }
}
