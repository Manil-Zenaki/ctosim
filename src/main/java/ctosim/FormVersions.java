package ctosim;

import java.math.BigInteger;
import java.time.LocalDate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The versions of a form update (spec 14, Amendment 9): {@code previous} is null when no update is
 * simulated, and {@code warning} then says why when one was asked for.
 */
record FormVersions(LocalDate date, String previous, String current, String warning) {

    private static final Pattern ATTRIBUTE = Pattern.compile("\\sversion=(\"[^\"]*\"|'[^']*')");

    static FormVersions of(LoadedForm form, SimulationConfig config) {
        String current = form.version();
        FormUpdate update = config.formUpdate().orElse(null);
        if (update == null) {
            return new FormVersions(null, null, current, null);
        }
        String previous = update.previousVersion();
        String why = null;
        if (current == null) {
            why = "the form has no version";
        } else if (previous == null && !current.matches("[0-9]+")) {
            why = "the form's version '" + current + "' is not a number, and no previousVersion is named";
        } else if (previous == null && new BigInteger(current).signum() == 0) {
            why = "the form's version is 0, and no previousVersion is named";
        } else {
            if (previous == null) {
                previous = new BigInteger(current).subtract(BigInteger.ONE).toString();
            }
            if (previous.equals(current)) {
                why = "the previous version is the form's version '" + current + "'";
            }
        }
        if (why != null) {
            return new FormVersions(null, null, current, "formUpdate: " + why + "; no form update was simulated");
        }
        return new FormVersions(update.date(), previous, current, null);
    }

    /** Whether the update is deployed that day. */
    boolean updated(LocalDate day) {
        return previous != null && !day.isBefore(date);
    }

    /** The version of an interview that starts that day, null without any; {@code outdated}: the tablet is never updated. */
    String at(LocalDate day, boolean outdated) {
        return previous == null || updated(day) && !outdated ? current : previous;
    }

    /** An instance with {@code version} as the version attribute of its root element. */
    static String stamp(String xml, String version) {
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
        Matcher m = ATTRIBUTE.matcher(tag);
        String replaced;
        if (m.find()) {
            replaced = tag.substring(0, m.start()) + " version=\"" + escaped + "\"" + tag.substring(m.end());
        } else {
            boolean empty = tag.endsWith("/");
            replaced = (empty ? tag.substring(0, tag.length() - 1) : tag) + " version=\"" + escaped + "\""
                    + (empty ? "/" : "");
        }
        return xml.substring(0, open) + replaced + xml.substring(close);
    }
}
