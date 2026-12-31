# Disputes — spec 07 (FormWalker)

## Dispute 1: retry-budget test now satisfied by constraint hints

**Test:** `FormWalkerDistributionTest.retriesUseFreshDrawsAndApproximateTheFiftyAttemptBudget`.

**Failure since spec 09 was implemented:**
`Exhausted retry budget ==> expected: <192.36...> but was: <0.0>`.

**Argument:** the test measures how often 50 proposals drawn from 1–20 all
fail the constraint `. = 1`. Spec 09 (which amends spec 07: "Using hints
in the walker") makes the walker derive hints from the constraint, and an
equality term gives both bounds, so the generator proposes 1 directly and
the budget is never exhausted. The test's premise ("each proposal
succeeds with p=1/20") no longer holds for this constraint. Spec 09's
"Amendment 1: effect on spec 07's retry behaviour" records this and names
constraint shapes that give no hints.

**Requested change:** keep the test and its statistics, but use a
constraint that is equivalent for validation and gives no hint under
spec 09, for example `. = 1 or . = 1` or `not(. != 1)`, so that each
proposal still succeeds with probability 1/20.

## Adjudication

### Dispute 1: accepted; update the constraint, retain the statistical test

Spec 07, Questions rule 6, requires fresh proposals up to 50 attempts in
total. Spec 09 explicitly amends the walker to pass constraint hints to
the generator while keeping that retry rule unchanged. Under spec 09's
"Deriving hints", `. = 1` supplies both inclusive bounds; its generator
rules therefore narrow the configured integer range 1..20 to the singleton
1. The old fixture's assumed per-proposal success probability of 1/20 is
no longer valid. This is a test-fixture error under the amended contract,
not evidence that the retry budget is wrong.

Changed the fixture to `. = 1 or . = 1`. It still accepts exactly 1, but
disjunctions explicitly provide no hints under spec 09, as also confirmed
by its Amendment 1. This restores proposals from 1..20 and the exhaustion
probability `(19/20)^50`. Retained the fixed seed, 2,500 submissions,
seven-sigma tolerance, and all answer, warning, and clock assertions.
The test remains an approximate statistical check, not proof of the exact
49/50/51 boundary. No implementation source was read or changed.

Validation: the prescribed `mvnw.cmd -o -q test` could not start because
the wrapper attempted an unavailable download. Cached Maven reached
`testCompile` but failed on `commons-io-2.5.jar`. The existing compilation
probe compiled all seven FormWalker test source files successfully, and
the existing JUnit probe ran all 128 FormWalker tests: 128 successful,
none skipped, none failed, including the amended retry test. The run log
is `.codex-runs/form-walker-dispute-junit.log`. These probe results do not
constitute a successful Maven build; the build limitation is also recorded
in `07-form-walker.questions.md`.

## Dispute 2: device ids are now 16 hexadecimal characters (Amendment 2)

Amendment 2 replaces the device id format of Amendment 1: a `deviceid` is
now "a string of 16 lowercase hexadecimal characters (`0-9a-f`) ...
instead of 15 decimal digits". Three tests written for Amendment 1 still
require `[0-9]{15}`:

- `FormWalkerAmendmentCoverageTest.coverageUsesDefaultEnumeratorIdentityAndUtcTimestamp`
  (line 52);
- `FormWalkerAmendmentEnumeratorTest.aSingleEnumeratorHasTheSameFifteenDigitDeviceForEverySubmission`
  (line 37);
- `FormWalkerAmendmentEnumeratorTest.defaultEnumeratorsAreUniformAndHaveStableDistinctDeviceIds`
  (line 55).

Requested change: expect `[0-9a-f]{16}` in these assertions (and rename
the "FifteenDigit" test); keep everything else they check.

## Adjudication of the current disputes

### Dispute 1: retain the previously corrected retry-budget test

The current test already uses `. = 1 or . = 1`. Spec 09's "Using hints
in the walker" amends spec 07, and its Amendment 1 explicitly identifies
this disjunction as a constraint that gives no hints. It accepts only 1
while preserving proposals from the configured integer range 1..20.
Spec 07's 50-attempt rule therefore still supports the test's exhaustion
probability `(19/20)^50`. Keep the current test unchanged; the earlier
adjudication remains valid.

### Dispute 2: accepted; update all three device-id assertions

Spec 07, Amendment 2, "Device ids", explicitly requires 16 lowercase
hexadecimal characters instead of 15 decimal digits. This supersedes
the earlier format in Amendment 1, including its coverage-form acceptance
check. The three disputed `[0-9]{15}` assertions are therefore wrong.

Changed them to `[0-9a-f]{16}` in
`coverageUsesDefaultEnumeratorIdentityAndUtcTimestamp`,
`defaultEnumeratorsAreUniformAndHaveStableDistinctDeviceIds`, and the
single-enumerator test. Renamed the latter to
`aSingleEnumeratorHasTheSameSixteenCharacterLowercaseHexDeviceForEverySubmission`.
Java's `String.matches` checks the entire value, so these assertions
enforce the required length, character set, and lowercase spelling.
All remaining checks are retained: stable per-enumerator identity,
distinct ids within a configuration, uniform enumerator assignment,
username formatting, and the UTC timestamp are unchanged by Amendment 2.
No implementation source was read or modified.

Validation for this adjudication: `mvnw.cmd -o -q test` reached
`testCompile` but failed on the cached `commons-io-2.5.jar`. The existing
compilation probe successfully compiled all 18 FormWalker test/support
sources against the project class files. A JUnit harness then ran
`FormWalkerAmendmentCoverageTest`, `FormWalkerAmendmentEnumeratorTest`,
and `FormWalkerDistributionTest`: all 36 cases passed, with none skipped
or aborted. Logs are `.codex-runs/walker-dispute2-compile.log` and
`.codex-runs/walker-dispute2-junit.log`. This verifies compilation and the
disputed test classes, but does not constitute a successful Maven suite run.

## Dispute 3: a `calculate_here` of `now()` stores the date only (Amendment 4)

Amendment 4 (from spec 03 Amendment 4) makes a `calculate_here` whose
result is a date-time store the date only. Two tests read a timestamp
from such a field:

1. `FormWalkerAmendmentCalculateHereTest.calculationRunsAtItsBodyPositionUsingTheCurrentClock`
   parses `at_here` (`now()`) as an offset date-time equal to the start
   plus the elapsed seconds.
2. `FormWalkerAmendmentTimeZoneTest.storedTimestampsAndGeneratedAnswersUseConfiguredOffset`
   parses `last_now` (`now()`) as an offset date-time equal to `end()`.

Requested: calculate those fields as
`format-date-time(now(), '%Y-%m-%dT%H:%M:%S')` (the time SurveyCTO's
documentation records this way) and compare the local date-time, or
assert the date-only value; keep the other fields of these tests
(`start`, `end`, `datetime` and `time` answers, `duration()`), which are
unchanged.

## Adjudication including Amendment 4

### Dispute 1: keep the corrected retry-budget test

The current fixture uses `. = 1 or . = 1`, which accepts exactly 1 and
provides no hints under spec 09's "Deriving hints" and Amendment 1.
Spec 07 still requires up to 50 fresh attempts. The configured range
1..20 therefore supports the existing exhaustion probability `(19/20)^50`.
Keep the fixture, statistics, and assertions unchanged.

### Dispute 2: keep the corrected device-id assertions

All three current assertions require `[0-9a-f]{16}`, and the
single-enumerator test has already been renamed accordingly. This is
exactly the format required by spec 07, Amendment 2, which supersedes
Amendment 1's 15-digit format. Keep those tests unchanged.

### Dispute 3, point 1: accepted; preserve the body-position timing check

Amendment 4 explicitly supersedes timestamp expectations for a
`calculate_here` whose result is a date-time. The old `at_here` fixture
used `now()` directly, so parsing it as an offset date-time was wrong.
Change its expression to `format-date-time(now(), '%Y-%m-%dT%H:%M:%S')`
and its bind type to `string`, and parse the resulting text as a
`LocalDateTime`. This follows Amendment 4's documented way to preserve
time as text and retains the assertion that the calculation runs at
`start()` plus the preceding question's elapsed seconds. Keep the
`duration()` checks, subsequent clock advance, and answered count.

### Dispute 3, point 2: accepted; assert dates for raw calculations

Keep `last_now` as a direct `now()` calculation and assert its exact
`YYYY-MM-DD` value equals `end()`'s local date. The same shared fixture
contains `opened`, calculated as `once(now())`; Amendment 4 applies to
every date/date-time calculation, so assert that field equals `start()`'s
local date as well. Neither calculated field should have an offset.

Apply this correction to both tests using that fixture's timestamp
assertions: `storedTimestampsAndGeneratedAnswersUseConfiguredOffset`
and `regionOffsetsFollowTheSimulatedDate`. Retain their configured-zone
and seasonal-offset checks for `started` and `finished`, as well as the
generated `datetime_answer` and `time_answer` offset checks and exact
start/end timestamp comparisons. These timestamps are explicitly
unchanged by Amendment 4. No production source was read or modified.

Validation: `mvnw.cmd -o -q test` reached `testCompile` but failed on
the cached `commons-io-2.5.jar`; this limitation is recorded in the
questions file. The existing offline compilation probe successfully
compiled all 23 FormWalker test/support sources. A JUnit harness ran
the five disputed test classes: 73 cases started, 62 passed, 11 failed,
none skipped or aborted, and no container failures. The body-position
test with formatted text passed, as did the retained retry and device-id
tests. All 11 failures are in the two time-zone parameterized tests at
the `opened` date-only assertion: the current XML contains a midnight
timestamp with an offset instead of `YYYY-MM-DD`. Those cases stop
before the `last_now` assertion. Retain the date-only expectations:
spec 03, Amendment 4's clarification explicitly says date storage
applies whatever the field's declared type, including this fixture's
`dateTime` binds. Compilation succeeded, but the targeted tests and the
Maven suite are not green. Logs are
`.codex-runs/walker-dispute3-maven-test.log`,
`.codex-runs/walker-dispute3-compile.log`, and
`.codex-runs/walker-dispute3-junit.log`.

## Dispute 4: retry-budget tests and the Amendment 5 oracle after spec 09 Amendment 2

1. `FormWalkerDistributionTest.retriesUseFreshDrawsAndApproximateTheFiftyAttemptBudget`
   (constraint `. = 1 or . = 1`) and
   `FormWalkerAmendment5FinalCheckTest.retriesUseFreshDrawsAndApproximatelyFiftyAttemptsBeforeClearing`
   (constraint `/data/gate = 0 or . = 'good'`) measure how often 50
   rejected draws exhaust. Spec 09 Amendment 2 derives hints from
   disjunctions and gives both constraints a candidate (`1`, `good`) that
   the walker tries after the 50 attempts, so they never exhaust.
   Requested: use constraints that give neither hints nor candidates,
   where `.` sits inside another expression: `. * 2 = 2` for the integer
   case, `concat(., '') = 'good'` (with the gate) for the select case.
2. `FormWalkerAmendment5AcceptanceTest.everyPopulatedQuestionInEveryPublishedSubmissionSatisfiesItsFinalConstraint`
   reports `/data/consented_grp[1]/f_hr_rpt[2]/f_hr_age_r[1] = 6 violates
   if(index() = 1, . >= 18, if(index() = 2, . >= 3 and . <=6, ...))`.
   For the second instance `index()` is 2 (spec 03), so the constraint is
   `. >= 3 and . <= 6`, which 6 satisfies; the engine accepted the value.
   The oracle's frozen form copies no repeat declaration, so the SurveyCTO
   `index()` (the position of the enclosing repeat instance) finds no
   repeat and returns 1 for every node. Requested: declare the form's
   repeats in the frozen form (templates and repeat controls) so that
   `index()` gives each instance's position, or evaluate constraints in
   the walked session itself.

## Adjudication after spec 09 Amendment 2

### Dispute 1: retain the budget check, supersede its disjunction fixture

The earlier adjudication was correct under spec 09 Amendment 1. Its
premise that disjunctions give no hints is explicitly superseded by
Amendment 2's whole-constraint alternatives and candidate rules. The
50-proposal budget remains, followed by candidate attempts when any
exist. Apply the fixture correction in Dispute 4 below; retain the
statistical check and its answer, warning, and clock assertions.

### Dispute 2: keep the corrected device-id tests

The current three assertions use `[0-9a-f]{16}`, and the renamed
single-enumerator test describes that format. These agree with spec 07
Amendment 2. Keep the format, stable identity, distinctness, enumerator
distribution, and timestamp assertions unchanged.

### Dispute 3: keep both previously corrected calculation tests

The body-position test now stores `format-date-time(now(), ...)` as text
and compares a local date-time. The time-zone tests assert date-only
values for raw `now()` and `once(now())` calculations, while retaining
offset assertions for preloaded timestamps and generated answers. These
are the distinctions required by spec 07 Amendment 4; no further change
is warranted.

### Dispute 4, point 1: accepted; use constraints without hints or candidates

Spec 09 Amendment 2 explicitly amends both navigation retries and the
Amendment 5 final check: after 50 rejected proposals, the walker tries
the constraint's candidates before clearing. It also derives alternatives
from disjunctions. Thus `. = 1 or . = 1` supplies singleton numeric hints
and candidate `1`; `/data/gate = 0 or . = 'good'` supplies candidate
`good`. Expecting the original exhaustion frequencies is now incorrect.

Change the navigation constraint to `. * 2 = 2` and the final-check
constraint to `/data/gate = 0 or concat(., '') = 'good'`. These validate
the same generated values but match none of the specified hint or
candidate shapes: `.` is inside arithmetic or a function, not a direct
equality operand. Keep the fixed seeds, sample sizes, generous binomial
tolerances, and all other assertions. The exhaustion probabilities remain
`(19/20)^50` and `0.98^51` respectively; the latter includes the original
navigation draw followed by 50 final-repair draws. These statistical tests
do not distinguish the exact 49/50/51 boundary.

### Dispute 4, point 2: accepted; preserve repeat identity in the oracle

Spec 07 Amendment 5 requires evaluating constraints in each relevant
repeat instance on the final instance. Spec 03's `index()` is the
1-based position of the innermost enclosing repeat, including through
ordinary groups. A frozen form with no repeat declarations instead gives
the expression an outside-repeat context. For the reported second row,
`6` satisfies the specified 3..6 branch; the oracle's first-row branch
is an invalid expectation. Keep the published-form acceptance assertion
and correct its evaluation context.

The oracle now copies the repeat hierarchy as structural controls and
adds blank templates from the source form. It does not copy `jr:count`,
calculations, actions, relevance, or preloads, and does not navigate or
answer the snapshot. Submitted values and actual repeat instances remain
the basis for evaluation; templates are excluded from inspection. A repeat
absent from the snapshot and its available templates is not recreated.

Added focused oracle checks that accept a valid second-row age and reject
a value allowed only in the first row; verify innermost indices across
nested repeats and separate parents; and ensure source repeat counts do
not change snapshot counts. Existing checks for invalid cross-field
values and suppressed recalculation remain. Updated questions 42 and 43
to record these corrections. No production source was read or modified.

## Dispute 5: tests that expect a blank answer for a satisfiable constraint (Amendment 6)

Amendment 6 makes the walker search before leaving a question blank:
a question stays blank only when no value of the search levels (spec 05,
Amendment 2) satisfies its constraint. Three tests expect a blank answer
for a constraint that such a value satisfies:

1. `FormWalkerDistributionTest.retriesUseFreshDrawsAndApproximateTheFiftyAttemptBudget`:
   `. * 2 = 2` is satisfied by 1, an integer of the drawing range, so no
   submission is blank. The 50-attempt budget is no longer observable
   through blank answers (attempts do not move the clock either).
   Requested: assert that every submission answers 1 without warnings,
   or remove the statistical exhaustion check.
2. `FormWalkerAmendment5FinalCheckTest.retriesUseFreshDrawsAndApproximatelyFiftyAttemptsBeforeClearing`:
   `concat(., '') = 'good'` is satisfied by the offered choice `good`,
   which level 1 of a select_one lists. Requested: as in point 1.
3. `FormWalkerAmendment5FinalCheckTest.anUnrepairableGeneratedAnswerIsClearedWithoutChangingAnswered`:
   the late constraint `. <= 5` is satisfied by 0 to 5; the final check
   repairs the fixed answer 9 (Clarification 45: the search applies also
   to a fixed value). Requested: make the late constraint unsatisfiable
   (for example `. <= 5 and . > 5`) so that the answer is cleared.

## Adjudication after Amendment 6

### Dispute 1: superseded by Amendment 6's search

The 50-attempt rule still applies, but exhausted random proposals no longer
imply a blank answer. The current arithmetic constraint has a searchable
answer, so retain the fixture and replace its exhaustion expectation as
described in Dispute 5, point 1. Neither the original equality nor the
later disjunction restores a valid statistical test of the retry budget.

### Dispute 2: keep the corrected device-id tests

All three disputed assertions already require `[0-9a-f]{16}`, and the
single-enumerator test has the corresponding name. These match Amendment
2. Keep their identity, distribution, username and timestamp checks.

### Dispute 3, points 1 and 2: keep the corrected calculation tests

The body-position test uses `format-date-time(now(), ...)` in a string
field and compares its local date-time. The time-zone tests expect date
strings for raw `now()` and `once(now())`, while checking offsets on
preloaded timestamps and generated date-time/time answers. These are the
distinctions required by Amendment 4; both corrections remain valid.

### Dispute 4, point 1: keep the constraints, replace exhaustion expectations

Arithmetic and `concat` still avoid the specified hint/candidate shapes,
but Amendment 6 adds search after those mechanisms fail. The former
exhaustion probabilities describe rejected draws, not final blanks.
Apply the two expectation changes in Dispute 5; do not claim these tests
measure exactly 50 attempts.

### Dispute 4, point 2: keep the corrected final-instance oracle

The oracle already preserves repeat declarations and templates, excludes
templates from inspection, and avoids reapplying counts or calculations.
Its focused tests check the second-row age branch and innermost indices
across nested repeats and parents. This supplies the repeat context
required by spec 03's `index()` and spec 07 Amendment 5's final-instance
guarantee. No further change is needed for this point.

### Dispute 5, point 1: accepted; require the searchable integer answer

Spec 05 Amendment 2 includes every integer of the drawing range 1..20
in search level 1. Exactly 1 satisfies `. * 2 = 2`. Spec 07 Amendment 6
therefore requires that answer even after all random proposals fail.
Renamed the test to
`aSearchableIntegerConstraintAlwaysGetsAnAnswerWithoutWarnings` and
require value `1`, `answered() == 1`, and no warnings in every submission.
Retained the fixed seed, 2,500 submissions, constraint and one-handling
clock assertion. Removed the blank-frequency assertion.

### Dispute 5, point 2: accepted; require the searchable final selection

Spec 05 Amendment 2 lists every offered select-one choice in level 1,
including `good`. Once the gate becomes 1, `good` satisfies the final
constraint. Amendment 6 applies expressly to Amendment 5's final check,
so no submission may remain blank because the repair draws failed.
Renamed the test to
`aSearchableFinalSelectionConstraintAlwaysGetsAnAnswerWithoutWarnings`.
Retained the fixture, weights, fixed seed and 700 submissions; require
`good` and no warnings each time. Keep `answered() == 2` and check the
elapsed time for two navigation handlings; final search adds no handling.
Removed the exhaustion-frequency assertion.

### Dispute 5, point 3: accepted; make final clearing unavoidable

The original `. <= 5` permits searchable integers even when the
configuration fixes the answer at 9. Amendment 6's confirmed assumption
45 explicitly applies search to fixed overrides; expecting clearing for
that fixture is wrong. Changed only its late constraint to
`. <= 5 and . > 5`. The gate initially allows the navigation answer 9,
then makes the constraint unsatisfiable at the final check. Keep both
requiredness cases and all clearing, answered-count, time, warning-order,
warning-prefix and unmodifiable-list assertions.

No production source was read or modified, and no commit was made.

Validation: `mvnw.cmd -o -q test` reached `testCompile` but failed on
the cached `commons-io-2.5.jar`; the questions file records this build
limitation. The existing offline compilation probe compiled all 38
FormWalker test/support sources successfully. The existing JUnit dispute
harness ran 214 cases, including both changed classes, the published-form
final-constraint acceptance tests and oracle checks, the earlier device-id
and calculation tests, and the two disputed time-zone parameterized tests.
All 214 passed, with no skipped or aborted tests or container failures.
This verifies compilation and the selected tests, not a successful Maven
suite run. Logs: `.codex-runs/walker-dispute5-maven-test.log`,
`.codex-runs/walker-dispute5-compile.log`, and
`.codex-runs/walker-dispute5-junit.log`.

## Dispute 6: two Amendment 9 tests of behaviour the amendment does not change

Amendment 9 changes only how the walker draws an `INTEGER` count
question (a question the generator answers as `INTEGER`) whose override
has no range. Two tests in `FormWalkerAmendment9DependencyTest` fail
identically with and without the amendment's implementation (checked by
running them on the code before it):

1. `decimalCountDependencyKeepsItsDecimalRange`: the decimal question is
   not a count question, and the amendment does not touch it. The
   generator writes `7` (spec 05: decimals without trailing zeros), but
   the engine stores a decimal answer as `7.0` in the instance, so
   `assertCount9` fails on `assertEquals("7", value(...))` with
   `expected: <7> but was: <7.0>`. How a decimal is serialised in the
   instance is not part of Amendment 9; the test should compare the
   number (or accept the engine's decimal text), as its name says it
   checks the decimal range.
2. `integerSelectCountStillUsesOfferedChoicesAndWeights`: an integer
   `select1` is answered as `SELECT_ONE` and is not a count question
   (assumption 59 says so). Its answer is `7`, as the test wants, but the
   engine creates no repeat instance from a `jr:count` that points to a
   select answer (`expected: <7> but was: <0>` on the instance count).
   That is the engine's handling of counted repeats (Amendment 3), not
   something Amendment 9 promises; the test should check the answer and
   its choice weights, which is what it is about, and not the number of
   repeat instances.

## Adjudication of Dispute 6

### Point 1: accepted; compare the decimal answer numerically

Amendment 9 applies only to `INTEGER` questions. This decimal question
therefore keeps the singleton `decimalRange` of 7 under spec 05's number
rules. Spec 05's formatting requirement describes the generator's answer
text; spec 07's "Converting answers" then uses the engine's own conversion
for decimals, and "End of the interview" uses the engine's submission
serialiser. Neither requires the stored decimal to preserve the generator's
exact spelling. Requiring `"7"` rather than the numerically equal `"7.0"`
is an unsupported serialization expectation.

Changed `decimalCountDependencyKeepsItsDecimalRange` to compare the stored
value with 7 using `BigDecimal.compareTo`, so differing scales are accepted
without a floating-point tolerance. Retained the seven-repeat assertion
and the no-warning assertion. The shared integer helper `assertCount9`
and the separate text/appearance test remain unchanged.

### Point 2: accepted; check select choices and weights without cardinality

Spec 07's controls-first mapping explicitly makes an integer select a
`SELECT_ONE`; it is not an `INTEGER` count question under Amendment 9.
The offered choices and spec 05's choice weights therefore still govern
its answer. The original repeat rule delegates counted-repeat creation to
the engine; Amendment 3 specifies the zero-count case but does not define
how the engine interprets a select answer as a numeric count. Neither rule
requires seven repeat instances from this fixture's selected value.
The reported before/after implementation results are not the basis for
this decision; the missing specification for that conversion is.

Replaced `assertCount9` in
`integerSelectCountStillUsesOfferedChoicesAndWeights` with assertions for
the selected value and no warnings, without prescribing any repeat count
(including zero). Parameterized the test over 7 and 8, assigning the
expected choice weight 1 and the other weight 0 in each case. This retains
the offered-choice check and also detects always choosing the first item
or ignoring the weights. The repeat declaration and repeat range 2..2
remain in the fixture. Questions-file point 65 records the unspecified
select-to-count conversion and decimal spelling.

Validation: `mvnw.cmd -o -q test` failed in the production `compile` phase
on the cached `commons-io-2.5.jar`, before test compilation or execution.
The existing offline compiler probe successfully compiled all 47
FormWalker test/support sources against the available project class files.
The existing Amendment 9 JUnit probe then ran all three Amendment 9 test
classes: 78 tests passed, with none failed, skipped or aborted and no
container failures. This verifies independent compilation and those tests
against available compiled classes, not a successful Maven build. Logs:
`.codex-runs/walker-dispute6-maven-test.log`,
`.codex-runs/walker-dispute6-compile.log`, and
`.codex-runs/walker-dispute6-junit.log`.

No production source was read or modified, and no commit was made.

## Dispute 7: Amendment 10 tests that count kept answers in a counted repeat

Four cases of the Amendment 10 tests check `answered()` on forms built by
`FormWalkerAmendment10Support.errorForm`, whose `source` repeat has a count
(`jr:count="/data/two"`) and two instances written in the primary
instance with phones `11` and `22`:

- `FormWalkerAmendment10RecoveryTest.repeatedReferenceConstraintLeavesBlankRecordsEngineMessageAndContinues`
  (`expected: <1> but was: <3>`);
- `FormWalkerAmendment10RecoveryTest.severalIndependentErrorsAreAllReportedInBodyOrder`
  (`expected: <2> but was: <4>`);
- `FormWalkerAmendment10PhasesTest.aConstraintThatStartsThrowingOnlyAtFinalCheckIsClearedAndRecorded`,
  both parameters (`expected: <3> but was: <5>`, `expected: <2> but was: <4>`).

The expected counts assume that the two written phones are kept, so that
only `answer`, `gate` and `after` are answered. Spec 07 Amendment 3 says
otherwise: the instances of a counted repeat are those its count creates
(a count of 0 leaves none), so the instances written in the form are not
used and the two instances the count creates start empty, as in any form
converted from an XLSForm. The walker then answers both phones (two
more answers), which is the original spec's rule for empty questions.
Each case's form-error assertions (one record, its field, its message,
blank question, the next question answered, no cut) pass; only the
`answered()` counts fail, by exactly the two phones. Amendment 10 does not
change how a counted repeat is filled, and assumption 68 of the questions
file already leaves answer accounting around a form error unprescribed.

Requested: count the phones in the expected values (or drop the
`answered()` assertions that only depend on them), keeping the other
assertions of these cases.

## Adjudication of Dispute 7

### Basis: accept removing the counts, not a mandated replacement count

Spec 07 Amendment 10's clarification expressly says that "answered
counts, the clock and required-field warnings are not prescribed for a
form error (68)". These fixtures exercise that outcome. Their exact total
answer counts are therefore not supported by the current contract.

The dispute's broader claim about Amendment 3 is not established by its
text: that amendment specifies a count of zero, and confirmed assumption
34 expressly leaves manually pre-populated rows and late count changes
unprescribed. It does not require discarding the two written phone values
for this positive count. The reported two-answer difference cannot itself
establish a new requirement. Drop the disputed total-count assertions
rather than replace them with 3, 4, or 5. Leave the shared fixture intact.

### Point 1: repeated-reference constraint recovery

Accepted the removal alternative for
`repeatedReferenceConstraintLeavesBlankRecordsEngineMessageAndContinues`.
Removed `answered() == 1`. Retained the single error record, field and
engine-message checks, blank failed answer, continued next answer, warning
diagnostics and no-cut assertion. Those are required by Amendment 10;
an exact total count is not.

### Point 2: several independent errors

Accepted the removal alternative for
`severalIndependentErrorsAreAllReportedInBodyOrder`.
Removed `answered() == 2`. Retained both errors in body order, their
diagnostics, both cleared answers, the populated intervening question,
the continued final answer and the no-cut assertion. These directly check
recovery from multiple independent errors without prescribing accounting.

### Point 3: errors first raised at the final check (both parameters)

Accepted the removal alternative for
`aConstraintThatStartsThrowingOnlyAtFinalCheckIsClearedAndRecorded`.
Removed the conditional expectation of 3 or 2 answers. Both the initially
empty and kept-value cases remain. They still require the error record,
cleared answer, changed gate, continued next answer, no unsatisfied-
constraint record and no premature cut. Amendment 5 specifies unchanged
accounting for normal final repairs; Amendment 10 explicitly leaves
accounting unspecified when a form expression throws during that check.

Updated questions-file point 68 to reflect this explicit clarification
instead of its earlier, narrower accounting assumption. Earlier resolved
disputes are unchanged. No production source was read or modified, and no
commit was made.

Validation: `mvnw.cmd -o -q test` failed in `testCompile` on the cached
`commons-io-2.5.jar`. The existing offline compiler probe compiled all 52
FormWalker test/support sources against available project class files.
The existing Amendment 10 JUnit probe then ran all four Amendment 10 test
classes: all 43 cases passed, including the four disputed cases, with no
skipped or aborted tests or failed containers. This verifies independent
compilation and those tests against compiled classes, not a successful
Maven suite run. Logs: `.codex-runs/walker-dispute7-maven-test.log`,
`.codex-runs/walker-dispute7-compile.log`, and
`.codex-runs/walker-dispute7-junit.log`.

## Dispute 8 (2026-12-22): paths of repairs, and a relevance on row[3]

**1. The end of a path.** `FormWalkerRepairSupport.change` requires
`blockerPath()` and `path()` to end with the question's name. Amendment 14
asks for the path "with repeat indices, as in a warning". The walker's
warnings, and `UnsatisfiedConstraint.path()` (Amendment 8), give every step
below the root its position, the last included: `/data/stop[1]`,
`/data/row[2]/stop[1]`. For example, the present warning is `submission 17:
field 'stop' (/data/stop[1]): its constraint could not be satisfied ...`.
`withinARepeatOnlyTheCurrentInstanceIsChangedAndBothPathsMatchWarnings`, which
compares with `UnsatisfiedConstraint.path()`, passes. A path that ended with
the bare name would not be the one of the warning. This check is the only
failure of all the tests that call `change`.

Requested: accept the position after the name.

**2. `/data/row[3]/amount` in a relevance.**
`FormWalkerRepairRepeatTest.outsideARepeatSearchContinuesAfterUnhelpfulInstances`
uses the relevance `/data/row[3]/amount != 6`. The engine does not evaluate
it as the test supposes: with `"amount": {"value": 6}`, where every instance
holds 6 from the start and no repair is involved, `stop` is still relevant and
blocked. No answer to `amount` can then unblock it. Written
`/data/row[position()=3]/amount != 6`, the same form gives the result the test
expects: one repair, in `row[3]`, from 1 to 6.

Requested: write the condition with `position()=3`, and keep every assertion.

## Adjudication of Dispute 8

### Point 1 — Accept a position on the final question step

Amendment 14 and clarification 89 tie both repair paths to the warning
format and require one-based repeat indices. They do not require a bare
question name at the end. The rule omitting the last position in Amendment
2 applies only to speed-violation lists. In `FormWalkerRepairSupport.change`,
check the entire final step against the expected name or that name with
`[1]`, since each question occurs once under its parent in these fixtures.
This also rejects a different name that merely ends in the expected text.
Keep the repeat test's exact comparison with the original warning paths.

### Point 2 — Accept the explicit third-row predicate

Amendment 14 requires the walker to try instances of a repeat outside
the blocker in form order, one at a time. Spec 07 delegates relevance to
the engine and does not require support for the numeric shorthand
`row[3]` in a form expression. In
`outsideARepeatSearchContinuesAfterUnhelpfulInstances`, use
`/data/row[position()=3]/amount != 6` so only the third amount can make
the impossible check irrelevant. Keep every assertion, including one
repair in `row[3]`, amounts 1, 1 and 6, and no warnings or unsatisfied
constraints. The bracketed indices in the recorded path and the checks
of the submitted XML stay unchanged.

## Dispute 9: two tests of Amendment 18

### 1. No "required" warning for an empty list

**Test:** `FormWalkerEmptyChoiceListTest.requiredMultipleWithFixedOverrideStaysBlankAndWalkContinues`,
its last two assertions (one warning, about `required`).

**Spec:** Amendment 18 says "The walker leaves it blank, as before" and "The
warnings do not change". In "Questions", the warning about a required question
is for one that ends without a value "because its constraint could not be
satisfied, or its answer could not be converted".

**Position:** neither case applies. Spec 05 makes a select question without
choices always blank, whatever its override, so the generator returns `null`
and rule 5 leaves it blank: no answer is refused or converted, and there was no
warning before the amendment. The expected list of warnings is empty. The rest
of the test is not disputed.

### 2. A filter that compares with a repeated field

**Test:** `FormWalkerEmptyChoiceVisitTest.repeatInstancesKeepLocalValuesAndTheFollowingQuestionSeesAllRows`,
for the question `after`, whose filter outside the repeat is
`zone = /data/row/area` with two rows.

**Position:** the engine cannot evaluate this filter. It stops with
"XPath evaluation: type mismatch. This field is repeated: /data/row[1]/area[1];
/data/row[2]/area[1]. You may need to use the indexed-repeat() function", so
the interview gets a form error at that question (spec 07, form errors). It is
not a question that "offers no choice": what it offers is unknown, and the
problem is already reported as a form error. A filter that takes several
values, such as `selected(join(' ', /data/row/area), zone)`, is evaluated
without error and can show the values of all rows. The records of the
questions inside the repeat are not disputed.

## Adjudication of Dispute 9

### Point 1 — Accepted

The clarification of Amendments 17 and 18 (109) explicitly excludes a
"required" warning for an empty list. The fixed override does not create
an offered choice. The test now expects no warnings and still checks that
the record marks `pick` as required, the answer stays blank and the walk
continues to `next`.

### Point 2 — Accepted

Amendment 10 describes the error from comparing a single value with a
reference to two repeat instances. The final clarification of Amendment 18
classifies a filter evaluation failure as a form error. A separate test
keeps the direct comparison and expects a form error for `after`, with only
the four in-repeat empty lists recorded. The original test now uses
`selected(join(' ', /data/row/area), zone)`. No zone matches either area,
so the filter evaluates successfully and offers no choices. This preserves
the Amendment 8 and 18 checks for local values within each row and
`area1 area2` outside the repeat.

# Dispute: tests of Amendment 17 that Amendment 19 replaces

Amendment 19 "replaces what Amendment 17 [...] say[s] otherwise". These tests
still check the earlier behaviour: an answer erased by a `jr:choice-name` during
the interview, or a filtered answer that is not offered at the end but stays in
the data with a `RETURN` record. Now the first stays, the second is erased at
finalisation with an `ERASED` record whose values are those of that moment,
`RETURN` is only for `search()`, and a repaired submission has neither record.

- `FormWalkerLostReturnTest`: `aLaterAnswerCanHide...`, `partialLossUses...`,
  `aCalculatedValueAbsent...` (erased at finalisation too), `selfExclusion...`,
  `filterKeepsLiteralPaths...`, `filterWithNoItemColumn...`, `formOrderIncludes...`.
- `FormWalkerLostDuringInterviewTest`: `laterErasureUses...`,
  `firstPartialErasure...`, `partialErasureTakesPriority...`,
  `orderTakesPrecedence...`, `laterErasureReplacesOrder...`,
  `aReaderAlone...`.
- `FormWalkerLostAnswerBoundaryTest`: `submissionFactory...`,
  `lossListIsUnmodifiable...`, `finalCheckDoesNotRemove...`.
- `FormWalkerLostAnswerFieldworkTest`: `correctingTheFilterSource...`,
  `correctingTheLostAnswerItself...` (nothing is left to correct),
  `aResentCopy...`, `successfulRepair...`, `configuringARepair...`,
  `aFailedRepair...`.

Requested: bring them in line with Amendment 19, or remove those that its own
tests already cover.

## Adjudication of the Amendment 17 tests under Amendment 19

Accepted all 22 challenges. Kept the tests and revised the superseded
expectations. Under Amendment 19, `jr:choice-name` can read the label of
a hidden choice without clearing it. Finalisation removes unavailable
filtered values and records `ERASED` with the values at that moment.
`RETURN` is reserved for `search()`. The decisions below use the original
test names from the dispute.

### FormWalkerLostReturnTest

1. `aLaterAnswerCanHide...` — Closing the list removes `a` silently.
   Both answers were accepted during the interview. The loss records
   `phase=close` and an empty search expression.
2. `partialLossUses...` — The default was offered when reached. The final
   selection is `b d`. The record retains the full answer, lists `café`
   and `a` in stored order and describes the first lost row.
3. `aCalculatedValueAbsent...` — The calculation supplies `missing` after
   the question was reached. Finalisation erases it, and no list row
   exists to supply choice details.
4. `selfExclusion...` — The question excludes its own held value even
   without a choice reader. Check the blank final answer and the held
   `a` in the record. An ordinary copy adds no reader.
5. `filterKeepsLiteralPaths...` — Change the cause to `ERASED`. Amendment
   17's filter text, reference order and choice column rules still apply.
6. `filterWithNoItemColumn...` — The final phase excludes every item.
   The record has the phase reference and no item columns.
7. `formOrderIncludes...` — All five selections are unavailable at
   finalisation. Keep the form order, indexed paths and local and
   cross-repeat reference checks for the five erasures.

### FormWalkerLostDuringInterviewTest

1. `laterErasureUses...` — Both questions lose their answers at
   finalisation in this fixture. The second record sees `phase=close`
   and `after=yellow`. Keep form order and each question's readers.
2. `firstPartialErasure...` — Both filter changes precede finalisation.
   One record lists `a`, `b` and `café` in answer order. Only `d` remains.
3. `partialErasureTakesPriority...` — Neither `a` nor `b` is still
   offered. Both appear in one erasure and the optional answer is blank.
4. `orderTakesPrecedence...` — Amendment 19 ranks `ERASED` above `ORDER`.
   Closing the list suffices even without a later reader.
5. `laterErasureReplacesOrder...` — The extra reader remains in the
   record. The snapshot includes the closing phase and the held values
   of `pick` and `allow` before clearing.
6. `aReaderAlone...` — A final erasure would mask a spurious `ORDER`.
   The revised fixture reads `Apple` while the choice is hidden and uses
   that label to offer it again. The answer was offered when given and
   at finalisation, so it survives with no record.

### FormWalkerLostAnswerBoundaryTest

1. `submissionFactory...` — The walked submission has an erasure.
   Amendment 17 still gives `Submission.of` an empty, unmodifiable list.
2. `lossListIsUnmodifiable...` — Expect `ERASED` across walks. The
   immutability, submission number and reproducibility checks still apply.
3. `finalCheckDoesNotRemove...` — Closing the list removes only `a`.
   The offered `b` stays and produces no record or warning.

### FormWalkerLostAnswerFieldworkTest

1. `correctingTheFilterSource...` — Reopening the list does not refill
   the blank. The first finalisation's erasure retains its original
   `phase=close` snapshot after correction.
2. `correctingTheLostAnswerItself...` — Spec 13 Amendment 8 requires a
   held answer at first finalisation for correction. The fully erased
   answer stays blank. Added a companion case where `b` survives a partial
   erasure and can be corrected to `d`, preserving the loss of `a`.
3. `aResentCopy...` — Both submissions carry the final blank. Amendment
   17 still assigns the loss record only to the original.
4. `successfulRepair...` — Finalisation still removes both unavailable
   answers. Amendment 19 excludes both `ERASED` and `RETURN` records
   throughout a submission with a repaired block.
5. `configuringARepair...` — An unused rule repairs no block. Both
   erasures are recorded in form order.
6. `aFailedRepair...` — An unsuccessful attempt also leaves the block
   unrepaired. Keep the blocker warning and require both erasures.

# Dispute: two tests of Amendment 20

- `FormWalkerAmendment20FilteredTest.repeatInstancesHaveSeparatePaths...` uses
  `repeatMin` and `repeatMax`, which the configuration reader refuses as unknown
  (spec 04 has `"repeats":{"min":2,"max":2}`). The rest of the test never runs.
- `FormWalkerAmendment20SearchTest.replayDuringRepairAddsNeither...` expects no record
  for `pick` and `lookup`. The repair is made (`phase` becomes `close`), then the
  enumerator goes through the two required questions again and they offer nothing.
  The clarification of Amendment 20 says that they have a record there; only the
  answers that a repair tries add none.

## Adjudication of the two Amendment 20 tests

1. **Accepted the repeat configuration challenge.** In
   `FormWalkerAmendment20FilteredTest.repeatInstancesHaveSeparatePathsAndDeduplicationStartsOverForEachSubmission`,
   `settings` takes JSON members. Spec 04 defines `repeatMin()` and `repeatMax()`
   as Java accessors and rejects unknown JSON keys. Changed the fixture to
   `"repeats":{"min":2,"max":2}` so spec 07's enumerator-controlled repeat
   has exactly two instances. Kept all path and deduplication assertions.

2. **Accepted the repair challenge.** Amendment 20 clarification 122 excludes
   trial answers. Once the repair changes `phase` to `close`, the enumerator
   revisits the questions under Amendments 14 and 18. The first visit already
   recorded `empty`. The revisit adds `pick` and `lookup` in that order, and
   visiting `empty` again adds no duplicate. Renamed
   `replayDuringRepairAddsNeitherFilteredNorSearchRecords` to
   `revisitingQuestionsAfterRepairRecordsNewlyEmptyFilteredAndSearchLists`
   and checked both required questions' references at the revisit. Kept the
   blank answers and empty `lostAnswers()` checks because Amendment 19 excludes
   `ERASED` and `RETURN` for a submission with a repaired block.

# Dispute: a test of Amendment 22 that Amendment 23 replaces

`FormWalkerAmendment22Test.aBlockedEditableQuestionCanStillUseTheGroupDespiteItsOwnRelevance`
expects the rule `*` to change `consent` for a question that is not a note, whose own
relevance refers to `total`. This was Amendment 14. Amendment 23 now excludes the
relevance of the group there: its own relevance refers to a field.

Requested: bring the test in line with Amendment 23.

## Adjudication of the Amendment 22 test under Amendment 23

**Accepted.** In `FormWalkerAmendment22Test`, the wildcard rule has no
`fix`. The editable question `stop` has a constant constraint (`1=0`),
but its own relevance refers to `total`. Under Amendment 23, that reference
alone excludes `consent`, which appears only in the group's relevance.
Every permitted `total` (1 through 10) keeps `stop` relevant, and no answer
can satisfy `1=0`. Clarification 130 rules out falling back to the group
when the named field cannot unblock the question.

Renamed the test to
`aBlockedEditableQuestionCannotUseTheGroupWhenItsOwnRelevanceNamesTotal`.
It now checks that no repair occurs, `consent` stays 1, `total` stays 6
and the interview retains a blank `stop`. The failure occurs when the
walker reaches this required question, so rule 6 and Amendments 8 and 14
require the constraint and required warnings and one unsatisfied constraint
record with `atEndOfForm` false. The editable question produces no blocking
note.

## Dispute: calculated questions recalculated after they are reached (Amendment 25)

Two tests put a calculation on a select question that is not read only, reach it while
the calculation is blank, then change `/data/phase` and expect the question to take the
new result of its calculation:

- `FormWalkerLostAnswerBoundaryTest.aBareItemsetHasNoChoiceFilterEvenWhenTheCalculationHasNoMatchingRow`
  (`unlisted`);
- `FormWalkerLostReturnTest.aCalculatedValueAbsentFromTheEntireListHasNoChoiceRow`
  (`missing`, then erased).

Under Amendment 25, "From then on, its calculation changes it no more, whether it was
kept, answered or left blank". Without a value when it is reached, the question is
answered as usual and keeps that answer. What these tests want to show (a held value
that no row of the list has) needs another way to get such a value into the question.

## Adjudication of the calculated selects under Amendment 25

1. **Accepted** for `FormWalkerLostAnswerBoundaryTest.aBareItemsetHasNoChoiceFilterEvenWhenTheCalculationHasNoMatchingRow`.
   Answering `phase` first lets the calculation supply `unlisted` before the
   walker reaches `pick`. The bare itemset has neither a filter nor `search()`,
   so Amendment 19's pre-filled answer removal does not apply. Question rule 2
   keeps the value. Only `phase` counts as answered and there is no loss record.

2. **Accepted** for `FormWalkerLostReturnTest.aCalculatedValueAbsentFromTheEntireListHasNoChoiceRow`.
   The renamed test `aCalculatedPrefillAbsentFromTheEntireListHasNoChoiceRow`
   also answers `phase` first. Here the filtered select already holds
   `missing` when reached. Amendment 19 removes it then and records
   `PREFILLED`. The optional question stays blank without a warning.
   Amendment 17 still requires an empty `choice` map because no row has
   that value. This supersedes the earlier `ERASED` decision for this test.

The new parameterized test
`aLaterCalculationCannotReplaceTheAnswerToAnInitiallyBlankSelect` keeps
the original order for both itemsets. Under Amendment 25, the initially
blank `pick` takes an ordinary offered answer. Closing `phase` later cannot
overwrite it, and neither list changes its offers, so there is no loss.

## Dispute: the outlier interval in Amendment 26

`FormWalkerAmendment26IntegerChangesTest.theLastNineDigitIntegerCanStillBeInjectedWhenItIsTheOnlyLegalOutlier`
draws from 999999749 to 999999849 and says that "a width of 100 puts the upper fence exactly
200 above the midpoint". By spec 14 ("Outliers"), for a uniform range of width w,
`Q3 + 1.5 (Q3 - Q1)` is w/4 + 0.75 w = w above the midpoint, and `mean + 3 sd` is 0.87 w above:
the fence is 100 above the midpoint, 999999899. Every integer from 999999899 to 999999999 is
then legal, and the walker gave 999999998. The fixture does not isolate the last integer. The
comment of `anOutlierCannotCrossEitherLimitEvenWhenTheEngineWouldAcceptIt` in the same file
(180 for a width of 90) has the same slip, without effect on its result.

## Adjudication of the Amendment 26 outlier interval

Spec 14, Amendment 1 (A7) uses continuous uniform quartiles even for
integers. For width `w`, the upper quartile is `w/4` above the midpoint
and the interquartile range is `w/2`. The upper fence is therefore
`w/4 + 1.5 × w/2 = w` above the midpoint, farther than three standard
deviations (about `0.866w`). The lower fence is equally far below it.

1. **Accepted the fixture challenge** for
   `theLastNineDigitIntegerCanStillBeInjectedWhenItIsTheOnlyLegalOutlier`.
   The original upper fence was 999999899, so 999999998 was legal.
   Shifted the drawing range to 999999849–999999949 and the constraint
   minimum to 999999849. The constraint excludes the lower interval.
   The inclusive upper interval now starts at 999999999, the only value
   in it that Amendment 26 allows the walker to type. Kept both checks
   of the exact value in the problem record and the submission.

2. **Accepted the comment correction** for
   `anOutlierCannotCrossEitherLimitEvenWhenTheEngineWouldAcceptIt`.
   With width 90, the outward fences are 1000000035 and -1000000035.
   Both already have ten digits, and each constraint excludes the inward
   interval. Amendment 26 clarification 141 still requires the usual
   fallback, so the fixtures and assertions stand.

## Dispute: Amendment 28, filters that change by themselves

**1. An unknown setting.**
`FormWalkerAmendment28ClockTest.differentRepeatInstancesRetainTheirOwnLastAnswerLists` configures
`"repeatMin":2,"repeatMax":2`. Spec 04 has no such keys and rejects unknown ones: the number of
instances is `"repeats":{"min":2,"max":2}`. The run stops on the configuration.

**2. The rule that Amendment 28 replaces.** It says that it "replaces 'Filters with `random()`' of
Amendment 19": pre-filled answers and finalisation now apply to these filters, and the warning
says that answers can be erased, "no longer that they are not checked". These tests still expect
the former rule:

- `FormWalkerAmendment19RandomFilterTest.configWarningsComeLastInBodyOrderOncePerQuestionEvenIfNeverVisited`
  (former wording);
- `FormWalkerAmendment19RandomFilterTest.uncheckedFiltersKeepBothSingleAndMultipleAnswersWithoutAnyLossRecord`
  (answers kept after `phase` closes);
- `FormWalkerAmendment19RandomFilterTest.aRandomFilterDoesNotCreateAPrefillRecordOrRemoveADefault`
  (a default that the list does not hold is kept);
- `SimulatedChoiceFilterTest.walkerStillWarnsOncePerRandomFilterInFormOrder` (former wording);
- `SimulatedChoiceFilterTest.finalisationSkipsRandomFiltersEvenWhenTheLastAnswerWouldExcludeTheSelection`.

## Adjudication of the Amendment 28 tests

1. **Accepted the configuration correction** in
   `differentRepeatInstancesRetainTheirOwnLastAnswerLists`. Spec 04 defines
   `repeatMin()` and `repeatMax()` as accessors and rejects unknown JSON keys.
   The fixture now uses `"repeats":{"min":2,"max":2}`. The assertions stand.
   The first instance offers `a` at zero screen time and the second offers
   `b` after time advances. Finalisation erases only the first answer.
   Amendment 28 keeps each instance's last answering list in its audit.

2. **Accepted all five challenges to expectations from Amendment 19.**
   Amendment 28 replaces the exemption for filters that call `random()`.
   The predicates in these fixtures give the same result for every draw.

   - `configWarningsComeLastInBodyOrderOncePerQuestionEvenIfNeverVisited`
     and `walkerStillWarnsOncePerRandomFilterInFormOrder` keep their count
     and ordering checks. Both now check that the warning names the field
     and `random()` and describes possible answer loss at finalisation.
     Clarification 150 leaves the wording free.
   - In `FormWalkerAmendment19RandomFilterTest`, the former
     `uncheckedFiltersKeepBothSingleAndMultipleAnswersWithoutAnyLossRecord`
     now gives required `pick` one choice at a time so a fixed override
     cannot force an unavailable value on return. Closing `phase` erases
     `a` and the enumerator must answer `b`. The same change removes `a`
     and `café` from `bag`, leaving `b`. Both losses have `ERASED` records
     with the final value of `phase`.
   - In `aRandomFilterDoesNotCreateAPrefillRecordOrRemoveADefault`, only
     `b` is offered when the question is reached. The revised test expects
     removal of default `a` with a `PREFILLED` record. The optional question
     stays blank without a warning under Amendment 19's pre-fill rule.
   - In `SimulatedChoiceFilterTest`, the former
     `finalisationSkipsRandomFiltersEvenWhenTheLastAnswerWouldExcludeTheSelection`
     now checks that closing `phase` removes `a` from both optional answers.
     Both stay blank without warnings, with one `ERASED` record each in
     form order.
