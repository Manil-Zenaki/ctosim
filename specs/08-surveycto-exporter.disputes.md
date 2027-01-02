# Disputes — spec 08 (SurveyCTO exporter)

## Dispute 1: audio audits are no longer written unchanged (Amendment 1)

Amendment 1 says "`audio audit` fields are written like `text audit`
fields: when the field's element is present in the XML, the attachment
URL of `AA_<u>_AFTER_0S.m4a`". The `"audio audit"` and `"AuDiO audit"`
cases of `SurveyCtoExporterValueTest.otherTypesAreStoredVerbatimIncludingSpecialMultiwordTypes`
still expect the stored value unchanged (the test author noted this in
question 11).

Requested change: remove those two cases from that parameterised test
(the new `SurveyCtoExporterAudioAuditAmendmentTest` covers audio audits,
including the case-insensitive type).

## Adjudication

### Dispute 1: upheld; obsolete verbatim expectations removed

Amendment 1 explicitly changes `audio audit` fields to emit the attachment
URL of `AA_<u>_AFTER_0S.m4a` when the field element is present, and an empty
cell when it is absent. This supersedes the original unchanged-value rule.
The confirmed case-insensitive type comparison applies to `AuDiO audit`
as well. Both disputed cases therefore contradict the current spec.

Removed only `"audio audit"` and `"AuDiO audit"` from
`SurveyCtoExporterValueTest.otherTypesAreStoredVerbatimIncludingSpecialMultiwordTypes`.
All other cases remain. Kept `SurveyCtoExporterAudioAuditAmendmentTest`
unchanged: its present-element, absent-element, synthesized-filename and
case-insensitive assertions follow Amendment 1 and the unchanged attachment
encoding rules. In particular,
`presentAudioAuditGeneratesAnAaFilenameRegardlessOfStoredValue` and
`audioAuditRecognitionRetainsCaseInsensitiveTypeComparison` retain coverage
of the behavior that replaces the two removed expectations.

Question 11 records an earlier instruction to preserve existing tests;
the current adjudication request explicitly authorizes fixing incorrect
tests. No implementation source was read or modified.

### Validation

- `mvnw.cmd -o -q test` stopped in `testCompile` with a fatal compiler
  error naming `.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar`.
  Log: `.codex-runs/exporter-dispute-test.log`.
- The existing independent compiler probe successfully compiled all 11
  selected exporter/catalog/factory test and support sources with
  `--release 17`, using existing compiled classes and cached dependencies.
  Log: `.codex-runs/exporter-dispute-compile.log`.
- A diagnostic JUnit run of `SurveyCtoExporterValueTest` and
  `SurveyCtoExporterAudioAuditAmendmentTest` passed all 145 tests, with no
  skipped/aborted tests or failed containers.
  Log: `.codex-runs/exporter-dispute-junit.log`.

This verifies compilation and execution of the affected tests; it does
not establish a successful full Maven suite run. No dependencies, build
configuration, production sources, or published fixtures were changed.

## Dispute 2: tests superseded by Amendment 2

1. Blank select_multiple dummies. Amendment 2 (from the third export,
   where the relevant select_multiple `m_blank` left blank has `0` in
   all twelve dummies) says a present but empty element gives `0` dummy
   cells; only an absent element gives empty cells. These tests expect
   empty dummies for a present empty element:
   `SurveyCtoExporterValueTest.dummySelectionUsesWholeItemsAndEmptySelectionsHaveEmptyDummies`,
   `SurveyCtoExporterRepeatTest.jobLongRowsFollowSubmissionThenParentThenInstanceAndRetainExpandedValues`
   (`J2`'s empty `<tags/>`),
   `SurveyCtoExporterRepeatTest.nestedSelectAndGeopointCellsUseTheRightInstanceAndPreserveEmptyVersusZero`,
   `SurveyCtoExporterSecondRepeatRulesTest.blankAbsentAndPaddedNestedSelectsHaveEmptyDummyCells`
   ("Present empty selection"). Requested: expect `0` for present empty
   elements; keep empty cells for absent elements and padded instances.
2. `SurveyCtoExporterAmendmentMetadataTest.instanceNameCellPreservesStoredTextAndCsvEscaping`
   expects `  leading and trailing  ` unchanged; Amendment 2 removes
   trailing spaces (`  leading and trailing`). Requested: expect the
   trailing spaces removed; the rest of the test is unchanged.
3. `SurveyCtoExporterValueTest.otherTypesAreStoredVerbatimIncludingSpecialMultiwordTypes`
   lists `comments` among types written unchanged; Amendment 2 writes
   `comments` fields like media fields (an attachment URL). Requested:
   drop `comments` from that list (`SurveyCtoExporterCommentsAmendment2Test`
   covers it).

## Adjudication of Dispute 2

### Point 1: upheld; present empty selections have zero dummy cells

Amendment 2 explicitly distinguishes an element that is present but empty
from one that is absent. The former produces `0` in every dummy column;
the latter produces empty dummy cells, including padded repeat instances.
The field's own column stays empty in both cases. This supersedes the
original empty-stored-value rule and the earlier confirmed assumptions
where they conflict with Amendment 2.

- Updated `SurveyCtoExporterValueTest` to expect four zero dummies for its
  present empty `<value>` element. Whole-item matching and repeated-item
  expectations remain. Renamed the method to
  `dummySelectionUsesWholeItemsAndPresentEmptySelectionsHaveZeroDummies`.
- Updated `SurveyCtoExporterRepeatTest` in both disputed methods: J2's
  present `<tags/>` now gives zero dummies in its wide block and long row.
  Its own tags cell and empty geopoint components remain empty. Existing
  absent/padded-instance assertions are unchanged.
- Updated `SurveyCtoExporterSecondRepeatRulesTest` for the present empty
  `<job_days/>` in both layouts: the own column remains empty, and all
  three dummies are zero. Kept empty cells for the absent selection in a
  present job, padded jobs, and padded outer members. Renamed the method to
  `blankNestedSelectsHaveZeroDummiesWhileAbsentAndPaddedSelectsHaveEmptyCells`.

### Point 2: upheld; instanceName loses trailing spaces only

Amendment 2 explicitly removes trailing spaces from `instanceName` cells.
The disputed input `  leading and trailing  ` must therefore produce
`  leading and trailing`, retaining its leading spaces. Updated that
expected value in `SurveyCtoExporterAmendmentMetadataTest`, and renamed
the method to
`instanceNameCellRemovesTrailingSpacesAndPreservesOtherTextAndCsvEscaping`.
The other inputs and assertions for empty text, Unicode, CSV-special
characters, and both output layouts remain unchanged. No broader
whitespace normalization is inferred.

### Point 3: upheld; comments are attachments, not verbatim values

Amendment 2 explicitly makes `comments` use the media-field rule: the
attachment URL of the stored filename, or an empty cell for an empty
value. Removed only `comments` from
`SurveyCtoExporterValueTest.otherTypesAreStoredVerbatimIncludingSpecialMultiwordTypes`.
Kept `SurveyCtoExporterCommentsAmendment2Test` unchanged: it covers stored
filenames, empty/absent fields, UTF-8 form encoding, and grouped/repeated
fields under the amended rule. Other verbatim-type cases are unchanged.

### Earlier Dispute 1: ruling retained

The two obsolete audio-audit cases are already absent from the verbatim
test. Amendment 2 leaves Amendment 1's audio-audit rule unchanged, so the
previous ruling and `SurveyCtoExporterAudioAuditAmendmentTest` are retained.

### Validation of this adjudication

- `mvnw.cmd -o -q test` stopped during `testCompile` with a fatal compiler
  error naming `.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar`.
  Log: `.codex-runs/exporter-dispute2-maven-test.log`.
- The existing independent compiler probe, adapted under `.codex-runs/`,
  successfully compiled all 18 exporter/catalog/factory test and support
  sources with `--release 17`, using existing compiled classes and cached
  dependencies. Log: `.codex-runs/exporter-dispute2-compile.log`.
- Diagnostic JUnit execution ran the four modified test classes, the
  unchanged audio-audit class, and all five Amendment 2 test classes:
  **268 tests passed**, with no skipped/aborted tests or failed containers.
  Log: `.codex-runs/exporter-dispute2-junit.log`.

These results verify compilation and the selected tests' execution; the
full Maven suite remains unverified. No production source was read or
modified, and no build configuration, dependencies, or fixtures changed.

## Dispute 3: the catalog's version, superseded by Amendment 3 (2026-11-07)

**Test:** `SurveyCtoExporterContractTest.catalogTitleAndVersionWinOverDefinitionAndInstanceMetadata`.

**Spec:** Amendment 3: "`formdef_version` is the `version` attribute of
the root element of the submission's instance when it has one, and the
catalog's version otherwise". Clarification (Amendment 3), assumption 17.

**What the test does:** its instance's root is
`<data id="export_test" version="instance-version">`, and it expects the
catalog's `v08` in `formdef_version`; the instance's version now wins, so
the cell holds `instance-version`.

**Requested change:** expect `instance-version` in `formdef_version` (or
drop the `version` attribute from this instance and keep `v08`), keeping
the assertions on the file name, the header, the title and the ignored
`instanceName` and `review_status`.

## Adjudication of Dispute 3 (2026-11-07)

### Dispute 3: upheld; the submission root's version takes precedence

Amendment 3 explicitly uses the submission root's `version` attribute
when present, falling back to the catalog only when that attribute is
absent. Its clarification confirms this rule and explicitly supersedes
the earlier catalog-wins contract test. The disputed instance has
`version="instance-version"`, so expecting the catalog's `v08` is wrong.

Changed that expected cell to `instance-version` and renamed the test to
`catalogTitleAndInstanceVersionWinOverDefinitionAndOtherInstanceMetadata`.
Kept the instance's version attribute so the test continues to exercise
precedence. The catalog-derived filename/title assertion, exact header,
and exclusion of the submitted `instanceName` and `review_status` remain
unchanged: Amendment 3 changes none of those rules.

Kept `SurveyCtoExporterSubmissionVersionAmendment3Test` unchanged. Its
root-attribute precedence, absent-attribute fallback, literal-value,
per-row, repeat-layout and file-writing assertions follow Amendment 3
and its confirmed clarifications. The earlier adjudications remain in
effect; Amendment 3 does not change the audio-audit, blank-selection,
instanceName or comments rules they address.

### Validation of Dispute 3

- `mvnw.cmd -o -q test` stopped in `testCompile` with a fatal compiler
  error naming `.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar`.
  Log: `.codex-runs/exporter-dispute3-maven-test.log`.
- Adapted the existing diagnostic compiler under `.codex-runs/` and
  successfully compiled the corrected contract test, the unchanged
  Amendment 3 test and their support class with `--release 17`, using
  existing compiled classes and cached dependencies.
  Log: `.codex-runs/exporter-dispute3-compile.log`.
- Diagnostic JUnit execution of both test classes passed all **137
  tests**, with no skipped/aborted tests or failed containers.
  Log: `.codex-runs/exporter-dispute3-junit.log`.

This verifies compilation and execution of the affected tests, not a
successful full Maven suite run. No production source was read or
modified; no build configuration, dependencies or fixtures changed.
No commit was made.

## Dispute: count columns that ignore the count field (Amendment 5)

These tests store in the count field a number that differs from the number of instances
(9 or 8) and expect the number of instances in the count column:

- `SurveyCtoExporterRepeatTest`: `emptyCountedRepeatDirectlyUnderRootHasZeroCountAndAnEmptyLongFile`,
  `longMainReplacesTopLevelRepeatsWithCountsAndSetLinksAtTheirCatalogPositions` (name as in
  the file), `memberLongRowsHaveUnsuffixedFieldsNestedLinksAndExactParentKeys`,
  `countsComeFromStoredInstancesNotTheCountExpressionOrWideMaximum`;
- `SurveyCtoExporterSecondRepeatRulesTest`:
  `longMemberCountPrecedesSetOfChildAndUsesEachParentsActualInstances`,
  `nestedCountIsAtTheRepeatPositionBeforeChildBlocksInEachOuterBlock`,
  `zeroGlobalChildMaximumRetainsCountsButNoChildInstanceColumns`.

Amendment 5, "Count columns", replaces that rule: the cell is the value of the field that
`jr:count` refers to, when it is present and a whole number of at least 0. Real
submissions show it (`samples/essai_fidelite/FINDINGS.md`: the count is 2 with three
instances in the data). Rows, columns and `SET-OF` cells still follow the instances.

## Adjudication of the Amendment 5 count dispute

Upheld for all seven tests. Amendment 5 replaces the original count rule in
both layouts. A valid submitted count can exceed the number of instances.
The spec gives no upper bound tied to that number. Actual instances still
determine the wide blocks, long rows and `SET-OF` links.

### SurveyCtoExporterRepeatTest

1. `emptyCountedRepeatDirectlyUnderRootHasZeroCountAndAnEmptyLongFile` —
   changed both `r_count` cells to `9`. The root exists and its `limit` is
   `9`. With no `r` elements, the link stays empty and the repeat file
   still has only its header.
2. `longMainReplacesTopLevelRepeatsWithCountsAndSetLinksAtTheirCatalogPositions` —
   changed both `member_count` cells to `9`. Both submissions supply
   `/data/limit` as `9` and both have members, so both links remain.
3. `memberLongRowsHaveUnsuffixedFieldsNestedLinksAndExactParentKeys` —
   changed all three `job_count` cells to `9`. Jobs use the same root
   limit. The first member of A has a present `<info/>` container, so
   its count is populated even though its job link is empty.
4. `countsComeFromStoredInstancesNotTheCountExpressionOrWideMaximum` —
   changed all five wide counts to `9`. Both repeats reference
   `/data/limit`, including jobs nested inside members.

### SurveyCtoExporterSecondRepeatRulesTest

5. `longMemberCountPrecedesSetOfChildAndUsesEachParentsActualInstances` —
   changed the three long counts to `9`. Each member supplies that value
   through `../n_children`. Only the first and third members have children
   and therefore links.
6. `nestedCountIsAtTheRepeatPositionBeforeChildBlocksInEachOuterBlock` —
   changed the first submission's three wide counts to `9` for the same
   reason. Kept the second submission's fallback `0` for its member with
   no count field or children, and empty cells for missing members.
7. `zeroGlobalChildMaximumRetainsCountsButNoChildInstanceColumns` —
   changed the count to the submitted `8`. With no children, there are
   still no child instance columns or long data rows.

Renamed the tests in points 1, 4 and 5 to reflect the amended rule.

## Dispute: tests older than Amendment 7 keep the spaces at the end of a value (2027-01-02)

Amendment 7 removes the spaces (U+0020) at the end of a stored value, "whatever the type of the
field". Seven tests written before it expect them in the cells, as the base spec ("written
unchanged") and Amendment 2 (only `instanceName`) then said. They fail in 32 cases:

- `SurveyCtoExporterValueTest`: `unreadableAndEmptyTemporalValuesArePreserved` (`  garbage  `),
  `csvQuotesOnlyRequiredCellsDoublesQuotesAndUsesSingleLfBetweenRows` (` leading and trailing `),
  `otherTypesAreStoredVerbatimIncludingSpecialMultiwordTypes`,
  `xmlTextContentDecodesEntitiesAndCdataWithoutTrimming`;
- `SurveyCtoExporterInstanceNameAmendment2Test.trimmingIsLimitedToInstanceNameAndDoesNotAlterStoredTextOrKeys`
  (`  ordinary text  `);
- `SurveyCtoExporterCommentsAmendment2Test.commentsPreserveFilenameSpacesBeforeEncoding`;
- `SurveyCtoExporterSensorStreamsAmendment6Test.otherSensorFieldsKeepStoredValuesIncludingEmptyText`.

The real exports have no cell that ends with a space, in 4,118 cells, including a calculation that
ended with one on the screen. The expectations on spaces at the beginning still hold.

## Adjudication of the Amendment 7 trailing spaces dispute (2027-01-02)

Upheld for all seven tests. Amendment 7 removes trailing U+0020 spaces
from every stored field value in both layouts. Clarification 29 puts
this step before type-specific processing. The test inputs retain their
spaces. The decisions below use the original method names.

1. `unreadableAndEmptyTemporalValuesArePreserved` — expect `  garbage`
   for all six temporal types. Failed parsing preserves the value left
   after removing the two trailing spaces. Empty cells stay empty.
2. `csvQuotesOnlyRequiredCellsDoublesQuotesAndUsesSingleLfBetweenRows` —
   expect ` leading and trailing`. The leading space remains and does
   not require CSV quotes.
3. `otherTypesAreStoredVerbatimIncludingSpecialMultiwordTypes` — remove
   only the space after the final CRLF. Amendment 7 preserves both line
   break characters and the space before them, including for calculations.
4. `xmlTextContentDecodesEntitiesAndCdataWithoutTrimming` — keep the
   two leading spaces and decoded text through the final `>`. The two
   spaces after it are trailing spaces in the element's text content.
5. `trimmingIsLimitedToInstanceNameAndDoesNotAlterStoredTextOrKeys` —
   expect `  ordinary text` alongside `  C3-A`. The rule now covers the
   ordinary text field too. Keep the trailing space in `instanceID` and
   `KEY` because both columns take the submission's instance id directly.
6. `commentsPreserveFilenameSpacesBeforeEncoding` — expect
   `file=+Comments-abc.csv`. Only the leading space reaches the URL
   encoder, which writes it as `+`.
7. `otherSensorFieldsKeepStoredValuesIncludingEmptyText` — the other
   streams and sensor statistics still use stored text under Amendment 6.
   Remove the two spaces after `file.csv` under Amendment 7, retaining
   the leading spaces, punctuation and empty or absent field checks.
