# Spec 10 CLI questions and test assumptions

The tests use spec 10 as the CLI contract and the public contracts of the
specifications it references for fixture formats and pipeline expectations.
No production source was opened, searched, or changed.

1. **Question:** What are the exact usage text and success/error sentences?
   **Assumption:** Their wording is not specified. Usage must show the
   `ctosim FORM` invocation; success has two lines containing the specified
   counts, form ID, directory, and report name. Errors identify the problem,
   and status 1 can identify a file or the failing step. The run report is
   tested exactly because its format is specified. No stack-trace prohibition
   or requirement for empty stderr on successful warning-bearing runs is added.
   **Tests:** `CliUsageTest`, `CliFailureTest`,
   `successfulSummaryHasTwoLinesWithCountsFormDirectoryAndReportName`, and
   `defaultsProduceOneHundredSubmissionsAndTheExactReport`.

2. **Question:** Does "a null argument" include an element of the args array,
   and does help override null inputs?
   **Assumption:** It clearly includes each of the three Java parameters.
   Tests require NPE for a null array, out, or err. Null elements and the
   interaction between help and null parameters are left untested.
   **Tests:** The three `null*ThrowsNullPointerException` tests.

3. **Question:** Does a help token consumed as another option's value still
   activate help? Are `--`, `--option=value`, combined short flags, or a FORM
   beginning with `-` supported?
   **Assumption:** These parsing details are not specified, so no expectations
   are imposed. Standalone help is tested before/after other arguments and
   with otherwise invalid arguments, as expressly required.
   **Tests:** The help tests in `CliUsageTest`; the unlisted syntax is excluded.

4. **Question:** If an invalid numeric value is followed by a valid duplicate,
   must the earlier value still be rejected? What integer spellings are valid?
   **Assumption:** Duplicate tests use valid numeric values and require the
   last one, including mixed short/long aliases. A superseded config/media path
   or Python executable need not exist because its value is not selected.
   Fractional/exponent notation, empty values, nonnumeric text, and overflow
   are rejected. Whitespace, leading `+`, and non-ASCII digits are not tested.
   **Tests:** `invalidNumericOptionsAreUsageErrorsBeforeAnyIo`,
   `duplicateOptionsKeepLastValuesAcrossAliases`,
   `explicitPythonOverridesEnvironmentAndRepeatedPythonKeepsLastExecutable`,
   and `everyBoundaryLongSeedIsAcceptedExactly`.

5. **Question:** Must the upper submissions limit be exercised by generating
   one million actual submissions in a unit test?
   **Assumption:** The CLI boundary can be tested without that workload: use
   `-n 1000000` and a missing config, which must reach status 1 rather than
   status 2. Actual successful runs test one, multiple, and the default 100
   submissions; byte comparison against the specified component pipeline
   checks the exact sequence 1 through N and the effective configuration.
   **Tests:** `submissionLimitsAreAcceptedByArgumentValidation`, the XML suffix
   test, defaults test, and
   `exportedBytesEqualFieldworkPlanWithEffectiveConfiguration`.

6. **Question:** Is CRLF one line break or two replacements? Must unusual
   Unicode line separators, blank converter stderr lines, and whitespace be
   normalized?
   **Assumption:** Test embedded isolated CR and LF, each becoming a space.
   Do not decide CRLF or unusual separators, nor whether empty stderr lines
   count as warnings. Repeated nonempty converter warning lines are retained
   because the specification says one entry per warning in its order.
   **Tests:** `warningsAreCollectedByCategoryThenSubmissionWithCorrectCountAndNoEmbeddedLineBreaks`
   and `converterWarningsComeBeforeAllLoaderAndWalkerWarnings`.

7. **Question:** How should title/version disagreements between the form and
   catalog, invalid server names, invalid native path syntax, and multiple
   simultaneous runtime errors be classified?
   **Assumption:** Spec 10 does not assign these all an unambiguous status or
   precedence. Fixtures keep form/catalog metadata consistent; invalid server
   names, NUL paths, and mismatched form IDs are not tested. Tests impose only
   the explicit usage-before-I/O and config-before-output/form ordering.
   **Tests:** All successful fixture tests and
   `missingConfigIsReportedBeforeFormOrOutputIsProcessed`;
   the unspecified cases are excluded.

8. **Question:** Does determinism across working directories mean that input
   basenames may change too?
   **Assumption:** No: report Source and Configuration explicitly contain
   basenames. Determinism tests keep names and contents equal while moving
   inputs/outputs or changing the actual process working directory and JVM
   time zone. They compare every generated file, including report bytes.
   **Tests:** Both `*WorkingDirectoriesAndTimeZones`/working-directory
   determinism tests in `CliRunTest` and `CliConverterTest`, plus the repeated
   run overwrite test.

9. **Question:** Is a previous successful report deleted when a rerun fails?
   **Assumption:** No deletion is specified, and only completed runs write
   reports. On a fresh failure no report is produced; on a failed rerun a
   pre-existing report is unchanged. Partial other output is allowed and its
   presence/absence is not constrained after failure.
   **Tests:** `failedRerunDoesNotRewriteAnEarlierSuccessfulReport` and the fresh
   failure tests in `CliFailureTest`/`CliConverterTest`.

10. **Question:** Must CLI unit tests perform real XLSForm conversion?
    **Assumption:** Conversion semantics belong to spec 02. The resource
    `ctosim/cli/converter/ctosim_xlsform` is a test-only process double, exposed
    only to child processes using PYTHONPATH. Its `.xlsx` input contains a JSON
    scenario, not a real workbook. It verifies the exact `-m ctosim_xlsform`
    invocation, argument boundaries, output paths, stderr warnings, exit
    status, interpreter selection, and integration with valid XML/catalog
    fixtures. No production converter is imported. Tests use the already
    installed repository `.venv` Python; they install nothing.
    **Tests:** `CliConverterTest`.

11. **Question:** Can component APIs be used as an integration oracle, and how
    is the requirement to use one FormWalker checked without implementation
    inspection or mock injection?
    **Assumption:** The published component contracts are suitable for checking
    CLI orchestration. Tests compare the result with one publicly constructed
    walker, submissions 1..N, and the exporter. They also assert independent
    report, row-count, metadata, attachment, and warning-category expectations.
    Construction count itself is not observable through Cli's public API
    because spec 07 makes walks independent of prior calls; no reflection into
    implementation internals is used to count constructors.
    **Tests:** The direct pipeline comparison in `CliRunTest` and warning
    collection tests in `CliWarningsTest`/`CliConverterTest`.

    **Amendment 4 update (Dispute 6):** The direct export oracle in
    `CliRunTest` and the shared Amendment 2 export oracle now use
    `new Fieldwork(form, config).walkAll()`, as Amendment 4 explicitly
    requires and confirmed assumption 31 describes. The former independent
    `FormWalker.walk(k)` sequence no longer defines the CLI's submissions.

    **Dispute 6 validation (2026-10-23):** `mvnw.cmd -o -q test` cannot
    complete test compilation; an `-e` retry confirms the cached
    `commons-io-2.5.jar` `AccessDeniedException` documented below. Logs:
    `.codex-runs/cli-dispute6-maven.log` and
    `.codex-runs/cli-dispute6-maven-detail.log`. Supplementary compilation
    of all 19 CLI/support sources succeeds with `--release 17`, and all
    80 diagnostic JUnit cases in `CliRunTest`, `CliFailureTest`,
    `CliAmendment2PipelineTest`, and `CliAmendment2ReportTest` pass, with
    none skipped or aborted. Logs: `.codex-runs/cli-dispute6-compile.log`
    and `.codex-runs/cli-dispute6-junit.log`. This is not a successful
    Maven build or full-suite run.

12. **Question:** How can a walk failure and filesystem write failures be
    triggered reliably without altering production or depending on permissions?
    **Assumption:** A counted repeat of 10001 instances with ten read-only
    questions per instance exceeds the 100000-step limit from spec 07 while
    requiring fewer repeat instances. It runs in a child JVM, as do main/working
    directory/environment tests. Child processes have a 45-second harness
    timeout and are forcibly stopped if stuck; this is a test safeguard, not
    a proposed product performance requirement. Nonempty directories at output
    file paths and regular files at directory paths provide deterministic I/O
    failures on Windows and other platforms. ACL-dependent unreadability is
    not assumed. All temporary inputs, outputs, and logs are under `.codex-runs`.
    **Tests:** `walkNavigationLimitFailureReturnsOneWithoutAReport`,
    `unwritableExportOrReportIsAnOutputError`,
    `outputDirectoryOrItsParentBeingAFileIsAnOutputError`, and child-process tests.

## Validation and environment blocker

- Requested command: `mvnw.cmd -o -q test-compile`. It reaches test compilation
  but fails with `java.nio.file.AccessDeniedException` for
  `.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar` while javac closes its
  ZIP filesystem (`WindowsPath.toRealPath`). An `-e` retry confirms the cause.
  The final diagnostic retry has the same failure; its log is
  `.codex-runs/cli-test-compile.log`.
  This is a build-environment failure, not an expected failing test. No Maven
  repository was copied, drive mapped, dependency installed, or build file or
  permissions changed.
- A diagnostic compiler adapted from the repository's existing probe reads
  cached binary classes directly in memory. With `--release 17`, the six new
  CLI Java sources and the existing exporter CSV helper compile successfully
  against the actual public APIs and JUnit 5.11.4. This is supplementary
  compilation evidence, not a successful Maven compile. Probe/output/logs are
  under `.codex-runs/CompileCli.java`, `.codex-runs/cli-classes`, and
  `.codex-runs/cli-memory-compile.log`.
- All four XML fixtures parse and initialize through the existing public
  one-argument FormLoader API. See `.codex-runs/cli-fixture-check.log`.
- The converter process double independently passes success, argument-boundary,
  warning-order, and nonzero-exit checks using the existing Python environment
  (`.codex-runs/check_cli_converter.py`).
- The final diagnostic JUnit run discovers and executes **138 cases**, with
  zero skipped/aborted cases and 138 expected failures at the unimplemented
  Cli APIs. There are no container/discovery failures. See
  `.codex-runs/cli-junit.log`. Downstream CLI behavior cannot yet be validated.

## Dispute adjudication validation (2026-10-09)

- `mvnw.cmd -o -q test` still stops during test compilation. An `-e` retry
  confirms `java.nio.file.AccessDeniedException` for the cached
  `.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar`; see
  `.codex-runs/cli-dispute-maven.log`. Maven cannot execute the tests in
  this environment.
- Reused the existing in-memory diagnostic compiler with `--release 17`:
  all seven CLI test/support sources compile successfully against cached
  binary dependencies. See `.codex-runs/cli-dispute-compile.log`. This is
  supplementary compilation evidence, not a successful Maven build.
- The existing diagnostic JUnit launcher ran all 138 CLI tests against
  cached binaries and the current fixtures: all passed, with no skipped
  or aborted tests. This includes the revised runaway fixture within the
  unchanged child-process timeout. See `.codex-runs/cli-dispute-junit.log`.

## Amendment 1 questions and test assumptions (2026-10-17)

The additional tests are in `CliAmendment1ReportTest`, with five new
XML/catalog fixture pairs under `src/test/resources/ctosim/cli/amendment1/`.
Existing tests and fixtures are unchanged. Only the published specifications,
existing test support, and public API calls were used; production sources
were not opened, searched, or modified.

13. **Question:** What exact sentence and singular/plural wording should the
    third stdout line use?
    **Assumption:** As in question 1, there is no exact sentence contract.
    Tests require the question count as a number, ordered names separated by
    `, `, `run-report.txt`, and wording about unsatisfied constraints. The
    semantic check accepts `not ... satisf...`, `unsatisf...`, `unable ...
    satisf...`, or `couldn't ... satisf...`, without fixing punctuation or
    the rest of the sentence. Other equivalent phrasing can require adjusting
    this matcher, without changing the report's exact format assertions.
    **Tests:** `thirdSummaryLineNamesQuestionCountOrderedNamesAndReportAfterTheOriginalTwoLines`,
    `thirdSummaryCountsQuestionsRatherThanWarningsAndRetainsEqualNamesAtDistinctPaths`,
    `oneQuestionSummaryIsPresentEvenWhenOnlyOneSubmissionFailed`,
    `unicodeQuestionNamesArePreservedInTheSectionAndThirdSummaryLine`, and
    `aQuestionFirstFailingInALaterSubmissionFollowsQuestionsAlreadyRecorded`.

14. **Question:** Does a repeated question count once for every repeat
    instance, and should distinct questions with equal names be merged or
    have their names deduplicated on stdout?
    **Assumption:** The explicit grouping key is the unindexed path, not
    the leaf name. Four failures across two nested repeat levels are one
    question and one membership per submission. Equal names at three
    distinct unindexed paths remain three questions, and stdout lists all
    three names in section order. Catalog lookup also uses the complete
    unindexed path; a same-name entry at another path cannot supply its row.
    **Tests:** `allNestedRepeatIndicesAreRemovedAndEachSubmissionIsCountedOnce`
    (including 21 submissions, so duplicates cannot consume the 20-item
    limit), the equal-name summary test, and
    `catalogEntryWithSameNameAtAnotherPathDoesNotSupplyTheRow`.

15. **Question:** Does "each line break" settle the earlier question about
    CRLF and unusual Unicode line separators, and can it be tested in names?
    **Assumption:** Question 6 still applies. The fixture uses isolated CR
    and LF, encoded as XML character references so XML attribute whitespace
    normalization cannot erase them. Both must become spaces in constraint
    text and reference values. Valid XML field names cannot contain those
    line breaks, so no artificial invalid-name records are injected. Unicode
    names and values are covered separately. Expressions use unpadded,
    parenthesized references to avoid guessing about converter whitespace.
    **Tests:** `isolatedCrAndLfInConstraintAndReferenceValuesEachBecomeOneSpace`,
    `referencesPreserveExpressionOrderUnicodeAndZeroAndLabelOnlyEmptyValuesBlank`,
    and the Unicode question-name test.

16. **Question:** How should the first-record rule be tested without a CLI
    injection API for synthetic submissions, especially if two records for
    one question had different constraint strings?
    **Assumption:** Exercise the real public pipeline, as confirmed for
    question 11. A question has one static constraint in these XForms; the
    tests assert that exact recorded expression, and do not invent a way
    to change it between records. Distinct repeat-instance values, changing
    values across submissions, and a reference overwritten after a failure
    distinguish the first snapshot from later/final values. An end-of-form
    failure distinguishes record order from body order. The partial-failure
    fixture derives membership from exported gate values, not from CLI
    report text or a hard-coded pseudorandom sequence; seed 1827 is fixed.
    Its coverage guards require both outcomes, not particular draw numbers.
    **Tests:** The nested-repeat, first-submission-reference, final-export
    snapshot, end-of-form ordering, partial-failure, and later-submission
    ordering tests in `CliAmendment1ReportTest`.

17. **Question:** Does the new section change exit status, existing warnings,
    the first two stdout lines, or behavior when there are no records?
    **Assumption:** The amendment expressly leaves everything else unchanged.
    Successful runs still return 0; warnings retain every repeat instance
    and required-field warning, and the first two lines retain the original
    counts. Satisfied, irrelevant, deliberately blank, and unconvertible
    answers produce no new section. A converter warning merely containing
    constraint-failure wording does not create a structured record. The
    converter test double from confirmed question 10 is reused unchanged.
    **Tests:** `groupingDoesNotDeduplicateTheOriginalWarningCases`,
    `requiredWarningsDoNotCreateExtraQuestionsOrSubmissionMemberships`, the
    no-section parameterized test, both converter tests, the summary test,
    and `repeatedCallsDoNotLeakConstraintGroupsAndOverwriteTheOldSection`.

## Amendment 1 validation

- `mvnw.cmd -o -q test-compile` reaches test compilation but fails on the
  cached `.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar`.
  The `-e` retry confirms `java.nio.file.AccessDeniedException`, the same
  environment issue documented above. Logs:
  `.codex-runs/cli-amendment1-test-compile.log` and
  `.codex-runs/cli-amendment1-test-compile-detail.log`. No repository was
  copied, drive mapped, dependency installed, or build configuration changed.
- Supplementary compilation with the existing in-memory compiler succeeds
  for all eight CLI/support Java sources, including the new class, against
  cached binaries and JUnit 5 with `--release 17`. This does not constitute
  a successful Maven build. Log:
  `.codex-runs/cli-amendment1-memory-compile.log`.
- The public FormLoader/FormWalker fixture probe loads and walks all five
  fixture pairs, confirming the intended warning counts/order, nested repeat
  failures, and end-of-form failure. Structured record inspection itself
  is unavailable because `Submission.unsatisfiedConstraints()` currently
  throws `UnsupportedOperationException`. The warning-only fixture probe log
  is `.codex-runs/cli-amendment1-fixtures.log`.
- The final diagnostic JUnit launch executes all **34 new cases** with no
  skipped/aborted tests or discovery failures: **7 pass, 27 fail**. Every
  failure is the expected missing section or missing third stdout line;
  there are no remaining fixture-load or setup failures. Log:
  `.codex-runs/cli-amendment1-junit.log`. This launch uses cached binaries
  and the supplementary compiled tests, not a successful Maven build.
- The final requested `mvnw.cmd -o -q test-compile` retry still fails on
  the same cached JAR. `git diff --check` passes, and the only tracked-file
  change is this questions file; the test class and fixture directory are
  new. Existing tests, production sources, specifications and build files
  are unchanged.

## Amendment 2 questions and test assumptions (2026-10-17)

New tests are isolated in `CliAmendment2PipelineTest`,
`CliAmendment2ReportTest`, and `CliAmendment2LifecycleTest`, with new
`CliAmendment2Support` helpers and fixtures under
`src/test/resources/ctosim/cli/amendment2/`. Existing tests and resources
are unchanged. Production sources were not opened, searched, or modified.

18. **Question:** When `files()` is empty, must the report/stdout omit the
    fictitious-attachment line, or print an empty line/list?
    **Assumption:** The amendment does not specify the empty-list presentation
    clearly enough to choose one. No assertion constrains that presentation.
    Step 2 explicitly applies only to a nonempty map: with no missing files,
    the existing exports/warnings remain the same and the attachments path
    must not be written or required to be a directory.
    **Tests:** `noMissingFilesLeavesExportsUnchangedAndDoesNotTouchAnAttachmentsPath`
    and `formWithNoAttachmentReferencesAlsoNeedsNoAttachmentsDirectory`.

19. **Question:** Must copied real CSVs also appear in the report's `Files:`
    list, and where would they appear relative to generated files?
    **Assumption:** The amendment mandates entries for generated files but
    does not specify copied-file entries. Mixed-media tests check the ordered
    projection of all mandatory entries and the final `run-report.txt`,
    allowing copied-file entries in between. The search fixture has no copied
    files and therefore asserts the complete exact list. Only generated files
    belong in `Fictitious attachments:`; that line uses the map's natural order,
    not expression discovery order.
    **Tests:** `generatedPathsFollowEveryLongExportAndPrecedeTheReport`,
    `xlsformConversionPrecedesGenerationAndItsWarningsAndFileOrderArePreserved`,
    `singleUnicodeAttachmentKeepsUtf8LfAndRelativeReportPaths`, and
    `fictitiousNamesUseFilesMapOrderImmediatelyAfterEnumerators`.

20. **Question:** What precise wording and filename ordering does the additional
    stdout line require?
    **Assumption:** There is no prescribed sentence or filename order on stdout.
    The tests require every generated basename including `.csv`, the line's
    position after all other summaries, and disclosure that the content is
    invented. The semantic matcher accepts wording containing `invent`,
    `fictiti`, `fabricat`, or `synthetic`, case-insensitively; other equivalent
    wording may require adjusting this matcher. Report wording/order is exact.
    **Tests:** The stdout assertions in `CliAmendment2ReportTest`, through
    `CliAmendment2Support.inventedSummary`.

21. **Question:** How should suggestions for integer key questions behave?
    **Resolution (Dispute 5):** Amendment 2 step 3 now explicitly applies
    `{"min":1,"max":N}` when an integer question's keys are row numbers
    `1` through `N`. This supersedes the original `texts` assumption, which
    the clarification rejected. Tests require answers in that range and
    successful lookups, plus equivalence with the public pipeline configured
    with the numeric range. The global integer range is fixed at 700 to
    distinguish the required override from ordinary integer generation.
    **Tests:** `integerKeySuggestionsUseOneThroughNRangeAndLookupsSucceed`
    and the public pipeline helper, whose integer question names are supplied
    by the fixture. The integer fixture is an isolated temporary variant of
    the resource XForm; no production inputs are changed.

22. **Question:** Does an existing `fields` entry block suggested keys even if
    it contains only `missingRate`, and do injected keys bypass global blanking?
    **Assumption:** The stated condition is whether configuration names the
    question, not whether it provides an explicit answer. Any existing entry
    prevents injection. An injected `texts` entry otherwise behaves exactly
    like user-supplied `texts`, including replacing an existing instance
    default, respecting global missing rate, and leaving required-field rules
    unchanged. Fixed values, texts, expressions, and conditional rules retain
    their normal precedence. Suppressing a suggestion does not suppress file
    creation.
    **Tests:** The explicit-override parameterized test,
    `merelyNamingAFieldInConfigurationSuppressesSuggestedTexts`,
    `suggestedTextsStillObeyGlobalMissingRateForOptionalQuestions`, and
    `generatedKeysReplaceAnUnconfiguredInstanceDefaultAndReloadedCalculationsMatchRows`.

23. **Question:** How can byte output, seed forwarding, and configuration
    preservation be checked without inspecting implementation or fixing an
    unspecified pseudorandom algorithm?
    **Assumption:** Continue confirmed assumption 11: independently load the
    original input/media, call the published `FakeAttachments.of(form, seed)`,
    persist its output in a separate oracle directory, add only absent field
    entries to independently parsed JSON, reload, walk, and export through
    public APIs. Independently check CSV key/value joins, activated branches,
    repeat row counts, real-file bytes, exact report sections, and search codes
    so orchestration assertions are not only API-to-API equality. Determinism
    snapshots recurse into attachments; child JVMs change actual working
    directories and time zones. All temporary files stay under `.codex-runs`.
    **Tests:** `CliAmendment2PipelineTest` and the determinism/rerun tests in
    `CliAmendment2LifecycleTest`. The converter test reuses the existing,
    explicitly approved process double without changing it.

24. **Question:** What happens to an existing destination CSV on a rerun, and
    are copying failures ordinary output failures?
    **Assumption:** The unchanged base rules apply: files the run writes replace
    existing files, unrelated files remain, and a write/copy failure returns 1,
    prints no success output, and writes no fresh report. Missing-file detection
    uses the selected source media directory, not stale output files. Real
    source CSVs are copied byte-for-byte, including unread CSVs. The tests do
    not specify `.CSV` case handling, recursive media copying, symlinks, or
    source-media/output-directory aliasing, which the amendment leaves open.
    **Tests:** `rerunReplacesGeneratedAndCopiedFilesButPreservesUnrelatedOutputAndInputs`,
    `allRealCsvFilesAreCopiedByteForByteAndRemainReadableAfterReload`,
    `anExistingFileWinsOverInventionWhileTheOtherMissingFileIsStillBuilt`,
    and `attachmentWriteOrCopyFailureReturnsOneWithNoSuccessOutputOrReport`.

## Amendment 2 validation

- `mvnw.cmd -o -q test-compile` reaches test compilation but cannot complete:
  the cached `.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar` raises
  `java.nio.file.AccessDeniedException`. The `-e` retry confirms the same
  existing Windows file-access issue recorded for previous test batches.
  Logs: `.codex-runs/cli-amendment2-test-compile.log` and
  `.codex-runs/cli-amendment2-test-compile-detail.log`. No dependency was
  installed, repository copied, drive mapped, or build configuration changed.
- The repository's existing in-memory diagnostic compiler successfully
  compiles all **12 CLI/support sources**, including the four new Amendment 2
  sources, against cached binary APIs and JUnit 5 with `--release 17`.
  Log: `.codex-runs/cli-amendment2-memory-compile.log`. This is supplementary
  compilation evidence, not a successful Maven build.
- The public-API fixture probe loads both new XForms and their catalogs, then
  walks and exports them with controlled media. It verifies that the fixture
  can activate a preload-dependent branch, create two counted repeat rows,
  produce the intended impossible-constraint warning, and resolve cascading
  search choices/labels. The repeat count references a calculated node, as
  required by the XForm engine. Log: `.codex-runs/cli-amendment2-fixtures.log`.
- A diagnostic JUnit run executes all **48 new cases**, with no skipped or
  aborted tests and no discovery/container failures: **4 pass, 44 fail**.
  Every failure is due to the current CLI rejecting `--fake-attachments` as
  an unknown option, either directly or instead of the expected downstream
  diagnostic. Log: `.codex-runs/cli-amendment2-junit.log`. Consequently the
  successful fake-attachment paths cannot yet be validated end to end.
- `git diff --check` passes. Only this questions file is modified; all Java
  and resource additions are new files. Existing tests/resources, production
  code, specifications, and build files are unchanged. No commit was made.

## Dispute 5 validation (2026-10-17)

- The requested `mvnw.cmd -o -q test` stopped during test compilation;
  an `-e` retry confirms `AccessDeniedException` for the cached
  `.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar`. Logs:
  `.codex-runs/cli-dispute5-maven.log` and
  `.codex-runs/cli-dispute5-maven-detail.log`.
- The existing diagnostic compiler compiled all 12 CLI/support sources
  successfully with `--release 17`; the diagnostic JUnit launcher ran
  all 48 Amendment 2 cases: 47 passed, one failed, none skipped or aborted.
  The remaining failure is the report file order in the XLSForm test;
  its assertion is retained for the reasons recorded in the disputes file.
  Logs: `.codex-runs/cli-dispute5-compile.log` and
  `.codex-runs/cli-dispute5-junit.log`.
- This is supplementary verification against cached binaries, not a
  successful Maven build. No production sources or build files were read
  or changed, and no dependencies were installed or copied.

## Amendment 3 questions and test assumptions (2026-10-18)

New tests are in `CliAmendment3ReportTest` and `CliAmendment3LifecycleTest`,
with a new `CliAmendment3Support` helper and two XML/catalog fixture pairs
under `src/test/resources/ctosim/cli/amendment3/`. Existing tests and fixtures
are unchanged. Production sources were not opened, searched, or modified.

25. **Question:** What exact sentence must follow `FORM ERRORS:` on stdout?
    **Assumption:** Only the prefix and specified content are fixed. Tests
    require the field count as a standalone number, ordered names separated
    by `, `, `run-report.txt`, and the words/stems `block` and `enumerator`
    case-insensitively. The fixed prefix already names form errors. Other
    equivalent phrasing may require adjusting this semantic matcher. The
    alert occurs once and is the final line; report text is checked exactly.
    **Tests:** `CliAmendment3Support.summary` and its report/lifecycle callers.

26. **Question:** How are engine-dependent messages and record grouping tested
    without injecting synthetic submissions into the CLI?
    **Assumption:** Continue confirmed assumption 11: independently load the
    same input and configuration and walk submissions through the public API.
    The CLI must reproduce the first `FormError.message()` verbatim. Expected
    sections group those records by unindexed path in insertion order, use
    independently specified catalog rows, and sort distinct submission numbers.
    Independent assertions check known field order, six records per nested
    submission, three distinct paths with the same leaf name, row omission,
    output counts, exports, and warning retention. Invalid regexes and a scalar
    reference to two repeat values exercise expression errors covered by spec
    07 Amendment 10. These tests depend on that amendment's recovery API.
    **Tests:** All `expected(...)` comparisons; the exact-section, nested,
    missing-catalog, export, warning, and converted-form tests.

27. **Question:** Can records for one field have different messages, and which
    one supplies the displayed message?
    **Assumption:** The explicit first-record rule applies across both repeat
    instances and submissions. An invalid regex containing the current gate
    value or repeat position produces distinguishable engine messages. Coverage
    guards require different messages before asserting the first one is used.
    Engine diagnostic wording itself is not hard-coded. Spec 07 already
    normalizes message line breaks; the CLI preserves the resulting text.
    The Unicode fixture includes isolated CR and LF in the erroneous regex,
    and verifies a five-line section and UTF-8/LF report framing. No new rule
    for CRLF or Unicode line separators is inferred.
    **Tests:** `messageComesFromTheFirstRecordEvenWhenLaterSubmissionsHaveDifferentMessages`,
    `messageComesFromFirstRepeatInstanceInsteadOfTheLast`, and
    `unicodeFieldsAndMessagesSurviveUtf8AndEveryReportEntryStaysOnOneLine`.

28. **Question:** How should sparse memberships and first occurrence in a
    later submission be checked without prescribing a random algorithm?
    **Assumption:** A fixed-seed gate drawn from two texts controls relevance.
    Expected membership comes independently from the exported gate column.
    Coverage guards require both outcomes, numbers above nine, and more than
    twenty failures in the 80-submission case. The later-first-occurrence test
    selects the gate value opposite the first submission's gate in an initial
    run, then reruns with that relevance condition; it explicitly checks that
    the first submission has only alpha's error and later submissions add zeta.
    No particular pseudorandom draw sequence is asserted.
    **Tests:** `onlySubmissionsWithRecordsAreListedAndNumbersAreSortedNumerically`
    and `aFieldFirstFailingInALaterSubmissionIsAppendedAfterPreviouslyRecordedFields`.

29. **Question:** Does the new report section affect unsatisfied constraints,
    fictitious attachments, warnings, successful exports, or a later clean run?
    **Assumption:** Everything not mentioned remains unchanged. The form-error
    section immediately follows Enumerators and precedes either or both older
    optional sections; the stdout alert follows all existing lines, including
    the invented-attachment summary. A false constraint, config warning, or
    converter warning resembling an error does not invent a structured form
    error. Successful error-bearing runs still export data and return zero;
    reruns replace old counts/groups and remove the section when healthy.
    Existing process-double and determinism assumptions 8 and 10 still apply.
    **Tests:** The optional-section and no-section parameterized tests,
    converter-warning test, rerun tests, original-summary/export test, and
    determinism tests in the new classes.

## Amendment 3 validation

- `mvnw.cmd -o -q test-compile` reached test compilation but failed on the
  cached `.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar`. An `-e`
  retry confirms `java.nio.file.AccessDeniedException`, the same environment
  blocker recorded above. Logs: `.codex-runs/cli-amendment3-test-compile.log`
  and `.codex-runs/cli-amendment3-test-compile-detail.log`. No dependency was
  installed, repository copied, drive mapped, or build configuration changed.
- The existing in-memory diagnostic compiler compiled all 15 CLI/support
  Java sources, including all three new sources, with `--release 17` against
  cached binary APIs and JUnit 5. Log:
  `.codex-runs/cli-amendment3-memory-compile.log`. This is supplementary
  evidence of compilation, not a successful Maven build.
- The diagnostic JUnit launch executed all **33 new cases**, with no skipped,
  aborted, discovery, or container failures: **1 passed, 32 failed**. Of the
  failures, 28 stop because the CLI returns status 1 for the intended form
  expression error instead of recovering, and four encounter the unimplemented
  `Submission.formErrors()` accessor. The converter-warning-only case passes.
  Log: `.codex-runs/cli-amendment3-junit.log`. These are expected missing-feature
  failures against cached binaries; downstream section assertions and fixture
  coverage guards cannot yet be fully exercised. The runs reach the intended
  invalid-regex/repeated-reference errors without fixture load failures.
- A final retry of the requested Maven command has the same cached-JAR access
  failure. `git diff --check` passes. Only this questions file is modified;
  Java and fixture additions are all new files. No commit was made.

## Amendment 4 questions and test assumptions (2026-10-18)

New tests are isolated in `CliAmendment4UsageTest`,
`CliAmendment4PipelineTest`, and `CliAmendment4AttachmentsTest`, with the
new `CliAmendment4Support` helper and two new XML/catalog fixture pairs
under `src/test/resources/ctosim/cli/amendment4/`. Existing tests and
fixtures are kept unchanged. Production sources were not read or changed.

30. **Question:** Does the CLI impose a stricter question-name grammar than
    the configuration's `id`, and what counts as edge white space?
    **Assumption:** The CLI uses the stated nonempty/unpadded-name rule, with
    space, tab, CR, LF, and form feed as explicitly clarified in spec 04
    Amendment 4. Such values are rejected, not trimmed. Unicode names and
    internal spaces/punctuation pass argument validation; absent names are
    handled by the plan. Unicode whitespace classes, a value beginning with
    `-`, and a help token consumed as an option value are left open, as in
    question 3. No exact diagnostic sentence is required, only the problem
    name and usage. Duplicate identical and different values both fail.
    **Tests:** `CliAmendment4UsageTest`; the Unicode and absent-name pipeline
    tests. Invalid-name tests also supply missing inputs to check usage
    validation precedes I/O, and check that outputs remain untouched.

31. **Question:** How is the replacement of the walker by the fieldwork plan
    observable through the CLI, without inspecting constructors or internals?
    **Assumption:** Continue confirmed question 11, using the newly required
    public `Fieldwork` API as the orchestration oracle. Independently load the
    input and effective configuration, call `walkAll()`, and compare every
    wide/long export byte. Independent assertions cover round-robin metadata,
    nonoverlap/travel, GPS proximity, repeat row counts, unique/cyclic IDs,
    and exact report/warning content. Current spec 13, including its daily
    quota amendment, supplies the plan contract: the short eight-interview,
    two-enumerator fixture fits four interviews per enumerator on day zero.
    No random algorithm or constructor count is prescribed. GPS checks allow
    0.2 metres for coordinate serialization rounding.
    **Tests:** `CliAmendment4PipelineTest`, especially the exports, metadata,
    GPS, default-configuration, seed, and ID-cycle tests.

32. **Question:** Does `--id` replacement change configuration validation,
    warning wording, report layout, or the other CLI overrides?
    **Assumption:** No additional precedence over invalid configuration is
    stated, so invalid configuration combined with a valid replacement is
    not tested. With a valid configuration the effective `id`, seed and N
    all reach the plan; the file itself is unchanged. Existing warning
    categories remain ordered, with the plan's configuration warnings in
    the configuration slot and its post-walk warnings last. Plan warning
    prose is taken from its public API, independently checked for specified
    names/counts, rather than hard-coded. Warnings alone add no extra stdout
    line or report section. Existing structured constraint/error summaries
    must use the returned planned submissions.
    **Tests:** The before/after FORM override test, both warning-order tests,
    missing/empty ID pool tests, structured-report tests, and rerun test in
    `CliAmendment4PipelineTest`. The converter-category test also retains
    loader and stub warnings ahead of plan configuration warnings.

33. **Question:** How are fictitious keys combined with `id` and explicit
    question overrides before the plan is constructed?
    **Assumption:** Amendment 2's rules still apply: missing text keys get
    `texts`, integer row keys get `min:1,max:N`, and any existing `fields`
    entry prevents that injection. Independently generate attachment bytes,
    install the permitted suggestions in an independent configuration,
    reload with an independent media directory, then construct the plan.
    Fifty and fifty-one submissions distinguish unique assignment from
    independent key draws and check exhaustion. Missing rate one must not
    blank an assigned survey ID (spec 13 clarification). A `missingRate`-only
    text override has no possible IDs and must still produce the plan warning.
    The already approved converter process double is reused unchanged.
    **Tests:** `CliAmendment4AttachmentsTest`, covering text/integer keys,
    config/CLI IDs, explicit overrides, no fake-attachment flag, and XLSForm
    conversion with converter warnings before the plan warning.

34. **Question:** Does the determinism rule also cover fieldwork plans when
    the CLI is called repeatedly or from another working directory/time zone?
    **Assumption:** Yes; everything else is expressly unchanged. Keep input
    basenames/bytes equal and compare complete output snapshots, including
    the report, in child JVMs with different directories and zones. Compare
    exports against the public plan for each of four fixed seeds and require
    more than one ID permutation, without choosing an exact permutation.
    A later call without `--id` removes the prior plan warning/ID setting.
    **Tests:** Determinism, distinct-seed, and rerun tests in
    `CliAmendment4PipelineTest`. Existing 45-second child-process safeguards
    and workspace-local temporary-file rules are retained.

## Amendment 4 validation

- The requested `mvnw.cmd -o -q test-compile` reaches test compilation but
  cannot complete. The `-e` retry confirms `java.nio.file.AccessDeniedException`
  for `.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar`, the same
  cached-JAR access failure documented above. Logs:
  `.codex-runs/cli-amendment4-author-test-compile.log` and
  `.codex-runs/cli-amendment4-author-test-compile-detail.log`.
- The existing in-memory diagnostic compiler successfully compiles all
  **19 CLI/support sources**, including the four new sources, with
  `--release 17` against the cached binary APIs and JUnit dependencies.
  Log: `.codex-runs/cli-amendment4-author-memory-compile.log`. This is
  supplementary compilation evidence, not a successful Maven build.
- A diagnostic JUnit run executes all **60 new cases**: **24 pass, 36 fail**,
  with no skipped/aborted tests or failed discovery containers. Failures
  concern the unsupported `--id` option, exports/metadata/GPS still using
  independent walks, duplicate IDs, and missing plan warnings. The new forms
  and catalogs load through the public APIs; no fixture-loading or setup
  exception occurs. Some downstream assertions cannot be reached until the
  CLI integration is implemented. Log:
  `.codex-runs/cli-amendment4-author-junit.log`.
- Only new test/support files, new fixtures, and this questions-file
  addition are included. Existing tests, production code, specifications,
  and build configuration are unchanged. No dependencies were installed,
  Maven repositories copied, drives mapped, or commits created.

## Clarification of Amendment 4: sized fictitious files (2026-10-23)

New coverage is isolated in `CliIdSizingBoundariesTest`,
`CliIdSizingPipelineTest`, and `CliIdSizingSupport`. The new fixture is
`src/test/resources/ctosim/cli/id-sizing/cascade.xml` with its catalog and
a two-household real CSV. Existing tests and fixtures are unchanged. No
production source was opened, searched, or modified.

35. **Question:** Which submission count, seed, and id reach the new overload
    when CLI options replace configuration settings?
    **Assumption:** "The run's" values mean the effective values after the
    documented replacements: last valid `-n`/`--submissions` and `-s`/`--seed`,
    and `--id` instead of the configuration's id. Defaults apply when no
    configuration is supplied. Unicode names retain their decoded spelling,
    consistent with confirmed question 30. The source configuration is not rewritten.
    **Tests:** `cliIdOverridesConfigurationAndLastCountAndSeedReachAttachmentGeneration`
    (options on either side of FORM),
    `cliCountCanReduceConfiguredExpansionBackToLegacySize`, and
    `defaultSubmissionCountAlsoSizesTheFileWhenOnlyCliIdIsGiven`, and
    `unicodeIdFromConfigurationOrCliIsForwardedToTheSizingFactory`.

36. **Question:** Does "enough rows" mean N rows exactly, and is expansion
    decided by the original file's row count or the id level's code count?
    **Assumption:** Use the explicitly referenced spec 12 Amendment 1 and its
    clarification: compare N with the original id-level code count; round
    child counts up per parent; retain earlier levels and make later levels
    unary on expansion. Thus district/20 produces 20 rows even though the
    ordinary file has 27 rows, village/10 produces 12, and household/501
    produces 504. At or below capacity, legacy bytes remain unchanged.
    First-level padding follows the spec 12 clarified examples. No exact
    pseudorandom sequence is invented: attachment bytes are additionally
    compared with the public four-argument factory on independent inputs.
    **Tests:** `effectiveIdLevelAndCountDetermineAttachmentSize` and
    `expandedCodesUseRoundedUpBranchCountAndCorrectZeroPadding`.

37. **Question:** Does the CLI infer an id when none is configured, expand
    plain pulldata key files, resize existing media, or size by an explicit
    override's pool instead of N?
    **Assumption:** No: pass null for absent id, otherwise pass the effective
    name and N unchanged. Eligibility and file sizing are spec 12's rules;
    only the fictitious search file containing the named id level expands.
    An explicit `fields` value still controls the plan's possible values
    but does not change the arguments passed to attachment generation.
    Existing media remains authoritative and copied byte-for-byte when
    another fictitious file causes creation of the attachments directory.
    **Tests:** `noIdOrAnIneligibleIdKeepsLegacyAttachmentBytesEvenForLargeN`,
    `textPulldataIdStillUsesFiftyKeysRatherThanExpandingNonSearchFiles`,
    `explicitIdPoolDoesNotChangeWhichFileOrHowManyRowsAreGenerated`,
    `existingMediaIsCopiedExactlyAndNeverExpandedToMeetN`, and the
    no-flag test. Existing spec 10 tests already cover invalid argument
    validation; no new option or error semantics are inferred here.

38. **Question:** Must the larger files affect the actual plan, exports,
    warnings, converted forms, and subsequent runs?
    **Assumption:** Amendment 2's reload still precedes the plan; sizing is
    not only an output-file change. Compare all wide/long bytes and warnings
    with independent public factory/load/Fieldwork/exporter calls. The
    current spec 13 cascade rules allow distinct ids with sufficient viable
    choices; no explicit parent override restricts these fixtures. The
    assigned id remains present with its missing rate set to one. Exact
    random id order is not prescribed. The existing converter process double
    is reused; this does not test actual XLSForm conversion. Original source
    media, not stale output attachments, supplies each new run's missing-file
    determination. Determinism includes every generated file recursively.
    **Tests:** `expandedAttachmentsAreReloadedBeforePlanningAndExporting`,
    `convertedXlsformUsesEffectiveIdNAndSeedForSizedAttachments`,
    `rerunResizesFromSourceAndDoesNotReusePriorOutputAttachmentsOrId`, and
    `expandedAttachmentsAndExportsAreByteIdenticalAcrossWorkingDirectoriesAndTimeZones`.

## Sized fictitious files validation

- Requested `mvnw.cmd -o -q test-compile` was run after adding the new
  sources. It fails during test compilation; the `-e` retry identifies
  `java.nio.file.AccessDeniedException` for
  `.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar`. Logs are
  `.codex-runs/cli-id-sizing-test-compile.log` and
  `.codex-runs/cli-id-sizing-test-compile-detail.log`. The initial check,
  before adding tests, had no diagnostics; it does not establish compilation
  of the new sources. No repository, dependency, permission, or build
  configuration changes were made to work around the error.
- The existing diagnostic in-memory compiler successfully compiles all
  **22 CLI/support sources**, including all three new Java files, against
  cached public binary APIs and JUnit with `--release 17`. This is
  supplementary compilation evidence, not a successful Maven build. Log:
  `.codex-runs/cli-id-sizing-memory-compile.log`.
- The diagnostic JUnit run executes all **37 new cases**: **10 pass and
  27 fail**, with no skipped/aborted tests or failed discovery containers.
  The fixtures and catalogs load successfully. Failures concern unchanged
  attachment sizes/content and insufficient distinct survey ids; assertions
  downstream of those failures remain unverified until implementation.
  Log: `.codex-runs/cli-id-sizing-junit.log`. This uses the supplementary
  compiled tests and cached binaries, not a successful Maven test run.
- The final requested Maven compilation attempt still reports the cached-JAR
  failure. Only new test/support files, new fixtures, and this questions-file
  addition are changes for this task. Existing tests are retained, and no
  production code, specification, build file, or commit was changed.

## Amendment 5 questions and test assumptions (2026-10-23)

New coverage is isolated in `CliAmendment5ActivationTest`,
`CliAmendment5ReportTest`, and `CliAmendment5LifecycleTest`, with the new
`CliAmendment5Support` helper and the XML/catalog fixture pair under
`src/test/resources/ctosim/cli/amendment5/`. Existing tests and fixtures are
unchanged. No production source was opened, searched, or modified.

39. **Question:** Does "without problems" mean disabled injection or an enabled
    plan that produces no records?
    **Assumption:** It means disabled injection. The explicit activation rule
    uses the presence of the configuration setting or flag; spec 04 Amendment
    6 confirms that all-zero rates are a present setting. Enabled runs with
    zero rates or no eligible targets therefore write a header-only answer
    key, list it in Files, and report zero in both summaries. A flag does not
    replace configured zero/custom rates or bypass invalid configuration.
    **Tests:** The all-zero, absent-setting, default/partial-setting,
    configured-rate precedence, invalid-configuration, and ineligible-target
    tests in the new activation/report classes.

40. **Question:** What exact sentence should stdout use, and where does the
    report's Problems line go relative to Files?
    **Assumption:** Stdout has no prescribed wording beyond the distinct
    submission count and `answer-key.csv`; tests require those tokens on
    the third line without prescribing a verb or punctuation. The report
    uses the exact specified line, following Enumerators and all present
    optional sections and preceding Files. All seven nonempty combinations
    of the three earlier optional sections are exercised. Existing summary
    order and the final FORM ERRORS alert remain unchanged.
    **Tests:** `summaryCountsDistinctAffectedSubmissionsRatherThanDurationRecords`,
    `problemReportLineFollowsOlderSectionsAndStdoutLinePrecedesTheirSummaries`,
    and shared `summary` assertions.

41. **Question:** How can CLI orchestration be checked independently without
    requiring a particular random algorithm or inspecting production code?
    **Assumption:** Continue confirmed assumptions 11 and 31: separately load
    the form and effective configuration, walk one public Fieldwork plan,
    compare AnswerKey.csv(plan.problems()) and every wide/long export byte.
    Spec 14 owns problem selection and distributions; these tests check CLI
    activation and forwarding for all seven rate settings, including the
    effective seed, count and id. Independent assertions check header/UTF-8,
    file order, two duration records per target, distinct target counts at
    N=1, N=3 and N=24, zero eligible targets, and preserved warnings.
    No particular target numbers or probabilistic frequencies are imposed.
    **Tests:** The default/custom-rate, effective-option, count, warning,
    seed, and export/key comparisons in all three new test classes.

42. **Question:** Should a disabled rerun delete an existing answer key, and
    should a failed key write delete an earlier successful report?
    **Assumption:** Neither deletion is specified. The unchanged rule says
    files the run does not write are left alone. A disabled rerun preserves
    the old key but removes it from its report and summary. An enabled run
    replaces/truncates the key, including to header-only at zero rates.
    A failure to write even a header is status 1 with no stdout and no new
    report; an older report remains byte-for-byte unchanged. A nonempty
    directory at the key path provides a portable failure without ACL changes.
    **Tests:** Rerun, obstructed-key, and disabled-obstructed-key tests in
    `CliAmendment5LifecycleTest`.

43. **Question:** Are new parsing conventions introduced for the flag?
    **Assumption:** Only the stated valueless option and duplicate rejection
    are added. It can precede or follow FORM, consumes no following FORM or
    option, and does not count as FORM. A third positional argument is not
    a boolean value for it. Duplicate validation precedes I/O, while help
    still ignores all other arguments. Unspecified syntax such as
    `--problems=true` and combined flags remains untested (question 3).
    **Tests:** Flag placement, duplicate-before-I/O, help, and positional
    argument tests in `CliAmendment5ActivationTest`.

44. **Question:** Do conversion, warnings, UTF-8, and determinism guarantees
    extend to the answer key?
    **Assumption:** Yes: everything not mentioned remains unchanged. The
    previously approved converter process double is reused read-only, now
    serving the new fixture. Converted filenames follow the answer key in
    Files, converter warnings stay first, and plan warnings stay last.
    AnswerKey uses spec 08 CSV text (no final LF), whereas the report ends
    with one LF. Determinism keeps source/config basenames equal across
    process directories/time zones, compares all output bytes, and also
    exercises repeated calls and distinct fixed seeds. Downstream component
    behavior is tested through its published API, not reimplemented.
    **Tests:** UTF-8/framing, fallback warning ordering, converted-form,
    working-directory/time-zone, and repeated-seed tests.

## Amendment 5 validation

- The requested `mvnw.cmd -o -q test-compile` reaches test compilation but
  cannot complete. The `-e` retry confirms `java.nio.file.AccessDeniedException`
  for `.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar`, the same
  environment blocker documented for prior amendments. Logs:
  `.codex-runs/cli-amendment5-test-compile.log` and
  `.codex-runs/cli-amendment5-test-compile-detail.log`.
- The existing in-memory diagnostic compiler successfully compiles all
  **26 CLI/support sources**, including the four new files, with
  `--release 17` against cached public binary APIs and JUnit dependencies.
  Log: `.codex-runs/cli-amendment5-memory-compile.log`. This is supplementary
  compilation evidence, not a successful Maven build.
- A diagnostic JUnit run executes all **50 new cases**: **9 pass, 41 fail**,
  with no skipped/aborted tests or failed discovery containers. Failures
  concern the unsupported `--problems` option, missing answer keys/report
  lines, and unimplemented problem APIs. The clean baseline and new fixture
  load/export successfully; assertions downstream of feature failures await
  implementation. Log: `.codex-runs/cli-amendment5-junit.log`.
- No dependency was installed, Maven repository copied, drive mapped,
  permissions changed, production code read/modified, or commit created.
  Existing test files are retained. Temporary probes and logs are confined
  to `.codex-runs/`.

## Dispute 7 validation (2026-10-24)

No new contract questions arose. The `only(name, rate)` test helper now
explicitly disables outliers and enumerator faults as required to isolate
the original problem settings under spec 04 Amendment 7.

`mvnw.cmd -o -q test` could not complete test compilation; an `-e` retry
confirmed `AccessDeniedException` for the cached
`.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar`. The existing
diagnostic compiler successfully compiled all 26 CLI/support sources,
and the diagnostic JUnit launcher ran all 50 Amendment 5 tests successfully.
These are supplementary checks, not a successful Maven build. Logs:
`.codex-runs/cli-dispute7-maven.log`,
`.codex-runs/cli-dispute7-maven-detail.log`,
`.codex-runs/cli-dispute7-compile.log`, and
`.codex-runs/cli-dispute7-junit.log`.

## Dispute 8 validation (2026-10-25)

No new contract questions arose. The `only(name, rate)` helper now sets
`leftOpen` to 0 to isolate the requested problems under spec 04 Amendment 9.

`mvnw.cmd -o -q test` could not complete test compilation; an `-e` retry
confirmed `AccessDeniedException` for the cached
`.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar`. The existing
diagnostic compiler successfully compiled all 26 CLI/support sources,
and the diagnostic JUnit launcher ran all 50 Amendment 5 tests successfully.
These are supplementary checks, not a successful Maven build. Logs:
`.codex-runs/cli-dispute8-maven.log`,
`.codex-runs/cli-dispute8-maven-detail.log`,
`.codex-runs/cli-dispute8-compile.log`, and
`.codex-runs/cli-dispute8-junit.log`.

## Amendment 6

45. Should `<blocker>` and `<field>` show names or unindexed paths? I assume the report prints `Repair.blocker()` and `Repair.field()`, using the unindexed paths for grouping and catalog lookup as in Amendment 1. This affects `fourNestedRepairsPerSubmissionCountOnceForBothBlockerAndField` and `pathsSeparateNamesakesAndFirstRecordsDetermineOrderCountsAndExamples`.

46. Does CRLF count as one line break? I assume CRLF, lone CR and lone LF each become one space, and two consecutive LFs become two spaces. This affects `eachLineBreakInEitherValueBecomesOneSpaceAndOtherTextSurvives`.

## Amendment 7

47. Does a repeat note keep the instance counts when no submission qualifies? I assume the line ends with `(0 of m repeat instances)`, even when m is zero, with no colon or list. This affects `countsDistinctSubmissionsAndOnlyTheRecordsOfEachNestedNote`, `exactlyTwentyArePrintedAndTheTwentyFirstAddsAnEllipsis` and `evenWhenAllRepeatsAreEmptyEachNoteHasTwoZeroCounts`.

48. How does one flag interact with an explicit configuration value? I assume it enables notes even with `exportNotes: false`, and only two command-line occurrences count as a duplicate. This affects `flagBeforeFormOverridesFalseAndPreservesOtherSettings` and `configuredTrueSurvivesOverridesAndOneExplicitFlagIsRedundant`.

## Amendment 8

49. Does an editable survey id appear in `not compared` even when classified? I count it there, along with unclassified exact questions, own questions and the back-checker question. This affects the exact sections in `CliBackCheckReportTest`.

50. Where do conversion and loading warnings go relative to the back-check simulation warnings? I require all four sources after the survey, with configuration before run, and leave their other relative positions open in `CliBackCheckInputsTest`.

51. Must a file invented only for the back-check appear in the survey's fictitious attachments section and file list? I require the file and its use, leaving its listing open in `fillsBackCheckOnlyFileWhetherOrNotTheSurveyNeededFakes`.

52. What Stata syntax can the Java tests assume? The script checks in `CliBackCheckDoFileTest` assume literal import paths and option lists, direct renames and conventional Stata commands for deduplication, encoding and date generation. Equivalent macro or loop implementations may need different assertions.

53. When the id has no match, does the script warning supplement the configuration warning from spec 15? I assume the reason for omitting the script is identifiable alongside the warning naming the id in `omitsScriptWhenTheSurveyIdDoesNotCorrespondToASharedQuestion`.

54. Does an unusable setting count as having neither source? The omission cases in `CliAmendment9Test` assume yes, including when the name is only a generated repeat column. They expect the setting in a warning about the missing username or omitted script, even if there is a separate configuration warning.

55. Does the 29-character limit also apply to a source used only to create numeric labels? `thirtyCharacterSourceCanSupplyLabelsThoughTooLongForComparison` assumes it limits the compared variables passed to IPA, so an importable 30-character source can still provide labels.

56. Which labelled conversion commands should the Java tests recognize? `CliAmendment9Script` assumes direct `encode` or `egen group(...), label` in the relevant import block, with the result passed to the corresponding IPA option. Equivalent multi-step conversions may need different assertions.

57. How should JUnit recognize exclusion of unanswered IDs? `CliBackCheckMissingIdTest` assumes each import filters its current ID column before saving or comparing, even if that export happens to have all IDs present or all absent. It recognizes direct `drop if` or `keep if` commands using missingness or empty-string comparisons. Equivalent multi-step filters may need different assertions.

58. How can a shared, exact ID be left blank when the survey supplied a value? `blankMappedIdIsFilteredFromTheComparisonWhileZeroIsAValidId` assumes spec 15's ordinary generation fallback applies when the check form rejects 1, so the optional field's `missingRate` of 1 leaves it blank while an accepted 0 copies exactly.

59. How should tests recognize free English advice? The tests using `CliCorrectionSupport` look for the field name and a common English correction verb or form term on the same line. `inventedFilesAreMentionedAsAPossibleCauseInTheAdviceItself` also looks for words indicating invented file content and possible causation, even for a filtered question without its own search. Equivalent wording may need additional vocabulary.

60. Does “at least one of these sections” on the back-check's output include all five problem sections? `CliCorrectionSectionsTest` assumes any one suffices, including an unsatisfied constraint alone, and that the back-check gets a single problem notice. Only the survey gets separate summaries of the new sections.

61. In what order should choice columns appear? `CliLostAnswerReportTest` assumes the record's iteration order. `CliRepeatedChoiceReportTest` uses the same order in the list and filter and assumes a blank choice cell is printed as `(blank)`.

62. Which loss cause or field should be expected when engine evaluation order or navigation determines it? `CliLostAnswerReportTest` and `repeatNavigationErrorsShowExpressionsForTheFieldNamedByTheEngine` use the public fieldwork records for those decisions. They assume a repeat named in an error shows its direct `jr:count` reference as `${two}`.

63. Can a repair have no constraint to display? Spec 07 Amendment 14 describes repairs only after constraint failures. `CliCorrectionSectionsTest` covers the constraint line when present and leaves the unreachable omission case open.

64. Which cause should the advice address when several are listed? `CliOfferReportTest` assumes it covers at least the cause supplying the details. It looks for broad English cues about that cause or what to inspect, so equivalent wording may need more vocabulary.

65. Can a loss show both expressions? Spec 07 Amendment 19 gives a `search()` loss an empty `choiceFilter`. `CliOfferReportTest` expects only the search even for `backup`, which also has an itemset filter, and only the filter for ordinary filtered questions. It leaves the relative order of two nonempty expressions untested.

66. Can a submission appear in two lists for one question? The repeat tests in `CliOfferReportTest` assume distinct submission numbers are counted separately per cause when different instances lose answers for different reasons. The first instance of the highest-priority cause supplies the details.

Answers to 64-66, reviewed one by one: confirmed. The advice addresses the cause
that gives the details (64); a question with `search()` shows only the search
(65); two instances of a question can put one submission in two lists (66).

67. In what order should several blank cells be listed? `CliFilteredProtectionTest` assumes the order of the displayed choice columns, skipping populated cells and columns belonging only to another lost value.

68. Does the grouping rule apply to both comparison values in a six-argument search? `nestedFunctionAndArithmeticFilterAreEachParenthesized` in `CliSearchProtectionTest` assumes both accept XPath expressions and each compound expression goes in round parentheses, including the filter value.

69. How can a test recognise the free wording about required being insufficient? For each constraint in `CliSearchProtectionTest`, the advice check looks for a reference to requiring an answer and a common English indication of insufficiency, without prescribing a sentence. Unusual paraphrases may need review.

70. Which code comes first if a later code shows its second value sooner? The file-order tests in `CliAttachedFileProtectionTest` use the earliest first row among conflicting codes for each column, ignoring the choice list's `sortby` order.

71. Does one unquoted column prevent checking the other column? The dynamic-column tests in `CliAttachedFileProtectionTest` assume the whole search keeps both Amendment 12 expressions, even when the quoted column alone would show a conflict.

72. How can tests recognise the two new explanations in free prose? `conflictAdvice` and `realFileAdvice` in `CliAttachedFileProtectionTest` look for English terms conveying the ambiguity and insufficiency of required, or verification of one value per code in the real file. Unusual paraphrases may need review.

73. Which brackets surround a compound count? The repeat assertions in `CliCorrectionRiskTest` assume XPath parentheses around the full expression in the protection only. A reference to a survey calculate stays a single field, unlike a converter-generated count node.

74. How should conditional read-only status affect the report? `bothKindsFollowCalculationsThroughReadOnlyFieldsButStopAtEditablePrefills` treats a question that can be edited in another interview as editable for both inclusion and dependency traversal, even if locked throughout this run.

75. Is a repeat containing only read-only questions protected? `protectionMustReachEveryEditableQuestionInsideTheRepeat` assumes yes because no editable question lacks a guard. It also takes any actual call in the specified relevance as sufficient, regardless of the comparison used.

76. What identifies a distinct dependency when names coincide? `equalNamesInDifferentGroupsAreResolvedAndDeduplicatedByPath` uses full instance paths without indices, as in Amendment 1, so the same name can appear with two different rows.

77. How should free advice be checked? `CliCorrectionRiskTest.advice` requires the field name and additional alphabetic text on the same line. Whether that text gives useful English guidance remains a matter for review.

78. What counts as a whole number or a name in brackets, and which spaces survive printing? `evenWithoutInstancesEveryOffendingColumnAppearsOnceInReportOrder` treats `0` and `member_2` as valid and preserves spaces other than the converter padding described in spec 07.

79. Does the calculated node generated for a repeat count get an entry too? `theRepeatOwnsBothItsRelevanceAndItsConverterGeneratedCount` assumes the expression belongs only to the repeat, since the helper has no survey row under spec 02, Amendment 1.

80. Must the new advice repeat the field name? `CliAlwaysBlankTest` assumes the new section needs nonempty advice and the specified `indexed-repeat()` for brackets. For existing constraint advice, `integerAdvice` retains Amendment 10's field name and checks for 9 or nine, digit or digits, and text. The precise meaning of the prose needs human review.

81. Does Amendment 15 remove the caveat even from Amendment 18? `CliRepeatRelevanceTest` and `CliRepeatSubjectTest` assume only the later protection against changing subjects carries `(not yet tried on SurveyCTO)`, including when both entries occur together.

82. Which spelling appears after `Language:` on a case-insensitive match or fallback? `CliInterviewLanguageTest` assumes the requested spelling survives, and each unavailable translation gives its own spec 07 warning with the usual back-check prefix where applicable.

83. How are several matching expressions on one row ordered? `CliRepeatSubjectTest` uses Amendment 10's column order within the row and counts two matching calls in one expression as one line.

84. How should tests recognize freely worded advice? `CliStaticReportSupport` checks for `and` with guidance on combining conditions, words about copying to a column and filtering for `value`, and words about all choices and reliance on `index()` alone for moving answers. Equivalent wording may need human review.

85. Does a zero count or a conditional read-only setting remove a risk when nobody answered in this run? `CliNeverAskedRelevanceTest` assumes the check is static as in Amendment 14. A count of zero is still a count, and a conditionally editable question still qualifies.

86. How should tests recognize the free advice in Amendment 19? `CliNeverAskedReportTest` looks for `count(`, wording about hidden instances or unticked choices, and a warning against using `begin repeat` for the choice condition. `CliChangingFilterAdviceTest` looks for `once(` and guidance on using a calculated value in the filter. Equivalent prose may need review.

87. How should tests distinguish the two kinds of free advice in Amendment 20? `CliChoiceMembershipTest` looks for the missing value, a reference to the list or choices, and wording about absence and addition. For a listed value it checks for the cause (pre-fill, finalisation or calculation order) and rejects claims of absence or instructions to add the choice. It follows question 86 for changing filters. Equivalent prose may need review.

88. Which value controls the advice when a multiple selection loses both listed and unlisted values? The basket and reverse cases in `CliChoiceMembershipTest` use the first lost value in answer order, as for the heading and choice details in Amendment 10.

89. What goes on a `no choice` line for a quoted value or a multiword equality? `CliConditionChoicesTest` and `CliConditionReportTest` show the missing value without quotes and, for a multiword equality, only the absent word. The relevance keeps the original literal.

90. What makes two comparisons different? `CliConditionDependenciesTest` treats reversed operands as the same comparison and keeps different operators distinct. It preserves the literal spelling on the left of the colon and single-quotes the value inside `selected()`.

91. What identifies a question when names coincide or catalog rows are missing? `CliConditionReportTest` uses the full path for identity as in Amendment 14 and omits only the row suffix for an absent catalog entry as in Amendment 1, including on detail lines.

92. How should tests recognise the freely worded advice? The three `CliCondition*Test` classes use `CliConditionSupport` to check for the main ideas with alternative English terms and check the actual suggested code for a matching label. Equivalent phrasing may need review.
