package ctosim;

import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerAmendment27LanguageTest {
    private static final String BASE = "\"seed\":731991,\"missingRate\":0,\"specialRate\":0";
    private static final String TEA = BASE + ",\"fields\":{\"drink\":{\"value\":\"T\"}}";
    private static final String PREFIX = "configuration: language";

    private static LoadedForm drinks() throws Exception {
        return loadXml(resource("interview-languages.xml"));
    }

    private static void assertLabels(Submission row, String drink, String milk) {
        String pair = drink + "|" + drink;
        String during = milk + "/" + drink;
        assertAll("submission " + row.number(),
                () -> assertEquals(milk, value(row, "initial"), "calculation independent of any answer"),
                () -> assertEquals(drink, value(row, "labelled"), "choice-label"),
                () -> assertEquals(drink, value(row, "named"), "jr:choice-name"),
                () -> assertEquals(pair, value(row, "pair"), "calculated from both labels"),
                () -> assertEquals(during, value(row, "during"), "calculate_here with a literal choice"),
                () -> assertEquals("[" + pair + "] " + during, value(row, "summary"), "second calculation"));
    }

    private static void assertLanguageWarning(List<String> warnings, String requested, String... available) {
        assertEquals(1, warnings.size(), warnings::toString);
        String warning = warnings.get(0);
        assertTrue(warning.startsWith(PREFIX), warning);
        String lower = warning.toLowerCase(Locale.ROOT);
        assertTrue(lower.contains(requested.toLowerCase(Locale.ROOT)), warning);
        for (String name : available) {
            assertTrue(lower.contains(name.toLowerCase(Locale.ROOT)), warning);
        }
    }

    @Test
    void omissionUsesTheDeclaredDefaultEvenWhenItIsNotTheFirstTranslation() throws Exception {
        var walker = new FormWalker(drinks(), config(TEA));
        assertEquals(List.of(), walker.configWarnings());
        assertLabels(walker.walk(1), "Green tea", "Milk");
    }

    @Test
    void theDefaultLanguageCanAlsoBeRequestedByName() throws Exception {
        var walker = new FormWalker(drinks(), config(TEA).withLanguage("eNGliSH"));
        assertEquals(List.of(), walker.configWarnings());
        assertLabels(walker.walk(1), "Green tea", "Milk");
    }

    @Test
    void mixedCaseIncludingAnAccentedLetterSelectsTheTranslationAtEveryWalk() throws Exception {
        var walker = new FormWalker(drinks(), config(TEA + ",\"language\":\"fRaNÇaIs\""));
        assertEquals(List.of(), walker.configWarnings());
        for (int number : List.of(3, 1, 4, 2)) {
            Submission row = walker.walk(number);
            assertEquals("T", value(row, "drink"));
            assertLabels(row, "Thé vert", "Lait");
        }
    }

    @Test
    void aMultiwordLanguageAppliesToEveryPlannedInterview() throws Exception {
        var plan = new Fieldwork(drinks(),
                config(TEA + ",\"submissions\":4,\"enumerators\":2").withLanguage("KISWAHILI sanifu"));
        assertEquals(List.of(), plan.configWarnings());
        var rows = plan.walkAll();
        assertEquals(4, rows.size());
        for (Submission row : rows) {
            assertLabels(row, "Chai ya kijani", "Maziwa");
        }
    }

    @Test
    void aMissingTranslationFallsBackForJustThatItem() throws Exception {
        var walker = new FormWalker(drinks(), config(BASE + ",\"fields\":{\"drink\":{\"value\":\"W\"}}")
                .withLanguage("Français"));
        assertEquals(List.of(), walker.configWarnings());
        // Water is absent from French, present as Maji in the third language.
        assertLabels(walker.walk(1), "Water", "Lait");
    }

    @Test
    void anInlineChoiceLabelIsStillAvailableAmongTranslatedItems() throws Exception {
        var walker = new FormWalker(drinks(), config(BASE + ",\"fields\":{\"drink\":{\"value\":\"S\"}}")
                .withLanguage("Français"));
        assertLabels(walker.walk(1), "Soda", "Lait");
    }

    @Test
    void anIncompleteLanguageNameFallsBackAndWarnsOnceAcrossWalks() throws Exception {
        var walker = new FormWalker(drinks(), config(TEA).withLanguage("Kiswahili"));
        assertLanguageWarning(walker.configWarnings(), "Kiswahili", "English", "Français", "Kiswahili Sanifu");
        assertLabels(walker.walk(1), "Green tea", "Milk");
        assertLabels(walker.walk(2), "Green tea", "Milk");
        assertLanguageWarning(walker.configWarnings(), "Kiswahili", "English", "Français", "Kiswahili Sanifu");
    }

    @Test
    void theWarningNamesTheRequestedLanguageAndAllAvailableLanguagesAlongsideOtherWarnings() throws Exception {
        var walker = new FormWalker(drinks(), config(BASE + ",\"fields\":{\"absentField\":{\"value\":1}}")
                .withLanguage("Español Perú"));
        List<String> warnings = walker.configWarnings();
        assertEquals(2, warnings.size(), warnings::toString);
        assertLanguageWarning(warnings.stream().filter(w -> w.startsWith(PREFIX)).toList(),
                "Español Perú", "English", "Français", "Kiswahili Sanifu");
        assertTrue(warnings.stream().anyMatch(w -> !w.startsWith(PREFIX) && w.contains("absentField")));
    }

    @Test
    void aFormWithoutNamedTranslationsStillAcceptsAnswersInItsDefaultLanguage() throws Exception {
        LoadedForm plain = select("select1", "select1", "required=\"true()\"");
        var baseline = new FormWalker(plain, completeConfig());
        var unknown = new FormWalker(plain, completeConfig().withLanguage("日本語"));
        assertLanguageWarning(unknown.configWarnings(), "日本語");
        assertEquals(value(baseline.walk(1), "answer"), value(unknown.walk(1), "answer"));
    }

    @Test
    void theTranslatedCalculationControlsRelevanceWhileTheInterviewIsInProgress() throws Exception {
        LoadedForm form = drinks();
        var english = new FormWalker(form, config(TEA));
        var french = new FormWalker(form, config(TEA).withLanguage("Français"));
        assertEquals(0, count(english.walk(1), "follow"));
        assertFalse(value(french.walk(1), "follow").isBlank(), "French tea makes the final question required");
    }

    @Test
    void languageDoesNotChangeDrawnCodesTheirOrderOrTheNextUnrelatedAnswer() throws Exception {
        var baseline = new FormWalker(drinks(), completeConfig());
        var french = new FormWalker(drinks(), completeConfig().withLanguage("Français"));
        for (int n = 1; n <= 16; n++) {
            Submission original = baseline.walk(n);
            Submission translated = french.walk(n);
            // Only the final question depends on a label, after all three draws.
            for (String field : List.of("drink", "extras", "quantity")) {
                String answer = value(original, field);
                assertFalse(answer.isBlank(), field);
                assertEquals(answer, value(translated, field), field + " in submission " + n);
            }
        }
    }

    @Test
    void bothFunctionsTranslateTheFirstSelectedCodeOfAMultipleAnswer() throws Exception {
        var walker = new FormWalker(drinks(), completeConfig().withLanguage("Français"));
        var extrasByCode = Map.of("su", "Sucre", "le", "Citron");
        for (int n = 1; n <= 8; n++) {
            Submission translated = walker.walk(n);
            String first = value(translated, "extras").split(" ")[0];
            String expected = extrasByCode.get(first);
            assertNotNull(expected, first);
            assertEquals(expected, value(translated, "firstLabel"), "choice-label on a multiple answer");
            assertEquals(expected, value(translated, "firstName"), "jr:choice-name on a multiple answer");
        }
    }

    @Test
    void walkersSharingOneLoadedFormDoNotChangeOneAnothersLanguage() throws Exception {
        LoadedForm form = drinks();
        var base = config(TEA);
        var french = new FormWalker(form, base.withLanguage("Français"));
        var swahili = new FormWalker(form, base.withLanguage("Kiswahili Sanifu"));
        var original = new FormWalker(form, base);
        Submission first = french.walk(2);
        assertLabels(first, "Thé vert", "Lait");
        assertLabels(swahili.walk(2), "Chai ya kijani", "Maziwa");
        assertLabels(original.walk(2), "Green tea", "Milk");
        assertSameSubmission(first, french.walk(2));
    }
}
