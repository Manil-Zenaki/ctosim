package ctosim;

import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

import static ctosim.CliTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class CliAttachedFileProtectionTest extends CliProtectionSupport {
    private static final String UNIQUE =
            "    protection, attached file: give each shop_id one value of ";
    private static final String REGION = UNIQUE + "region only; Z9 has Île, Ouest, Côte \"B\"";
    private static final String SECTOR = UNIQUE + "sector only; A2 has Zone, (blank)";
    private static final String SIMPLE = "pulldata('outlets', 'region', 'shop_id', @) = ${region}";

    private void outlets(String data) throws Exception {
        write(dir.resolve("outlets.csv"), resource("corrections/outlet-" + data + ".csv"));
    }

    private Run searchesWith(String data) throws Exception {
        outlets(data);
        return simulateForm("protection-search", 1, "protection");
    }

    @Test
    void fourArgumentsCheckAllRowsInMediaOrderEvenForUnselectedCodes() throws Exception {
        // A2 conflicts sooner, and has lower sortby. Z9 occurs first, repeats its
        // first value verbatim and has a third distinct value that must be omitted.
        var media = dir.resolve("media");
        write(media.resolve("outlets.csv"), resource("corrections/outlet-conflicts.csv"));
        attach("outlets.csv"); // The file next to the XML has no conflict.
        Run run = simulateForm("protection-search", 1, "protection", "--media", media.toString());
        loss(run, "simple", RETURN).protections(MAKE_REQUIRED, REGION);
    }

    @Test
    void sixArgumentsChooseTheFirstOffendingCodeIndependentlyForEachColumn() throws Exception {
        Run run = searchesWith("conflicts");
        // The existing constraint and static alternatives cannot make pulldata safe.
        loss(run, "combined", RETURN).protections(REGION, SECTOR);
    }

    @Test
    void doubleQuotedCsvNameAndReversedColumnsFollowCallOrderNotHeaderOrderOrCacheOrder() throws Exception {
        Run run = searchesWith("conflicts");
        loss(run, "quoted", RETURN).protections(MAKE_REQUIRED, SECTOR, REGION);
    }

    @Test
    void onlyMatchColumnConflictsEvenWhenTheCodeIsTheAnswerItself() throws Exception {
        Run run = searchesWith("region");
        loss(run, "combined", RETURN).protections(UNIQUE + "region only; K1 has Nord, nord");
    }

    @Test
    void filterConflictAloneSuppressesBothExpressionsAndShowsTheLeadingBlankOnce() throws Exception {
        Run run = searchesWith("filter");
        loss(run, "combined", RETURN).protections(UNIQUE + "sector only; B5 has (blank), Fête");
        // The same key is safe when only region is compared.
        copyable(loss(run, "simple", RETURN), "simple", true, SIMPLE);
    }

    @Test
    void differingLabelsUnusedColumnsAndBlankKeysDoNotInvalidateConsistentDuplicates() throws Exception {
        Run run = searchesWith("stable");
        copyable(loss(run, "simple", RETURN), "simple", true, SIMPLE);
        copyable(loss(run, "quoted", RETURN), "quoted", true,
                "pulldata(\"outlets.csv\", \"sector\", 'shop_id', @) = \"Côte Est\""
                + " and pulldata(\"outlets.csv\", 'region', 'shop_id', @) = ${region}");
    }

    @Test
    void aConflictDoesNotAddFileAdviceToEntriesThatNeverQualifiedForTheLookup() throws Exception {
        Run run = searchesWith("conflicts");
        loss(run, "multiple", RETURN).protections(MAKE_REQUIRED);
        loss(run, "portion", RETURN).protections(MAKE_REQUIRED);
        loss(run, "prefix", RETURN).protections();
        loss(run, "suffix", RETURN).protections(MAKE_REQUIRED);
        loss(run, "stale", PREFILLED).protections(MAKE_REQUIRED);
    }

    @Test
    void conflictAdviceExplainsWhyTheLookupIsUnsafeAndRequiredIsInsufficient() throws Exception {
        Run run = searchesWith("conflicts");
        conflictAdvice(loss(run, "simple", RETURN));
        conflictAdvice(loss(run, "combined", RETURN));
    }

    @Test
    void backCheckAlsoReplacesBothExpressionsAfterItsOwnAdvice() throws Exception {
        outlets("region");
        Run run = simulateForm("clean", 1, "protection", "--backcheck",
                form("blocking-order").form().toString());
        Entry market = entry(run, CHECK + LOST, "market");
        market.detail(RETURN);
        market.protections(MAKE_REQUIRED, UNIQUE + "region only; K1 has Nord, nord");
        conflictAdvice(market);
    }

    private Run unchecked() throws Exception {
        outlets("conflicts");
        return simulateForm("unchecked-search", 1, null, "--fake-attachments");
    }

    @Test
    void aDynamicFileNameKeepsBothExpressionsEvenIfItsEvaluatedFileHasConflicts() throws Exception {
        copyable(loss(unchecked(), "by_file", RETURN), "by_file", false,
                "pulldata(${source}, 'region', 'shop_id', @) = ${zone}");
    }

    @Test
    void aDynamicMatchColumnDisablesCheckingEvenTheLiteralFilter() throws Exception {
        copyable(loss(unchecked(), "by_match", RETURN), "by_match", false,
                "pulldata('outlets', ${match_col}, 'shop_id', @) = ${zone}"
                + " and pulldata('outlets', 'sector', 'shop_id', @) = 'Côte Est'");
    }

    @Test
    void aDynamicFilterColumnDisablesCheckingEvenTheLiteralMatchColumn() throws Exception {
        copyable(loss(unchecked(), "by_filter", RETURN), "by_filter", false,
                "pulldata('outlets', 'region', 'shop_id', @) = ${zone}"
                + " and pulldata('outlets', ${filter_col}, 'shop_id', @) = 'Côte Est'");
    }

    @Test
    void inventedRowsAreNeverEvidenceOfAConflictButCopiedRealRowsStillAre() throws Exception {
        Run run = unchecked();
        Entry parent = loss(run, "parent", RETURN);
        copyable(parent, "parent", true, "pulldata('tree', 'branch', 'area', @) = ${child_code}");
        realFileAdvice(parent);
        loss(run, "literal", RETURN).protections(REGION);
    }

    @Test
    void evenAnApparentlyUniqueInventedKeyNeedsVerificationAgainstTheRealFile() throws Exception {
        Entry child = loss(unchecked(), "child", RETURN);
        copyable(child, "child", false, "pulldata('tree', 'branch', 'branch', @) = ${child_code}");
        realFileAdvice(child);
    }

    // @ marks the two different answer references in Amendment 12.
    private static void copyable(Entry entry, String field, boolean needsRequired, String test) {
        String reference = "${" + field + "}";
        String constraint = CONSTRAINT + test.replace("@", ".");
        String note = "    protection, or a blocking note: calculate " + field
                + "_check with calculation if(" + test.replace("@", reference)
                + ", 1, 0), then a note with required yes and relevance " + reference
                + " != '' and ${" + field + "_check} = 0";
        if (needsRequired) entry.protections(MAKE_REQUIRED, constraint, note);
        else entry.protections(constraint, note);
    }

    // The prose is free. Check for the concepts without fixing their order or a sentence.
    private static void mentions(Entry entry, String concept, String pattern) {
        assertTrue(Pattern.compile(pattern, Pattern.CASE_INSENSITIVE).matcher(entry.advice()).find(),
                () -> "Expected " + concept + " in advice: " + entry.advice());
    }

    private static void conflictAdvice(Entry entry) {
        mentions(entry, "a constraint or lookup", "constraint|pulldata|look.?up|copy|formula");
        mentions(entry, "the ambiguity", "first|differ|multiple|several|more than|two|duplicat|"
                + "unique|ambig|conflict|inconsisten|repeat|same (?:code|key|shop_id)|one value|varies");
        mentions(entry, "required", "requir|mandatory|compulsory|obligatory|must be answered");
        mentions(entry, "why requiring an answer is insufficient", "not enough|not sufficient|insufficient|"
                + "inadequate|alone|by itself|on its own|still|even|despite|merely|only checks|"
                + "does not|cannot prevent|won['’]t|doesn['’]t|no guarantee|more than required");
    }

    private static void realFileAdvice(Entry entry) {
        mentions(entry, "the real attachment", "real|actual|original|production|genuine|true file|own (?:file|data)");
        mentions(entry, "checking the mapping", "check|verif|confirm|ensure|make sure|validat|inspect|"
                + "review|test|must|should|need|look for");
        mentions(entry, "the code", "code|key|\\barea\\b|\\bbranch\\b|identifier");
        mentions(entry, "one value per code", "one|single|unique|same|consistent|distinct|multiple|duplicat|"
                + "several|different|unambiguous|only once|always");
    }
}
