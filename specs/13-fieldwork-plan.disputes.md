# Spec 13 — disputes

## Dispute 1: tests of the quota that Amendment 1 replaced, and one search() pool

### Point 1: the quota derived from `fieldworkDays` (Amendment 1, assumption 14)

Amendment 1 sets the daily quota `q` to `config.interviewsPerDay()`
(4 by default), "whatever `N`, `E` and `D`"; assumption 14 of the
questions file already records that the earlier quota tests conflict
with it. Two tests still check the earlier quota `N / (E × D)` rounded
up:

- `FieldworkScheduleTest.roundRobinAssignmentsAndCeilingQuotaDetermineShortInterviewDays`,
  all three cases (`ceiling quota, counted separately per enumerator ==>
  expected: <1> but was: <0>`): with a quota of 4, short interviews stay
  on day 0 where the old quota moved them to day 1.
- `FieldworkScheduleTest.firstInterviewMinutesOnInitialAndLaterDaysAreUniformIncludingBothEndpoints`,
  case `100,61` (line 125): 6 100 submissions over 100 enumerators and 61
  days gave an old quota of 1, so every interview was the first of its
  day and started 0 to 60 minutes after the start of work. With a quota
  of 4 most interviews follow the previous one, more than 60 minutes
  after the start of work. Case `6100,1` passes.

Requested: base these cases on `interviewsPerDay` (for example set it in
the configuration, or set it to 1 where the test needs one interview a
day), keeping what they check (round-robin assignment, days counted per
enumerator, uniform first-interview minutes).

### Point 2: `startswith` on the label column

`FieldworkAmendment1SearchIdTest.onlyRowsOfferedByTheOpeningSearchEnterThePool`,
case `'startswith', 'label', 'Al'` (`unexpected IDs: [A01, 7, 8, A01,
7]`), expects the pool `{A01, 7}`. The fixture `households.csv` has the
row `8,Also static,south,yes`, whose label `Also static` starts with
`Al`, so spec 07 Amendment 3 (`startswith`, exact and case-sensitive)
offers `8` too: the pool is `{A01, 8, 7}`, which is what the walker
offers at the question as well (the test's stored-id check agrees). The
six other cases of this test pass.

Requested: add `8` to the expected pool of that case (or change the
fixture row's label so that it does not start with `Al`).

## Adjudication (2026-10-23)

### Point 1: upheld; correct the superseded quota expectations

Amendment 1 explicitly replaces `ceil(N / (E * D))` with
`config.interviewsPerDay()`, defaulting to 4 independently of N, E and D.
The clarification also confirms that the earlier quota expectations are
superseded. The tests are wrong wherever they retain the old formula.

Renamed the round-robin test to
`roundRobinAssignmentsAndConfiguredQuotaDetermineShortInterviewDays` and
made its expected day use `config.interviewsPerDay()`. Its six input cases,
submission ordering, per-enumerator counting and schedule checks are retained.
The shared `assertSchedule` helper now uses the configured quota too, so its
daily-cap and quota-exhaustion checks follow the same amended contract.

Both cases of
`firstInterviewMinutesOnInitialAndLaterDaysAreUniformIncludingBothEndpoints`
now explicitly set `interviewsPerDay` to 1. This guarantees that all 6,100
observations are first interviews of a day, preserving the initial-day and
later-day coverage, fixed seed, uniformity checks and endpoint checks without
depending on the obsolete quota formula.

### Point 2: upheld; include ID `8` in the expected search pool

Spec 13 Amendment 1 includes the loaded and static choices offered at opening
for this literal-argument search. The incorporated spec 07 Amendment 3 defines
`startswith` as an exact, case-sensitive comparison. Both `Alpha` (ID `A01`)
and `Also static` (ID `8`) start with `Al`; the static ID `7` is also offered.
The correct pool is therefore `{A01, 8, 7}`.

Added `8` to this case's expected set, leaving the fixture and the other six
cases unchanged. The existing helper still checks pool membership,
distinctness before exhaustion, cycling, stored IDs and the warning's K/N
counts, now with K = 3 and N = 7 for this case.

### Verification

Ran `.\mvnw.cmd -o -q test`; it exited 1 at `testCompile` with a fatal
compiler error naming the cached `commons-io-2.5.jar`. The full Maven suite
could not run. This limitation is also recorded in the questions file.

As supplementary verification, adapted the existing diagnostic compiler and
JUnit launcher under `.codex-runs/fieldwork-dispute/`. Compilation of both
changed test classes, the Amendment 1 quota class and their test-support
dependencies succeeded against the existing compiled APIs with `--release 17`.
JUnit ran all 85 cases in `FieldworkScheduleTest`,
`FieldworkAmendment1QuotaTest` and `FieldworkAmendment1SearchIdTest`:
85 passed, none failed, skipped or aborted. Logs are `memory-compile.log`
and `junit.log` in that directory; the Maven log is `maven-test.log`.
This supplements, but does not establish, a successful Maven build.

No production source was read or changed, no build configuration or fixtures
were changed, and no commit was made.

## Dispute 2: an Amendment 1 test of an answer-dependent filter (Amendment 2)

`FieldworkAmendment1SearchIdTest.idPoolUsesBlankOrDefaultValuesBeforeAnEarlierQuestionIsAnswered`,
both cases (`no repeats before exhaustion ==> expected: <2> but was:
<1>`, line 103), allocates visit ids at opening for
`search('opening', 'matches', 'region', /data/region)`. That filter's
`text` argument is a field reference, so Amendment 2 now gives the id at
the question and the visit's `id()` is null; assumption 20 of the
questions file records the conflict. The Amendment 2 tests of the same
situation pass.

Requested: drop this case, or turn it into a case with a literal filter,
which keeps Amendment 1's rule.

## Adjudication of Dispute 2 (2026-10-23)

### Answer-dependent opening-time pool: upheld; replace the superseded test

The original test is wrong under Amendment 2. In
`search('opening', 'matches', 'region', /data/region)`, the `text`
argument is not a string literal. With no `value` or `texts` override on
the id question, Amendment 2 requires a null visit id and allocation from
the choices offered when the walker reaches that question. The earlier
expectation of an opening-time pool based on blank/default region values
is explicitly superseded by Amendment 2's clarification of assumption 20.

Renamed the test to
`literalFilterKeepsItsVisitIdPoolWhenAnEarlierAnswerChanges` and replaced
the reference with a quoted literal in both cases (`''` and `'initial'`).
Amendment 2 explicitly preserves Amendment 1 for all-literal searches.
These cases therefore retain their two-value pools, cycling, K/N warning
checks and deterministic replay. The test now also checks that the ids
are stored as answers and that replay stores those same ids despite the
earlier region question being answered `later`. No fixture was changed.

Kept the existing Amendment 2 tests, including
`idsComeFromTheAnsweredVillageRatherThanTheOpeningValue` and
`eitherNonliteralFilterArgumentActivatesAllocationAtTheQuestion`, which
cover the superseding dynamic-filter behavior. No new interpretation of
the spec is needed. The already-adjudicated Dispute 1 corrections are
present and remain unchanged.

### Verification

Ran `.\mvnw.cmd -o -q test`; it exited 1 at `testCompile`. A diagnostic
`-e test-compile` run confirmed `java.nio.file.AccessDeniedException` for
the cached `.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar`.
The full Maven suite could not run; this is also recorded in the questions
file.

Adapted the existing offline diagnostic compiler and JUnit launcher under
`.codex-runs/fieldwork-dispute2/`. All 11 selected test/support sources
compiled successfully with `--release 17` against the existing compiled
project APIs. JUnit ran 137 cases across `FieldworkScheduleTest`,
`FieldworkAmendment1QuotaTest`, `FieldworkAmendment1SearchIdTest`,
`FieldworkAmendment2CascadeTest`, `FieldworkAmendment2ContractTest` and
`FieldworkAmendment2RandomnessTest`: all passed, none skipped or aborted,
and no failed containers. This supplements, but does not establish, a
successful Maven build. Logs in that directory are `maven-test.log`,
`maven-detail.log`, `memory-compile.log` and `junit.log`.

No production source was read or changed, no dependency or build
configuration was changed, and no commit was made.

## Dispute 3: a reuse warning that depends on an ordinary draw (Amendment 3)

`FieldworkAmendment3FallbackTest.aHigherFixedAnswerIsRespectedWhileLowerUpperQuestionsStillSteer`
(line 89, `expected: <1> but was: <0>`) runs 8 submissions of the `deep`
fixture with `region` fixed to `R1`, under which 7 ids are reachable,
and expects the 8th submission to reuse an id (one warning). Every
assertion before line 89 passes: the first 7 submissions are steered and
receive the 7 reachable ids.

At the 8th submission no district and no village is viable, so the
amendment says they are "answered as before": an ordinary draw. The draw
gives district `D2`, whose villages are `C` and `X`, then village `X`,
the fixture's deliberately empty branch: the id question offers no
choice, so no id is received and none is reused (Clarification of
Amendment 2, point 21), and there is no warning. With village `C` the
id would have been reused. The amendment does not make the ordinary
draw avoid empty branches, so the warning count at line 89 depends on
that draw, not on the specified behaviour.

Requested: drop the assertion on the 8th submission's warning (or
accept 0 or 1 warning with the matching reuse count), or use 7
submissions, keeping the steering assertions.

## Adjudication of Dispute 3 (2026-10-23)

### Reuse warning after reachable IDs are exhausted: upheld; correct the test

The unconditional warning expectation is wrong. Amendment 3, "Answering an
upper question", restores ordinary answering when no offered choice is viable.
It does not require that ordinary answering avoid an empty branch. Amendment 2's
clarification (21) says that when no choices are offered, the question is
answered as usual and no ID counts as received. Its reuse warning counts
submissions that actually receive a previously received ID, not submissions
attempted after the reachable pool is exhausted.

The test fixture confirms that fixed region R1 offers districts D1 and D2,
whose villages A, B and C contain seven distinct eligible IDs altogether.
D2 also offers village X, which has no household rows. Consequently, an
eighth submission may reuse an ID or receive none; the spec does not require
one reuse warning for this configuration, regardless of the current seeded draw.

Changed `aHigherFixedAnswerIsRespectedWhileLowerUpperQuestionsStillSteer`
to request seven submissions. All seven are checked for lower-question
steering, offered parent/child relationships, distinct IDs and complete coverage
of the reachable pool; the fixed R1 answer is still checked on every submission.
The test now asserts no plan ID warning and null visit IDs with the existing
`assertNoPlanIdWarning` helper. This directly tests Amendment 3 clarification
(32): an override disables steering only on its own question.

Kept the neighboring exhaustion tests unchanged. In particular,
`exhaustingAllOfferedBranchesRestoresTheOrdinaryWeightsAndCountsReusedIds`
uses nonempty branches and controlled ordinary weights, so its reuse count
does follow from the spec. The previously adjudicated corrections for
Disputes 1 and 2 remain present and unchanged. No new spec assumption or
fixture change is needed.

### Verification

Ran `.\mvnw.cmd -o -q test`; it exited 1 at `testCompile`. A diagnostic
`-e test-compile` run confirmed `java.nio.file.AccessDeniedException` for
`.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar`. The full Maven suite
could not run; this limitation is also recorded in the questions file.

Adapted the existing offline diagnostic compiler and JUnit launcher under
`.codex-runs/fieldwork-dispute3/`. All eight Amendment 3 test/support sources
compiled successfully with `--release 17` against existing compiled project
APIs. JUnit ran all 57 cases in `FieldworkAmendment3ViabilityTest`,
`FieldworkAmendment3FallbackTest` and `FieldworkAmendment3RandomnessTest`:
57 passed, none failed, skipped or aborted, and no containers failed.
This supplements, but does not establish, a successful Maven build. Logs are
`maven-test.log`, `maven-detail.log`, `memory-compile.log` and `junit.log`
in that diagnostic directory.

No production source was read or changed, no dependency or build configuration
was changed, and no commit was made.

## Dispute 4: a reuse count that depends on an ordinary draw (Amendment 4)

`FieldworkAmendment4WarningsTest.twoMissingColumnsProduceTwoWarningsAfterOverflowAndReusedIdWarnings`
(line 39) runs 3 submissions, one enumerator, one interview a day, with
`single-village.csv` (village `A` in district `D1` only) and
`two-households.csv` (`A01` in `A`, `B01` in `B`, which no district
offers). Only one id, `A01`, is reachable. The test expects the reuse
warning to give 2, i.e. submissions 2 and 3 both reuse `A01`. The other
assertions (overflow warning first, two column warnings last, four
warnings, unmodifiable list) pass.

Submissions 2 and 3 are each the first interview of a new day, so their
place is drawn as in Amendment 3; no district is viable, so the district
is "answered as before", an ordinary draw among `D1`, `D2` and `D3`. The
seeded draw gives `D1` for submission 2 (village `A`, id `A01` reused)
and `D2` for submission 3: `D2` offers no village, so the id question
offers no choice, no id is received and none is reused (Clarification of
Amendment 2, point 21). The warning then gives 1. Whether it gives 1 or 2
depends on that ordinary draw, which no amendment prescribes. This is
the situation of Dispute 3.

Requested: keep the warning's position (second, after the overflow
warning) and its field, but check its count against the submissions
themselves (the number of submissions whose id was received by an
earlier one), or accept 1 or 2; keep every other assertion.

## Adjudication of Dispute 4 (2026-10-31)

### Reuse count after exhaustion: upheld; make the warning scenario deterministic

The original unconditional count of two reused IDs is wrong. Amendment 4
starts each new day's place as in Amendment 3, which restores ordinary
answering when no offered choice is viable. Amendment 2 clarification (21)
says that an empty offered list receives no ID; clarification (22) counts
only an accepted answer. Exhausting the reachable pool therefore does not
itself imply that each later submission reuses an ID.

The fixtures confirm that districts D1, D2 and D3 are offered, but only D1
has a village (A), whose only household is A01. B01 belongs to village B,
which is never offered. After A01 has been received, an ordinary district
draw may reach an empty branch. The spec prescribes neither the reported
seed's particular draws nor a minimum of one reuse: both later draws could
reach empty branches. Merely accepting one or two would retain an unsupported
assumption, as would requiring four warnings without ensuring a reuse occurs.

Changed only this test's configuration to give district a fixed value of D1,
and added an assertion that the three accepted ID answers are A01, A01, A01.
Amendment 3 clarification (32) disables steering only on the overridden
question. The village has no such override, so Amendment 4 still applies
and its missing-coordinate-column diagnostics remain required. With D1
fixed, the village offers A and the ID offers A01 on every submission,
making exactly two reused submissions a consequence of the fixture and spec.

All original warning assertions are retained: four warnings, overflow first
with three actual days and one configured day, the answer-field reuse warning
second with count two, exactly one warning for each missing column/file pair
afterward, and an unmodifiable warnings list. No production-specific draw
sequence or warning wording is assumed. The existing adjudications of
Disputes 1, 2 and 3 remain unchanged; no new spec ambiguity or fixture change
is needed.

### Verification

Ran `.\mvnw.cmd -o -q test`; it exited 1 at `testCompile`. A diagnostic
`-e test-compile` run confirmed `java.nio.file.AccessDeniedException` for
`.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar`. The full Maven suite
could not run; this limitation is also recorded in the questions file.

Adapted the existing offline diagnostic compiler and JUnit launcher under
`.codex-runs/fieldwork-dispute4/`. All ten Amendment 4 test/support sources
compiled successfully with `--release 17` against existing compiled project
APIs. JUnit ran all 94 cases in `FieldworkAmendment4PlaceTest`,
`FieldworkAmendment4MoveTest`, `FieldworkAmendment4LocationTest`,
`FieldworkAmendment4WarningsTest` and `FieldworkAmendment4RandomnessTest`:
94 passed, none failed, skipped or aborted, and no containers failed.
This supplements, but does not establish, a successful Maven build. Logs are
`maven-test.log`, `maven-detail.log`, `memory-compile.log` and `junit.log`
in that diagnostic directory.

No production source was read or changed, no dependency or build configuration
was changed, and no commit was made.

## Dispute 5: outlier tests that need revisits while every submission is a target (Amendment 7)

`FieldworkAmendment7ProtectionTest.outlierTargetsLeaveReplayedNumbersAloneAndMayChangeQuestionsAfterAvailability`
(line 90) and
`FieldworkAmendment7ProtectionTest.aRevisitWithOnlyAReplayedNumericCandidateGetsNoOutlierRecordForIt`
(line 102) run with `problems(1)`: an outlier rate of 1, so every one of
the `N` submissions is an outlier target (spec 14: counts are computed from
`N`). By spec 14, Amendment 10 ("Targets"), a problem's target always finds
its household at its first visit and is never a revisit, and the
clarification of that amendment adds that the visit rates do not change
which submissions are targets (J6). A plan whose every submission is a
target therefore has no failed visit and no revisit. The first test then
fails its first assertion (an outlier on `after` at an `attempt() > 1`),
and the second fails `assertReplayedAndUnrecorded` ("many protected answers
must be exercised": no revisit at all). The questions file (57) already
notes that these runs have no revisits; the Clarification of Amendment 7
now states it.

Requested: give these two tests an outlier rate below 1 (for example 0.5,
or a value that leaves enough submissions free to be revisited), and
assert outliers at revisits only where spec 14 allows them (an outlier
moved from a target with no eligible question); keep the protection
assertions: a repeated answer is unchanged and has no outlier record.

## Adjudication of Dispute 5 (2026-11-08)

### Point 1: outliers after availability at revisits — upheld; exercise relocation

`outlierTargetsLeaveReplayedNumbersAloneAndMayChangeQuestionsAfterAvailability`
is wrong under the Clarification of spec 13 Amendment 7 and spec 14
Amendment 10 (Targets, J3 and J6). At rate 1 every submission is a target,
each target is a found first visit, and no revisit can occur. Reducing the
rate alone would not justify its positive assertion either: the original
fixture offers eligible numeric questions at every target, so those outliers
have no reason to move to revisits.

Renamed it to
`relocatedOutliersLeaveReplayedNumbersAloneAndChangeQuestionsAfterAvailability`.
It now uses 160 submissions and an outlier rate of 0.5, leaving non-target
interviews available for failed visits and revisits. The identity question's
constraint accepts only 10–20 at a first visit and permits outliers at later
visits; its ordinary drawing range remains 10–20. The question after
availability is relevant only at revisits. Consequently no target has an
eligible outlier question, and spec 14 Amendment 2 requires attempted
relocation to later non-target submissions. Amendment 10 J3 preserves those
submissions' own visit outcomes.

The test requires an actual outlier on `after` at a revisit, checks that every
problem record is such an outlier and matches the stored answer, and retains
the checks that each revisit's identity equals its household's first answer
and has no new problem record. Its constraint would allow an identity outlier
at a revisit, so replay protection is necessary. No particular target numbers
or random draw sequence are assumed.

### Point 2: a revisit with only replayed identification — upheld; retain protection

`aRevisitWithOnlyAReplayedNumericCandidateGetsNoOutlierRecordForIt` has the
same invalid rate-one precondition. It now also uses 160 submissions, rate
0.5, and the identity constraint described above. There is no post-availability
numeric question. Targets cannot accept outliers, and relocation cannot change
the only numeric candidate at a revisit because it is replayed identification.
The survey id and visit number remain protected by their own spec rules.

Removed the original positive assertion requiring an outlier on a first
visit, which is incompatible with this relocation fixture. The test instead
requires an empty answer key, while retaining first-answer equality and no
record for every revisited identity. Both corrected tests retain the helper's
requirement of at least ten revisits, so protection cannot pass vacuously.
The first test supplies the positive control that relocated outliers can
actually reach an unprotected question at a revisit.

Earlier adjudications remain unchanged. No new spec assumption is needed;
the superseded interpretation in questions-file point 57 is corrected by
the clarification, as recorded in an appended note there.

### Verification

Ran `.\mvnw.cmd -o -q test`; Maven failed at `testCompile`. A diagnostic
`-e test-compile` run exited 1 and confirmed `java.nio.file.AccessDeniedException`
for `.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar`. The full Maven
suite could not run; this limitation is also recorded in the questions file.

Adapted the existing offline diagnostic compiler and JUnit launcher under
`.codex-runs/fieldwork-dispute5/`. All twelve Amendment 7 test/support sources
compiled successfully with `--release 17` against the existing compiled
project APIs. JUnit ran all 64 cases in the six `FieldworkAmendment7*Test`
classes: all passed, none skipped or aborted, and no containers failed.
This supplements, but does not establish, a successful Maven build. Logs are
`maven-test.log`, `maven-detail.log`, `memory-compile.log` and `junit.log`
in that diagnostic directory. `git diff --check` also passed.

No production source was read or changed, no dependency or build configuration
was changed, and no commit was made.

## Dispute 6: whole minutes after the form's own finalisation (Amendment 8)

`FieldworkAmendment8TimingTest.metadataUploadAndDurationFollowTheSecondFinalisationButStartAndOnceAreFrozen`
(line 31) runs 32 submissions by 2 enumerators and requires, for every
corrected submission, a whole number of minutes between its own first
finalisation (`first.end()`) and its reopening. Amendment 8 ("When") counts
the evening wait from the latest first finalisation of the enumerator's
interviews that day, which is another submission's for all but the last
interview of the day, and queued forms from the previous one's second
finalisation. The seconds of those times differ, so a residual is expected
(the run fails with 53 seconds). The class's
`feasibleImmediateAndEveningSessionsAreEquallyLikelyAndEveningsAreQueuedPerEnumerator`
measures each wait from the right time and passes.

Requested: in that assertion, only require that the reopening is at least
one minute after the submission's own first finalisation; keep every other
assertion.

## Adjudication of Dispute 6 (2026-12-22)

**Upheld.** Amendment 8 (“When” and its clarification) measures an immediate
wait from the form's own first finalisation. The first evening wait runs
from the enumerator's latest first finalisation that day. Each later
evening wait runs from the preceding queued form's second finalisation.
Those times can differ in their seconds, so a valid evening reopening can
leave residual seconds when measured from the form's own first finalisation.

Changed `metadataUploadAndDurationFollowTheSecondFinalisationButStartAndOnceAreFrozen`
to compare the reopening time directly with the form's first finalisation
plus one minute. Equality is allowed. This preserves the minimum delay for
every reopening without imposing whole minutes from the wrong starting
time. All other assertions remain unchanged, including the separate
checks of immediate, first evening and queued delays.

## Dispute 7: conditions that do not parse (Amendment 9)

`FieldworkAmendment9ConditionTest.aMalformedExpressionCountsAsFalseAndWarnsOnEachSubmission`
and `FieldworkAmendment9ConditionTest.directWalkDoesNotEvaluateCorrectionConditions`
read a configuration whose `if` does not parse (unbalanced parentheses) and
expect it to be accepted. While these tests were being written, spec 04,
Amendment 18 was corrected: such a condition is an error of the
configuration at `corrections[0].if`, as for the `if` of a field's rule
(spec 04, Amendment 3, "Expressions"; checked by
`SimulationConfigAmendment18ErrorsTest`). `ConfigParser` therefore refuses
these configurations.

Requested: in both tests, use a condition that parses but cannot be
evaluated (for example one that calls an unknown function), and keep every
other assertion.

## Adjudication of Dispute 7 (2026-12-22)

1. **Upheld for `aMalformedExpressionCountsAsFalseAndWarnsOnEachSubmission`.**
   Amendment 9's clarification says the configuration reader rejects a
   condition that fails to parse. It explicitly includes unknown functions
   among evaluation errors. Replaced `1 + (` with `unknownFunction(.)` and
   renamed the test to match. The assertions still require unchanged answers,
   a warning on each submission and three misses in the plan's report.

2. **Upheld for `directWalkDoesNotEvaluateCorrectionConditions`.**
   The same syntax error prevented the test from reaching either walk.
   Amendment 8 says a standalone `walk(number, visit)` never corrects, and
   Amendment 9 leaves that rule in place. Using `unknownFunction(.)` lets
   the comparison check that the standalone walk neither warns about the
   condition nor applies the separate marker correction.

# Dispute: an optional choice that a correction makes unavailable

`FieldworkAmendment8LogicTest` expects `stop`, a question with a choice filter
that is not required, to get a new answer when `route` is corrected. Amendment 10
sends such answers to spec 07, Amendment 19: the answer is erased at finalisation
and only a required question is answered again. So
`choiceNoLongerInTheFilteredListIsReplacedFromTheNewList` should find a blank, and
`editingTimeIncludesEachReplacementAndNewAnswerButNoUntouchedQuestion` should not
count the time of that answer.

## Adjudication of the optional choice dispute (2026-12-30)

1. **Upheld for the filtered choice.** Spec 13 Amendment 10 applies spec 07
   Amendment 19 (“Finalisation erases”). In `branch.xml`, `stop` is optional
   and its itemset filters by route without `search()` or `random()`. Changing
   the route from 1 to 2 removes `North` from the list. The question stays
   blank even though `South` is available. Renamed the test to
   `optionalFilteredChoiceIsClearedWhenTheCorrectedRouteNoLongerOffersIt`
   and checked the original answer, corrected route and blank final answer.

2. **Upheld for editing time.** Amendment 8 charges question time for each
   answer given during reopening. Clearing `stop` gives no answer, so
   `editingTimeIncludesEachReplacementAndNewAnswerButNoUntouchedQuestion`
   now excludes its 240 seconds. The corrected `route` (120 seconds), newly
   relevant `after` (180) and constraint-driven replacement of `quantity`
   (300) total 600 seconds, plus the unchanged 30–180 seconds for reopening.
