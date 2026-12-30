package ctosim;

import org.junit.jupiter.api.Test;

class CliFilteredProtectionTest extends CliProtectionSupport {
    @Test
    void onlyBlankColumnsOfTheDisplayedLostChoiceAreListedInFilterOrder() throws Exception {
        Entry basket = loss(filtered(), "basket", PREFILLED);
        basket.detail("    choice café: zeta = (blank); tag = ok; alpha = (blank)");
        basket.protections(FILL + "zeta of choice café", FILL + "alpha of choice café", MAKE_REQUIRED);
    }

    @Test
    void conditionalRequiredStillNeedsProtectionEvenWhenTrueInEverySubmission() throws Exception {
        loss(filtered(), "conditional", PREFILLED)
                .protections(FILL + "alpha of choice café", MAKE_REQUIRED);
    }

    @Test
    void alwaysRequiredPrefilledAnswerStillGetsTheChoiceCellRepair() throws Exception {
        loss(filtered(), "preset", PREFILLED).protections(FILL + "alpha of choice café");
    }

    @Test
    void optionalErasedAnswerGetsBothTheMissingCellAndRequired() throws Exception {
        loss(filtered(), "removed", ERASED).protections(FILL + "tag of choice other", MAKE_REQUIRED);
    }

    @Test
    void alwaysRequiredSuppressesOnlyTheRequiredSuggestion() throws Exception {
        loss(filtered(), "fixed", ERASED).protections(FILL + "tag of choice other");
    }

    @Test
    void erasedAnswerWithNoBlankChoiceColumnGetsOnlyRequired() throws Exception {
        loss(simulateForm("survey", 1, "protection"), "fruit", ERASED).protections(MAKE_REQUIRED);
    }

    @Test
    void calculationOrderAloneDoesNotCallForRequired() throws Exception {
        loss(simulateForm("offer-phases", 2, "phases-two"), "pick", ORDER).protections();
    }

    @Test
    void prefilledAndOrderListsTogetherGetRequiredOnce() throws Exception {
        Entry pick = loss(simulateForm("offer-phases", 4, "phases-four"), "pick", PREFILLED);
        pick.detail(ORDER);
        pick.protections(MAKE_REQUIRED);
    }

    @Test
    void requiredEmptyFilterUsesDistinctFieldsInEvidenceOrder() throws Exception {
        Entry needed = emptyList(filtered(), "needed", REQUIRED);
        needed.detail("    in submission 1: zone = Nord; district = Est");
        needed.protections(CHOICES + "zone, district");
    }

    @Test
    void singleInputOfRequiredMultipleSelectIsEnoughForChoiceAdvice() throws Exception {
        attach("villages.csv");
        emptyList(simulateForm("empty", 3, "empty"), "alpha", REQUIRED).protections(CHOICES + "serial");
    }

    @Test
    void optionalEmptyFilterWithCompleteInputsGetsNoProtection() throws Exception {
        Entry optional = emptyList(filtered(), "optional", OPTIONAL);
        optional.detail("    in submission 1: zone = Nord");
        optional.protections();
    }

    @Test
    void oneBlankBetweenPopulatedInputsSuppressesChoiceAdvice() throws Exception {
        Entry incomplete = emptyList(filtered(), "incomplete", REQUIRED);
        incomplete.detail("    in submission 1: zone = Nord; vacant = (blank); district = Est");
        incomplete.protections();
    }

    @Test
    void requiredFilterWithNoFieldReferencesGetsNoProtection() throws Exception {
        emptyList(filtered(), "constant", REQUIRED).protections();
    }

    @Test
    void backCheckUsesItsOwnChoiceCellsAndFilterInputs() throws Exception {
        Run run = simulateForm("clean", 1, "protection", "--backcheck", form("protection-filter").form().toString());
        entry(run, CHECK + LOST, "basket").protections(
                FILL + "zeta of choice café", FILL + "alpha of choice café", MAKE_REQUIRED);
        entry(run, CHECK + LOST, "fixed").protections(FILL + "tag of choice other");
        entry(run, CHECK + EMPTY, "needed").protections(CHOICES + "zone, district");
        entry(run, CHECK + EMPTY, "optional").protections();
    }
}
