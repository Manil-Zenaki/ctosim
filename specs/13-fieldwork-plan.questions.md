# Spec 13 fieldwork-plan test questions and assumptions

The tests use spec 13 and the contracts it explicitly incorporates from specs
01, 04, 05 and 07. No production source was read or changed. Expectations are
black-box properties; no RNG implementation, exact seed output or warning
wording is prescribed by these tests.

## 1. Optional IDs and missing answers

**Question:** Does a visit's ID bypass the missing-answer rule, or does "as if
its override were value" preserve the blank rule in spec 05?

**Assumption:** Do not resolve this conflict in tests. ID-answer tests use
missingRate 0, or a required question when the field's missingRate is 1.

**Tests:** `FieldworkVisitTest.visitIdReplacesAConfiguredValueAndAnExistingDefault`
uses a required question. Other visit and plan ID tests use missingRate 0.
No test asserts what happens to an optional ID with missingRate 1.

## 2. Duplicate entries in texts

**Question:** If an override's texts list repeats a value, is K the number of
entries or the number of distinct values? Should the pool be deduplicated?

**Assumption:** Unspecified; test pools contain distinct entries. No behavior
for duplicate or empty-string entries is asserted.

**Tests:** All pool/cycling tests in `FieldworkIdTest` avoid duplicates and
empty strings.

## 3. Overrides that do not define an ID pool

**Question:** Does "without such an override" mean no field override at all,
or no override defining value, texts, or an integer min/max range?

**Assumption:** The latter, following the explicit precedence list. A select's
weights alone do not remove values from the choice list, even at weight zero.
Special-value exclusion still applies to that list.

**Tests:** `FieldworkIdTest.choiceWeightsDoNotRemoveAllowedChoicesFromTheIdPool`.

## 4. Whole numbers and empty numeric ranges

**Question:** How are noninteger bounds converted to an ID pool, and what
happens when they enclose no whole number?

**Assumption:** "Whole numbers of the range" includes exactly the integers
between ceil(min) and floor(max), inclusive (including negative integers).
An empty set follows the no-possible-values rule, without division by zero.
No assumption is made about the ordinary generated answer in that case.

**Tests:** `FieldworkIdTest.integerOverrideRangeIncludesExactlyTheWholeNumbersBetweenItsBounds`,
`integerWithoutAnOverrideUsesTheConfiguredGlobalRange`, and the
`emptyIntegerRange` case of `noPossibleValuesLeavesVisitIdsNullAndProducesOneFieldWarning`.

## 5. Texts on integer/select questions and explicit special values

**Question:** Do the ID-pool precedence rules apply even when the ordinary
generator would ignore texts for that question kind? Are explicit fixed
special values removed?

**Assumption:** Spec 13's explicit pool precedence applies. Texts precede an
integer range and a select choice list; special-value exclusion applies to
the choice-list fallback, not an explicitly configured value. Tests use
texts that the engine accepts as integers or offered choices.

**Tests:** `FieldworkIdTest.textsTakePrecedenceOverAnIntegerOverridesRange`,
`textsTakePrecedenceOverASelectChoiceList`, and `aFixedSpecialChoiceRemainsAnExplicitlyAllowedId`.

## 6. Groups, metadata, relevance and changing choice lists

**Question:** What should runtime warnings/IDs be when id names an existing
nonquestion element, an irrelevant/read-only question, multiple distinct
questions with the same name, or a question with dynamically filtered choices?

**Assumption:** Leave those allocation behaviors open. The absent-element
configuration warning must not fire for an existing group. Repeat instances
of one question receive the same visit ID, as explicitly required by "each
question of that name". Static unfiltered lists are used for allocation tests.

**Tests:** `FieldworkIdTest.anExistingNonQuestionElementIsNotReportedAsAnAbsentElement`
checks only configWarnings, without asserting runtime behavior.
`FieldworkVisitTest.visitIdAppliesToEveryQuestionInstanceOfTheNameInRepeats`
checks repeat instances, and
`visitIdTargetsEveryQuestionWithTheNameAcrossSeparateGroups` checks direct
visit injection across groups. No dynamic-choice or duplicate-name pool
allocation oracle is imposed.

## 7. Rejected IDs and fallback

**Question:** Does "not accept" include conversion failure, an unavailable
select choice, and a constraint failure? What is the precise fallback RNG
position and how many warnings are emitted?

**Assumption:** All three rejection mechanisms trigger normal answering and
a warning naming field and attempted ID. Exact retry counts, RNG consumption,
warning count and wording are unspecified. Fallback fixtures use an accepted
ordinary fixed value so the test does not prescribe a new random sequence.

**Tests:** `FieldworkVisitTest.rejectedVisitIdsFallBackToAnOrdinaryAnswerAndWarnWithFieldAndValue`.

## 8. Validation location and nonfinite coordinates

**Question:** Must invalid Visit values be rejected in the record constructor
or specifically by walk? Is NaN an invalid coordinate?

**Assumption:** Constructor and walk validation are both accepted by placing
construction inside assertThrows. Infinity is outside the explicit numeric
intervals; NaN handling is not specified and is not tested. Null Fieldwork
constructor arguments are also unspecified and not tested.

**Tests:** Validation tests in `FieldworkVisitTest`.

## 9. Very long interviews and workdays crossing midnight

**Question:** If an interview extends beyond the following day's opening,
does the scheduler skip days, delay that day's opening, or follow "next day"
even though that would overlap? What is the definition of day for an evening
start whose nine-hour work window crosses midnight?

**Assumption:** No policy is inferred. Timing fixtures use morning starts
and durations no greater than nine hours, so finishing after closing is
tested without the cross-day overlap conflict. Day indices are measured
relative to config.start, not the wall-clock date. A nonzero seconds
component is preserved by whole-minute scheduling.

**Tests:** `FieldworkScheduleTest`, especially
`interviewsMayFinishAfterWorkButTheFollowingInterviewStartsNextDay`.
Multi-day-duration and midnight-window cases await clarification.

## 10. What the random draws depend on

**Question:** Does "from its number alone" mean minute draws are independent
of form-answer draws, the duration of an interview, and how many values are
consumed before that submission? Does the ID permutation depend on N?

**Assumption:** Given a fixed seed, scheduling minutes are derived from the
submission number independently of form answering. Village/interview locations
are independent of form contents when enumerator/day assignments agree.
The ID order depends on the seed and pool, so extending N preserves its
prefix. No particular PRNG, shuffle or seed-mixing formula is assumed.

**Tests:** `FieldworkScheduleTest.minuteDrawsAreIndependentOfHowManyQuestionsTheWalkerAnswers`,
`aCandidateAtExactlyClosingTimeStaysTodayButOneSecondLaterMovesTomorrow`,
`FieldworkLocationTest.answerRandomnessAndInterviewDurationDoNotChangePlannedLocationsWhenTheDayIsUnchanged`,
and `FieldworkIdTest.longerPlansKeepThePrefixOfTheSameSeededIdPermutation`.

## 11. Village observability and geographic tolerances

**Question:** Village centers are not exposed. How can the uniform village
draw and the exact 1.5-km household-to-village bound be checked through the API?

**Assumption:** Do not invent an API or inspect private state. Test the stated
observable consequences: visits stay in the rectangle, all pairs in an
enumerator/day cluster are at most 3 km apart, and independent villages spread
across the rectangle. Distribution checks sample one visit per village and
allow the full boundary-band mass attributable to a 1.5-km displacement, plus
seven binomial standard deviations. These do not completely identify a
hidden village or prove its individual 1.5-km bound. Household displacement
itself is not required to be uniform, so no radial-distribution test is added.

**Tests:** Clustering, area-boundary and distribution tests in
`FieldworkLocationTest`. The independent haversine oracle uses radius
6,371,000 m. Serialized GPS checks allow 0.16 m for spec 05's six-decimal
coordinate rounding; unrounded Visit clustering allows only 0.000001 m of
floating-point tolerance. Degenerate and polar areas are valid under spec 04.

## 12. Empty state, immutability and saved references

**Question:** Are lists from earlier walkAll calls snapshots, or may they be
unmodifiable views that update on later calls?

**Assumption:** Only the specified unmodifiable and last-call properties are
required. Tests copy observations before replay and do not assert the identity
or lifetime semantics of earlier list objects.

**Tests:** `FieldworkContractTest.allReturnedListsRejectModificationBeforeAndAfterWalking`
and `repeatedCallsReproduceResultsAndReplaceRatherThanAccumulateLastRunState`.

## 13. Warning order and meaning of days taken

**Question:** Does days taken mean calendar span through the latest workday,
or a sum of enumerator-days? Are warning strings standardized?

**Assumption:** Days taken is max workday index + 1 across all enumerators,
not a sum. There is one overflow warning, before the single ID-pool warning.
Configuration warnings retain the walker's list as a prefix, followed by the
unknown-ID warning. Tests check required field names and whole-number tokens,
not exact prose. Submission warnings stay outside plan warnings.

**Tests:** Overflow tests in `FieldworkScheduleTest`,
`FieldworkContractTest.overflowWarningComesBeforeTheIdPoolWarning`,
`planWarningsExcludeWarningsBelongingToIndividualSubmissions`, and
`FieldworkIdTest.absentFieldWarnsAtConfigurationTimeAfterTheWalkersWarnings`.

## Build verification

The requested `.\mvnw.cmd -o -q test-compile` was attempted. Maven reached
testCompile but its in-process compiler failed with
`java.nio.file.AccessDeniedException` for
`.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar` while closing the JDK
ZIP filesystem (`WindowsPath.toRealPath`). The diagnostic log is under
`.codex-runs/fieldwork-plan/test-compile.log`. No Maven repository was copied,
no drive mapped, and no production/build configuration file changed.

The diagnostic retry with `-Dmaven.compiler.fork=true` also failed, reporting
unresolved existing production symbols in older tests and the same cached-JAR
`AccessDeniedException`. This is not a successful Maven build.

For supplementary compilation evidence, the existing diagnostic compiler
driver was adapted under `.codex-runs/fieldwork-plan/`. It loads the existing
compiled binary APIs and cached dependencies into the compiler's file manager,
without opening production sources or copying the Maven repository. All eight
relevant sources (the seven new Fieldwork Java files plus the existing
FormWalkerTestSupport) compile successfully with `--release 17` and JUnit 5.
Log: `.codex-runs/fieldwork-plan/memory-compile.log`.

The diagnostic JUnit launch discovered and ran **135 cases** from the six new
test classes: **10 passed, 125 failed**, with no skipped or aborted cases,
container failures or form-loading errors. Failures are expected missing
implementation behavior: 48 reject the not-yet-supported `id` configuration
key, 54 throw `UnsupportedOperationException`, and 23 validation/boundary
assertions encounter that stub exception instead of their expected result.
The passing cases are the invalid-ID configuration cases; they alone do not
establish implemented ID support. Downstream assertions remain unexercised
until the module is implemented. Log: `.codex-runs/fieldwork-plan/junit.log`.

The test sources have **71 test methods**, expanding to the 135 parameterized
cases above. No commit was made. The requested Maven command remains blocked
by the environment; the supplementary compiler/JUnit results do not claim a
successful Maven build.

## Amendment 1 additions

The new tests are in `FieldworkAmendment1QuotaTest` and
`FieldworkAmendment1SearchIdTest`, with `FieldworkAmendment1SearchSupport`
and four CSV fixtures under `src/test/resources/ctosim/fieldwork-plan/amendment1/`.
Existing test files and fixtures are unchanged. No production source was read
or changed; no public API stub inspection was necessary.

### 14. Previously committed quota expectations

**Question:** Should existing tests for the old `ceil(N / (E * D))` quota be
updated now that Amendment 1 explicitly replaces it?

**Assumption:** No, following this run's instruction to keep committed tests
and add new files/classes only. The amendment is the oracle for the new tests;
some old schedule assertions will conflict with a correct new implementation.

**Tests:** All of `FieldworkAmendment1QuotaTest`. This is a known conflict in
the retained tests, not a reason to preserve the old quota in production.

### 15. Numeric ranges on search select questions

**Question:** Amendment 1 excludes an override with a range from its search
fallback, but the original survey-ID rules define a range pool only for an
integer question. What pool should a range-only override on a `select_one`
question produce, especially when its bind is numeric?

**Assumption:** Leave this unspecified. Tests cover absent overrides,
weights/missingRate-only overrides, fixed values and texts. They do not assert
an ID pool for a range-only select override, nor infer integer-question
semantics from a numeric select bind. Conditional rules and expressions that
change the pool are also not given an additional allocation oracle here.

**Tests:** `aFixedLoadedValueTakesPrecedenceOverSearchAndStaticChoices`,
`explicitTextsTakePrecedenceOverTheSearchPoolAndRetainExplicitSpecialCodes`,
and `weightsAndMissingRateDoNotSuppressPossibleSearchIds` cover the
unambiguous precedence cases; no test depends on a range-only interpretation.

### 16. Form-opening choices versus the choices at answer time

**Question:** What should be checked when an earlier answer changes a search
argument, so an allocated opening-time ID is no longer offered at the question?

**Assumption:** Amendment 1 explicitly fixes the allocation pool at opening,
before answers. Empty instance values and literal defaults are therefore used
for that pool, even when an earlier question has a configured fixed answer.
The unchanged visit-ID rejection/fallback contract may change the stored
answer; these tests assert the visits' IDs, not equality with that later
answer. Repeat-specific contexts and opening actions/calculations are not
assigned new semantics. Repeating walkAll must use a fresh opening state.

**Tests:** `idPoolUsesBlankOrDefaultValuesBeforeAnEarlierQuestionIsAnswered`
(blank and nonblank defaults) and
`sourceFileExpressionIsAlsoEvaluatedBeforeEarlierAnswers`.

### 17. Deduplication and special values across sources

**Question:** Does an ID present in both the attached file and the static
choices count once, and do configured special values apply to both sources?

**Assumption:** Yes: the existing clarification says K counts distinct
nonempty values, and Amendment 1 excludes configured special values from the
combined offered list. Explicit value/texts overrides retain their established
precedence, including explicitly allowed special codes. Placeholder labels
are never IDs, and numeric-looking strings such as `0007` retain their text.

**Tests:** `loadedAndStaticDuplicatesCountAsOnePossibleId`,
`attachedValuesAndStaticChoicesReplaceThePlaceholderAndCycleWithoutDuplicates`,
`configuredSpecialValuesAreRemovedFromBothLoadedAndStaticChoices`,
`clearingSpecialValuesRestoresCodesFromTheFileAndStaticList`, and
`explicitTextsTakePrecedenceOverTheSearchPoolAndRetainExplicitSpecialCodes`.

### 18. Unreadable attachments and warning ownership

**Question:** Which diagnostics belong to the plan when loading a search list
fails, and must tests force operating-system permission errors?

**Assumption:** Use portable missing-file and missing-value-column cases from
spec 07 Amendment 3. Both give an empty loaded list and retain static choices.
A header-only file and a no-match search are also empty lists, but are not
read errors. Only the specified exhaustion/no-pool warnings are asserted on
the plan; search diagnostics belong to the submission under the incorporated
walker contract. No exact diagnostic wording or OS permission setup is required.

**Tests:** `anUnreadableSearchFallsBackToStaticChoicesOnBothSidesOfThePlaceholder`,
`noUsableLoadedOrStaticChoicesLeavesNullVisitIdsAndOnePlanWarning`,
`readableHeaderOnlyFileLeavesStaticChoicesAsTheIdPool`,
`noMatchingRowsWithoutStaticChoicesGivesAnEmptyPool`, and
`fixedStaticValueStillWorksWhenTheAttachmentIsMissing`.

### 19. Observable scheduling and search-list order

**Question:** How can exact scheduling boundaries and shuffled pools be checked
without prescribing the random implementation?

**Assumption:** One-question forms with a 60-second minimum have exactly
60-second interviews under spec 07. Quotas up to six always fit within the
nine-hour window even with maximum opening/travel draws. A five-hour interview
always permits exactly two starts per day, including with quota 1000. The
closing-boundary test obtains the travel draw through the public plan, then
changes only the form duration, as the confirmed number-only minute rule
permits. ID tests compare pool membership, distinctness, periodicity, replay
and prefix stability; they impose no exact shuffle or file-order permutation.

**Tests:** `FieldworkAmendment1QuotaTest`, `searchPoolExhaustionWarnsExactlyWhenDistinctKIsLessThanN`,
`differentSeedsCanChangeTheSearchIdPermutation`, and
`extendingNPreservesTheSeededSearchIdPrefix`. Search filtering and itemset
choices use the explicitly incorporated spec 07 Amendment 3 contract,
including bypassing choice filters.

### Amendment 1 build verification

The requested `.\mvnw.cmd -o -q test-compile` was run again after the final
test edits and exited 1. Maven reaches `testCompile` but the compiler fails
with `java.nio.file.AccessDeniedException` for the cached
`.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar`. An `-e` diagnostic run
confirmed the ZIP-filesystem / `WindowsPath.toRealPath` failure. Logs are
`.codex-runs/fieldwork-amendment1/test-compile.log` and
`test-compile-detail.log`. No dependencies were installed or copied, drives
mapped, or production/build settings changed.

As a supplementary source check, the existing diagnostic compiler driver
was adapted under `.codex-runs/fieldwork-amendment1/`. It compiled all three
new Java files and their three existing test-support dependencies against
the existing compiled public APIs and cached JUnit 5 dependencies, with
`--release 17`. Result: `compiled=true`; log: `memory-compile.log`. This
checks the test sources without opening production sources, and does not
claim the requested Maven build succeeded.

The supplementary JUnit run discovered and executed **70 test cases** from
the two new test classes: **9 passed, 61 failed**, with no skipped/aborted
tests or failed containers. Of the failures, 23 reject the unimplemented
`interviewsPerDay` key; 38 are assertion failures consistent with the old
quota or placeholder-based search ID pool. There were no form-loading
exceptions. Assertions after an earlier failure remain unexercised until
the amendment is implemented. Log: `.codex-runs/fieldwork-amendment1/junit.log`.

Only this questions file, the three new Java files and the four new CSV
fixtures are task changes. Previously committed tests are preserved, and no
commit was made.

### Dispute adjudication build verification (2026-10-23)

The requested `.\mvnw.cmd -o -q test` exited 1 at `testCompile` with a
fatal compiler error naming
`.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar`. The Maven test run
is blocked; its log is `.codex-runs/fieldwork-dispute/maven-test.log`.
No dependencies were installed or copied and no build configuration was
changed.

The existing diagnostic compiler and JUnit launcher were adapted under
`.codex-runs/fieldwork-dispute/`. All seven selected test/support source
files compiled successfully with `--release 17` against existing compiled
APIs. All 85 cases in `FieldworkScheduleTest`, `FieldworkAmendment1QuotaTest`
and `FieldworkAmendment1SearchIdTest` passed, with no skipped/aborted cases
or failed containers. Logs: `memory-compile.log` and `junit.log` in that
directory. These supplementary results do not claim the Maven build passed.

The decisions correcting assumptions affected by the disputed tests are
recorded at the end of `13-fieldwork-plan.disputes.md`. No new behavioral
assumption was needed for either disputed point.

## Amendment 2 additions

The new tests are `FieldworkAmendment2CascadeTest`,
`FieldworkAmendment2ContractTest`, and `FieldworkAmendment2RandomnessTest`,
with `FieldworkAmendment2Support` and three CSV fixtures under
`src/test/resources/ctosim/fieldwork-plan/amendment2/`. They reuse existing
test helpers without changing them. No production source or public API
stub was opened; expectations come from the spec and its incorporated
contracts. Existing test files are unchanged.

### 20. Previously committed opening-time expectations

**Question:** Should the old Amendment 1 tests that preallocate IDs for an
answer-dependent search be rewritten for Amendment 2?

**Assumption:** No: this run explicitly requires retaining the committed
tests and adding new classes only. Amendment 2 supersedes opening-time
allocation for its qualifying filters. In particular, the old
`idPoolUsesBlankOrDefaultValuesBeforeAnEarlierQuestionIsAnswered` oracle
conflicts with the new rule. That conflict is recorded, not resolved by
editing the old test or weakening the new tests.

**Tests:** `idsComeFromTheAnsweredVillageRatherThanTheOpeningValue` and
`eitherNonliteralFilterArgumentActivatesAllocationAtTheQuestion` assert the
new behavior. Literal filters are separately checked against Amendment 1.

### 21. No eligible choices at question time

**Question:** What happens when the dynamic list is empty, or every offered
value is special? The instruction to draw among all choices after exhaustion
does not define a draw from an empty eligible set, nor a reuse count for it.

**Assumption:** Do not prescribe the answer, fallback, or runtime diagnostic
in this case. The visit still has a null ID; the configured question exists,
so it does not receive an absent-field configuration warning. Nonempty
static fallbacks are unambiguous and are fully tested, including unreadable
files and filters with no matching rows.

**Tests:** `evenAnEmptyDynamicListIsNotAssignedAnOpeningTimeVisitId` checks
only visits and configuration warnings. The unreadable-file and no-match
tests with static choices check allocation, reuse counts and warning
ownership. No test interprets empty-list exhaustion or all-special lists.

### 22. Repeated questions, existing values and rejected answers

**Question:** How does question-time allocation interact with repeated ID
questions, irrelevant/read-only questions, existing defaults, engine
rejections, or conditional overrides that acquire a value/texts at runtime?
Does an attempted but rejected ID count as received?

**Assumption:** Leave these interactions open. Amendment 2 says an earlier
submission must have "received" the value but does not define per-repeat
allocation, reservation after rejection, or when to inspect conditional
overrides. Fixtures contain one relevant writable ID question, no ID default,
and choices that the engine accepts. Nonempty unconditional value/texts
overrides retain the explicit exception in Amendment 2.

**Tests:** All new allocation tests use these restricted fixtures.
`aFixedValueOverrideKeepsVisitAllocationEvenForAnAnswerDependentSearch`,
`explicitTextsKeepVisitAllocationIncludingExplicitSpecialCodes`, and
`aFixedSpecialCodeStillOverridesTheDeferredChoiceRule` cover the explicit
override exceptions. No repeat/rejection/conditional-override oracle is added.

### 23. Which search arguments activate the new rule

**Question:** Is any nonliteral search argument enough, including source,
type or column expressions? Does a constant expression count as depending on
answers?

**Assumption:** Tests use only the explicitly named `text` and `filterText`
positions to activate deferred allocation. They exercise field references,
a concatenation containing a field reference, both positions together, and
single/double-quoted literal syntax. No new semantics are inferred for a
dynamic source/type/column alone or a nonliteral constant expression.
Weights, a field missing rate, and a numeric select range contain neither
value nor texts and therefore do not disable deferred allocation; the
Amendment 1 clarification also says ranges define pools only for integers.

**Tests:** `eitherNonliteralFilterArgumentActivatesAllocationAtTheQuestion`,
`literalFiltersStillAllocateAndCycleVisitIdsUnderAmendmentOne`,
`weightsAndNumericRangesDoNotDisableDeferredSelectIdAllocation`, and the
missing-rate tests.

### 24. Global receipt history and warning counts

**Question:** Is history global across filters, enumerators and days, and
does the warning count distinct reused codes or submissions receiving a
previously used code? Is warning prose standardized?

**Assumption:** The phrases "no earlier submission of the same walkAll"
and "number of submissions whose id was used before" require global
value-based history and a count of submissions, excluding each value's
first receipt. Duplicate CSV rows, loaded/static duplicates and empty CSV
values follow the existing distinct-choice rules. No exact warning text
is imposed: tests require the field name and whole-number count, one
aggregate warning, and its position after the overflow warning. Search
diagnostics remain in submissions, as in spec 07.

**Tests:** `checkAllocation` reconstructs offered sets from fixture data
and actual earlier submissions, without assuming the PRNG or choice order.
The overlapping-list, static-choice, singleton, cross-enumerator/day,
warning-count, warning-order and warning-ownership tests use this oracle.

### 25. Seed/number dependence and statistical tolerances

**Question:** Must the ID draw be independent of unrelated answer draws when
the eligible values and previous receipts are identical? How can uniformity
be checked without prescribing an RNG or exact output?

**Assumption:** "From config.seed() and n" means unrelated preceding answer
draws do not change that ID decision. Increasing N retains its earlier ID
decisions, including after exhaustion. No mapping of a particular seed to
an ID is assumed. For unused IDs, 360 reproducibly selected seeds sample
the first choice and ordered pairs from three distinct choices. After
exhaustion, a fixed-seed run supplies 900 draws from the same three choices,
even with ordinary weights favoring just one. Each marginal frequency uses
the existing seven-binomial-standard-deviation tolerance plus two counts.
This is a statistical check, not a proof of uniformity or independence.

**Tests:** `FieldworkAmendment2RandomnessTest`, especially
`unrelatedAnswerDrawsDoNotChangeIdsWhenTheOfferedSetsAreTheSame`,
`unusedChoicesAreDrawnUniformlyAndDifferentSeedsCanChangeTheirOrder`, and
`exhaustedListsDrawUniformlyFromAllEligibleChoicesDespiteOrdinaryWeights`.

### 26. Standalone walking versus planned results

**Question:** Does the original equality between planned submissions and
walking their visits directly still apply to dynamically allocated IDs?

**Assumption:** Amendment 2's explicit standalone-walk exception supersedes
that equality for these questions. A standalone walk with a null visit ID
uses ordinary answer weights and missing rates, and has no shared allocation
history. A plan must not leak ID state into another plan or a standalone
walker using the same LoadedForm. Replay within the planned workflow remains
fully deterministic, including times, XML and warnings.

**Tests:** The standalone-walk tests in `FieldworkAmendment2ContractTest`,
the repeated/separate-plan tests, and the locale/time-zone replay test.
No test equates a deferred-ID plan's answer to its standalone null-ID visit.

### Amendment 2 build verification (2026-10-23)

The requested `.\mvnw.cmd -o -q test-compile` was run and exited 1 at
`testCompile`. A diagnostic retry with `-e` identified
`java.nio.file.AccessDeniedException` for
`.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar`. Logs are
`.codex-runs/fieldwork-amendment2/test-compile.log` and
`test-compile-detail.log`. The Maven compilation is blocked by the
environment; no repository was copied, drive mapped, dependency installed,
or production/build configuration changed.

The existing diagnostic compiler driver was adapted in
`.codex-runs/fieldwork-amendment2/`. All eight new/support Java sources
compiled successfully with `--release 17` against the existing compiled
public APIs and cached JUnit 5 dependencies, without opening production
sources. Result: `compiled=true`; log: `memory-compile.log`. This is
supplementary compilation evidence, not a successful Maven build.

The diagnostic JUnit run executed **52 cases** from the three new test
classes: **11 passed, 41 failed**, with no skipped/aborted cases, container
failures or fixture-loading exceptions. All failures were assertion failures
consistent with the prior opening-time allocation and ordinary-answer
behavior; later assertions remain unexercised until Amendment 2 is
implemented. Log: `.codex-runs/fieldwork-amendment2/junit.log`. Existing
tests were not changed or committed.

## Amendment 3 additions (2026-10-23)

This run adds `FieldworkAmendment3ViabilityTest`,
`FieldworkAmendment3FallbackTest`, `FieldworkAmendment3RandomnessTest`,
and their new support class. Five CSV fixtures live under
`src/test/resources/ctosim/fieldwork-plan/amendment3/`. Existing test
classes and fixtures are unchanged. No production source was opened,
searched or modified. The tests use the public APIs already exercised
by the existing test support.

### 27. Which references establish a cascade edge?

**Question:** Does a single reference include a relative XPath reference,
and what happens with two different eligible parent references, cycles,
repeats, or a reference to a calculated alias rather than a question?

**Assumption:** Absolute `/data/village` and relative `../village` are
single references in the ID question's context. Either the `text` or
`filterText` position can establish an edge; quoting and extra appearance
words do not change this. `concat('', /data/village)` and
`string(/data/village)` are expressions containing a reference, not a
single reference. A parent must itself be a search-loaded `select_one`.
No behavior is prescribed for cycles, repeat contexts, calculated aliases,
or two different qualifying select parents. The two-answer filter fixture
uses a text input for `cohort`, so it cannot be a second upper question.

**Tests:** `aSingleQuestionReferenceRecognizesTheUpperQuestion`,
`viabilityPropagatesThroughThreeUpperQuestionsForEitherFilterPosition`,
`aFilterExpressionContainingAReferenceIsNotASingleReference`,
`aReferencedSelectWithoutSearchIsNotAnUpperQuestion`, and
`aReferencedSearchSelectMultipleIsNotAnUpperQuestion`.

### 28. Zero weights after restriction to viable choices

**Question:** What happens when an override has positive weight only on
exhausted, nonviable or unoffered choices, leaving total weight zero on
the viable subset?

**Assumption:** The unchanged select-one rule of spec 05 supplies the
uniform fallback when all remaining weights are zero; absent entries
also have weight zero. This still chooses only viable offered choices,
as Amendment 3 requires. Positive weights on the remaining choices retain
their relative proportions. Once no choices are viable, the ordinary
unrestricted weights and missing rate apply again.

**Tests:** `zeroTotalWeightOnTheViableSubsetUsesTheExistingUniformFallback`,
`upperWeightsAreRestrictedToViableOfferedChoicesAndRetainTheirRelativeRatio`,
`higherUpperQuestionsAlsoRestrictWeightsToTheirViableChoices`,
`staticUpperChoicesAndStaticIdChoicesParticipateInViability`, and both
`exhaustingAllOfferedBranchesRestoresTheOrdinary...` tests. No exact RNG
output is assumed: the exact route assertions use probability-one draws.

### 29. Rules that exist versus rules that apply

**Question:** Does merely having a `when` list disable steering, or must
a rule's condition be true? Does a matching rule disable steering even
if it supplies neither value, texts nor expression?

**Assumption:** "Whose rules apply" means a condition evaluates true.
A false rule does not disable steering; a true rule does, including one
that only changes `missingRate`. Ordinary effective-override semantics
remain those of spec 07 Amendment 7. A `texts` override disables steering
even on a select whose ordinary generator ignores texts (spec 05); that
test supplies weights to make the ordinary answer unambiguous. A range
alone is not one of the exceptions. No additional policy is imposed for
invalid expressions or failing rule evaluations.

**Tests:** `explicitOverridesAndApplicableRulesKeepOrdinaryAnswersEvenAfterTheirBranchIsExhausted`,
`anApplicableMissingRateRuleStillBlanksTheUpperQuestion`,
`rulesWhoseConditionsAreFalseDoNotDisableSteering`, and
`aRangeOnlyUpperOverrideDoesNotDisableSteering`.

### 30. What viability counts and what hypothetical evaluation may change

**Question:** Is viability based on rows, distinct values, or whole
branches, and may looking ahead consume an ID or alter other answers?

**Assumption:** Amendment 2's global history of accepted ID values still
applies. Duplicate rows and values shared by villages do not create extra
capacity. Upper choices must actually be offered in the current context;
an unoffered village with free households does not make a selected branch
viable. Loaded and static choices follow spec 07's search contract, and
the placeholder is never an ID. Hypothetical choices are not receipts
by an earlier submission and cannot reserve IDs. Other current answers
must remain available when evaluating the search arguments. The tests
use accepted, writable, relevant, nonrepeated questions without defaults
or constraints; they do not impose new policies for rejected upper
answers, relevance, defaults, final repairs or constraint filtering.

**Tests:** `assertSteered` reconstructs remaining sets from submitted IDs;
the shared-ID, static-choice, currently-offered-choice, singleton,
other-current-answer and `hypotheticalViabilityChecksDoNotReceiveOrReserveIds`
tests exercise these rules. The core fixture has eight reachable distinct
ordinary IDs, unequal branch sizes, a special-only branch, an empty
branch and an unoffered village with a free ID.

### 31. Special values on upper questions

**Question:** Does `specialRate` still apply to an upper question when
its own special-valued choice is viable, or does the amendment's draw
among viable choices replace that rule too?

**Assumption:** Leave this interaction open. Upper choices in these
tests are not configured special values. Special values on the ID
question are explicitly excluded from viability, even at specialRate 1.
Clearing `specialValues` makes those IDs eligible again. The no-viable
tests check the upper question's ordinary missing behavior without
prescribing a new answer/warning rule for an empty ID list.

**Tests:** `aVillageWithOnlySpecialIdsIsNotViableEvenWhenSpecialRateIsOne`,
`changingSpecialValuesChangesWhichBranchesAreViable`, and
`noViableChoiceInitiallyRestoresTheOrdinaryMissingRule`.

### 32. Overrides higher in the chain and ordinary standalone walks

**Question:** Does an override on a higher upper question disable all
steering below it? Does planned/standalone equality apply after steering?

**Assumption:** The exception is local to the overridden question. Lower
upper questions still steer within the branch actually chosen, even if
a fixed higher answer leaves free IDs elsewhere unreachable. As in
Amendment 2, the explicit standalone exception supersedes planned versus
standalone answer equality. Both `walk(n)` and `walk(n, visit)` retain
ordinary answering and cannot inherit steering history from a plan.
No configured ID, a literal ID filter, or an explicit ID value/texts
pool fails Amendment 3's prerequisite and must not enable steering.

**Tests:** `aHigherFixedAnswerIsRespectedWhileLowerUpperQuestionsStillSteer`,
the two standalone-walk tests, and the no-ID, literal-filter and
explicit-ID-pool tests in `FieldworkAmendment3FallbackTest`.

### 33. Randomness, statistical checks and replay

**Question:** Does "from config.seed() and the submission number" require
independence from unrelated answer draws and the requested total N? Is
an unweighted upper choice uniform over branches or over descendant IDs?

**Assumption:** With the same offered/viable sets and earlier receipts,
seed and number determine the upper choice. Unrelated questions and a
larger N do not change earlier choices. Uniformity is over viable offered
choices, not household capacity. Statistical tests use 640 first-submission
draws with reproducibly generated seeds, using a one-household versus
nineteen-household fixture. Each bin allows seven binomial standard
deviations plus two counts, following existing test support. These checks
do not prescribe a PRNG or prove independence. All-zero and 1:3 weighted
cases use the same sample size. Deterministic replays compare complete
submissions, visits and warnings; prior list lifetimes are not assumed.

**Tests:** `FieldworkAmendment3RandomnessTest`, plus
`steeringSharesIdHistoryAcrossEnumeratorsAndDays`.

### Amendment 3 build verification (2026-10-23)

**Question:** Can the required offline Maven compilation finish in this
sandbox, and have the new sources been independently checked?

**Observation:** `.\mvnw.cmd -o -q test-compile` was run again after the
final Java changes and exited 1 in `testCompile`. The diagnostic `-e`
run confirms `java.nio.file.AccessDeniedException` for
`.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar`. No dependency
was installed, cache copied, drive mapped or build configuration changed.
Logs: `.codex-runs/fieldwork-amendment3/test-compile.log` and
`test-compile-detail.log`.

**Independent compilation:** The existing offline diagnostic compiler
was adapted under `.codex-runs/fieldwork-amendment3/`. It compiled all
eight required test/support sources, including the four new files,
with `--release 17` against existing compiled project APIs and cached
JUnit 5/JavaRosa classes. It uses an in-memory file manager to avoid the
failing JAR path canonicalization, with no replacement production stubs
or production source inspection. Result: `compiled=true`, in
`memory-compile.log`. This does not claim a successful Maven build.

**Execution:** The new suite ran 57 cases: 23 passed and 34 failed with
assertion failures consistent with absent cascade steering. There were
no fixture-load errors, configuration errors, skipped/aborted tests or
failed containers in the final run. Assertions following an earlier
failure, including later statistical checks, remain unexercised until
the amendment is implemented. Log:
`.codex-runs/fieldwork-amendment3/junit.log`.

Existing tests and fixtures remain unchanged. No commit was made;
temporary probes and logs stay under `.codex-runs/`.

## Dispute 2 verification (2026-10-23)

**Question:** Can the required offline Maven test run compile the corrected
Amendment 1 test in this sandbox?

**Observation:** `.\mvnw.cmd -o -q test` exited 1 at `testCompile`;
`-e test-compile` confirmed `java.nio.file.AccessDeniedException` for
`.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar`. The full Maven
suite could not run. Logs are under `.codex-runs/fieldwork-dispute2/`.

**Verification:** The existing offline diagnostic compiler compiled all
11 selected test/support sources with `--release 17` against existing
compiled APIs. The diagnostic JUnit run passed all 137 cases in the
schedule, Amendment 1 quota/search-id and Amendment 2 cascade/contract/
randomness classes. No cases were skipped or aborted. This does not
establish a successful Maven build.

**Tests:** The obsolete test identified in assumption 20 is now replaced
by `literalFilterKeepsItsVisitIdPoolWhenAnEarlierAnswerChanges`, as
explained in the Dispute 2 adjudication. Dynamic-filter coverage remains
in the existing Amendment 2 tests. No new behavioral assumption was made.

## Dispute 3 verification (2026-10-23)

**Question:** Can the required offline Maven test run compile the corrected
Amendment 3 fallback test in this sandbox?

**Observation:** `.\mvnw.cmd -o -q test` exited 1 at `testCompile`;
`-e test-compile` confirmed `java.nio.file.AccessDeniedException` for
`.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar`. The full Maven suite
could not run. Logs are under `.codex-runs/fieldwork-dispute3/`.

**Verification:** The existing offline diagnostic compiler compiled all eight
Amendment 3 test/support sources with `--release 17` against existing compiled
APIs. The diagnostic JUnit run passed all 57 cases in the viability, fallback
and randomness classes, with no skipped/aborted cases or failed containers.
This does not establish a successful Maven build.

**Tests:** `aHigherFixedAnswerIsRespectedWhileLowerUpperQuestionsStillSteer`
now checks seven submissions, the number of distinct eligible IDs reachable
under R1. It no longer assumes that an ordinary draw after exhaustion must
avoid the empty branch. The reasoning is recorded in the Dispute 3
adjudication; no new behavioral assumption was made.

## Amendment 4 assumptions and questions (2026-10-31)

### 34. What happens when a remembered place is no longer offered?

**Question:** The reuse rule requires an answer to be both offered and
viable, but the move rule specifically describes exhaustion. What route
should be chosen if earlier answers simply stop offering yesterday's
answer within the same work day?

**Assumption:** Do not prescribe a route, nearest-candidate selection, or
travel charge for that case. Require only that the answer is currently
offered. Days use the original work-day index, not midnight; a place is
maintained separately for each enumerator, including interleaved visits.

**Tests:** `aRememberedVillageIsNotReusedWhenItIsNoLongerOffered`, the
enumerator/day and midnight cases in `FieldworkAmendment4PlaceTest`.

### 35. Which duplicate CSV row supplies the coordinates?

**Question:** Does "the first row ... among those whose placeholder column
holds the choice's value" mean the entire file, or the currently filtered
choice rows? Can a later valid row repair an invalid first row?

**Assumption:** Read the wording literally: the first matching code in the
whole CSV supplies both coordinate cells, even outside the active filter.
A later duplicate does not repair it. Codes are matched as strings, using
the actual placeholder column, without dropping leading zeros. No tests
prescribe extra numeric syntax such as localized decimal separators.
Blank, nonnumeric, nonfinite and out-of-range cells are unlocated; they
are not missing columns and do not themselves create column warnings.

**Tests:** The duplicate-row, filtered-row, exact-code and invalid-cell
cases in `FieldworkAmendment4LocationTest`.

### 36. When can a rule disable the village for configuration diagnostics?

**Question:** A rule can depend on answers that are not known when
`configWarnings()` is called. Should a rule that applies only to some
submissions produce a configuration warning, and what happens to an
existing place when the rule switches on or off?

**Assumption:** Leave answer-dependent rule transitions and their warning
timing untested. Constant `true()` rules are applicable, and constant
`false()` rules are not, following Amendment 3's clarification. Test
`value`, `texts`, expression and constant-applicable-rule exclusions. An
excluded village also disables located placement, because "nothing of
this amendment applies". No new precedence is imposed on overrides of
higher upper questions.

**Tests:** `anUnsteeredVillageWarnsAndDisablesCoordinatePlacement`,
`anInapplicableRuleDoesNotDisableTheVillageOrItsCoordinates`.

### 37. Which time and distance are used for a move?

**Question:** Is travel added to the normal rest/travel gap or substituted
for it? Does an attempted move that rolls to a new day consume a household
or carry the old candidate to the new day?

**Assumption:** "Later ... by" adds the ceiling of two minutes per
great-circle kilometre between CSV coordinates to the existing gap.
Controlled two-village fixtures compare with an otherwise identical
unlocated plan, whose time draws have the same seed and submission number.
The attempted candidate is not an interview and receives no household ID;
the next day draws its place afresh. There is no inter-day travel charge.
Exactly closing time is allowed; one minute later starts a new day.

**Tests:** `FieldworkAmendment4MoveTest`. Closing-time tests use ten-minute
minimum times on all three questions to retain whole-minute schedules,
then derive equatorial coordinates from the observed baseline gap. The
distance is a quarter-minute away from a rounding boundary, avoiding
floating-point ties. No internal PRNG sequence is assumed.

### 38. How are ties and partially located candidates handled?

**Question:** Is order for equal-distance candidates global CSV order or
the order of the offered cascade choices, and are unlocated candidates
eligible to displace located candidates?

**Assumption:** Use the stated order, upper questions first, then village
choices. Identical coordinates produce exact ties without a tolerance
policy. A located origin with located viable candidates chooses among
those candidates, irrespective of ordinary weights on other branches.
If the origin or every candidate is unlocated, Amendment 3 applies. Tests
do not prescribe extra travel behavior after every candidate is exhausted.

**Tests:** Tie, cross-district, high-latitude, antimeridian, unavailable
candidate and absent-location cases in `FieldworkAmendment4MoveTest`;
the deeper cascade case in `FieldworkAmendment4PlaceTest`.

### 39. What distribution and reproducibility are promised?

**Question:** Does the 1.5 km location rule prescribe a radial distribution?
Does the original standalone-walk equality apply unchanged to a cascade
whose choices and received-ID history exist only inside `walkAll()`?

**Assumption:** No uniform disk or radial density is prescribed, so test
distance bounds, variation and deterministic replay only. Preserve
Amendments 2 and 3's explicit standalone behavior: a standalone walk uses
its supplied visit and has no shared place or ID history. Full submission
replay comparisons are between plans, fresh loads and repeated calls.
Located points for the same village depend on seed and submission number,
not on enumerator/day assignment. GPS rounding allows 0.16 m beyond the
30 m bound, as in existing location tests; unrounded visits allow 0.000001 m.

**Tests:** `FieldworkAmendment4RandomnessTest` and location-bound tests.
First-day and new-day unweighted and 1:3 weighted draws use 320 fixed-seed
trials, each with enough free households, and the existing seven-standard-
deviation binomial tolerance. Day changes must sometimes change the place,
but no particular switch frequency or PRNG is required.

### 40. What wording and ordering are required for new warnings?

**Question:** The spec gives diagnostic content and the placement of
missing-column warnings, but not exact prose or ordering between the two
coordinate-column warnings. What happens if the CSV itself cannot be read?

**Assumption:** Check one inapplicability configuration warning mentioning
village, and one runtime warning per missing column/file pair identifying
both. Check that column warnings follow overflow and reused-ID warnings,
without imposing latitude-before-longitude ordering. Do not require a
missing-column warning for an unreadable/missing file; that distinction
is left open. Constant configuration diagnostics exist before walking;
runtime diagnostics start empty and reset on each walk.

**Tests:** `FieldworkAmendment4WarningsTest`.

### Amendment 4 build verification (2026-10-31)

**Question:** Can the requested offline Maven test compilation complete in
this sandbox, and have the added sources been checked separately?

**Observation:** The final `.\mvnw.cmd -o -q test-compile` exits 1 during
`testCompile`. A diagnostic `-e` run identifies
`java.nio.file.AccessDeniedException` on
`.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar`.
Logs are `.codex-runs/fieldwork-amendment4/test-compile-final.log` and
`test-compile-detail.log`. No repository, dependency, drive mapping or
build configuration was changed to bypass this failure.

**Independent compilation:** The existing in-memory compiler probe was
adapted under `.codex-runs/fieldwork-amendment4/`. With `--release 17`, it
successfully compiled all six new sources and their four existing support
sources against the compiled project APIs and cached JUnit/JavaRosa
classes, without reading production sources or introducing replacement
production stubs. `memory-compile.log` records `compiled=true`. This is
not a successful Maven build.

**Execution and limits:** The diagnostic JUnit run found 94 cases: 6
passed and 88 failed, with no skipped/aborted tests or failed containers.
Of the failures, 86 are configuration errors because the existing
compiled configuration API rejects the new `villages` key; 2 are
assertion failures detecting changes of village within one enumerator's
day without coordinates configured. The log is `junit.log`. Assertions
after these failures, including most located behavior and statistical
draw checks, remain unexercised until the corresponding implementation
is available. No expectation was weakened to match these failures.

Existing committed tests and fixtures were kept unchanged. All additions
are Amendment 4 test/support classes and fixtures, plus this appended
questions section. Temporary probes and logs are under `.codex-runs/`;
no commit was made.

### Dispute 4 build verification (2026-10-31)

**Question:** Can the corrected warning test compile and run through the
required offline Maven build in this sandbox?

**Observation:** `.\mvnw.cmd -o -q test` exits 1 at `testCompile`.
A diagnostic `-e test-compile` run confirms `java.nio.file.AccessDeniedException`
for `.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar`.

**Verification and limits:** The existing offline diagnostic compiler and
JUnit launcher were adapted under `.codex-runs/fieldwork-dispute4/`.
All ten Amendment 4 test/support sources compiled with `--release 17`
against existing compiled project APIs, and all 94 Amendment 4 test cases
passed, with none skipped or aborted and no failed containers. This verifies
the changed test separately; it does not establish a successful Maven build.
The directory contains `maven-test.log`, `maven-detail.log`,
`memory-compile.log` and `junit.log`. No production source was read, no
dependency or build configuration was changed, and no commit was made.

## Amendment 5 additions

This run adds only `FieldworkAmendment5WalkTest`, `FieldworkAmendment5PlanTest`,
`FieldworkAmendment5CascadeTest`, `FieldworkAmendment5RandomnessTest`, their new
support class and four CSV fixtures in `fieldwork-plan/amendment5/`.
Previously committed tests and fixtures are retained unchanged. Expectations
come from Amendment 5 and the contracts it incorporates; no production source
or public implementation bodies were read.

### 41. What does "each question ... that the walker answers" include?

**Question:** Do visit answers overwrite existing defaults/calculations, or
answer irrelevant/read-only elements? Are expressions and conditional rules
also overrides replaced by visit answers?

**Assumption:** Do not change the walker's definition of an answered question:
irrelevant and read-only questions stay unanswered. Tests use initially empty,
writable questions; defaults, calculates and nonquestion targets remain open.
Once a question is answered, "its override" includes fixed values, weights,
expressions and applicable conditional rules. All answered repeat instances
and separately grouped questions of the same name receive the injections.
The available code is exact, even if it is listed as a special code; special
code exclusion is stated only for failed visits. A non-select question offers
no failure choices and therefore uses the stated fallback. No interpretation
of select-multiple availability or a field shared with consent/id is imposed.

**Tests:** `FieldworkAmendment5WalkTest`, especially the repetition, grouped
questions, override, relevance, exact-code and no-offered-values cases;
`failedAvailabilityUsesTheChoicesOfferedAfterEarlierAnswers` checks a filtered
search list rather than inferring its offered values from the unfiltered CSV.

### 42. Validation and rejected answers

**Question:** May the Visit constructor reject an invalid attempt? Does
maxVisits constrain externally supplied attempts? What changes after the
engine refuses an injected answer?

**Assumption:** An invalid construction or its subsequent walk may throw
IllegalArgumentException, as in the earlier validation tests. The explicit
Visit validation rule has only a lower bound; positive attempts above the
configured maximum, including Integer.MAX_VALUE, remain legal. maxVisits
limits planned households, not the standalone public Visit argument. Normal
fallback covers conversion, offered-choice and constraint rejection; warning
tests require the field and attempted value without specifying retry counts
or wording. For no eligible failure value there is no attempted value to name.
Whether failed injection changes a household's already planned outcome or
queue is not specified and is not tested: plan fixtures accept the injections.

**Tests:** validation, whole-number and fallback cases in
`FieldworkAmendment5WalkTest`; all scheduling tests use accepted status and
attempt answers.

### 43. Household identity and ID exhaustion

**Question:** What identifies a household when IDs are absent, unallocatable
or reused? Does a cascade revisit still have a null Visit.id? Does deliberately
revisiting an ID count toward the cascade's reused-ID warning?

**Assumption:** A household is a planned entity, not a distinct ID string.
No configured ID is required for visits; duplicate static IDs do not merge
households. A first cascade visit keeps Amendment 2's null Visit.id, while a
revisit carries its accepted first answer, following Amendment 5's explicit
"the visit's id() is the household's". Such a revisit does not newly receive
an ID or create an exhaustion count. For an unallocatable text ID the visits
remain null and the existing no-pool warning remains; tests do not prescribe
the text generator's answers across those revisits. IDs skipped by relevance,
rejected first IDs and repeated cascade ID questions remain unspecified.

**Tests:** household-based static pool/cycle tests, missing-ID/no-pool tests,
`waitingWarningComesAfterOverflowAndHouseholdIdExhaustionWarnings`, and the
cascade replay, first-receipt and reused-ID-count tests.

### 44. Final scheduling day and the waiting queue

**Question:** When scheduling rolls to another day, should a tentative new
household or revisit be kept, even if another household is now due? Are waits
measured by calendar dates or workday indices?

**Assumption:** Apply the explicit final-day rule: select the earliest latest
visit among that enumerator's households waiting from an earlier workday,
and only otherwise admit a new household. Re-evaluate after ordinary duration
or travel rollover. Workdays retain the original definition relative to
config.start, including across midnight. The oracle tracks waiting households
only from observed successful/failed visits, their attempt numbers and their
last submission positions. It never peeks at implementation state or predicts
a random draw. A terminal failure is not waiting.

**Tests:** `FieldworkAmendment5PlanTest.checkQueue`, quota/long-form/midnight
cases, `aMovePastClosingRechecksWaitingHouseholdsOnTheFinalScheduledDay`, and
`onlyATripStrictlyPastClosingMovesARevisitToTheNextDay` (where a later failure
must not displace the household with an older latest visit).

### 45. Trip charges and day/place transitions

**Question:** Is a first revisit of a new day charged for the previous day's
journey? Are trip charges added to, or substituted for, Amendment 4's located
move charge when both describe the same journey? Does a later revisit change
the place of the day established by its first interview?

**Assumption:** Leave these intersections open. Exact charge assertions are
for same-day revisit-to-revisit trips, using household coordinates and the
number-only ordinary gap measured in a run with coincident locations. They
do not combine an ordinary new-household village move with a revisit charge.
A trip pushed past closing follows "first interview ... next day" with its
0..60-minute opening draw; exactly closing remains today under the retained
When rule. Additional checks cover the explicitly stated first-revisit
village center and restoration of every revisited household's cascade place.
No rule for a subsequent revisit changing that day's place is inferred.

**Tests:** trip tests in `FieldworkAmendment5CascadeTest` and
`newHouseholdsUseTheFirstRevisitsPointAsThatDaysVillage`. The tests cover
distances guaranteed below/at the 3 km bound and guaranteed above it. They
do not force exactly 3000.000000 m: the API does not expose a setter for a
planned household point, and no displacement distribution is specified.
The closing boundary is tested at minus one second, exactly, and plus one
second by varying a relevant question's minimum duration. The delay is based
on public observations and does not prescribe any particular RNG sequence.

### 46. Independent randomness and statistical checks

**Question:** Which changes may affect the new random draws, and how should
outcome proportions be measured in a submission-limited plan?

**Assumption:** Household outcomes depend on seed and first submission number
apart from other draws, as stated. Failure choices depend on seed and the
submission number given the same offered set, not earlier unrelated answers
or attempt number. Tests compare full replays, fresh loads, locale/time-zone
changes, longer-plan prefixes and fixtures with extra unrelated questions.
Quota one isolates outcomes from differing interview durations. Different
seeds need change a sequence, not every individual visit.

For statistics, group by unique household IDs, excluding only an unfinished
last household when necessary. The stopping boundary can censor at most one
household with quota one. Rates are checked on completed households, not on
visits; successful revisit attempts have a uniform distribution over 2..max.
Fixed seeds and seven-binomial-standard-deviation tolerances (plus two) avoid
fragile exact frequencies. Tests exercise maxVisits 2, 5 and 10 and the
zero/unit/sum-one probability boundaries. Revisit location checks require
exact coordinate reuse, not merely a second nearby draw.

**Tests:** `FieldworkAmendment5RandomnessTest`, boundary outcome tests in
`FieldworkAmendment5PlanTest`, and the uniform failed-choice test in
`FieldworkAmendment5WalkTest`.

### 47. New warning counts and ordering

**Question:** What prose is required, which warning comes first when both
configured question names are absent, and are waits counted as households,
failed visits or remaining attempts?

**Assumption:** Require exact named fields and numeric tokens, not prose.
Both absent-name warnings follow pre-existing configuration warnings, without
requiring an order between those two. Missing availability disables failed
visits; missing visit number alone does not. Final waiting counts count
households with future planned attempts, including a just-failed first visit,
and exclude found households and terminal failures. One aggregate waiting
warning follows overflow, ID exhaustion and missing village-column warnings.
The missing-availability case with an existing visit-number question is not
assigned an extra number-answer oracle beyond attempt 1 in visits().

**Tests:** configuration and runtime warning cases in
`FieldworkAmendment5PlanTest`, `waitingWarningFollowsMissingVillageColumnWarnings`,
and replay/reset checks in `FieldworkAmendment5RandomnessTest`.

### Amendment 5 build verification

The requested `.\mvnw.cmd -o -q test-compile` was run and failed at
testCompile. The diagnostic `-e` run identifies
`java.nio.file.AccessDeniedException` for
`.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar`.
Logs are `.codex-runs/fieldwork-amendment5/test-compile.log` and
`test-compile-detail.log`. No dependency repository was copied, no drive
mapped, and no build configuration or production code was modified.

A supplementary offline compiler driver, adapted from the existing test
diagnostics, successfully compiled all ten required test/support sources
with `--release 17` against the existing compiled public APIs and cached
JUnit 5 dependencies. It reads class bytes, not production source. Log:
`.codex-runs/fieldwork-amendment5/memory-compile.log`. This is source compilation
evidence, not a successful Maven build. Runtime checks cannot exercise most
new expectations yet because the existing parser rejects the `visits` key.

The diagnostic JUnit run discovered **89 cases from 58 test methods**:
3 passed, 86 failed, none skipped or aborted, and no failed containers.
Of the failures, 83 reject the unimplemented `visits` configuration key;
the other three show that nonpositive attempts are not yet rejected.
Log: `.codex-runs/fieldwork-amendment5/junit.log`. These expected failures
do not validate assertions hidden behind the configuration error.
A separate fixture probe loaded both simple duration variants and three
cascade/delay variants successfully (`fixtures.log` in the same directory).

## Amendment 6 additions

New tests are in `FieldworkAmendment6ReasonsTest`,
`FieldworkAmendment6TerminationTest` and `FieldworkAmendment6RandomnessTest`,
with `FieldworkAmendment6Support` and an XML template under
`src/test/resources/ctosim/fieldwork-plan/amendment6/`. Existing test sources
and fixtures are unchanged. No production source or API bodies were read.
Configuration syntax comes from the explicitly referenced spec 04 Amendment 16;
its parser validation is outside this run's spec 13 scope.

### 48. A final fallback on a household planned to be found

**Question:** Does the all-final fallback for a revisited household terminate
that household, despite its planned successful visit?

**Assumption:** No. The termination rule explicitly belongs to the unreached
household bullet. A revisited household uses all eligible failure choices if
none is nonfinal and retains its later success, including its waiting warning
when the submission limit interrupts it. No new warning is required merely
because the fallback uses a final code.

**Tests:** `allFinalFallbackDoesNotCancelARevisitedHouseholdsPlannedSuccess`,
`allFinalFallbackDrawsUniformlyAmongEveryEligibleReason`,
`aRevisitedHouseholdStillWaitsAfterAnAllFinalFallbackAtThePlanBoundary`, and
`filteringUsesChoicesOfferedAtEachAttemptRatherThanAllChoicesInTheForm`.

### 49. Final at the maximum visit and the meaning of the value given

**Question:** Can the last allowed visit draw a final code, given the phrase
"it has fewer than maxVisits visits"? Does a rejected final answer, an
ordinary fallback that is final, an irrelevant availability question, or
conflicting repeated instances end a household?

**Assumption:** The draw among all eligible reasons applies on every failed
visit, including attempt maxVisits. A final before that boundary stops early;
a final at the boundary leaves no further visit or wait, just as an ordinary
terminal failure does. No rule is inferred for rejected final injections,
final ordinary fallbacks, skipped availability or repeated conflicting
availability instances. Tests of final termination use one answered question
with an accepted final value. The no-eligible-choice test uses a nonfinal
ordinary fallback and checks only the retained Amendment 5 behavior.

**Tests:** `finalOnTheLastAllowedAttemptStillLeavesNoWaitingHousehold`,
`aFinalFailureOnARevisitRemovesTheHouseholdImmediately`,
`noEligibleFailureChoiceKeepsTheExistingWarningAndOrdinaryAnswerFallback`;
no tests impose the unresolved rejection/repeat behavior.

### 50. Offered choices, code comparisons and exclusions

**Question:** Is a nonfinal value that exists in the form but is not offered
now eligible? Can a final designation restore a special value? Are codes
normalised, or must the configured final list intersect the form's choices?

**Assumption:** Intersect exact configured strings with the currently offered
choices. Exclude available and all four special-code families before applying
the final restriction or its fallback. Codes retain case, leading zeros and
Unicode, consistent with the configuration's code contract. Unoffered final
codes neither become answers nor terminate a household. The itemset fixture
offers absent only on attempt 1 and moved only on attempt 2; this makes
answer-time filtering observable without reading implementation state.

**Tests:** the special-code, exact-string and dynamic-offer tests in
`FieldworkAmendment6ReasonsTest`, and
`anUnofferedFinalReasonDoesNotShortenUnreachedHouseholds`.

### 51. Terminations, household identity and waiting counts

**Question:** How should early termination affect other queued households,
ID allocation and the warning at a truncated plan boundary?

**Assumption:** The unchanged Amendment 5 queue rule applies after removing
the terminated household. Waiting counts exclude final unreached households
immediately, including a final failure on the last submission. New households
fill freed slots and advance household-based ID allocation. Most fixtures
use a unique integer ID pool so household histories are observable; the
two-value exhaustion case deliberately reuses IDs without merging households.
Warnings are checked for counts and field names, not exact prose.

**Tests:** `checkUnreachedQueue` derives each eligible revisit from observed
enumerator, workday, prior submission position, attempt and accepted reason.
Its callers cover one/multiple enumerators and one/multiple interviews per
day. Boundary warning tests and
`earlyFinalTerminationAllocatesIdsAndCountsExhaustionForEachNewHousehold`
check the resulting counts and allocation.

### 52. Uniformity and unchanged random contracts

**Question:** Does "as in Amendment 5" retain uniform draws and their seeded
independence, and how can distributions be tested without selecting a biased
subset of households?

**Assumption:** Retain those contracts. For revisited households with maxVisits
2 and quota 1, each pair of submissions contains exactly one failed draw and
one success, yielding 600 failure draws in 1,200 submissions. For unreached
households, all 1,200 submissions are failures: include every draw, even those
that terminate a household. Use the existing seven-binomial-standard-deviation
plus two tolerance with a fixed seed; do not impose an RNG sequence. Outcomes
remain independent of the failed-reason draw. Quota-one comparisons isolate
schedules from the duration of an extra unrelated question. Different seeds
must be capable of changing a sequence, not every individual answer.

**Tests:** uniformity tests in the reasons and termination classes; replay,
fresh load, prefix, outcome independence, unrelated-answer independence,
different-seed and locale/time-zone tests in the randomness class. Omitted
versus empty final settings, first-visit successes and standalone walks are
compared with complete submission/visit observations where unchanged behavior
is explicitly required.

### Amendment 6 build verification

The requested `.\mvnw.cmd -o -q test-compile` reached testCompile but failed
because the compiler could not access
`.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar`. A diagnostic `-e`
retry confirms `java.nio.file.AccessDeniedException`. Logs are in
`.codex-runs/fieldwork-amendment6/test-compile.log` and
`test-compile-detail.log`. No dependencies were installed or copied, no drives
were mapped, and no production or build configuration files were changed.

The existing offline diagnostic compiler was adapted under
`.codex-runs/fieldwork-amendment6/`. It successfully compiled all seven required
test/support sources with `--release 17` against existing compiled public APIs
and cached JUnit 5 dependencies, without reading production source.
Log: `memory-compile.log`. This verifies source compilation but is not a
successful Maven build.

The supplementary JUnit run discovered **42 cases from 30 test methods**:
**26 passed and 16 failed**, with no skipped or aborted tests, failed
containers or fixture-loading failures. All failures are assertion failures
consistent with Amendment 6 being absent: final reasons appear for households
later found despite an offered nonfinal alternative, or final failures still
queue revisits, affecting IDs and waiting counts. Both static and
attempt-filtered itemset fixtures ran. Log: `junit.log` in the same directory.
No assertions were weakened to match the existing implementation.

## Amendment 7 additions

This run adds `FieldworkAmendment7ReplayTest`, `FieldworkAmendment7ScopeTest`,
`FieldworkAmendment7FallbackTest`, `FieldworkAmendment7ProtectionTest`,
`FieldworkAmendment7RandomnessTest`, `FieldworkAmendment7CascadeTest`, one new
support class, and a form template under
`src/test/resources/ctosim/fieldwork-plan/amendment7/`. Existing tests and
fixtures are unchanged. Expectations come from Amendment 7 and the public
contracts it incorporates. No production sources or implementation bodies
were inspected, and no production/build configuration was changed.

### 53. Which questions belong to the first-visit prefix?

**Question:** Is the boundary the first availability element in instance
order, the first availability control encountered, or the first one actually
answered? What happens when availability is never answered on the first visit?

**Assumption:** Follow the explicit walk-order and "first answered" language.
An irrelevant availability question does not end the prefix; a second answered
availability question does not extend it. Questions inside ordinary groups
qualify, but anything inside a repeat remains excluded even inside an ordinary
group nested in that repeat. No behavior is imposed when the first visit
never answers availability, nor for defaults, actions, read-only controls or
calculated values that the walker keeps without answering. Fixtures use
writable initially empty questions, except constant fixture metadata and
read-only calculations used to observe the effect of replay.

**Tests:** boundary, repeat, nested-group, skipped-availability and
second-availability cases in `FieldworkAmendment7ScopeTest`; nested groups and
downstream calculations/relevance in `FieldworkAmendment7ReplayTest`.

### 54. Blank, skipped and temporarily irrelevant answers

**Question:** Does an unanswered first-visit question count as a recorded
blank? Can a later revisit replace the original snapshot? Must a recorded
blank satisfy a newly required constraint?

**Assumption:** A question handled with a missing answer is a recorded blank,
as Amendment 7 explicitly requires. A question skipped by relevance was not
answered and has no recorded answer. A question first asked on attempt 2 is
still answered normally on attempt 3; the snapshot always belongs to attempt
1. Relevance on the revisit still decides whether a question is answered.
Skipping a question on attempt 2 does not erase its first answer for attempt
3. Tests of blank replay use optional questions without constraints; the
intersection of a stored blank with newly required/constraint behavior is
left open.

**Tests:** the two missing-rate tests in `FieldworkAmendment7ReplayTest`;
`questionsAskedOnlyOnRevisitsUseTheirCurrentOverride`,
`replayDoesNotForceAQuestionThatIsIrrelevantOnTheRevisit`, and
`aQuestionSkippedOnOneRevisitStillRecoversTheFirstAnswerOnALaterRevisit`.

### 55. Identity of a question and of a household

**Question:** Do same-named questions in different nonrepeat groups share
one answer? Do distinct households that receive a reused survey ID share a
snapshot? Is a configured ID required for replay?

**Assumption:** "The answer recorded for it" refers to each actual question,
not a map keyed only by its last path component. Household identity follows
the Amendment 5 clarification: households are planned entities, not ID
strings. A fresh household sharing an exhausted ID gets its own first-visit
answers, and a household without a configured ID still retains identification.
No new API or private state is assumed. Unique IDs identify households in
interleaving tests; a fixed quota and maximum of two visits make the reused-ID
test's three separate household pairs unambiguous.

**Tests:** `sameNamedQuestionsInSeparateGroupsRetainTheirOwnFirstAnswers`,
`replayUsesEachHouseholdsFirstVisitAcrossInterleavedEnumerators`,
`reusedSurveyIdsDoNotMakeNewHouseholdsInheritOldIdentification`, and
`identificationIsRetainedWhenNoSurveyIdIsConfigured`.

### 56. Rejection, fallback and the stored first answer

**Question:** What changes when a first-visit answer fails a revisit's current
constraint or is no longer an offered choice? Are warning text, retry count
and random-stream consumption prescribed?

**Assumption:** Both are engine rejections under the amendment. The ordinary
fallback answers using the revisit's configuration and current choices, but
does not overwrite the first-visit snapshot. The warning belongs to that
submission and names the field and the original attempted answer. Exact
wording, warning counts, retries and random-stream positions are not asserted.
Fixtures use deterministic accepted fallback values or a singleton current
choice list. Conversion errors from changing a question's static data type
are not fabricated; removed offered choices exercise conversion rejection
through an actual form.

**Tests:** `FieldworkAmendment7FallbackTest`, including a third visit that can
accept the original answer again after attempt 2 rejected it, and a second
identification question that must still be replayed after another rejects.

### 57. What is protected from faults and outliers?

**Question:** Is the stored answer the actual accepted first-visit answer,
including an injected code/outlier, or its hypothetical clean value? Can an
outlier target suppress an otherwise due revisit? Does replay suppress fault
records for unrelated questions or time/version problems?

**Assumption:** Store the actual recorded first answer. On a revisit that
answer is unchanged and receives no new answer-key record, even if its first
visit had a fault record. Questions after availability remain eligible for
faults/outliers. As in spec 14's ordinary-visit rule, an outlier changes an
answer, not household outcome or revisit eligibility; a rate-one outlier
fixture must still contain the revisits required by spec 13. These tests
check the `problems()` records for the copied field, not unrelated records
such as duration or form-version records. The interaction with consent's
own injected answers (`fakeRefusal`), a fallback after replay rejection, and
injected duplicates is left open here.

**Tests:** `FieldworkAmendment7ProtectionTest` covers `dontKnow`, `refuse`,
`other`, `skipModules`, and outliers, including the case where only a copied
numeric question would otherwise be an outlier candidate. Fixed seeds and
many households expose protection without prescribing a random sequence;
positive-control assertions require actual fault opportunities/records.
The current outlier runs fail those controls (no revisits), so they do not
yet exercise all downstream protection assertions. This is recorded rather
than silently accepting a vacuous protection test.

### 58. Ordinary answers and determinism without prescribing RNG internals

**Question:** Must excluded or later questions have exactly the same random
values as a standalone walk even when earlier replay changed the form's
answers or random consumption? What textual representation must date/time
and media answers have?

**Assumption:** Do not impose that stronger random-stream equivalence. The
excluded-type tests use changing fixed overrides and compare each excluded
answer to a standalone walk of the same visit, allowing engine serialization
and normalization. Deterministic expressions distinguish current answers from
replay in after-boundary and repeat tests. Full submission equality is used
only for explicit unchanged behavior (no visit configuration, first visits),
identical replay/fresh-load runs, locale/time-zone changes and longer-plan
prefixes under the retained randomness contract. No new probability
distribution is introduced by Amendment 7, so no new rate test is inferred.

**Tests:** all ten excluded temporal/location/media cases and standalone/no-
visits/first-visit cases in `FieldworkAmendment7ScopeTest`;
`FieldworkAmendment7RandomnessTest`. Static IDs and search cascades after
availability remain governed by Amendment 5, checked in
`staticSurveyIdAfterAvailabilityStillUsesTheHouseholdsId` and
`FieldworkAmendment7CascadeTest`.

### Amendment 7 build verification

The requested `./mvnw.cmd -o -q test-compile` was run after the test additions
and exited 1 at testCompile because Maven's compiler could not access the
cached `.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar`. Logs are
`.codex-runs/fieldwork-amendment7/test-compile.log` and
`test-compile-detail.log` (the diagnostic `-e` retry). No repository was
copied, dependency installed, drive mapped, or build configuration changed.

As supplementary source verification, the existing offline diagnostic
compiler was adapted under `.codex-runs/fieldwork-amendment7/`. All twelve
required test/support sources compiled successfully with `--release 17`
against existing compiled public APIs and cached JUnit 5 dependencies.
It reads binary class files, not production sources. Log:
`memory-compile.log`. This is compilation evidence, not a successful Maven
build.

The supplementary JUnit run discovered **64 cases**: **23 passed and 41
failed**, with no skipped/aborted cases, failed containers or fixture-loading
errors. All failures are assertions: primarily missing replay or rejection
warnings, fault changes/records on identification, and the outlier/revisit
preconditions described above. Assertions after these failures remain
unexercised. Log: `.codex-runs/fieldwork-amendment7/junit.log`. No expectations
were weakened to agree with the current implementation, and no commit was
made.

### Dispute 5 adjudication: correction to point 57 and verification (2026-11-08)

The Clarification of Amendment 7 supersedes point 57's assumption that a
rate-one outlier run must retain revisits. Spec 14 Amendment 10 makes every
target a found first visit, and at rate 1 all submissions are targets. An
outlier can reach a revisit only by relocation from a target with no eligible
question; the receiving submission retains its own outcome (J3).

The two disputed outlier tests in `FieldworkAmendment7ProtectionTest` now use
rate 0.5 and constraints that reject first-visit outliers but allow their
values at revisits. One exposes a post-availability candidate only at revisits
and requires actual relocated outliers there; the other exposes only replayed
identification and requires no records. Both retain nonvacuous replay equality
and protection checks. No unresolved assumption is introduced. Decisions are
recorded in `13-fieldwork-plan.disputes.md`, Adjudication of Dispute 5.

The required `.\mvnw.cmd -o -q test` failed at `testCompile`; a diagnostic
`-e test-compile` run exited 1 with `java.nio.file.AccessDeniedException` for
`.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar`. Supplementary offline
compilation of all twelve Amendment 7 test/support sources succeeded against
existing compiled APIs with `--release 17`, and all 64 Amendment 7 JUnit cases
passed, with none skipped or aborted and no failed containers. Logs are under
`.codex-runs/fieldwork-dispute5/`: `maven-test.log`, `maven-detail.log`,
`memory-compile.log` and `junit.log`. This does not establish a successful full
Maven build. No production sources or build configuration were read or changed.

## Amendment 8 — answers corrected after the interview

The class names below all have the prefix `FieldworkAmendment8`.

### 59. Eligible answers and replacement values

**Question.** Do defaults count as answers, and are explicit values subject
to the exclusions for generated replacements? How long should the walker
search for a different answer?

**Assumption.** A relevant editable question holding a default at first
finalisation qualifies. An explicit accepted value can replace an override
or be a special code. The three code lists in “Without one” apply to
generated replacements. The tests use small pools with obvious alternatives
or none. They prescribe neither a retry count nor an alternative distribution.
They do not decide how to compare different spellings of the same typed
value, or how to treat a special code inside a generated multi-selection.

**Tests.** `AnswerTest`, especially the special-code, filtered choice,
two-value pool and no-alternative cases.

### 60. Eligibility snapshot and interactions

**Question.** Can a correction make a previously skipped question eligible
for another correction in the same session? What happens to conflicting
edits, existing repeat rows and answers subject to new rules?

**Assumption.** Eligibility is fixed at first finalisation. Newly relevant
questions get ordinary answers even if named for correction. Existing
valid answers and blanks survive changes in the effective override. Growing
a counted repeat preserves its old rows. Tests avoid conflicting edits,
shrinking repeats, and ambiguous names shared by distinct questions. Where
repeat instances are blank, only filled instances participate. No instance
means no correction.

**Tests.** `LogicTest`, especially the route fixture and counted repeats.

### 61. No change and warnings

**Question.** Which diagnostics accompany skipped or unsuccessful edits,
and what should be counted as answered after a successful edit?

**Assumption.** An equal value, an unfilled question, or a draw that is
not due has no effect. Rejection and failure to find an alternative leave
the original submission intact except for submission warnings. Ignored
fields produce configuration warnings in list order, following earlier
configuration warnings. Tests check the required names, values and counts,
without prescribing wording or the order of submission warnings. They do
not prescribe `answered()` for reopened forms.

**Tests.** `AnswerTest`, `ScopeTest` and the no-answered-instance cases
in `LogicTest`.

### 62. Session cost and observable times

**Question.** What is the usual time for a changed answer? Are delays or
opening overhead uniform? How is the last interview classified when the
two delay ranges meet?

**Assumption.** The ordinary 5–60 second advance and bind minimum apply
once per answer given, including new and replacement answers. Opening
overhead is charged once. The tests recover the opening instant by
subtracting the increase in screen duration from the second end. They
check ranges only for delays and overhead. Only non-last interviews with
enough room for every immediate edit contribute to the 50/50 check. A
five-minute wait on the last interview fits either rule. Forced deferral
uses edits longer than any possible inter-interview gap. No equality at
the next interview's start or scheduling conflict between two kinds of
reopening is required.

**Tests.** `TimingTest` and `LogicTest.editingTimeIncludesEachReplacementAndNewAnswerButNoUntouchedQuestion`.

### 63. Calendar boundary and counting failures

**Question.** Should another moment be tried when the selected moment
would run past midnight? Is the warning count per field or per form?

**Assumption.** Tests use dates where every moment fits or even the
earliest possible finish is too late. No retry policy is assumed. Two
edits that cannot fit on the same form count once. Calendar dates are
those of the simulated local clock, including a first session that crosses
New Year's midnight.

**Tests.** The calendar-date and impossible-reopening cases in `TimingTest`.

### 64. Problem carriers, faults and household history

**Question.** Do reservations, duplicate originals and faulty enumerators
prevent corrections? Which duration goes into the key?

**Assumption.** Actual table problems exclude a submission, including
outliers and left-open forms. A reservation that fell back to an ordinary
interview does not. The extra original exclusion applies to resent copies
only. Faulty enumerators remain eligible. Both duration columns include
the second session for an exact `duration()` field. The tests do not
require identical random draws for the clean duration or decide what to
write without a duration field. A revisit can be corrected independently
but replays the pre-edit identification.

**Tests.** `ProblemTest` and the two visit cases in `ScopeTest`.

### 65. Randomness and plan comparisons

**Question.** Which draws must remain identical under configuration
changes, and what statistical precision should be required?

**Assumption.** With eligibility held constant, only the due decisions
are compared across changes of form, plan size, enumerators, quota and
correction order. Field names and seeds must be able to change those
decisions. No particular random stream is required. Fixed-seed rate,
repeat and timing checks use six binomial standard deviations. The
unchanged-plan oracle uses the same form and settings with the corrections
key omitted. It compares complete submissions only when unedited or
reproducing the same run.

**Tests.** `RandomnessTest`, the uniform repeat case in `LogicTest`, and
the feasible-moments case in `TimingTest`.

### Amendment 8 build verification

The requested `.\mvnw.cmd -o -q test-compile` exited 1 during test
compilation. The diagnostic run reported `java.nio.file.AccessDeniedException`
while the JDK resolved the cached `slf4j-nop-1.7.33.jar` path. The request
to retry outside the sandbox failed at the approval step. Resolving the
existing repository path and trying a forked compiler also failed. No
repository was copied, drive mapped, dependency installed or project
configuration changed.

As a separate check, the JDK compiler with `--release 17` compiled all
seven new sources with their existing test helpers against the compiled
project classes and cached dependencies, using an in-memory file manager.
JUnit discovered and ran all 57 cases. All 57 stopped during configuration
parsing because the current parser does not recognise `corrections`.
Separate fixture probes with the setting omitted exercised the baseline
forms, including the five-minute overlap precondition. The new correction
behaviour remains unverified. Logs are under `.codex-runs/a8/`, including
`test-compile.log`, `initial.log` and `junit.log`.

### Amendment 9

66. Does “Amendment 8 lets correct” require an existing answer somewhere? I count a due interview with no rows or only blank answers as a miss for a filtered correction, provided the submission is eligible under the problem and duplicate exclusions. An existing qualifying answer equal to the replacement or rejected on edit is not a miss. The blank-position cases in `FieldworkAmendment9InstanceTest` and the roster, equality and rejection cases in `FieldworkAmendment9ReportTest` depend on this.

67. How should repeated unknown references in one condition be reported? I apply spec 07’s one configuration warning per distinct unknown name in natural order, plus a submission warning naming the target and original expression when evaluation fails. `unknownReferencesAreReportedBeforeWalkingAndFailClosedAtEvaluation` depends on this.

68. Does “same draws” also apply when a preceding filtered correction has no match? I assume that inserting such a correction preserves the unfiltered correction’s choice of row, replacement and reopening times. `anUnmatchedRuleLeavesAnUnfilteredCorrectionsDrawsAndTimingIntact` compares the two runs.
