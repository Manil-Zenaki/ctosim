package ctosim;

import org.junit.jupiter.api.Test;

class CliSearchProtectionTest extends CliProtectionSupport {
    private static final String SIMPLE_TEST = "pulldata('outlets', 'region', 'shop_id', .) = ${region}";
    private static final String SIMPLE_NOTE =
            "    protection, or a blocking note: calculate simple_check with calculation "
            + "if(pulldata('outlets', 'region', 'shop_id', ${simple}) = ${region}, 1, 0), "
            + "then a note with required yes and relevance ${simple} != '' and ${simple_check} = 0";

    @Test
    void fourArgumentMatchUsesTheValueColumnAndTheRightAnswerReferenceForEachProtection() throws Exception {
        Entry shop = loss(searches(), "simple", RETURN);
        shop.protections(MAKE_REQUIRED, CONSTRAINT + SIMPLE_TEST, SIMPLE_NOTE);
    }

    @Test
    void existingConstraintIsGroupedAndStaticChoicesSurroundingThePlaceholderKeepListOrder() throws Exception {
        Entry shop = loss(searches(), "combined", RETURN);
        shop.protections(
                CONSTRAINT + "(. != '0' or ${region} = 'Nord') and ("
                + "pulldata('outlets', 'region', 'shop_id', .) = ${region}"
                + " and pulldata('outlets', 'sector', 'shop_id', .) = 'Côte Est'"
                + " or . = '9' or . = '2' or . = '10')",
                "    protection, or a blocking note: calculate combined_check with calculation "
                + "if(pulldata('outlets', 'region', 'shop_id', ${combined}) = ${region}"
                + " and pulldata('outlets', 'sector', 'shop_id', ${combined}) = 'Côte Est'"
                + " or ${combined} = '9' or ${combined} = '2' or ${combined} = '10', 1, 0), "
                + "then a note with required yes and relevance ${combined} != '' and ${combined_check} = 0");
    }

    @Test
    void nestedFunctionAndArithmeticFilterAreEachParenthesized() throws Exception {
        loss(searches(), "complex", RETURN).protections(MAKE_REQUIRED,
                CONSTRAINT + "pulldata('outlets', 'combined', 'shop_id', .) = (concat(${region}, '-7'))"
                + " and pulldata('outlets', 'rank', 'shop_id', .) = (${level} + 1)",
                "    protection, or a blocking note: calculate complex_check with calculation "
                + "if(pulldata('outlets', 'combined', 'shop_id', ${complex}) = (concat(${region}, '-7'))"
                + " and pulldata('outlets', 'rank', 'shop_id', ${complex}) = (${level} + 1), 1, 0), "
                + "then a note with required yes and relevance ${complex} != '' and ${complex_check} = 0");
    }

    @Test
    void bareNumberIsNeitherQuotedNorParenthesized() throws Exception {
        loss(searches(), "numbered", RETURN).protections(MAKE_REQUIRED,
                CONSTRAINT + "pulldata('outlets', 'rank', 'shop_id', .) = 7"
                + " and pulldata('outlets', 'region', 'shop_id', .) = ${region}",
                "    protection, or a blocking note: calculate numbered_check with calculation "
                + "if(pulldata('outlets', 'rank', 'shop_id', ${numbered}) = 7"
                + " and pulldata('outlets', 'region', 'shop_id', ${numbered}) = ${region}, 1, 0), "
                + "then a note with required yes and relevance ${numbered} != '' and ${numbered_check} = 0");
    }

    @Test
    void doubleQuotedArgumentsAndExplicitFileExtensionArePreserved() throws Exception {
        loss(searches(), "quoted", RETURN).protections(MAKE_REQUIRED,
                CONSTRAINT + "pulldata(\"outlets.csv\", \"sector\", 'shop_id', .) = \"Côte Est\""
                + " and pulldata(\"outlets.csv\", 'region', 'shop_id', .) = ${region}",
                "    protection, or a blocking note: calculate quoted_check with calculation "
                + "if(pulldata(\"outlets.csv\", \"sector\", 'shop_id', ${quoted}) = \"Côte Est\""
                + " and pulldata(\"outlets.csv\", 'region', 'shop_id', ${quoted}) = ${region}, 1, 0), "
                + "then a note with required yes and relevance ${quoted} != '' and ${quoted_check} = 0");
    }

    @Test
    void keptListTriggersBothExpressionsEvenWhenPrefilledTakesPriorityForDetails() throws Exception {
        attach("markets.csv");
        Entry backup = loss(simulateForm("offer-search", 4, "market-move"), "backup", PREFILLED);
        backup.detail(RETURN);
        backup.protections(MAKE_REQUIRED,
                CONSTRAINT + "pulldata('markets', 'id', 'code', .) = ${serial}"
                + " and pulldata('markets', 'zone', 'code', .) = ${zone}",
                "    protection, or a blocking note: calculate backup_check with calculation "
                + "if(pulldata('markets', 'id', 'code', ${backup}) = ${serial}"
                + " and pulldata('markets', 'zone', 'code', ${backup}) = ${zone}, 1, 0), "
                + "then a note with required yes and relevance ${backup} != '' and ${backup_check} = 0");
    }

    @Test
    void prefilledSearchWithoutKeptAnswersDoesNotGetAConstraintOrNote() throws Exception {
        loss(searches(), "stale", PREFILLED).protections(MAKE_REQUIRED);
    }

    @Test
    void keptMultipleSelectDoesNotGetASingleValueTest() throws Exception {
        loss(searches(), "multiple", RETURN).protections(MAKE_REQUIRED);
    }

    @Test
    void substringSearchesDoNotGetEqualityTestsEvenIfTheirAnswersAreKept() throws Exception {
        Run run = searches();
        loss(run, "portion", RETURN).protections(MAKE_REQUIRED);
        loss(run, "prefix", RETURN).protections();
        loss(run, "suffix", RETURN).protections(MAKE_REQUIRED);
    }

    @Test
    void requiredEmptySearchUsesUnquotedFileNameEvenForContains() throws Exception {
        emptyList(searches(), "absent", REQUIRED)
                .protections(ROW + "outlets.csv for every value of district");
    }

    @Test
    void searchTakesPrecedenceOverChoiceFilterAndUsesAllEvidenceNamesInOrder() throws Exception {
        Entry mixed = emptyList(searches(), "mixed", REQUIRED);
        mixed.detail("    in submission 1: district = Ouest; region = Nord; level = 6");
        mixed.protections(ROW + "outlets for every value of district, region, level");
    }

    @Test
    void blankFilterValueSuppressesAttachedFileAdvice() throws Exception {
        Entry incomplete = emptyList(searches(), "incomplete", REQUIRED);
        incomplete.detail("    in submission 1: region = Nord; vacant = (blank)");
        incomplete.protections();
    }

    @Test
    void constantSearchHasNoFieldsToCover() throws Exception {
        emptyList(searches(), "constant", REQUIRED).protections();
    }

    @Test
    void optionalEmptySearchWithCompleteInputsGetsNoProtection() throws Exception {
        Entry optional = emptyList(searches(), "optional", OPTIONAL);
        optional.detail("    in submission 1: district = Ouest");
        optional.protections();
    }

    @Test
    void backCheckIncludesBothSearchProtectionsAndTheWarningInItsOwnSections() throws Exception {
        attach("outlets.csv");
        Run run = simulateForm("clean", 1, "protection", "--backcheck", form("protection-search").form().toString());
        Entry shop = entry(run, CHECK + LOST, "simple");
        shop.protections(MAKE_REQUIRED, CONSTRAINT + SIMPLE_TEST, SIMPLE_NOTE);
        entry(run, CHECK + LOST, "multiple").protections(MAKE_REQUIRED);
        entry(run, CHECK + EMPTY, "mixed").protections(ROW + "outlets for every value of district, region, level");
        entry(run, CHECK + EMPTY, "incomplete").protections();
    }
}
