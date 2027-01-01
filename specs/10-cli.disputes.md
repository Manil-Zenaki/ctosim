# Disputes — spec 10 (command line)

## Dispute 1: the runaway fixture cannot fail within the test's 45 seconds

`CliFailureTest.walkNavigationLimitFailureReturnsOneWithoutAReport` runs
the CLI on `runaway.xml`, a counted repeat of 100 005 instances of one
read-only question, in a child JVM that must finish within 45 seconds.
The walker stops at the 100 000-step limit (spec 07) as required, at
`/data/row[50000]/note[1]`, but reaching it takes about 50 seconds on the
owner's machine: JavaRosa's navigation slows down with the size of a
repeat (each step costs more as instances accumulate), so the time grows
roughly with the square of the number of instances crossed. The result
(status 1, a message naming the submission, no report) is correct; only
the harness timeout is exceeded.

Requested change: keep the test's assertions but reach the step limit
with fewer repeat instances, for example several read-only questions per
instance (ten notes per row and a count of 10 001 reach 100 000 steps
around row 5 000), so that the run is well within the timeout.

## Adjudication

### Dispute 1: accept the fixture change; keep the assertions

Spec 10 requires status 1 when a walk fails, an error naming the failed
file or step, no standard output on failure, and a run report only when
the run completes. The disputed test's assertions enforce those rules
and remain unchanged. The referenced spec 07 requires a walk exceeding
100000 navigation steps to fail, but neither spec imposes a 45-second
runtime limit. That timeout is a harness safeguard, as already stated in
question 12; timing out alone does not establish a contract violation.

Changed `runaway.xml` to 10001 counted repeat instances containing ten
read-only notes each, and updated its field catalog to match. The 100010
question visits alone exceed the navigation limit without depending on
an exact count of repeat-navigation events or a particular failure path.
The fixture still exercises the CLI's handling of a walk failure while
reducing the repeat-instance workload. The shared timeout is unchanged.
Question 12 now describes the revised fixture. No implementation source
was read or modified.

Validation: `mvnw.cmd -o -q test` was attempted but could not complete
test compilation because of `AccessDeniedException` on the cached
`commons-io-2.5.jar`; an `-e` retry confirmed the cause. The existing
diagnostic compiler successfully compiled all seven CLI test/support
sources with `--release 17` against cached binaries. The existing
diagnostic JUnit launcher then ran all 138 CLI tests: all passed, none
were skipped or aborted, including the disputed test with the unchanged
45-second child-process timeout. Logs are under `.codex-runs/`:
`cli-dispute-maven.log`, `cli-dispute-compile.log`, and
`cli-dispute-junit.log`. The diagnostic run is supplementary validation,
not a successful Maven build.

## Dispute 5: fictitious files read with the export parser; integer keys (Amendment 2)

1. Ten tests of `CliAmendment2PipelineTest` and `CliAmendment2ReportTest`
   (for example `generatedFilesAreWrittenExactlyWithTheDefaultSeed`,
   `anExistingFileWinsOverInventionWhileTheOtherMissingFileIsStillBuilt`,
   the four `anyExplicitAnswerOverrideTakesPrecedenceOverSuggestedKeys`
   cases) read `attachments/<name>.csv` through
   `SurveyCtoExporterTestSupport.csv`, which asserts "CSV must not have a
   final line feed". That rule belongs to SurveyCTO exports (spec 08).
   The fictitious files follow spec 12, "Content of a file": "lines end
   with LF", confirmed by assumption 3 of `12-fake-attachments.questions.md`
   ("the final CSV record is terminated by LF"), and the spec 12 tests
   require that final LF. The CLI tests should read these files with a
   parser that accepts the final LF, as spec 12 requires them to have it.
2. `integerKeySuggestionsHaveExactlyTheSpecifiedTextsOverrideSemantics`:
   assumption 21 of `10-cli.questions.md` pointed out that `texts` has no
   effect on an integer question, so integer keys could never match. The
   amendment's step 3 is now amended: a question whose keys are row
   numbers `1` to `N` is answered as if the configuration gave it
   `{"min": 1, "max": N}`. The test should check that semantics (answers
   within 1 to N, lookups succeeding).

## Adjudication of Dispute 5 (2026-10-17)

### Point 1: accept; use the fictitious-file CSV contract

Spec 10 Amendment 2 writes the content supplied by spec 12. Spec 12's
"Content of a file" and its clarification explicitly require a final LF.
The export helper's prohibition on a final LF therefore imposed the wrong
contract on these attachments.

Added `CliAmendment2Support.fictitiousCsv`: it requires the final LF,
removes just that record terminator, and delegates cell parsing to the
existing independent CSV reader. BOM, quoting, embedded cell line breaks,
and row-width checks remain intact. Both `lookup` (used by the pipeline
and report tests) and the direct attachment row-count assertion now use
this adapter. Export parsing remains unchanged, and attachment bytes are
still compared exactly against `FakeAttachments.files()`.

### Point 2: accept; replace the superseded integer-text expectation

Amendment 2 step 3 now expressly gives integer row-number keys a field
range of `min: 1, max: N`; its clarification rejects the former assumption
21. Renamed the test to
`integerKeySuggestionsUseOneThroughNRangeAndLookupsSucceed`. It checks
that the no-level attachment has 50 data rows, every exported integer key
is in `1..N`, and each calculated lookup matches its generated CSV row.
The global integer range remains fixed at 700, outside the generated keys,
so ignoring the injected range cannot satisfy these assertions.

The public-pipeline oracle now accepts the fixture's integer key question
names and supplies the numeric range for those questions, retaining
`texts` for text questions and preserving any existing field entry. The
test still compares all export bytes against that public pipeline. Updated
question 21 to record the amended contract instead of the obsolete assumption.

### Previously adjudicated Dispute 1: retain the current test and fixture

The current runaway fixture already contains 10001 repeat instances with
ten read-only questions each, as the earlier adjudication requested. Its
status-1, error-step, empty-stdout and absent-report assertions follow
spec 10's failure rules. No further change is needed; the 45-second timeout
remains a harness safeguard rather than a specification requirement.

### Validation

- `mvnw.cmd -o -q test` stopped during test compilation. A diagnostic
  `-e` retry confirms `AccessDeniedException` for the cached
  `.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar`. Logs are
  `.codex-runs/cli-dispute5-maven.log` and
  `.codex-runs/cli-dispute5-maven-detail.log`.
- The existing diagnostic compiler successfully compiled all 12 CLI and
  support sources with `--release 17` against cached binary dependencies.
  Log: `.codex-runs/cli-dispute5-compile.log`.
- The existing diagnostic JUnit launcher executed all 48 Amendment 2 cases:
  47 passed, one failed, none skipped or aborted, and no container failures.
  The corrected integer-key test passed. Log:
  `.codex-runs/cli-dispute5-junit.log`.
- The remaining failure is
  `xlsformConversionPrecedesGenerationAndItsWarningsAndFileOrderArePreserved`:
  the report lists `form.xml` and `form.fields.json` before the generated
  attachment paths. Keep this assertion: Amendment 2 inserts the generated
  attachment entries after the long exports, ahead of the converted-form
  entries in the otherwise unchanged base order. The CSV fix lets this test
  reach that independent ordering assertion.

The diagnostic compilation and execution are supplementary validation,
not a successful Maven build. No production source was read or modified,
no dependency or build configuration was changed, and no commit was made.

## Dispute 6: tests that rebuild a run with `FormWalker.walk(k)` (Amendment 4)

Amendment 4 makes a run simulate through the fieldwork plan:
`new Fieldwork(form, config).walkAll()` instead of `FormWalker.walk(k)`
for each `k`, so the submissions now have planned enumerators, start
times and locations. Four earlier tests build their expected exports by
calling `FormWalker.walk(n)` for `n` = 1 to N, and compare them byte for
byte with the run's:

- `CliRunTest.exportedBytesEqualWalkingSubmissionsOneThroughNWithEffectiveConfiguration`
  (line 196; its oracle is lines 192-194);
- `CliAmendment2PipelineTest.injectingKeysPreservesOtherSettingsAndExplicitFieldsExactly` (line 145),
  `integerKeySuggestionsUseOneThroughNRangeAndLookupsSucceed` (line 176) and
  `merelyNamingAFieldInConfigurationSuppressesSuggestedTexts` (line 131),
  whose oracle is `CliAmendment2Support` lines 113-115.

Each fails on the first differing line of the wide export (the
`SubmissionDate`, `starttime`, `endtime` and enumerator columns). The
Amendment 4 tests already compare runs with `Fieldwork.walkAll()` on the
same inputs (assumption 31), and they pass.

Requested: build these oracles with `new Fieldwork(form,
config).walkAll()`, keeping what each test checks.

## Adjudication of Dispute 6 (2026-10-23)

Accept all four oracle corrections. Amendment 4 explicitly replaces the
CLI's independent `FormWalker.walk(k)` calls with
`new Fieldwork(form, config).walkAll()`. Its clarification confirms the
public plan as the comparison oracle on the same inputs (assumption 31).
Thus the old expected submissions are no longer specified CLI behavior;
requiring their export bytes would reject the newly required plan.

- `exportedBytesEqualWalkingSubmissionsOneThroughNWithEffectiveConfiguration`:
  replace the walker and loop with a `Fieldwork` using the same loaded
  form and configuration with submissions 3 and seed 42. Rename the test
  to `exportedBytesEqualFieldworkPlanWithEffectiveConfiguration`. Keep
  all wide/long export comparisons, the server setting, and the distinct
  instance-ID assertion.
- `injectingKeysPreservesOtherSettingsAndExplicitFieldsExactly`: correct
  its shared `assertPublicPipeline` oracle to call `Fieldwork.walkAll()`.
  Preserve suggested-key injection before constructing the plan, all
  unrelated settings and explicit fields, effective seed/count, the
  independent media reload, all export comparisons, and the assertions
  that the input configuration is unchanged and its settings are reported.
- `integerKeySuggestionsUseOneThroughNRangeAndLookupsSucceed`: use that
  same corrected oracle. Keep the 50-row attachment assertion, every
  integer answer's `1..N` range check, successful lookup checks, and export
  comparisons. Amendment 4 does not repeal Amendment 2's integer-key rule.
- `merelyNamingAFieldInConfigurationSuppressesSuggestedTexts`: use that
  same corrected oracle. Keep the independent check that exported keys
  are nonempty and outside the generated keys, and the export comparisons.
  The confirmed Amendment 2 rule that any existing `fields` entry blocks
  suggested answers remains unchanged.

Only the two oracle locations needed code changes. Updated the questions
file's renamed-test reference and noted that Amendment 4 supersedes its
earlier walker-oracle description. No new contract assumptions are needed.

### Earlier disputed points: retain the adjudicated tests

Dispute 1 already has the reduced-repeat fixture (10001 rows of ten
read-only notes); keep its failure assertions and existing timeout. Spec
10 requires status 1 for a failed walk and no report for an incomplete run,
without specifying a runtime limit. Dispute 5 point 1 already uses the
fictitious-file CSV adapter accepting and checking the final LF; keep it,
since generated attachments follow spec 12, not the export CSV contract.
Dispute 5 point 2 already checks the amended integer range and successful
lookups; keep those assertions. Its only further change is the shared
fieldwork oracle described above. No fixture changes are needed.

### Validation

- `mvnw.cmd -o -q test` stopped during test compilation. An `-e` retry
  confirms `java.nio.file.AccessDeniedException` for the cached
  `.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar`. Logs:
  `.codex-runs/cli-dispute6-maven.log` and
  `.codex-runs/cli-dispute6-maven-detail.log`.
- The existing diagnostic compiler successfully compiled all 19
  CLI/support sources with `--release 17` against cached binary APIs and
  dependencies. Log: `.codex-runs/cli-dispute6-compile.log`.
- The diagnostic JUnit launcher ran `CliRunTest`, `CliFailureTest`,
  `CliAmendment2PipelineTest`, and `CliAmendment2ReportTest`: all 80 tests
  passed, with none skipped or aborted and no container failures. This
  includes all four tests in Dispute 6 and the earlier runaway, attachment
  CSV, integer-key, and file-order checks. Log:
  `.codex-runs/cli-dispute6-junit.log`.
- `git diff --check` passes. Diagnostic compilation and execution are
  supplementary validation, not a successful Maven build or full-suite run.

No production source was read or modified, no dependencies or build
configuration were changed, and no commit was made.

## Dispute 7: problem settings that only name the seven fieldwork rates (Amendment 5, superseded by spec 04 Amendment 7)

**Tests:** in `CliAmendment5ActivationTest`, `CliAmendment5LifecycleTest`
and `CliAmendment5ReportTest`, every test whose configuration builds its
`problems` object with `CliAmendment5Support.only(name, rate)`:
`allZeroRatesStillWriteHeaderAndZeroSummariesEvenWithFlag` (both
cases), `rerunReplacesExistingKeyThenZeroRatesTruncateItToHeader`,
`effectiveSeedCountAndIdReachTheProblemPlanAndAllExports` (both cases),
`enabledButIneligibleProblemsWriteHeaderAndReportActualZeroWithWarnings`,
`fallbackWarningsAreRetainedAfterSubmissionWarningsAndDoNotCountAsInjectedProblems`
and `summaryCountsDistinctAffectedSubmissionsRatherThanDurationRecords`
(three cases).

**Spec:** spec 04 Amendment 7 adds two keys to the `problems` object,
`outliers` (default 0.02) and `faults` (default all three), and says
that `"problems": {}` in a file has `outliers` 0.02 and the three faults.
As for the seven rates of Amendment 6, a key left out of the object takes
its default. Spec 14 Amendment 1 then injects outliers and faulty
enumerators.

**What the tests do:** `only(name, rate)` sets the seven rates of
Amendment 6 (all 0, or one of them) and leaves `outliers` and `faults`
out. Under Amendment 7 such a configuration asks for outliers at 0.02
and for the three faults. The tests then expect what was true before
Amendment 7: a header-only key when the seven rates are 0, exactly two
duration records per affected submission, a count of affected
submissions limited to the named problem. The failures show the key
holding `tooFast` records (`expected: <3> but was: <6>`, a header
followed by `tooFast` rows where only the header was expected).

**Why the tests are superseded:** they were right for Amendment 6 alone;
Amendment 7 changed what a `problems` object without `outliers` and
`faults` means. The behaviour they check (activation, header-only key,
counts of distinct submissions, warnings, file order) is unchanged once
the configuration asks for no outliers and no faults.

**Requested change:** make `only(name, rate)` also set `"outliers": 0`
and `"faults": []` (unless the test means to inject them), keeping every
assertion.

## Adjudication of Dispute 7 (2026-10-24)

Accept the fixture correction for every disputed case; keep all assertions.
Spec 04 Amendment 7 adds default-enabled outliers and enumerator faults to
the JSON `problems` object. Its clarification applies the existing default
rules to the new keys. The compatibility constructor with seven rates
disables those additions, but these tests construct JSON, so that constructor
rule does not apply. Spec 14 Amendment 1 injects the additional problems;
spec 10 Amendment 5 still reports all records from the resulting plan.
Consequently, setting only the seven original rates to zero no longer
requests a run without injected problems.

Changed `CliAmendment5Support.only(name, rate)` to set `outliers` to 0 and
`faults` to an empty array before applying the named rate. This restores
the helper's intended isolation of the original fieldwork problems.

- `allZeroRatesStillWriteHeaderAndZeroSummariesEvenWithFlag` (both cases):
  retain the header-only key, zero summaries, clean-export comparison and
  file-list checks. Spec 10 Amendment 5 explicitly requires an enabled
  all-zero configuration to write a key and report zero; the corrected
  fixture now explicitly disables every problem, including faults.
- `rerunReplacesExistingKeyThenZeroRatesTruncateItToHeader`: retain the
  replacement, truncation, zero-summary and unrelated-file assertions.
  The second run now requests no problems, while keeping injection enabled.
- `effectiveSeedCountAndIdReachTheProblemPlanAndAllExports` (both cases):
  retain the effective-option, public-plan, export, summary and household
  field assertions. The fixture intends only reinterviews; default faults
  would add records for other fields and invalidate that premise.
- `enabledButIneligibleProblemsWriteHeaderAndReportActualZeroWithWarnings`:
  retain the empty key, zero count and warnings assertions. The single
  submission cannot supply a resent pair, and the corrected configuration
  no longer enables other eligible problems.
- `fallbackWarningsAreRetainedAfterSubmissionWarningsAndDoNotCountAsInjectedProblems`:
  retain the empty key, zero count and exact warning-order comparisons.
  The fixture enables only reinterview and travel, whose prerequisites it
  lacks; unrelated faults must be disabled for that premise to hold.
- `summaryCountsDistinctAffectedSubmissionsRatherThanDurationRecords`
  (all three cases): retain the two duration records per affected
  submission, distinct-submission counts, ordering, summary and file-list
  checks. The corrected fixture enables only short-duration problems;
  `tooFast` records are no longer implicitly requested.

Other callers of this helper also intend isolated original problems and
receive the same correction. Tests that intentionally exercise defaults,
including empty/partial JSON objects and the flag with no `problems`
setting, do not use this helper and remain unchanged. No new specification
assumptions are needed. Earlier adjudications remain unchanged.

### Validation

- `mvnw.cmd -o -q test` stopped during test compilation. An `-e` retry
  confirmed `java.nio.file.AccessDeniedException` for the cached
  `.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar`. Logs:
  `.codex-runs/cli-dispute7-maven.log` and
  `.codex-runs/cli-dispute7-maven-detail.log`.
- The existing diagnostic compiler compiled all 26 CLI/support sources
  with `--release 17` against cached binary dependencies. Log:
  `.codex-runs/cli-dispute7-compile.log`.
- The existing diagnostic JUnit launcher executed all three Amendment 5
  test classes: 50 tests passed, none failed, skipped or aborted, and no
  container failures. This includes every disputed case and the unchanged
  default-activation tests. Log: `.codex-runs/cli-dispute7-junit.log`.
- `git diff --check` passed. Diagnostic compilation and execution are
  supplementary validation, not a successful Maven build or full-suite run.

No production source was read or modified, no dependency or build
configuration was changed, and no commit was made.

## Dispute 8: problem settings without `leftOpen` (Amendment 5, superseded by spec 04 Amendment 9)

**Tests:** `CliAmendment5ActivationTest.allZeroRatesStillWriteHeaderAndZeroSummariesEvenWithFlag`
(both cases), `CliAmendment5LifecycleTest.effectiveSeedCountAndIdReachTheProblemPlanAndAllExports`
(both cases), `CliAmendment5LifecycleTest.rerunReplacesExistingKeyThenZeroRatesTruncateItToHeader`,
`CliAmendment5ReportTest.enabledButIneligibleProblemsWriteHeaderAndReportActualZeroWithWarnings`,
`CliAmendment5ReportTest.fallbackWarningsAreRetainedAfterSubmissionWarningsAndDoNotCountAsInjectedProblems`,
`CliAmendment5ReportTest.summaryCountsDistinctAffectedSubmissionsRatherThanDurationRecords`.

**Spec:** spec 04 Amendment 9 adds `leftOpen` to the `problems` object,
0.02 by default, and "a `problems` object without the key" has
`leftOpen` 0.02; spec 14 Amendment 3 injects it. This is the same change
as in Dispute 7 for `outliers` and `faults`.

**What the tests do:** `CliAmendment5Support.only(name, rate)` (as fixed
in Dispute 7) sets the seven fieldwork rates, `outliers` 0 and `faults`
`[]`, but not `leftOpen`, so the runs inject forms left open and the
counts, header-only keys and records the tests expect no longer hold.

**Requested change:** make `only(name, rate)` also set `"leftOpen": 0`
(unless the test means to inject it), keeping every assertion.

## Adjudication of Dispute 8 (2026-10-25)

Accept the fixture correction for all disputed cases; keep every assertion.
Spec 04 Amendment 9 explicitly gives a JSON `problems` object without
`leftOpen` the rate 0.02. Its compatibility constructors give 0, but these
tests build JSON, so that exception does not apply. Spec 14 Amendment 3
injects the new problem and produces answer-key records. Spec 10 Amendment
5 still reports all problems from the fieldwork plan and counts distinct
affected submissions. The omitted key therefore invalidated the fixtures'
premise that only the named problems were enabled.

Changed `CliAmendment5Support.only(name, rate)` to put `leftOpen: 0` before
applying the named rate. This disables the new default while still allowing
an explicit `only("leftOpen", rate)` call to request it.

- `allZeroRatesStillWriteHeaderAndZeroSummariesEvenWithFlag` (both cases):
  keep the header-only key, zero summaries, clean-export comparison and
  file-list check. The fixture now explicitly disables every problem,
  matching Amendment 5's all-zero rule even when the flag is present.
- `effectiveSeedCountAndIdReachTheProblemPlanAndAllExports` (both cases):
  keep the effective-option, public-plan, export, count and household-field
  assertions. The fixture requests only reinterviews; an implicit
  `leftOpen` problem would produce records for a different field.
- `rerunReplacesExistingKeyThenZeroRatesTruncateItToHeader`: keep key
  replacement and truncation, zero summaries and preservation of the
  unrelated file. The second run now actually requests zero problems.
- `enabledButIneligibleProblemsWriteHeaderAndReportActualZeroWithWarnings`:
  keep the header-only key, zero count and warning checks. The single
  submission cannot provide a resent pair; no additional eligible problem
  should be enabled by this fixture.
- `fallbackWarningsAreRetainedAfterSubmissionWarningsAndDoNotCountAsInjectedProblems`:
  keep the empty key, zero summaries and exact warning-order comparisons.
  The fixture enables only reinterview and travel and lacks their
  prerequisites. An unrelated `leftOpen` target would defeat that premise.
- `summaryCountsDistinctAffectedSubmissionsRatherThanDurationRecords`
  (all three cases): keep the two duration records per affected submission,
  distinct-submission count, record order, summaries and file-list checks.
  The fixture now isolates short-duration problems as intended.

Other helper callers also isolate named problems and receive the same
correction. Default-activation tests using an empty or partial JSON object,
or the flag without a `problems` setting, remain unchanged and continue to
exercise the current defaults. Earlier adjudications remain unchanged;
no new contract assumptions are needed.

### Validation

- `mvnw.cmd -o -q test` stopped during test compilation. An `-e` retry
  confirmed `java.nio.file.AccessDeniedException` for the cached
  `.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar`. Logs:
  `.codex-runs/cli-dispute8-maven.log` and
  `.codex-runs/cli-dispute8-maven-detail.log`.
- The existing diagnostic compiler compiled all 26 CLI/support sources
  with `--release 17` against cached binary dependencies. Log:
  `.codex-runs/cli-dispute8-compile.log`.
- The existing diagnostic JUnit launcher ran all three Amendment 5 test
  classes: 50 tests passed, none failed, skipped or aborted, and no
  container failures. This includes every disputed case and the unchanged
  default-activation tests. Log: `.codex-runs/cli-dispute8-junit.log`.
- `git diff --check` passed. Diagnostic compilation and execution are
  supplementary validation, not a successful Maven build or full-suite run.

No production source was read or modified, no dependencies or build
configuration were changed, and no commit was made.

## Dispute 9: a fictitious attachment ends with a line feed

**Tests:** `CliBackCheckInputsTest.fillsBackCheckOnlyFileWhetherOrNotTheSurveyNeededFakes`,
both cases (`true` at the first `csv(shared)`, `false` at `csv(extra)`).

**Spec:** spec 12, "File content" and its clarification of question 3 ("the
last line ends with LF"). Spec 08, "CSV text" (no line feed after the last
row), is about exports, not about the files invented for the form.

**Position:** the test reads files of `attachments/` that `--fake-attachments`
invented with the helper `csv(...)` (and `column(...)`, which calls it). That
helper asserts that the text has no final line feed, as for an export. The
invented files must have one, which `CliAmendment2Support` already asserts for
the same files ("Spec 12 requires a final LF in fictitious attachments"). The
two cases fail on "CSV must not have a final line feed" before they check
anything of Amendment 8. The rest of what the test checks is not disputed:
the number of rows, the bytes shared with a run without the option, the
values looked up by the back-check, the warnings and the report. The copies of
real files of the media directory keep their own bytes, with or without a
final line feed.

## Adjudication of Dispute 9

Accept the parser correction for both cases. Spec 10 Amendment 8 extends
the fictitious attachments of Amendment 2 to files needed only by the
back-check. Spec 12 requires a final LF on every generated file. Spec 08
forbids it on the wide export. Both the row count and the lookup in the
test used the export reader on generated files.

- With `missingShared=true`, read both `z_people.csv` and `only_here.csv`
  with `CliAmendment2Support.fictitiousCsv`. Keep the byte comparison
  with the survey-only run for the shared file.
- With `missingShared=false`, use that reader only for `only_here.csv`.
  Compare the copied `z_people.csv` byte for byte with the supplied file
  and check the exported name against the fixture's value for `K0001`.
  This imposes no line-ending rule on the copy.

Each generated file still needs a header, 50 data rows and a matching
`K0001` entry. Both cases retain the export reader for `Lookup_WIDE.csv`
and the existing media, warning, report and console checks.

## Dispute 10: a default that is not offered when the question is reached

**Tests:** `CliLostAnswerReportTest` (both tests, for the question `extra` of
`causes.xml`) and `CliRepeatedChoiceReportTest` (both tests, for the question
`/data/other/basket` of `repeated.xml`).

**Position:** both questions have a default that their filter refuses at the
moment the interview reaches them: `extra` has `blue` when `later` is already
`done`; `basket` has `obsolete`, which is not in the list at all. The engine
removes such a default as soon as it reads the choices to show the question.
The walker then finds the question blank and answers it with an offered choice
(`green` for `extra`), as it did before this amendment, and spec 07 Amendment 17
says that the answers do not change. At the end the question holds an offered
answer, so it has no `RETURN` record; nor an `ERASED` one, since no accepted
answer was lost. The expected entries cannot occur with these forms.

A default gives a `RETURN` record when it is still offered (or not read) when
the question is reached and refused afterwards, for instance when the filter
depends on a later question, or when the question is never shown because it is
read-only or calculated. The other expectations of the four tests are not
disputed.

**Also in `repeated.xml`:** the defaults `keep b a` and `a` of `member/basket`
are written in two instances of a counted repeat that also has a template,
whose `basket` is empty. An XLSForm cannot give a different default to each
instance: the converter writes the same content in the template and in the
initial instance. ctosim creates all instances of a counted repeat from its
template (spec 07, Amendment 3, and clarification 34), so these two defaults
never reach the interview and `basket` gets generated answers (`a b keep` in
submission 1): the expected `<value>`, answer and choice of the first entry
cannot be observed either. A default written in the template reaches every
instance.

## Dispute 11: earlier tests that do not know the lines of Amendment 10

**Tests:** those of `CliAmendment1ReportTest`, `CliAmendment2ReportTest`,
`CliAmendment3ReportTest`, `CliAmendment3LifecycleTest`,
`CliAmendment4PipelineTest` and `CliRepairedBlocksTest` that compare whole
sections `FORM ERRORS`, `Unsatisfied constraints` or `Repaired blocks`.

**Spec:** Amendment 10, "Lines added to the existing sections".

**Position:** these tests were written for the sections as they were. They fail
because each entry now ends with the added lines: the field's expressions
(`constraint: ...` and so on) and `to correct: ...`. The lines they expect are
all there, unchanged and in the same order, before the added ones. They should
accept the added lines at the end of each entry, whose text is free for the
advice only. What they check about headings, rows, counts, lists of submissions,
values, order and line breaks is not disputed.

## Adjudication of Dispute 10

Accept the three fixture corrections. Keep the report assertions in both
tests of each class. Spec 10 Amendment 10 reports recorded losses. Spec 07
Amendment 17 and its clarification exclude a default removed before an
answer is accepted. A relevant question that still holds an unavailable
default at the end can instead have a `RETURN` record.

1. In `causes.xml`, ask `extra` before `later`. This lets the interview
   keep `blue` while it is offered. Answering `done` then excludes it, so
   `CliLostAnswerReportTest` can check the final filter values and the
   separate entry after `pick`.
2. In `repeated.xml`, make `/data/other/basket` read-only. Its default
   `obsolete` has no choice row at any time. Keeping it out of ordinary
   answering preserves that value for the end check and exercises the
   omission of the empty choice details in `CliRepeatedChoiceReportTest`.
3. Put `keep b a` on the counted `member` template and remove the two
   conflicting initial instances. Spec 07 Amendment 3 describes counted
   instances created from the template. Both now start with the same
   answer. After `stop` becomes `yes`, the first lost value in answer
   order is `b`. The 20- and 21-submission cases still check grouping
   across instances and separation of the two paths named `basket`.

## Adjudication of Dispute 11

Accept the changes to all six classes. Spec 10 Amendment 10 appends
details to each entry. The earlier comparisons ended the entry too soon.
The shared comparison checks every fixed line exactly and uses the
existing advice check from clarification 59 once at the end of each entry.

- **Unsatisfied constraints.** In `CliAmendment1ReportTest`,
  `CliAmendment2ReportTest`, `CliAmendment4PipelineTest` and
  `CliRepairedBlocksTest`, require advice after the submission list and
  any references. Keep the original section boundaries and ordering.
- **Form errors.** In `CliAmendment3ReportTest`,
  `CliAmendment3LifecycleTest` and `CliAmendment4PipelineTest`, require
  the fixture's relevance expression when present, then its constraint
  and advice. Check XLSForm references and the modified expressions in
  the individual cases. The Unicode example now has nine lines, one
  heading and four lines per field.
- **Repaired blocks.** In `CliRepairedBlocksTest`, each blocker has the
  constraint `1=0`. Require it after all changes for that blocker and
  before its advice. Keep the exact checks on counts, examples, blank
  values, line breaks and the absence of a section without repairs.

# Dispute 12: the report of lost answers after Amendment 11

`CliLostAnswerReportTest` was written for Amendment 10. Amendment 11 and spec 07,
Amendment 19 replace part of what it checks, and it no longer compiles: its
`switch` on `LostAnswer.Cause` does not cover `PREFILLED`, and spec 07 gives the
order `ERASED, PREFILLED, ORDER, RETURN`.

Also superseded, wherever this class or `CliCorrectionSupport` rely on them: the
wording of the `ERASED` and `RETURN` lists; and `RETURN` for a question with a
choice filter, such as `extra`, whose answer is now erased when the form is
finalised.

Requested: bring this class, and the shared constants, in line with the two
amendments.

## Adjudication of Dispute 12

Accept all three corrections.

1. **Cause order and example.** Spec 10 Amendment 11 lists `ERASED`,
   `PREFILLED`, `ORDER`, then `RETURN`. The first record of the first
   cause present supplies the details. `CliLostAnswerReportTest` now
   covers all four cases in the switch and checks the nonempty lists in
   that order. It still uses the public fieldwork records for `pick`
   and checks the first submission within the selected cause.
2. **List wording.** Amendment 11 fixes the text of the submission lists.
   In `CliCorrectionSupport`, replace the two superseded labels, add
   `PREFILLED` and keep the existing `ORDER` label. The advice remains
   free text.
3. **Filtered answers.** Spec 07 Amendment 19 reserves `RETURN` for
   `search()`. In `causes.xml`, `blue` is offered when `extra` is
   reached. The later answer `done` excludes it, so all six submissions
   belong in `ERASED`. Keep the evidence showing `later = done`.
   The same rule applies to the filtered `fruit` and `basket` entries
   using the shared labels in `CliCorrectionSectionsTest` and
   `CliRepeatedChoiceReportTest`. The read-only basket retains its
   default until finalisation. Repaired submissions remain excluded
   from the fruit loss list as Amendment 19 requires.

# Dispute 13: how many interviews the back-check of `CliOfferReportTest` has

`backCheckUsesItsOwnRowsSubmissionNumbersAndDenominatorForBothCauses` expects 2
checks for 5 interviews with a share of 0.4. Spec 15 gives each enumerator the
share, rounded, "and at least 1", and `basket-check.json` leaves the default
number of enumerators, so each of the 5 interviews can be checked. The older
`check.json` sets `"enumerators":1`. Requested: make the fixture or the expected
number agree with spec 15.

## Adjudication of Dispute 13

Accept the fixture correction. Spec 15 applies the share to each
enumerator's eligible interviews, rounding half up with a minimum of one
for each nonempty group. With the default five enumerators, a share of
0.4 does not guarantee two checks across five interviews.

Set `enumerators` to 1 in `basket-check.json`. The five eligible interviews
now form one group, so 0.4 × 5 gives two checks. Keep `mixedBasket(lines, 2)`
in `CliOfferReportTest`. Spec 10 Amendment 10 requires the back-check's own
submission numbers and denominator. Expecting 1 and 2 out of 2 for both
Amendment 11 causes catches a report that uses the survey total of 5.

# Dispute 14: complete reports without the lines of Amendment 12

These tests of Amendments 10 and 11 compare whole entries and expect the next entry
or section right after `to correct:`. Amendment 12 adds lines there.

- `CliEmptyChoiceReportTest.firstRequiredOccurrence...`
- `CliLostAnswerReportTest`: `finalisationLossesPrecede...`, `laterExclusionStill...`
- `CliOfferReportTest`: `preFillOutranksReturn...`, `onlyTheUnavailableDefault...`,
  `preFillOutranksOrder...`, `finalisationAlone...`, `twentyDistinct...`,
  `twoPreFilledRepeats...`, `twentyFirstDistinct...`,
  `finalisationTakesPrecedence...`, `reversingWhichIds...`,
  `listsOfTwentyAndTwentyOne...`, `backCheckUsesItsOwnRows...`

Requested: add the expected `protection` lines, or skip them where they are not the
subject of the test.

## Adjudication of Dispute 14

Accept all three points. Amendment 12 places the applicable protections
immediately after the advice. Keep the consecutive line comparisons and
check the exact protections before the next entry or section.

1. **`CliEmptyChoiceReportTest`**. In the first-required-occurrence test,
   `alpha` is required and its only reference, `serial`, has a value.
   Require the choices-sheet line for `serial`. Keep the immediate transition
   from `zulu` to `alpha` because `vacant` is blank.
2. **`CliLostAnswerReportTest`**. In both tests, `extra` is optional and
   has a finalisation loss, so require `protection, required: yes`.
   `pick` is already always required. Both use choice filters with populated
   choice columns, so neither needs another protection.
3. **`CliOfferReportTest`**. Expect one `protection, required: yes` line
   for optional `pick` with finalisation or pre-fill losses, including reversed IDs.
   Calculation order alone still gives no protection. Apply the same rule
   to the pre-fill-only and mixed `basket` entries, including the 20 and 21
   submission cases and the back-check. The repeated multiple selection
   has no search constraint.

   With an unchanged search, `backup` has only a pre-fill loss and gets
   just the required line. In both moving-market cases, `market` and
   `backup` also have kept answers, so require the constraint and blocking
   note even though the example comes from a pre-fill. `route` is already
   required and gets just those two lines. Check both lookup columns in
   each search's order, the key `code`, and the quoted filter value `'1'`
   for `route`. Keep the original cause, evidence, advice and list checks.

# Dispute 15: other complete reports without the lines of Amendment 12

Found by the whole suite, for the same reason as Dispute 14, and because spec 07,
Amendment 20 adds a record.

- `CliCorrectionSectionsTest`, the five tests on the forms `problems` and `survey`
  (`allFiveSurveySections...`, `choiceNoticesFollow...`, `checkUsesItsOwnRows...`,
  `problemsInTheCheckAlone...`, `evenAnUnsatisfied...`): the entry of `fruit` in
  `survey` has a `protection, required: yes` line. In `problems`, `fruit` is required,
  its only choice is erased at finalisation and nothing is left to choose, so it is
  also in `QUESTIONS WITHOUT ANY CHOICE`.
- `CliRepeatedChoiceReportTest`, both tests: the two entries named `basket` have the
  lines of Amendment 12 that apply to them, such as the blank cell `tag` of choice `b`.

Requested: bring the expected reports in line with the two amendments.

## Adjudication of Dispute 15

Accept both corrections. Keep the consecutive report comparisons and
check the applicable protections immediately after each entry's advice.

1. **`CliCorrectionSectionsTest`**. In `problems`, `finish = apple` removes
   the only choice for required `fruit`. Spec 07 Amendment 20 records the
   empty list at finalisation even after a repair. In both the survey and
   back-check reports, expect `fruit` after `desert` in all 20 submissions,
   with `finish = apple` as evidence. Keep the separate erasure list limited
   to unrepaired submissions under spec 07 Amendment 19. The survey console
   notice for `problems` must name both questions in that order. Under
   spec 10 Amendment 12, both required questions have nonblank filter
   references, so check choices-sheet protections for `target` and `finish`
   respectively. In `survey`, `fruit` is optional and `gold` remains available
   after `red` is erased. Only `desert` has an empty list. Require
   `protection, required: yes` after the advice for the lost `fruit` answer.
2. **`CliRepeatedChoiceReportTest`**. Both paths named `basket` have
   erasures and neither is always required. Amendment 12 therefore adds
   `protection, required: yes` to both. Only the repeated path shows a blank
   choice cell, so its instruction to fill in `tag` for choice `b` comes
   first. The read-only path has no choice row for `obsolete`. Keep the
   distinct paths, submission counts and 20/21 truncation checks.

# Dispute 16: constraints expected for a file whose codes have several values

Amendment 13 replaces the lines `constraint` and `or a blocking note` when the rows of a
code do not all have the same value in a column that the search compares. Three tests
written for Amendment 12 still expect these two lines:

- `CliOfferReportTest.preFillOutranksReturnAndOnlyReturnUsesTheCorrectedSearchValues` and
  `CliOfferReportTest.listsOfTwentyAndTwentyOneAreTruncatedIndependentlyForEachCause`;
- `CliSearchProtectionTest.keptListTriggersBothExpressionsEvenWhenPrefilledTakesPriorityForDetails`.

In `corrections/markets.csv`, the code `p` has the `id` 1, 3 and 5, `q` has 2, 4 and 5 and
`s` has 1 to 4, while each code has one `zone` only. `pulldata()` would read the first
row only and refuse good answers.

Requested: bring the expected lines in line with Amendment 13 for this file.

## Adjudication of Dispute 16

Accept both points. Amendment 13 supersedes the moving-market part of
Dispute 14. All three searches use the real `markets.csv` and quoted file
and column names. Each code has one `zone`, but the first conflicting code
in file order is `p`, whose first two distinct `id` values are `1` and `3`.
Only `id` warrants a line, even when it is the filter column or the
example answer is `q`.

1. **`CliOfferReportTest`**. In both the 4- and 41-submission cases,
   expect `protection, attached file: give each code one value of id only; p has 1, 3`
   in place of the constraint and blocking note for `market`, `backup` and
   `route`. Keep `protection, required: yes` before it for the two optional
   questions. `route` is already required. Cause priority and list truncation
   are unchanged.
2. **`CliSearchProtectionTest`**. Rename the disputed test to describe the
   file conflict. Pre-fill takes priority for the details under Amendment 11,
   but the kept list still triggers the search check under Amendments 12
   and 13. Expect the required line followed by the same conflict for
   `backup`. Keep the advice check that making the question required alone
   is insufficient.

## Dispute: tests around Amendment 14

1. **Fixtures without an instance ID.** Fifteen tests of `CliCorrectionRiskTest` stop with
   "submission 1: the instance has no meta/instanceID element". The eleven forms
   `src/test/resources/ctosim/cli/corrections/follow-*.xml` have no `meta/instanceID`, which
   spec 08 ("Inputs read from each submission") requires for an export; the other fixtures
   of the CLI have `<meta><instanceID/></meta>` and its bind with `jr:preload="uid"`.
2. **Earlier reports without the new section.** The forms of these tests have a counted
   repeat, or a calculation on a question, that depends on answers, so that their reports
   now have `ANSWERS THAT DO NOT FOLLOW A CORRECTION` where they expect the next section:
   - `CliOfferReportTest`: `twoPreFilledRepeatsCountOnceAndUseTheFirstPartialLoss`,
     `twentyDistinctSubmissionsInBothListsHaveNoEllipsis`,
     `twentyFirstDistinctSubmissionCountsButIsNotPrintedInEitherList`,
     `backCheckUsesItsOwnRowsSubmissionNumbersAndDenominatorForBothCauses` expect `Files:`
     right after `ANSWERS ERASED BY THE FORM`;
   - `CliAmendment2ReportTest`: `fictitiousNamesUseFilesMapOrderImmediatelyAfterEnumerators`
     and the test on the order of the disclosure of fictitious attachments (line 63) expect
     `Fictitious attachments:` right after `Enumerators:`. The new section comes right after
     `NOTES THAT BLOCK THE FORM`, "or in its place without one", which is before that line.

## Adjudication of the Amendment 14 dispute

1. **Accept the fixture correction.** Spec 10 requires the CLI to export
   submissions before writing the report. Spec 08 requires a
   `meta/instanceID` under the instance root for that export. Added the
   element and its read-only UID preload bind to all eleven `follow-*.xml`
   forms. Keep all fifteen `CliCorrectionRiskTest` cases unchanged. The
   missing metadata prevented them from reaching the report assertions.

2. **Accept both report-order corrections.** Amendment 14 reports risks
   even when no answer changed during the run. Neither fixture has a
   blocking note, so the new section takes that section's place.

   - In all four `CliOfferReportTest` cases, the count of `member` is
     `${size}` and the editable `basket` has no relevance guard. Its choice
     filter does not protect the repeat. Expect the repeat risk between
     the erasure entry and `Files:`, with the `Back-check form: ` prefix
     on the heading only when this is the back-check. Keep the loss lists,
     truncation checks and back-check denominator.
   - In both `CliAmendment2ReportTest` cases, the count of `children`
     depends on `qkey` through `repeat_total` and `child_count`. Its
     editable `item` is unguarded. Expect this risk immediately after
     `Enumerators:`, then the fictitious files in map order, then either
     `Files:` or the unsatisfied constraint. Keep the console assertions
     because Amendment 14 adds no console line.

## Dispute: a space in three calculations (Amendment 14)

`CliCorrectionRiskTest.theBackCheckUsesItsOwnCatalogAndPrefixesOnlyItsSectionHeading`,
`anIrrelevantGroupAndARepeatWithZeroInstancesStillContributeRisks` and
`equalNamesInDifferentGroupsAreResolvedAndDeduplicatedByPath` expect
`concat('ID-', ${size})` for the attribute `concat('ID-', /data/size )` (and likewise
`concat('/data/first/units: ', ${quote})`). Expressions are written as in the XLSForm, without
the space that the converter puts on each side of a path (spec 07, Amendments 7, 17 and 18;
question 112). An author's `concat('ID-', ${size})` converts to two spaces before the path,
`concat('ID-',  /data/size )`; with one, the author wrote `concat('ID-',${size})`, which is what
the report shows. Either the expectation or the fixture needs that space.

## Adjudication of the Amendment 14 calculation spacing dispute

Accept the fixture corrections and keep all three exact report assertions.
Spec 10 Amendment 14 uses Amendment 10's XLSForm expression rules. Spec 07
Amendments 7 and 17 and the clarification of question 112 require removing
only the converter's one space on each side of a field path. To preserve
one space after the comma in the report, the XForm needs two there.

1. In `follow-skipped.xml`, added a second space before `/data/size`.
   Both the skipped-group test and the back-check test use `skippedEntries`
   to check the survey calculation `concat('ID-', ${size})`.
2. In `follow-paths.xml`, added a second space before `/data/second/quote`.
   The equal-names test still expects `concat('/data/first/units: ', ${quote})`.
   The quoted text, including its trailing space, stays literal. Only the
   second argument refers to a field.

## Dispute: fixtures of Amendment 16

1. The fixtures `blank-*.xml` have no `meta/instanceID`, so every test of `CliAlwaysBlankTest`
   stops with "the instance has no meta/instanceID element" (spec 08). They need the element
   and its bind, as the other fixtures of the CLI have.
2. In `blank-counts.xml` and `blank-columns.xml`, several attributes start directly with a
   path followed by one space: `relevant="/data/members/info/age [2] &gt; 0"`, and likewise
   `required`, `readonly` and `relevant` of `/data/section` and `/data/visits`. The converter
   puts a space on each side of a path, so `${age}[2] > 0` is converted to
   `relevant=" /data/members/info/age [2] &gt; 0"`. Only this pair of spaces is removed
   (spec 07, Amendments 7 and 17, and the earlier decision above): without the first one, the
   expression is reported as `${age} [2] > 0`. These attributes need the leading space.

## Adjudication of the Amendment 16 fixture dispute

1. **Accept the metadata fix.** Spec 10 requires `writeAll` before the report.
   Spec 08 requires each submission to have `meta/instanceID` under the root.
   All seven `blank-*.xml` forms lacked it. Added the element and a `uid`
   preload bind (spec 06) so the survey and back-check can both be exported.
2. **Accept the spacing fix and keep the exact assertions.** Amendment 16
   ignores blanks when identifying brackets, but Amendment 10 governs how
   expressions are printed. Spec 07 Amendments 7 and 17 and clarification 112
   remove only the converter's space on each side of a reference. Added the
   leading space to `pick`'s read only, required and relevance expressions and
   to `section`'s relevance in `blank-columns.xml`, and to `visits`' relevance
   in `blank-counts.xml`. The two spaces after the path for `section` preserve
   the one intentional space in `${age} [ member_2 ]`.

# Dispute: Amendments 15, 17 and 18

**1. Forms without `meta/instanceID`.** The twelve new forms of
`src/test/resources/ctosim/cli/corrections/` (`interview`, `known`, `moving`,
`nestedSubjects`, `observed`, `openCounts`, `positionOnly`, `protectedCounts`, `revisit`,
`stableSubjects`, `subjectColumns`, `unseen`) have no `meta/instanceID`. Spec 08 requires it
of every submission, so every run ends with "the instance has no meta/instanceID element" and
exit code 1, before the report. It is the case already accepted for the `blank-*.xml` forms.
The tests affected are all those of `CliInterviewLanguageTest` that run a form,
`CliRepeatRelevanceTest`, `CliRepeatSubjectTest` and `CliUnknownChoiceColumnTest`. Their
expectations are not disputed.

**2. The former protection of a repeat.** `CliCorrectionRiskTest`, `CliOfferReportTest` and
`CliAmendment2ReportTest` still expect the line of Amendment 14
(`    protection, inside the repeat: a group around all its questions with relevance ...
(not yet tried on SurveyCTO)`). Amendment 15 replaces it with
`    protection, relevance of the repeat: index() <= <count>`.

## Adjudication of the Amendments 15, 17 and 18 dispute

1. **Accept the fixture correction.** Spec 10 requires the survey and
   back-check exports before the report. Spec 08 requires a `meta/instanceID`
   under each submission root for `writeAll`. Added that element and the
   read-only `uid` preload bind from spec 06 to all twelve named forms.
   Keep the four test classes' language, repeat and filter expectations.
   The missing metadata prevented the runs from reaching those checks.

2. **Accept the report correction.** Amendment 15 replaces the inner group
   recommendation with `protection, relevance of the repeat: index() <= <count>`
   for both survey and back-check. Updated `CliCorrectionRiskTest` and
   `CliOfferReportTest` to keep the exact counts and Amendment 14 parentheses.
   `CliAmendment2ReportTest` checks the new prefix, a nonblank count and
   the absence of the old caveat. Clarification 81 keeps that caveat for
   Amendment 18's separate protection against a change of subject.

## Dispute: Amendment 19, instances that are never asked

**1. Relevances that the engine refuses.** In `visit-risk.xml` the relevance is on the repeat
`/data/visits`. An expression that refers to `.` or to `/data/visits/marker` makes the repeat
depend on itself, and the form engine rejects the form: "Cycle detected in form's relevant and
calculation logic! ... /data/visits". The form is never simulated, so there is no report. The
clarification of Amendment 19 now says so. This concerns
`CliNeverAskedRelevanceTest.leavesOutConditionsThatCannotHideAMiddleInstance` (cases 6, 8 and 9,
with `position(.)`), `CliNeverAskedRelevanceTest.reportsTheWholeUnsafeConditionOncePerRepeat`
(cases 12 and 14 to 19, with `position(.)` or `$marker`) and
`CliNeverAskedReportTest.aRepeatWithAnInternalReferenceCanAlsoNeedTheCountProtection`. The same
conditions with `position()`, `position(..)` or `index()` are accepted by the engine.

**2. Repeats that now have an entry.** `CliRepeatRelevanceTest.aCallInTheRepeatRelevanceProtectsEvenWithoutGuardsOnItsChildren`
and `protectedRepeatsAreOmittedFromTheBackCheckToo` expect no section at all for
`protectedCounts.xml`. The relevances `position() != 99` (`ownPosition`) and
`(${size} > 0) and (index() > 0)` (`nestedCall`) depend on the instance and are not one of the
upper bounds that Amendment 19 leaves out, so its section has these two entries. The two repeats
still have no entry in `ANSWERS THAT DO NOT FOLLOW A CORRECTION`.

**3. The former protection line.** Five tests of `CliRepeatSubjectTest` still expect the line of
Amendment 18 (`    protection, one instance for each choice of the list: relevance ... (not yet
tried on SurveyCTO)`), which Amendment 19 replaces:
`fallingCountsAndShiftingChoicesAreTwoDifferentRisksForOneRepeat`,
`theBackCheckHasItsOwnRowsProtectionAndSectionOrderWithoutAProblemNotice`,
`positionAloneQualifiesAndEachRepeatKeepsItsOwnDependenciesInFormOrder`,
`onlyTheInnerRepeatOwnsItsCalculationAndItsOuterSelectIsExternal` and
`countProtectionDoesNotPreventSubjectChangesEvenWhenThereAreNoInstances`.

## Adjudication of the Amendment 19 dispute

1. **Accept the cycle objection.** The clarification excludes a repeat's
   reference to itself or its own field from successful simulations.
   `CliNeverAskedRelevanceTest` now uses `position()` and `position(..)`
   for valid comparisons and checks cyclic `position(.)` and `marker`
   references as load failures under the CLI error rules (status 1, a
   diagnostic, empty stdout and no report). In `CliNeverAskedReportTest`,
   keep the answer-dependent count and use `index() != 2`. This protects
   the count under Amendment 15 but can hide a middle instance under
   Amendment 19. Only the latter section applies.

2. **Accept both report corrections.** In `protectedCounts`, neither
   `position() != 99` nor `(${size} > 0) and (index() > 0)` is an upper
   bound of the kind Amendment 19 excludes. The check applies regardless
   of the actual count. Expect `ownPosition` (row 6) then `nestedCall`
   (row 9) in the new section for both forms, with the back-check prefix
   on its heading only. Keep the absence of a count warning under
   Amendment 15 and of any extra console line.

3. **Accept the new choice protection in all five tests.** Amendment 19
   puts `selected(...)` on a group inside the repeat and removes the
   trial caveat. The shared check covers the exact line and the advice
   about all choices, the index-only code, keeping the condition off
   `begin repeat` and what `count()` includes. The count protection stays
   on the repeat. In `subjectColumns`, also expect `details` (row 5) in
   the new section before `Files:`. Its own relevance uses `index()` in
   `selected-at()` and is not an upper bound, even with zero instances.

## Dispute: Amendment 20, a word that ends with an accent

`CliChoiceMembershipTest.aMatchingLabelAndAnExactValueOnAnotherListDoNotSupplyTheMissingChoice`
fails in `CliCorrectionSupport.containsWord`, although the advice reads "the choice list of
imported has no choice café: add it, ...". The helper searches `\bcafé\b`. Since JDK 19, `\b` is
ASCII-only by default, so there is no boundary between `é` and `:`, neither of which is an ASCII
word character. The pattern needs `Pattern.UNICODE_CHARACTER_CLASS` (or another way to delimit
the word). The expectation itself is not disputed.

## Adjudication of the Amendment 20 dispute

**Accept the matcher correction and keep the expectation.** Amendment 20
checks values on the question's own list. For `imported`, the `imports`
list has the label `café` with value `caféine`. The value `café` belongs
to `goods`. The advice must therefore identify `café` as missing and
recommend adding it. Its punctuation is free.

Enabled Unicode word boundaries in `CliCorrectionSupport.containsWord`
and in `CliChoiceMembershipTest.matches` for the corresponding check
against adding an existing value. Both checks can now recognize `café`
before punctuation without matching the prefix of `caféine`.

## Dispute: Amendment 21, fixtures without an instanceID

All 16 tests of `CliConditionChoicesTest`, `CliConditionDependenciesTest` and `CliConditionReportTest`
fail with `submission 1: the instance has no meta/instanceID element`, status 1, before any report is
written. None of the fixtures in `src/test/resources/ctosim/cli/corrections/conditions/` has the
`<meta><instanceID/></meta>` block that every other fixture has and that a submission needs (spec 06).

Requested change: add this block as the last child of each form's root element. With the block added
in a copy of the compiled fixtures, the 16 tests pass. No expectation is disputed.

## Adjudication of the Amendment 21 fixture dispute

**Accept the fixture correction.** Spec 10 requires the CLI to export
submissions before writing the report. Amendment 8 applies the same
export rules to the back-check. Under spec 08, `writeAll` rejects a
submission missing `meta/instanceID` under its root, so the tests could
not reach the Amendment 21 report checks.

Added `<meta><instanceID/></meta>` as the last child of the primary
`data` element in all 15 condition fixtures, including `review` and
`paths` for the back-check. A read-only `uid` preload bind supplies
the simulated identifier under spec 06. All 16 tests keep their
original assertions.

## Dispute: Amendment 21, earlier tests whose forms have a relevance on a later question

Four tests written before Amendment 21 compare the report line by line and do not expect its sections:

- `CliBlockingNotesTest`: `finalVisibilityOwnRelevanceAndInheritedReferencesDetermineTheDetails`,
  `notesAloneOnTheBackCheckTriggerExactlyOneNoticeAndUseItsOwnCountsAndRows` and
  `mainAndBackCheckHaveIndependentSectionsAndTheCheckNoticePrecedesMainNotes`. In `blocking-details`,
  `alert` (row 8) and `temporary` (row 14) have relevances on `finish` (row 17), which is asked after them.
- `CliExportNotesTest.oneSubmissionListsEveryNoteInCatalogOrderEvenWhenNeverReached`. The two notes named
  `alert` (rows 6 and 10) have relevances on `reply` (row 16).

Under Amendment 21 these reports have `RELEVANCES THAT DEPEND ON A LATER QUESTION: 2` (with the prefix for
the back-check's form). The forms need the later question for what these tests check, so the
expectations are out of date, not the fixtures.

Requested change: accept this section, at its place, in these four tests. Nothing else is disputed.

## Adjudication of the Amendment 21 dispute on earlier note reports

1. **Accept all three `CliBlockingNotesTest` corrections.** In
   `blocking-details`, the relevance expressions on `alert` (row 8) and
   `temporary` (row 14) both read `finish` (row 17). The enumerator
   answers it later and none of Amendment 21's exclusions apply.
   `temporary` qualifies even though it no longer blocks finalisation.
   Expect both entries in form order immediately after the blocking notes,
   before `Files:` or the `Back-check:` section.
   When this is the back-check form, prefix the new heading with
   `Back-check form: `. Keep the console checks because this section
   adds no notice.

2. **Accept the `CliExportNotesTest` correction.** In `visibility`, both
   `alert` notes depend on the later answer `reply` (row 16). Their paths
   are distinct. Amendment 21 lists west (row 6) before east (row 10)
   in form order, between `Enumerators:` and `Notes:`. Amendment 7 still
   lists east before west in catalog order. Keep all five notes, their
   visibility counts and the following `Files:` heading.
