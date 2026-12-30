package ctosim;

import java.util.List;
import java.util.function.IntPredicate;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import static ctosim.CliProtectionSupport.CONSTRAINT;
import static ctosim.CliProtectionSupport.MAKE_REQUIRED;
import static ctosim.CliTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class CliOfferReportTest extends CliCorrectionSupport {
    private static final String FINALISED = "    erased when the form is finalised, in submissions";
    private static final String PREFILLED = "    pre-filled but not offered, in submissions";
    private static final String KEPT = "    kept although no longer offered "
            + "(erased if the enumerator comes back), in submissions";

    private static final String PHASE_FILTER = "    choice filter: (name = 'old' and (${phase} < 3 or ${phase} > 4))"
            + " or (name = 'fresh' and (${phase} > 2 or name != ${pick} or name = ${mirror})"
            + " and (${phase} < 5 or ${later} != 'done'))";
    private static final String BASKET_FILTER = "    choice filter: kind = 'fixed' or (${slot} < 3 and kind = 'blé')"
            + " or (${slot} > 2 and ${finish} != 'done')";

    // The guidance is free English. Accept descriptions of the cause or what to inspect.
    private static void guidance(Lines lines, String field, String cues) {
        String advice = lines.advice(field);
        assertTrue(Pattern.compile(cues, Pattern.CASE_INSENSITIVE).matcher(advice.replace(field, "")).find(),
                () -> "Expected advice relevant to this loss: " + advice);
    }

    private static final String AT_END = "final|finish|end|complet|submit|submission|later|last|remain|still|eras|"
            + "remov|clear|los[ets]|after|chang|throughout|always";
    private static final String ON_ENTRY = "pre[- ]?(fill|load|populat|select|set)|default|initial|start|reach|before|already|"
            + "exist|setvalue|action|calculat|suppl|prior|enter|load|populate|first|shown|display|on entry";
    private static final String COMPUTATION = "order|sequenc|calculat|comput|choice-name|caption|mirror|read|"
            + "refresh|evaluat|depend|circular|cyclic";
    private static final String COMING_BACK = "return|back|revisit|reopen|kept|keep|stay|retain|inconsisten|remains?|"
            + "correc(ted|tion)|chang|edit|again|re-enter|go(es)? to|no longer|still|stale";

    private List<Integer> serials(String title) throws Exception {
        return column(output().resolve(title + "_WIDE.csv"), "serial").stream().map(Integer::valueOf).toList();
    }

    // Fieldwork permutes the survey IDs. Classify the exported IDs independently of the report.
    private static List<Integer> submissions(List<Integer> ids, IntPredicate matches) {
        return IntStream.rangeClosed(1, ids.size()).filter(s -> matches.test(ids.get(s - 1))).boxed().toList();
    }

    private static String list(String cause, int total, List<Integer> numbers) {
        return cause + " (" + numbers.size() + " of " + total + "): "
                + numbers.stream().limit(20).map(String::valueOf).collect(Collectors.joining(", "))
                + (numbers.size() > 20 ? ", ..." : "");
    }

    private static String all(String cause, int n) {
        return list(cause, n, IntStream.rangeClosed(1, n).boxed().toList());
    }

    @Test
    void finalisationAloneShowsJustOneListEvenWhenACalculationReadsTheChoices() throws Exception {
        Run run = simulateForm("offer-phases", 1, "phase-late");
        Lines lines = run.problems();
        lines.expect(LOST + ": 1", "  pick, row 5: fresh is not always offered",
                all(FINALISED, 1), PHASE_FILTER,
                "    in submission 1, answer fresh: phase = 5; pick = fresh; mirror = fresh; later = done",
                "    choice fresh: name = fresh", "    choices read again by: caption, row 7");
        guidance(lines, "pick", AT_END);
        lines.expect(MAKE_REQUIRED, "Files:");
    }

    @Test
    void finalisationTakesPrecedenceOverPreFillAndCalculationOrder() throws Exception {
        Run run = simulateForm("offer-phases", 6, "phases-six");
        var ids = serials("Offer phases");
        var erased = submissions(ids, id -> id >= 5);
        var prefilled = submissions(ids, id -> id == 3 || id == 4);
        var order = submissions(ids, id -> id <= 2);
        int first = erased.get(0);
        Lines lines = run.problems();
        lines.expect(LOST + ": 1", "  pick, row 5: fresh is not always offered",
                list(FINALISED, 6, erased), list(PREFILLED, 6, prefilled), list(ORDER, 6, order),
                PHASE_FILTER,
                "    in submission " + first + ", answer fresh: phase = " + ids.get(first - 1)
                        + "; pick = fresh; mirror = fresh; later = done",
                "    choice fresh: name = fresh", "    choices read again by: caption, row 7");
        guidance(lines, "pick", AT_END);
        lines.expect(MAKE_REQUIRED, "Files:");
    }

    @Test
    void preFillOutranksOrderAndShowsTheOriginalAnswerBeforeTheOverride() throws Exception {
        checkPreFillAndOrder("phases-four", false);
    }

    @Test
    void reversingWhichIdsLoseDefaultsStillSelectsTheFirstPreFill() throws Exception {
        checkPreFillAndOrder("phases-reversed", true);
    }

    private void checkPreFillAndOrder(String settings, boolean reversed) throws Exception {
        Run run = simulateForm("offer-phases", 4, settings);
        var phases = serials("Offer phases").stream().map(id -> reversed ? 5 - id : id).toList();
        var prefilled = submissions(phases, phase -> phase >= 3);
        var order = submissions(phases, phase -> phase <= 2);
        int first = prefilled.get(0);
        Lines lines = run.problems();
        lines.expect(LOST + ": 1", "  pick, row 5: old is not always offered",
                list(PREFILLED, 4, prefilled), list(ORDER, 4, order), PHASE_FILTER,
                "    in submission " + first + ", answer old: phase = " + phases.get(first - 1)
                        + "; pick = old; mirror = old; later = (blank)",
                "    choice old: name = old", "    choices read again by: caption, row 7");
        guidance(lines, "pick", ON_ENTRY);
        lines.expect(MAKE_REQUIRED, "Files:");
    }

    @Test
    void orderAloneShowsTheHeldAnswerWithTheEarlierCalculation() throws Exception {
        Run run = simulateForm("offer-phases", 2, "phases-two");
        Lines lines = run.problems();
        lines.expect(LOST + ": 1", "  pick, row 5: fresh is not always offered",
                all(ORDER, 2), PHASE_FILTER,
                "    in submission 1, answer fresh: phase = " + serials("Offer phases").get(0)
                        + "; pick = fresh; mirror = old; later = (blank)",
                "    choice fresh: name = fresh", "    choices read again by: caption, row 7");
        guidance(lines, "pick", COMPUTATION);
        lines.expect("Files:");
    }

    private Run markets(int count, String settings) throws Exception {
        write(dir.resolve("markets.csv"), resource("corrections/markets.csv"));
        return simulateForm("offer-search", count, settings);
    }

    private static final String MARKET_SEARCH =
            "    search: search('markets', 'matches', 'zone', ${zone}, 'id', ${serial})";
    private static final String BACKUP_SEARCH =
            "    search: search('markets', 'matches', 'id', ${serial}, 'zone', ${zone})";

    @Test
    void offeredSearchDefaultsProduceNeitherASectionNorANotice() throws Exception {
        Run run = markets(1, "market-valid");
        run.problems().expect("Files:");
        assertFalse(run.report().stream().anyMatch(line -> line.startsWith(LOST + ":")));
        assertFalse(run.out().stream().anyMatch(line -> line.startsWith(LOST + ":")));
    }

    @Test
    void onlyTheUnavailableDefaultIsReportedWhenTheSearchDoesNotChange() throws Exception {
        Run run = markets(1, "market-stay");
        Lines lines = run.problems();
        lines.expect(LOST + ": 1", "  backup, row 7: q is not always offered",
                all(PREFILLED, 1), BACKUP_SEARCH,
                "    in submission 1, answer q: serial = 1; zone = Nord");
        guidance(lines, "backup", ON_ENTRY);
        lines.expect(MAKE_REQUIRED, "Files:");
        summary(run.out().get(run.out().size() - 1), LOST, "backup");
    }

    @Test
    void preFillOutranksReturnAndOnlyReturnUsesTheCorrectedSearchValues() throws Exception {
        checkMarketMove(4);
    }

    @Test
    void listsOfTwentyAndTwentyOneAreTruncatedIndependentlyForEachCause() throws Exception {
        // Ten full cycles of four survey IDs and one extra ID.
        checkMarketMove(41);
    }

    private void checkMarketMove(int count) throws Exception {
        Run run = markets(count, "market-move");
        var ids = serials("Market offers");
        var odd = submissions(ids, id -> id % 2 == 1);
        var even = submissions(ids, id -> id % 2 == 0);

        // The defaults p and q are offered on complementary IDs. Both questions
        // have a record in submission 1, but only one has its winning cause there.
        Lines lines = run.problems();
        lines.expect(LOST + ": 3", "  market, row 6: p is not always offered",
                list(PREFILLED, count, even), list(KEPT, count, odd), MARKET_SEARCH,
                "    in submission " + even.get(0) + ", answer p: zone = Nord; serial = " + ids.get(even.get(0) - 1));
        guidance(lines, "market", ON_ENTRY);
        lines.expect(MAKE_REQUIRED);
        searchProtections(lines, "market", "pulldata('markets', 'zone', 'code', <x>) = ${zone}"
                + " and pulldata('markets', 'id', 'code', <x>) = ${serial}");
        lines.expect("  backup, row 7: q is not always offered",
                list(PREFILLED, count, odd), list(KEPT, count, even), BACKUP_SEARCH,
                "    in submission " + odd.get(0) + ", answer q: serial = " + ids.get(odd.get(0) - 1) + "; zone = Nord");
        guidance(lines, "backup", ON_ENTRY);
        lines.expect(MAKE_REQUIRED);
        searchProtections(lines, "backup", "pulldata('markets', 'id', 'code', <x>) = ${serial}"
                + " and pulldata('markets', 'zone', 'code', <x>) = ${zone}");
        lines.expect("  route, row 9: p is not always offered", all(KEPT, count),
                "    search: search('markets', 'matches', 'zone', ${zone}, 'id', '1')",
                "    in submission 1, answer p: zone = Été");
        guidance(lines, "route", COMING_BACK);
        searchProtections(lines, "route", "pulldata('markets', 'zone', 'code', <x>) = ${zone}"
                + " and pulldata('markets', 'id', 'code', <x>) = '1'");
        lines.expect("Files:");
        summary(run.out().get(run.out().size() - 1), LOST, "market", "backup", "route");
    }

    private static void searchProtections(Lines lines, String field, String test) {
        String answer = "${" + field + "}";
        lines.expect(CONSTRAINT + test.replace("<x>", "."),
                "    protection, or a blocking note: calculate " + field + "_check with calculation if("
                        + test.replace("<x>", answer) + ", 1, 0), then a note with required yes and relevance "
                        + answer + " != '' and ${" + field + "_check} = 0");
    }

    @Test
    void twoPreFilledRepeatsCountOnceAndUseTheFirstPartialLoss() throws Exception {
        Run run = simulateForm("offer-repeat", 1, "basket-preset");
        Lines lines = run.problems();
        lines.expect(LOST + ": 1", "  basket, row 5: a is not always offered",
                all(PREFILLED, 1), BASKET_FILTER,
                "    in submission 1, answer keep b a: slot = 1; finish = (blank)",
                "    choice a: kind = fruit");
        guidance(lines, "basket", ON_ENTRY);
        lines.expect(MAKE_REQUIRED, "Files:");
    }

    // Slots 1 and 2 lose a on entry. Slots 3 and 4 lose b and a on finalisation.
    // Both cause lists include each submission exactly once. Slot 3 supplies the details.
    private static void mixedBasket(Lines lines, int count) {
        lines.expect("  basket, row 5: b is not always offered",
                all(FINALISED, count), all(PREFILLED, count), BASKET_FILTER,
                "    in submission 1, answer keep b a: slot = 3; finish = done",
                "    choice b: kind = blé");
        guidance(lines, "basket", AT_END);
        lines.expect(MAKE_REQUIRED, "Files:");
    }

    @Test
    void twentyDistinctSubmissionsInBothListsHaveNoEllipsis() throws Exception {
        Run run = simulateForm("offer-repeat", 20, null);
        Lines lines = run.problems();
        lines.expect(LOST + ": 1");
        mixedBasket(lines, 20);
    }

    @Test
    void twentyFirstDistinctSubmissionCountsButIsNotPrintedInEitherList() throws Exception {
        Run run = simulateForm("offer-repeat", 21, null);
        Lines lines = run.problems();
        lines.expect(LOST + ": 1");
        mixedBasket(lines, 21);
    }

    @Test
    void backCheckUsesItsOwnRowsSubmissionNumbersAndDenominatorForBothCauses() throws Exception {
        Run run = simulateForm("clean", 5, "basket-check", "--backcheck", form("offer-repeat").form().toString());
        Lines lines = run.after("  differences: ");
        lines.expect(CHECK + LOST + ": 1");
        mixedBasket(lines, 2);
        checkNotice(run.out().get(run.out().size() - 1));
        assertFalse(run.out().stream().anyMatch(line -> line.startsWith(LOST + ":")));
    }
}
