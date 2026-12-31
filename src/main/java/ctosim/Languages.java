package ctosim;

import java.util.Optional;
import org.javarosa.core.model.FormDef;
import org.javarosa.core.services.locale.Localizer;

/** The language in which the interviews of a form are held (spec 07, Amendment 27). */
final class Languages {

    private Languages() {
    }

    /** The form's own name for the language asked for; null when none is, or when the form lacks it. */
    static String of(FormDef form, SimulationConfig config) {
        for (String name : names(form)) {
            if (name.equalsIgnoreCase(config.language().orElse(null))) {
                return name;
            }
        }
        return null;
    }

    /** The warning about a language that the form lacks. */
    static Optional<String> warning(FormDef form, String formId, SimulationConfig config) {
        if (config.language().isEmpty() || of(form, config) != null) {
            return Optional.empty();
        }
        String[] names = names(form);
        return Optional.of("configuration: language: form '" + formId + "' has no language '" + config.language().get()
                + "' (" + (names.length == 0 ? "it names none" : "it has: " + String.join(", ", names))
                + "); the interviews are held in its default language");
    }

    private static String[] names(FormDef form) {
        Localizer localizer = form.getLocalizer();
        return localizer == null ? new String[0] : localizer.getAvailableLocales();
    }
}
