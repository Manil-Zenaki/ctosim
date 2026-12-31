# SimulationConfig test questions and assumptions

The tests use only spec 04's public API and behavioral contract. No production
implementation was read. The following points identify interpretations or gaps;
they do not extend the production specification.

1. **Which dotted path should identify a cross-property failure, a missing key,
   an invalid name, or an invalid array element?**
   - **Assumption:** A reversed range, missing bound, mixed range types, or an
     override conflict may identify the containing object or a more specific
     member. Invalid field names must at least identify `fields`. Array errors
     must identify `specialValues` or `fields.age.texts`; bracket versus dotted
     indexes are unspecified. Single-value failures with an unambiguous path
     require that full path. Error wording is not fixed, but some explanation
     beyond the source and path must be present.
   - **Dependent tests:** `SimulationConfigValidationTest` validation methods;
     `SimulationConfigIoTest.loadAppliesValueValidationAndUsesThePathAsSource`
     and `loadIncludesTheFullNestedLocationForABadWeight`.

2. **Are duplicate object keys syntax errors or configuration-rule errors?**
   - **Assumption:** Both detection routes are acceptable. Duplicate-key tests
     require `ConfigException`, source attribution, and explanatory text, but
     do not choose a path/line/cause convention for this ambiguous category.
     Dedicated malformed-JSON tests independently require the actual failing
     line and a retained cause. Escaped keys are compared as decoded strings.
   - **Dependent tests:**
     `rejectsDuplicateObjectKeysIncludingIdenticalValuesAndEscapedNames`,
     `loadEnforcesRootShapeDuplicateNullUnknownAndTrailingContentRules`,
     `parseReportsTheActualFailingLineAndRetainsSyntaxCause`, and
     `loadReportsTheActualFailingLinePathAndSyntaxCause`.

3. **Does leading BOM acceptance also apply to `parse(String, String)`?**
   - **Assumption:** Yes. `load` accepts UTF-8 BOM bytes and `parse` accepts
     their decoded leading U+FEFF. The spec gives a shared file format and does
     not distinguish parsing entry points. Embedded or repeated BOM handling
     is not tested.
   - **Dependent tests:** `loadAcceptsALeadingUtf8ByteOrderMark` and
     `parseAcceptsALeadingDecodedByteOrderMark`.

4. **Can ranges, weights, and texts coexist in one override?**
   - **Assumption:** Yes. Only `value` is explicitly mutually exclusive with
     the other answer settings. Form compatibility and generator precedence
     belong to later modules. This test checks preservation, not precedence.
   - **Dependent test:** `nonValueOverrideKindsCanCoexist`.

5. **Are empty or whitespace-only strings accepted where no nonempty rule is
   stated, and are field names restricted to an XLSForm identifier grammar?**
   - **Assumption:** Fixed strings and text entries may be empty or whitespace
     only; text duplicates are allowed. `specialValues` may be an empty array,
     but its individual strings must be nonempty and unique. Nonempty whitespace
     strings are not the same as empty strings. Field names are subject only to
     the stated nonempty/no-edge-whitespace rules; Unicode and internal spaces
     are accepted without consulting a form. Unknown choice names are allowed.
   - **Dependent tests:** `fixedStringsArePreservedExactly`,
     `textsKeepOrderDuplicatesEmptyStringsWhitespaceAndUnicode`,
     `specialValuesCanBeEmpty`, `specialValuesAreExactStringsInFileOrder`,
     `arbitraryNonemptyNamesAreAcceptedWithoutConsultingAForm`, and
     `onePositiveWeightIsSufficientAndChoiceCodesNeedNotBeKnown`.
   - **Unresolved:** The precise Unicode definition of edge whitespace, and
     whether empty choice-weight keys are intended to be valid. No assertions
     depend on those cases. Name rejection covers space, tab, CR, and LF.

6. **Are integral JSON numbers checked before floating-point rounding?**
   - **Assumption:** Yes. The explicit definition is a JSON number with no
     fractional part, and the seed domain is the entire Java `long` range.
     Thus `42.0` and `4.2e1` are valid, a tiny nonzero fractional part remains
     invalid even if rounded away by a double, and 64-bit seed endpoints must
     not be truncated, rounded, or wrapped. Fractional bounds are permitted in
     `integerRange` because its documented type is number, not integer.
   - **Dependent tests:** `seedAcceptsIntegralJsonNumbersWithoutDoubleRounding`,
     integer-form acceptance tests, `defaultNumericRangesAcceptNegativeFractionalAndEqualBounds`,
     and `rejectsOutOfRangeOrInvalidTopLevelValuesWithTheirLocation`.

7. **How are extreme fixed numbers and non-finite double results handled?**
   - **Assumption:** Ordinary integral fixed values lose a fractional suffix;
     fractional values use `Double.toString`'s shortest form, including its
     scientific notation. No expectation is imposed on signed zero, integers
     beyond exact double precision used as fixed values, numeric underflow,
     or valid JSON exponents that overflow a double such as `1e400`.
     Unquoted `NaN` and `Infinity` are rejected because they are not JSON.
   - **Dependent tests:** `numericFixedValuesUseWholeNumberOrShortestDoubleText`
     and `malformedJsonAlwaysUsesConfigException`. Extreme representation cases
     remain untested pending clarification.

8. **Which ISO date-time extensions are allowed?**
   - **Assumption:** Both explicitly documented minute and second forms are
     accepted, with strict calendar validation. Offset/UTC designators are
     rejected because the type is a local date-time. Date bounds follow the
     explicit `YYYY-MM-DD` format. Fractional seconds, expanded/signed years,
     and alternate ISO forms are left untested because the spec does not
     settle them clearly.
   - **Dependent tests:** `startAcceptsMinuteAndSecondPrecisionAndLeapDays`,
     date-range acceptance tests, top-level validation, and range validation.

9. **Must null API arguments throw `NullPointerException`, or is that merely
   permitted?**
   - **Assumption:** The stated exception for null arguments documents the
     intended rejection: each null `parse` argument and a null `load` path
     produces `NullPointerException`. Java null is separate from JSON `null`,
     which must produce `ConfigException`.
   - **Dependent tests:** `parseNullJsonThrowsNullPointerException`,
     `parseNullSourceNameThrowsNullPointerException`, and
     `loadNullPathThrowsNullPointerException`.
   - **Unresolved:** `field(null)` is unspecified and is not tested.

10. **What does unmodifiable mean for collection views and no-op mutations?**
    - **Assumption:** Java collection mutation attempts that would change a
      returned collection throw `UnsupportedOperationException`, including
      entry mutation, iterators, and sorted-set/list views. The same applies
      after copying. Empty collections are checked using additions, avoiding
      implementation-dependent behavior for no-op `clear` or `remove` calls.
    - **Dependent tests:** Collection tests in `SimulationConfigCopiesTest`.

11. **Does 'a new configuration' require a distinct object when the value is
    unchanged?**
    - **Assumption:** Yes, following the explicit copy wording. Both copy tests
      include the receiver's current setting among their parameters and check
      distinct identity, all retained settings, and the unchanged receiver.
    - **Dependent tests:** `withSeedReturnsANewConfigurationAndChangesOnlyTheSeed`
      and `withSubmissionsReturnsANewConfigurationAndChangesOnlyTheCount`.

12. **Which additional file-system and size limits should be tested?**
    - **Assumption:** Missing files and directory paths exercise deterministic
      I/O failures and retained I/O causes. No unreadable-permissions fixture is
      assumed portable across Windows accounts. Malformed UTF-8 replacement
      policy, maximum file size, maximum number of fields, and nesting limits
      are unspecified and are not tested. No random draws or statistical rate
      tests are appropriate here: the spec assigns generation to modules 05
      and 06. This suite checks rates as configuration and repeated parsing as
      deterministic observable data.
    - **Dependent tests:** I/O tests and
      `repeatedParsingProducesTheSameObservableConfiguration`; no tests assert
      undocumented size limits or generation behavior.

## Amendment 1: time zone and enumerators

The original questions and tests above are preserved. Amendment coverage is in
new `SimulationConfigTimeZoneTest`, `SimulationConfigEnumeratorsTest`,
`SimulationConfigAmendmentIoTest`, and `SimulationConfigAmendmentCopiesTest`
classes. Only the spec and existing tests/fixtures were read; no production code
was inspected.

13. **Does a zone ID have to retain its input spelling, or can it normalize?**
    - **Assumption:** The specified `ZoneId.of(text)` is the exact oracle. Tests
      compare `ZoneId` equality with that result, not the original spelling or
      merely the current offset. For example, `UTC`, `Z`, and `Etc/UTC` must not
      be collapsed just because they can have the same offset; compact offsets
      may normalize exactly as `ZoneId.of` does. Region rules, prefix IDs,
      fractional-hour offsets, offset seconds, and the +/-18-hour bounds are
      covered. No alias map, trimming, or case folding is implied. Named region
      tests use long-established IDs; no particular time-zone database version
      or historical offset is asserted.
    - **Dependent tests:** `acceptsRegionPrefixAndOffsetFormsWithExactlyZoneIdOfSemantics`,
      `rejectsInvalidIdsWrongTypesAndNullAtTimeZone`,
      `loadAcceptsTheSameZoneIdFormsAsParse`, and the amendment copy tests.

14. **Should `timeZone` change or impose DST validity constraints on `start`?**
    - **Assumption:** No. Amendment 1 says everything else is unchanged;
      `start()` remains a local date-time and the config module only reads and
      validates settings. A valid local time within a DST gap or overlap remains
      unchanged. Resolving that time to an instant/offset belongs to the consumer
      module and is not tested here.
    - **Dependent test:**
      `zoneDoesNotConvertOrRejectTheLocalStartDuringDstTransitions`.

15. **May the enumerator count exceed the number of submissions?**
    - **Assumption:** Yes. The only enumerator constraint is the independent
      inclusive interval 1..10000. Neither parsing nor `withSubmissions` may
      silently clamp or reject an otherwise valid count because there are fewer
      submissions. Usernames, device IDs, allocation, and random distributions
      belong to spec 07 and are intentionally not tested here.
    - **Dependent tests:** `enumeratorsMayOutnumberSubmissions`,
      `withSubmissionsPreservesBothNewSettingsEvenWhenEnumeratorsOutnumberTheNewCount`,
      and `copyChainsPreserveBothSettingsAtEveryStep`.

16. **Do exact-integer validation and existing diagnostic conventions extend to
    the new keys? Must invalid zone IDs retain a particular exception cause?**
    - **Assumption:** The confirmed exact-JSON-number rule applies to
      `enumerators`: integral decimals/exponents are accepted, fractional values
      that would round to integers are rejected, and overflow cannot wrap into
      the accepted interval. `1e400` is unambiguously out of range for this key,
      unlike the unspecified double-valued settings in question 7. Wrong types
      and JSON null report the new key's path. Duplicate-key diagnostics retain
      the confirmed flexibility from question 2. Syntax failures must retain a
      cause and report the failing line, without prescribing parser wording.
    - **Unresolved:** Whether a rejected zone must have the original
      `DateTimeException` as its cause is not explicitly addressed. Zone-value
      rejection tests require `ConfigException`, source, location, and an
      explanation, but do not prescribe a cause type or presence.
    - **Dependent tests:** `acceptsInclusiveLimitsAndExactIntegralDecimalAndExponentForms`,
      `rejectsOutOfRangeFractionalUnrepresentableWrongTypeAndNullCounts`,
      `rejectsInvalidIdsWrongTypesAndNullAtTimeZone`, and the invalid-value,
      duplicate-key, and syntax-diagnostic tests in `SimulationConfigAmendmentIoTest`.

17. **Do the new names become reserved outside the top-level config object?**
    - **Assumption:** No. The amendment adds top-level keys only. These names
      remain unknown as members of range/repeat/field-override schema objects;
      they remain legal arbitrary field names under `fields`, whose documented
      naming constraints are unchanged.
    - **Dependent tests:** `newKeysAreCaseSensitiveAndOnlyExtendTheTopLevelSchema`,
      `loadRejectsMisspelledAndMisplacedNewKeys`, and
      `newTopLevelKeyNamesRemainValidAsUnrelatedFieldNames`.

### Amendment build verification (2026-10-09)

- Ran the requested `mvnw.cmd -o -q test-compile`. Maven reached
  `maven-compiler-plugin:3.15.0:testCompile` but failed with
  `java.nio.file.AccessDeniedException` for
  `.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar` while javac was
  closing its archive file manager. The detailed retry is saved in
  `.codex-runs/04-amendment-test-compile.log`.
- A diagnostic retry with `-Dmaven.compiler.fork=true` also failed. It reported
  unresolved production types in existing tests (including `QuestionKind`,
  `SimulationConfig`, and `ConfigException`), then the same archive access
  exception. Its output is in
  `.codex-runs/04-amendment-forked-test-compile.log`.
- Successful compilation could not be verified in this environment. No Maven
  repositories were copied, no drives were mapped, and no production code,
  existing tests, build configuration, or dependency permissions were changed.
  The build needs to be rerun in the calling environment with accessible cached
  dependencies and the public API classes available. Runtime tests were not run
  because test compilation did not complete.

## Amendment 2: speed violations

Existing questions, tests, and fixtures are preserved. New coverage is in
`SimulationConfigSpeedViolationRateTest`, `SimulationConfigSpeedViolationIoTest`,
and `SimulationConfigSpeedViolationCopiesTest`. Expectations come only from
spec 04; no production source was read.

18. **Must the three probability settings sum to at most one or depend on a
    form containing minimum-time fields?**
    - **Assumption:** No. Each rate has its own inclusive 0..1 constraint; this
      module has no form knowledge. A config with rates summing above one is
      valid. No random draws, speed-violation events, or statistical frequency
      assertions belong here; those are behavior of spec 07.
    - **Dependent tests:** `allThreeRatesAreIndependentAndNeedNotSumToOne`;
      the acceptance tests parse/load the rate without a form.

19. **What numeric precision and extreme-number behavior should rate tests
    require?**
    - **Assumption:** Ordinary fractional and exponent JSON numbers are valid
      and exposed as the corresponding Java double, including representable
      values immediately below/above one. Negative zero is accepted as zero,
      without requiring a particular sign bit. No rounding to a fixed number
      of decimal places or replacement of zero with the default is implied.
    - **Unresolved:** Exact-decimal validation for values which round onto an
      endpoint, underflow, and exponents overflowing a double remain untested,
      consistent with question 7. Tests do not extrapolate the confirmed
      exact-integer rule to this number-valued key. Unquoted NaN/Infinity are
      invalid JSON and are tested separately as syntax failures.
    - **Dependent tests:** `acceptedRates` and `invalidRates` in
      `SimulationConfigSpeedViolationRateTest`, reused by the load/copy tests;
      syntax-diagnostic tests in `SimulationConfigSpeedViolationIoTest`.

20. **Does the new name become valid in nested schema objects or reserved as
    an arbitrary field name/choice code?**
    - **Assumption:** No. Only the top-level schema is extended. It is unknown
      in repeat, numeric-range, and field-override objects, but remains a legal
      name in the arbitrary `fields` and choice-weight mappings. JSON escape
      decoding occurs before recognizing or comparing keys.
    - **Dependent tests:** `theNewKeyRemainsLegalAsAnArbitraryFieldNameAndChoiceCode`,
      `anEscapedJsonKeyIsRecognizedAsTheNewSetting`, and the unknown/duplicate
      key tests in `SimulationConfigSpeedViolationIoTest`.

21. **Do established diagnostic and copy conventions apply to the new key?**
    - **Assumption:** Yes. Invalid values require source, `speedViolationRate`,
      and a reason, without prescribed wording or cause type. Syntax errors
      require the failing line and a retained cause. Duplicate-key diagnostics
      keep question 2's confirmed flexibility. Copies, including unchanged
      seed/count copies, retain the rate and return distinct objects. This is
      the unchanged base contract, not additional behavior for the amendment.
    - **Dependent tests:** Diagnostic tests in `SimulationConfigSpeedViolationIoTest`
      and `SimulationConfigSpeedViolationRateTest`; all tests in
      `SimulationConfigSpeedViolationCopiesTest` and
      `copiesOfALoadedConfigurationRetainItsRate`.

### Amendment 2 build verification (2026-10-10)

- Ran `.\mvnw.cmd -o -q test-compile` with the supplied `JAVA_HOME` and
  `MAVEN_USER_HOME`. It reached `maven-compiler-plugin:3.15.0:testCompile`
  and failed on `.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar`.
- Retried with `-e` to identify the failure. The cause is
  `java.nio.file.AccessDeniedException` while javac closes its archive file
  manager (`WindowsPath.toRealPath` / `ZipFileSystemProvider.removeFileSystem`).
  Logs are `.codex-runs/04-speed-test-compile.log` and
  `.codex-runs/04-speed-test-compile-detail.log`.
- **Question:** Can the calling environment rerun the requested compilation
  with accessible cached dependencies? **Assumption:** This is an environment
  blocker; no production source, dependency permissions, Maven configuration,
  or existing tests should be changed to work around it. **Dependent tests:**
  Compilation of all three new Amendment 2 test classes remains unverified.
  Runtime tests were not run because compilation did not complete.

## Amendment 3: realistic data

Existing tests, fixtures, and questions are preserved. New coverage is in
`SimulationConfigRealisticParsingTest`, `SimulationConfigRealisticRulesTest`,
`SimulationConfigRealisticValidationTest`, `SimulationConfigRealisticCopiesTest`,
and `SimulationConfigRealisticIoTest`, with `SimulationConfigRealisticSupport`
and `amendment-realistic.json`. Only the spec, build configuration, and existing
tests were inspected; no production source was read.

22. **Which override combinations are permitted with `area`, and does a rule
    conflict with the parent override's settings?**
    - **Assumption:** The explicit exclusion lists govern combinations. `area`
      alone is a setting; it can coexist with `expr`, `distribution`, or `value`
      and `missingRate`. A parent's settings and each rule body are validated
      separately: a parent `value` does not prohibit a rule's `expr` or
      `distribution`. No settings are merged or evaluated by this module.
    - **Dependent tests:** `areaCanAccompanySettingsWithNoExplicitAreaConflict`,
      `ruleAndParentAnswerKindsAreValidatedSeparately`,
      `whenAloneIsAValidOverrideAndDoesNotPromoteRuleSettingsToTheParent`, and
      `incompatibleOverrideSettings` (also exercised through `load`).

23. **Are absent settings inherited into accessors, and which empty containers
    are valid?**
    - **Assumption:** An absent field area remains an empty optional even with
      a top-level area. `textPools()` contains only explicitly overridden pools,
      not the generator's built-in pools. An empty `textPools` object is valid:
      only its individual arrays have a nonempty constraint. Empty `profiles`
      and empty individual text pools are explicitly invalid.
    - **Unresolved:** `when: []` has no stated minimum length, but the base rule
      requires at least one override setting. No test requires acceptance or
      rejection of an empty top-level `when` array. A nested `when: []` inside
      a rule is rejected because nesting is expressly forbidden.
    - **Dependent tests:** `fieldAreaDoesNotRequireOrOverwriteGlobalArea`,
      `customTextPoolsContainOnlySpecifiedPoolsAndPreserveExactEntries`,
      `emptyTextPoolMappingDoesNotInventOverrides`, and `invalidRules`.

24. **What expression validation and preservation are required?**
    - **Assumption:** Parseable expressions are preserved exactly, including
      whitespace. The parser accepts `${name}` references to absent fields and
      `profile()` without a profile declaration; no form lookup, evaluation,
      boolean-result requirement for `if`, or profile-name resolution occurs.
      Tests use basic XPath syntax, plus the explicitly supported extensions.
      Expressions in false or later rules are still validated. Rule order and
      duplicate conditions are retained in the returned list.
    - **Unresolved:** Unknown function handling, detailed `${name}` grammar,
      quoted literal `${...}` substitution, and whitespace-only `if`/`expr`
      strings are not tested. Invalid XPath tests require source, key, and
      explanation; they do not prescribe an exception cause type or parser
      wording. JSON syntax failures independently require line and cause.
    - **Dependent tests:** All expression and order tests in
      `SimulationConfigRealisticRulesTest`, their load counterparts, and the
      false-condition case in `invalidRules`.

25. **How specific must paths be for compound errors?**
    - **Assumption:** Existing confirmed question 1 still governs missing
      members, reversed bounds, invalid names, and conflicts: the containing
      object or a more specific path is accepted. A value with one unambiguous
      location must name its full path. Amendment 3 explicitly illustrates
      bracket indexes, so malformed second-rule conditions require
      `fields.answer.when[1].if` and invalid third pool entries require
      `textPools.place[2]`. An out-of-domain coordinate that also reverses the
      bounds may report the area object or a member. Duplicate keys retain
      question 2's flexibility about syntax versus validation classification.
    - **Dependent tests:** The validation matrices, malformed XPath tests,
      duplicate-key tests, and their corresponding load tests.

26. **Are text duplicates, Unicode, internal spaces, and extreme numbers valid?**
    - **Assumption:** Profile names permit Unicode and internal spaces under
      the stated nonempty/no-edge-whitespace rule; names are case-sensitive.
      Text pool entries preserve Unicode, leading/trailing spaces, newlines,
      order, and duplicates. Only zero-length pool entries are expressly
      forbidden. Profile weights remain relative, unnormalized values.
      Normal means may be negative or zero; lognormal means must be positive;
      zero standard deviation and standard deviations exceeding the mean are
      allowed. Numeric distribution bounds need not contain the mean.
    - **Unresolved:** Whitespace-only pool entries, Unicode edge-whitespace
      classification, exact-decimal rounding at numeric limits, underflow,
      and double overflow remain untested, consistent with questions 7 and 19.
      No constructor validation is inferred for the new public records.
    - **Dependent tests:** Profile/text/distribution acceptance tests,
      `distributionAllowsEqualFractionalNumericBoundsAndMissingRate`, and the
      corresponding rejection matrices. Record constructors only build valid
      expected values.

27. **How do immutability, copies, and generation requirements extend?**
    - **Assumption:** Every new collection is unmodifiable, including nested
      pool lists and rule-body collections. Mutations that change a collection
      throw `UnsupportedOperationException`, as confirmed in question 10.
      Copies preserve all new settings and their order, including nested rule
      bodies, without requiring identity sharing or copying of immutable
      values. Loading reads a snapshot rather than a live view of the file.
      Repeated parsing gives the same observable data. No sampling,
      statistical-rate, geometry-generation, rule-selection, or seed-diversity
      behavior is tested: the amendment assigns use to specs 05 and 07.
    - **Dependent tests:** All tests in `SimulationConfigRealisticCopiesTest`,
      `loadedSettingsSurviveCopiesAndReplacementOfTheSourceFile`, and the
      parse/load fixture comparison. No undocumented size limits are asserted.

28. **Do new schema words become reserved in arbitrary-name mappings?**
    - **Assumption:** No. The explicit schemas accept each new key only at its
      documented location, with case-sensitive spelling after JSON escape
      decoding. Arbitrary field names, choice codes, and profile names keep
      their documented naming rules. In particular, `if` is allowed only in a
      rule schema and is not itself a field-override setting.
    - **Dependent tests:** `newWordsRemainLegalArbitraryFieldAndChoiceNames`,
      `escapedNewKeysAndNamesAreDecodedBeforeRecognition`, `unknownKeys`, and
      `duplicateKeys` (including their load counterparts).

### Amendment 3 build verification (2026-10-12)

- Ran the requested `.\mvnw.cmd -o -q test-compile`, then repeated with `-e`
  for diagnosis. Both failed at `maven-compiler-plugin:3.15.0:testCompile`.
  The detailed cause is `java.nio.file.AccessDeniedException` for
  `.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar` while javac closes
  its archive file manager (`WindowsPath.toRealPath` /
  `ZipFileSystemProvider.removeFileSystem`). Logs are
  `.codex-runs/04-realistic-test-compile.log` and
  `.codex-runs/04-realistic-test-compile-detail.log`.
- A direct javac check limited to the new tests, existing test support,
  `target/classes`, and cached JUnit dependencies could not resolve production
  types such as `SimulationConfig` and `FieldOverride`; it also encountered
  the archive-close access error on a cached `opentest4j` jar. Its log is
  `.codex-runs/04-realistic-javac.log`.
- As a separate source check, all six new Java files plus the existing test
  support **compiled successfully with Java release 17** against temporary
  signatures transcribed solely from spec 04 and the actual cached JUnit API.
  This probe lives entirely in `.codex-runs/04-realistic-probe/`. It uses the
  compiler API and leaves the archive manager open until process exit to
  avoid the sandbox's archive-close error; compiler diagnostics still fail
  the probe. Result: `.codex-runs/04-realistic-signature-compile.log`.
  This checks Java syntax, types, and JUnit overloads against the documented
  contract; it does **not** establish that the repository Maven build passes.
- **Question:** Can the calling environment rerun the requested Maven command
  with accessible cached dependencies and compiled public API classes?
  **Assumption:** This environment limitation does not authorize edits to
  production code, dependency permissions, or the build. No Maven repository
  was copied, no drive was mapped, and no dependencies were installed.
  **Dependent tests:** Repository compilation and runtime execution of all
  Amendment 3 test classes remain unverified. Existing tests are unchanged.

## Amendment 4: survey id

Existing tests, fixtures, and questions are preserved, including the committed
`FieldworkIdConfigTest`. New coverage is in `SimulationConfigSurveyIdTest`,
`SimulationConfigSurveyIdIoTest`, and `SimulationConfigSurveyIdCopiesTest`, with
the minimal UTF-8 fixture `amendment-survey-id.json`. Expectations come only from
spec 04. No production source was opened, read, searched, or changed.

29. **Does the id name have an identifier grammar, normalization rule, or size
    limit beyond the three stated constraints?**
    - **Assumption:** No additional constraint is inferred. A nonempty string
      without edge whitespace is preserved exactly after JSON decoding,
      including case, internal spaces, punctuation, non-ASCII characters,
      supplementary Unicode characters, and distinct composed/decomposed
      spellings. It need not appear in `fields`, and parsing does not create
      a field override. No undocumented maximum length is tested.
    - **Dependent tests:** `acceptedNames` and its parse/load consumers,
      `escapedKeyAndEscapedValueAreDecodedBeforeBeingExposed`,
      `loadDecodesEscapesInTheKeyAndValue`, and
      `independentParsesCannotChangePreviouslyReturnedIdsOrDefaults`.

30. **What counts as leading or trailing white space?**
    - **Assumption:** Space, tab, CR, LF, and form feed are whitespace and are
      rejected at either edge, including whitespace-only strings. They must
      be rejected rather than silently trimmed. Escaped whitespace is checked
      after JSON decoding; the test inputs contain valid JSON escapes.
    - **Unresolved:** The specification does not define Unicode whitespace
      classification (such as nonbreaking spaces) or handling of other
      control characters. No assertions depend on those cases. Internal
      ordinary spaces are covered, but internal control characters are not.
    - **Dependent tests:** `invalidValues` and its parse/load consumers;
      `rejectsAnEscapedEdgeSpaceAfterDecodingTheString`.

31. **Does id become a reserved name elsewhere or interact with field
    overrides for the named question?**
    - **Assumption:** Only the top-level schema gains the key. The spelling is
      case-sensitive after JSON escape decoding. It remains unknown inside
      closed nested schemas, and remains legal in arbitrary field, profile,
      and choice-name mappings. An override for the named question is retained
      without a new conflict rule. An override named `id` does not supply the
      top-level setting when that setting is omitted. These tests check storage
      only, not the precedence of id generation over an answer override.
    - **Dependent tests:** `unknownKeys` and its parse/load consumers,
      `idRemainsALegalArbitraryFieldProfileAndChoiceName`,
      `omittedIdStaysAbsentEvenWithAFieldOverrideNamedId`, and
      `idDoesNotConflictWithOrReplaceAnOverrideForTheSameName`.

32. **Do existing diagnostics and I/O conventions apply to id?**
    - **Assumption:** Yes, under "everything else is unchanged". Invalid id
      values require `ConfigException`, the source, the `id` key, and a reason;
      no exact wording or validation-cause type is required. Duplicate keys
      retain question 2's confirmed syntax/schema flexibility. Malformed JSON
      retains its underlying cause and names the failing line. The UTF-8/BOM
      contract applies to the new setting as it does to existing settings.
    - **Dependent tests:** `assertIdDiagnostic`, duplicate-key tests, and the
      syntax/UTF-8/BOM/root-shape tests in `SimulationConfigSurveyIdIoTest`.

33. **Must copying preserve id, including absence, and does configuration
    testing need to verify generated survey-id uniqueness?**
    - **Assumption:** The existing immutable-copy contract preserves id and
      every other setting, including copies with unchanged seed/count. Adding
      id does not reset defaults or previously configured settings. Independent
      configurations and loaded snapshots cannot change one another's ids.
      Generated values, uniqueness, form existence checks, and plan warnings
      belong to spec 13 and are not tested in this module.
    - **Dependent tests:** All `SimulationConfigSurveyIdCopiesTest` methods;
      `loadedIdAndItsCopiesRemainUnchangedAfterTheFileIsReplaced`.

### Amendment 4 build verification (2026-10-18)

- Ran the requested `.\mvnw.cmd -o -q test-compile`, then repeated with `-e`
  to diagnose the failure. Both reached
  `maven-compiler-plugin:3.15.0:testCompile` and failed with
  `java.nio.file.AccessDeniedException` for
  `.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar` while javac closed
  its archive file manager. Logs are
  `.codex-runs/04-survey-id-test-compile.log` and
  `.codex-runs/04-survey-id-test-compile-detail.log`.
- As an independent compilation check, all three new test classes and the
  two existing support classes they use **compiled successfully with Java
  release 17 against the actual `target/classes` binaries and cached JUnit
  5.11.4 API**. The temporary compiler probe reads dependency class entries
  in memory to avoid the archive-close failure, without copying repositories,
  changing permissions, or inspecting production implementation. It is saved
  at `.codex-runs/SurveyIdCompileProbe.java`; the result is
  `.codex-runs/04-survey-id-probe-compile.log` (`compiled=true`). This confirms
  compilation of the new sources, but does not claim the Maven command passed.
- **Question:** Can the calling environment rerun the requested Maven command
  with accessible cached dependencies? **Assumption:** The access error is an
  environment blocker; production code, Maven configuration, and dependencies
  should remain unchanged. **Dependent tests:** Full Maven test compilation
  remains unverified. Runtime tests were not requested and were not run.

## Amendment 5: interviews per day

Existing tests, fixtures, and questions are preserved. New coverage is in
`SimulationConfigInterviewsPerDayTest`, `SimulationConfigInterviewsPerDayIoTest`,
and `SimulationConfigInterviewsPerDayCopiesTest`, with the minimal UTF-8 fixture
`amendment-interviews-per-day.json`. Expectations come solely from spec 04;
no production source was opened, read, searched, or changed.

34. **Does the exact-integer rule extend to interviewsPerDay?**
    - **Assumption:** Yes. The new key is an integer, explicitly validated as
      enumerators is. Integral decimal and exponent forms are accepted;
      fractional values remain invalid even when double rounding would make
      them integral. Values outside 1..1000 cannot wrap, truncate, clamp, or
      fall back to the default. Extreme exponents are unambiguously outside
      this integer domain; they do not extend the unresolved double-valued
      behavior discussed in question 7.
    - **Dependent tests:** `acceptedCounts` and `invalidCounts`, and their
      parse/load consumers.

35. **Does expected fieldwork duration impose a capacity constraint on config?**
    - **Assumption:** No. Amendment 5 assigns warnings about longer fieldwork
      to the plan. Parsing retains the independently valid submissions,
      enumerators, fieldworkDays, and interviewsPerDay values, even when
      submissions exceed their nominal capacity or the daily limit exceeds
      submissions. Copies likewise do not recalculate or clamp those values.
      Scheduling, warnings, allocation, and generated interview counts belong
      to spec 13; no statistical or generation tests are added here.
    - **Dependent tests:**
      `aWorkloadBeyondExpectedFieldworkDaysIsStillValidConfiguration`,
      `dailyCapacityMayExceedSubmissionsWithoutClamping`,
      `omissionUsesFourRegardlessOfOtherSettings`, and the submission-copy tests.

36. **Does interviewsPerDay extend or reserve names in nested schemas?**
    - **Assumption:** Only the top-level schema changes. Keys are recognized
      case-sensitively after JSON decoding. Closed nested schemas reject the
      new word; arbitrary field, profile, and choice-name mappings, and the
      id name, can still use it. A same-named field override does not supply
      the top-level value. This follows the previously confirmed conventions
      for amendments 1 through 4.
    - **Dependent tests:** `onlyTheExactTopLevelSchemaKeyIsAdded`,
      `theNewNameRemainsLegalInArbitraryNameMappings`, escaped/duplicate-key
      tests, the omitted-setting test, and their load counterparts.

37. **Which diagnostic, copy, and input conventions apply to the new key?**
    - **Assumption:** The unchanged base contract applies: invalid values
      name the source and interviewsPerDay location and explain the failure,
      without prescribed wording or validation-cause type. Duplicate-key
      diagnostics retain question 2's confirmed flexibility. JSON syntax
      errors require the failing line and underlying cause. UTF-8 and a
      leading BOM are accepted. Copies preserve the daily limit and all
      other settings, including unchanged seed/count copies, and loaded
      configurations remain snapshots. No new API setter is inferred.
    - **Dependent tests:** Diagnostic and input tests in the parsing/I/O
      classes; all tests in `SimulationConfigInterviewsPerDayCopiesTest`;
      `loadedConfigurationAndItsCopiesRetainTheirSnapshotAfterFileReplacement`.

### Amendment 5 build verification (2026-10-18)

- Ran the requested `.\mvnw.cmd -o -q test-compile` and a diagnostic retry
  with `-e`. Both reached `maven-compiler-plugin:3.15.0:testCompile` and
  failed with `java.nio.file.AccessDeniedException` on
  `.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar` while javac closed
  its archive file manager. Logs are
  `.codex-runs/04-interviews-test-compile.log` and
  `.codex-runs/04-interviews-test-compile-detail.log`.
- All three new test classes and their two existing support classes
  **compiled successfully with Java release 17 against the actual
  target/classes binaries and cached JUnit 5.11.4 API**. The temporary
  compiler probe reads dependency class entries in memory to avoid the
  archive-close error, without inspecting production implementation,
  copying repositories, changing permissions, or installing dependencies.
  Probe: `.codex-runs/InterviewsPerDayCompileProbe.java`; result:
  `.codex-runs/04-interviews-probe-compile.log` (`compiled=true`). This
  verifies compilation of the new sources, but does not make the requested
  Maven command successful. Runtime tests were not requested and were not run.
- **Question:** Can the calling environment rerun Maven with accessible
  cached dependencies? **Assumption:** The archive access failure is an
  environment blocker and does not authorize changes to production code,
  dependencies, or build configuration. **Dependent tests:** Full Maven
  test compilation remains unverified. All existing tests are unchanged.

## Amendment 6: injected problems

Existing tests, fixtures, and questions are preserved. New coverage is in
`ProblemRatesAmendment6Test`, `SimulationConfigProblemsParsingTest`,
`SimulationConfigProblemsCopiesTest`, and `SimulationConfigProblemsIoTest`,
with `SimulationConfigProblemsSupport` and `amendment-problems.json`.
Expectations come solely from spec 04. No production source was opened,
read, searched, or changed.

38. **Must the problem rates sum to at most one, or require a form, id,
    area, or sufficient interview capacity?**
    - **Assumption:** No. Each rate has its own inclusive 0..1 constraint.
      All seven may be one, independently of existing probability settings.
      This module reads configuration without form knowledge. Tests do not
      impose scheduling, feasibility, generation, answer-key, or statistical
      requirements; those belong to spec 14. An all-zero object remains a
      present setting, distinct from an omitted key or `withProblems(null)`.
    - **Dependent tests:** `allOneRatesAreValidWithoutASumConstraint`,
      `problemRatesAreIndependentOfOtherProbabilitiesAndFieldworkCapacity`,
      `allRatesCanBeAtTheSameEndpointWithoutDroppingTheOptionalOrNormalizing`,
      and absent/empty/zero parsing, loading, and copy tests.

39. **Which numeric representations and precision rules apply to rates?**
    - **Assumption:** As for earlier number-valued rates, ordinary decimal
      and exponent forms are accepted as Java doubles without normalization
      or fixed-decimal rounding. Either sign of zero is numerically zero;
      no sign-bit preservation is required. Representable values just below
      and above one exercise the boundary. Constructor validation also covers
      NaN, infinities, and the smallest positive and negative doubles in
      every component, since its domain is explicitly Java doubles.
    - **Unresolved:** Exact-decimal validation when JSON numbers round onto
      an endpoint, JSON numeric underflow, and overflowing exponents remain
      untested, consistent with questions 7 and 19. Unquoted NaN and Infinity
      are instead tested as invalid JSON. No constructor message or cause
      requirement is inferred.
    - **Dependent tests:** `acceptedRates`, `invalidRates`, their parse/load
      consumers, the syntax-diagnostic tests, and constructor parameterized
      tests in `ProblemRatesAmendment6Test`.

40. **Does the amendment reserve the new names elsewhere in the schema?**
    - **Assumption:** Only top-level `problems` and its seven exact member
      names are added. Closed nested schemas still reject misplaced keys;
      arbitrary field, profile, choice, and id names remain legal. JSON
      escape decoding precedes key recognition and duplicate detection.
    - **Dependent tests:** `unknownKeys`, `duplicateKeys`, their parse/load
      consumers, escaped-key tests, and
      `newSchemaNamesRemainLegalInArbitraryNameMappingsWithoutEnablingProblems`.

41. **Do existing diagnostic and immutable-copy conventions apply, including
    an unchanged or null problems setting?**
    - **Assumption:** Yes. `withProblems` explicitly returns a new configuration
      as `withSeed` does, so every call returns a distinct configuration,
      including null-to-null, equal-rate, and same-instance assignments.
      ProblemRates object identity itself is not prescribed. Copies retain
      all other settings and collection immutability. `withProblems(null)`
      clears the setting, while JSON null is a configuration error.
      Validation errors name source and path and explain the problem without
      prescribed wording or cause. Duplicate errors retain question 2's
      confirmed flexibility; syntax errors require a line and retained cause.
      UTF-8, BOM, and loaded-snapshot rules continue to apply.
    - **Dependent tests:** All tests in `SimulationConfigProblemsCopiesTest`;
      validation, duplicate, syntax, UTF-8/BOM, and snapshot tests in the
      parsing and I/O classes. No tests require distinct `ProblemRates.defaults()`
      identities, since no such requirement is stated.

### Amendment 6 build verification (2026-10-23)

- Ran the requested `.\mvnw.cmd -o -q test-compile`, followed by an `-e`
  diagnostic retry. Both reached `maven-compiler-plugin:3.15.0:testCompile`
  and failed with `java.nio.file.AccessDeniedException` for
  `.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar` while javac closed
  its archive file manager. Logs are `.codex-runs/04-problems-test-compile.log`
  and `.codex-runs/04-problems-test-compile-detail.log`.
- The five new Java source files and the two existing support classes they
  use compiled successfully with Java release 17 against the actual
  `target/classes` binaries and cached JUnit 5.11.4 API. The temporary probe
  reads class entries in memory to avoid the archive-close failure; it does
  not inspect implementation, copy repositories, alter permissions, or
  install dependencies. Probe: `.codex-runs/ProblemsCompileProbe.java`;
  result: `.codex-runs/04-problems-probe-compile.log` (`compiled=true`).
  This verifies the new sources compile, but does not make Maven successful.
- **Question:** Can the calling environment rerun the requested Maven command
  with accessible cached dependencies? **Assumption:** This is an environment
  blocker, not a reason to change production code, dependencies, or build
  configuration. **Dependent tests:** Full Maven test compilation remains
  unverified. Runtime tests were not requested and were not run.

## Amendment 7: faulty enumerators and outliers

Existing tests, fixtures, and questions are preserved. New coverage is in
`ProblemRatesAmendment7Test`, `SimulationConfigAmendment7ParsingTest`,
`SimulationConfigAmendment7IoTest`, and `SimulationConfigAmendment7CopiesTest`,
with `SimulationConfigAmendment7Support` and the minimal fixture
`amendment-7-faults-outliers.json`. Expectations come solely from spec 04;
no production source was opened, read, searched, or changed.

42. **Does Amendment 7's reference to defaults enable problems in an otherwise
    default SimulationConfig?**
    - **Assumption:** No. It refers to `ProblemRates.defaults()` and the
      explicitly present `"problems": {}`. The unchanged Amendment 6 rule
      keeps `SimulationConfig.defaults().problems()` and an omitted problems
      key empty. The seven-rate constructor deliberately differs from the
      defaults factory: it sets outliers to zero and faults to an empty list.
    - **Dependent tests:** `defaultsIncludeOutliersAndAllFaultsInTheSpecifiedOrder`,
      `sevenRateConstructorPreservesItsArgumentsAndDisablesBothNewProblemKinds`,
      `omittedProblemsRemainAbsentInsteadOfEnablingNewDefaults`, the empty and
      partial parsing tests, and the load default/absence test.

43. **Are fault names exact, and which location identifies an invalid or
    repeated array entry?**
    - **Assumption:** Names are compared exactly after JSON string decoding;
      no trimming, case folding, sorting, or silent deduplication is allowed.
      An invalid entry reports its zero-based bracket index, following the
      amendment's example and Amendment 3's indexed paths. For duplicates,
      the second occurrence is the offending entry (including nonadjacent
      duplicates and differently escaped spellings of the same name).
      Duplicate object keys retain question 2's confirmed flexibility about
      syntax versus schema diagnostics.
    - **Dependent tests:** `invalidValues`, its parse/load consumers, the
      escaped-name test, constructor duplicate/name tests, and all sixteen
      ordered-subset tests.

44. **Must the constructor copy a caller-owned list, and what mutation
    failures are required of faults()?**
    - **Assumption:** Yes: retaining a mutable caller list would violate the
      immutable configuration contract once it is passed to `withProblems`.
      Tests check defensive snapshots and mutation attempts which actually
      change a list, including iterator and sublist mutation. No identity
      requirements are imposed on lists or ProblemRates objects. The empty
      list is tested with addition, avoiding no-op mutation ambiguity.
      Null list/element behavior is explicitly NPE; invalid typed String
      entries are IAE. Passing raw, heap-polluted non-String Java lists is
      left untested because the public constructor accepts `List<String>`;
      wrong JSON array-element types are comprehensively tested instead.
    - **Dependent tests:** Constructor defensive-copy and mutation tests;
      parsing immutability tests; `mutatingCallerListCannotChangeConfigurationOrCopies`
      and the other copy tests.

45. **Do the existing number, schema, independence, and copy rules apply to
    the two new components?**
    - **Assumption:** Yes. Outliers follows prior number-valued rates, including
      inclusive endpoints and ordinary exponent forms. Constructor NaN and
      infinities are rejected, and its eight rates are validated independently.
      JSON rounding onto endpoints, numeric underflow, and overflowing
      exponents remain untested as in questions 7, 19, and 39. Faults may be
      empty or any ordered subset independently of all rates and capacity.
      Only the problems object gains these keys; arbitrary field/profile/
      choice/id names remain legal. Existing diagnostics, UTF-8/BOM handling,
      immutable copies (including unchanged assignments), and snapshots apply.
      Fault assignment, outlier generation, feasibility, and statistical
      frequencies belong to spec 14 and are not asserted here.
    - **Dependent tests:** Outlier acceptance/rejection and syntax tests,
      `canonicalConstructorValidatesEveryRateIncludingOutliers`, independence
      tests, `unknownKeys`, arbitrary-name tests, and all copy/I/O tests.

### Amendment 7 build verification (2026-10-24)

- Ran the requested `.\mvnw.cmd -o -q test-compile`, then an `-e` diagnostic
  retry. Both reached `maven-compiler-plugin:3.15.0:testCompile` and failed
  with `java.nio.file.AccessDeniedException` for
  `.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar` while javac closed
  its archive file manager. Logs: `.codex-runs/04-amendment7-test-compile.log`
  and `.codex-runs/04-amendment7-test-compile-detail.log`.
- All five new Java files and their existing test-source dependencies
  compiled successfully with Java release 17 against the actual
  `target/classes` binaries and cached JUnit 5.11.4 API (eleven source files
  total). The existing compiler-probe approach reads class entries in memory
  to avoid the archive-close failure; it does not inspect implementation,
  copy repositories, change permissions, or install dependencies. Probe:
  `.codex-runs/Amendment7CompileProbe.java`; result:
  `.codex-runs/04-amendment7-probe-compile.log` (`compiled=true`). This verifies
  compilation of the added sources, but does not make Maven successful.
- **Question:** Can the calling environment rerun the requested Maven command
  with accessible cached dependencies? **Assumption:** This is an environment
  blocker; production, build configuration, dependencies, and existing tests
  remain unchanged. **Dependent tests:** Full Maven test compilation remains
  unverified. Runtime tests were not requested and were not run.

## Amendment 8: consent questions and fakeRefusal

New coverage is in `ConsentAmendment8Test`, `ProblemRatesAmendment8Test`,
`SimulationConfigAmendment8ParsingTest`, `SimulationConfigAmendment8IoTest`,
and `SimulationConfigAmendment8CopiesTest`, with
`SimulationConfigAmendment8Support` and `amendment-8-consent.json`.
Existing tests, fixtures, and questions are preserved. Expectations come only
from spec 04; no production source was opened, read, searched, or changed.

46. **How are consent names and choice codes compared, and what counts as
    forbidden whitespace?**
    - **Assumption:** Names and codes are compared as exact decoded strings,
      without trimming, case folding, sorting, or Unicode normalization.
      Consent field names follow the same stated nonempty/no-edge-whitespace
      restriction as earlier field and id names. Tests reject space, tab, CR,
      LF, and form feed at either edge, accept Unicode and internal spaces,
      and do not impose an identifier grammar or consult a form. Choice codes
      have only the stated nonempty/distinct constraints, so whitespace-only
      and edge-whitespace codes are accepted and preserved. A supplied code
      must also differ from the other code's default when that other member
      is absent. The precise Unicode whitespace boundary is left untested.
    - **Dependent tests:** `acceptedFields`, `invalidNames`, `invalidConsent`,
      their parse/load/constructor consumers, `exactCodes`,
      `choiceCodesAreExactNonemptyStringsWithoutFieldNameWhitespaceRestrictions`,
      and `constructorRejectsEqualChoiceCodes`.

47. **Which path must diagnose missing fields, equal codes, or duplicate
    field names?**
    - **Assumption:** A missing required member or a cross-member collision
      may identify `consent` or a more specific child. Invalid array entries
      identify their zero-based bracket index; a repeated field identifies
      the second occurrence, following the confirmed Amendment 7 convention.
      Single-value errors require their complete path. Duplicate object keys
      retain question 2's syntax-versus-schema flexibility. All errors require
      source attribution and an explanation; syntax errors also retain their
      cause and failing line. No exact wording or constructor message is
      imposed.
    - **Dependent tests:** `invalidConsent`, `duplicateKeys`, parse/load
      diagnostics, and syntax-error tests in the Amendment 8 classes.

48. **Do consent and fakeRefusal impose cross-setting or form prerequisites?**
    - **Assumption:** No new prerequisite is stated. An absent consent key
      stays absent even with fakeRefusal or a field override named consent;
      consent does not enable problems. Its rate is independent of other
      rates. Explicit overrides and special-value codes are retained without
      resolving generator precedence. FakeRefusal can be selected without
      consent and with all problem rates zero. Only the consent schema and
      accepted fault-name set change; arbitrary field, profile, and choice
      names remain valid. Actual consent simulation, refusal assignment,
      form order/existence checks, and statistical frequencies belong to
      specs 07 and 14 and are not tested here.
    - **Dependent tests:** `omissionDoesNotInferConsentFromFaultsOrAnOverride`,
      `requiredFieldsAloneSupplyOnlyTheDocumentedConsentDefaults`,
      `consentIsIndependentOfOtherProbabilitiesNamesAndOverrides`,
      `fakeRefusalDoesNotRequireConsentOrAnyPositiveProblemRate`, `unknownKeys`,
      and every ordered-subset test containing fakeRefusal.

49. **What numeric precision and immutability conventions apply to Consent?**
    - **Assumption:** The prior number-valued rate conventions apply, including
      inclusive endpoints, ordinary exponent forms, and numeric equality of
      either sign of zero. Constructor validation covers the Java double
      boundaries, NaN, and infinities. JSON values that round onto endpoints,
      underflow, or overflow remain untested as in questions 7, 19, and 39.
      The constructor takes a defensive snapshot of fields: retaining a
      caller-owned mutable list would violate the immutable configuration
      contract. Mutation attempts which change a list must throw
      UnsupportedOperationException, including iterators and views. No list
      or Consent identity requirement is inferred. Raw, heap-polluted Java
      lists are not tested; wrong JSON element types are tested.
    - **Dependent tests:** Consent rate and constructor tests, all consent
      list mutation/snapshot tests, `mutations`, and the copy tests.

50. **Does the new fault default change explicitly configured or legacy
    fault lists, and should older committed tests be rewritten?**
    - **Assumption:** Only the default fault list gains fakeRefusal. Explicit
      arrays preserve exactly their members and order, including empty lists.
      The seven-rate constructor still has no faults. Every existing copy API
      preserves consent, including absence, zero rate, unchanged assignments,
      and clearing problems. Older tests asserting the Amendment 7 three-fault
      default may conflict with Amendment 8 at runtime; they remain unchanged
      as explicitly requested for this run. The new tests assert four defaults.
    - **Dependent tests:** `defaultsAppendFakeRefusalAfterTheThreeExistingFaults`,
      `omittedFaultsInAnyPresentProblemsObjectUseAllFourDefaults`,
      `explicitlySelectedLegacyFaultsDoNotAutomaticallyAcquireFakeRefusal`,
      `sevenRateConstructorStillDisablesEveryFaultIncludingFakeRefusal`, and
      all Amendment 8 copy tests.

### Amendment 8 build verification (2026-10-24)

- Ran the requested `.\mvnw.cmd -o -q test-compile`, followed by an `-e`
  diagnostic retry. Both reached `maven-compiler-plugin:3.15.0:testCompile`
  and failed with `java.nio.file.AccessDeniedException` for
  `.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar`. Logs:
  `.codex-runs/04-amendment8-test-compile.log` and
  `.codex-runs/04-amendment8-test-compile-detail.log`.
- All six new Java files and their existing test-source dependencies compiled
  successfully with Java release 17 against the actual `target/classes`
  binaries and cached JUnit 5.11.4 API (twelve source files total). The
  existing compiler-probe approach reads class entries in memory to avoid
  the archive-access failure. It does not inspect production implementation,
  copy repositories, alter permissions, or install dependencies. Probe:
  `.codex-runs/Amendment8CompileProbe.java`; result:
  `.codex-runs/04-amendment8-probe-compile.log` (`compiled=true`). This verifies
  compilation of the added sources, but does not make Maven successful.
- **Question:** Can the calling environment rerun the requested Maven command
  with accessible cached dependencies? **Assumption:** The access failure is
  an environment blocker; production, build configuration, dependencies,
  and existing tests remain unchanged. **Dependent tests:** Full Maven test
  compilation remains unverified. Runtime tests were not requested and were
  not run. No commit was created.

### Dispute 1 build verification (2026-10-24)

- **Question:** Can the calling environment rerun `.\mvnw.cmd -o -q test`
  with accessible cached dependencies? The command failed during `testCompile`;
  an `-e` retry confirmed `java.nio.file.AccessDeniedException` for
  `.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar`.
- **Assumption:** This is an environment blocker, not evidence about the
  disputed expectations. Build configuration and dependencies remain unchanged.
  The existing `.codex-runs/Amendment7CompileProbe.java` compiled all 11 selected
  test/support sources against existing production binaries and cached JUnit
  with Java release 17 (`compiled=true`), without inspecting implementation
  source. Logs: `.codex-runs/04-dispute-test.log`,
  `.codex-runs/04-dispute-test-detail.log`, and
  `.codex-runs/04-dispute-probe-compile.log`.
- **Dependent tests:** The three disputed Amendment 7 test classes compile
  successfully through the probe. Runtime execution and the full Maven suite
  remain unverified; Maven did not reach test execution.

## Amendment 9: a form left open

New coverage is in `ProblemRatesAmendment9Test`,
`SimulationConfigAmendment9ParsingTest`, and
`SimulationConfigAmendment9CopiesTest`, with
`SimulationConfigAmendment9Support` and `amendment-9-left-open.json`.
Existing tests, fixtures, and questions are preserved. Expectations come only
from spec 04; no production source was opened, read, searched, or changed.

51. **Does the new default enable problems when the entire object is absent,
    or change either legacy constructor's behavior?**
    - **Assumption:** No. `defaults()` in Amendment 9 refers to
      `ProblemRates.defaults()`. An omitted problems object stays absent;
      every present problems object defaults omitted `leftOpen` to 0.02,
      even when all its explicitly configured rates are zero. Both legacy
      constructors supply zero for leftOpen; the nine-argument constructor
      preserves outliers/faults, while the seven-argument one disables them.
      Explicit zero is preserved rather than replaced with the default.
    - **Dependent tests:** Default, omission, zero-rate, and legacy-constructor
      tests in the Amendment 9 classes; `omittedKeyInputs` and copy chains.

52. **Does leftOpen impose a relationship with overlap, travel, capacity,
    faults, or consent, or become a valid fault name?**
    - **Assumption:** No. Amendment 6's confirmed independence rule applies.
      Each rate is independently in 0..1; no sum or feasibility constraint
      is introduced. Only the problems object's schema gains this member;
      `leftOpen` remains legal as an arbitrary field/profile/choice/id name
      and does not join the fault-name set. Event timing, number of generated
      problems, feasibility, and statistical frequencies belong to spec 14,
      so no tests here generate interviews or make statistical assertions.
    - **Dependent tests:** `leftOpenMayBeTheOnlyEnabledProblemWithoutOtherConfigurationPrerequisites`,
      both `allNine...` tests, `unknownKeys`, arbitrary-name coverage,
      and the canonical-constructor fault validation tests.

53. **Do earlier precision and diagnostic conventions apply to the new rate?**
    - **Assumption:** Yes. Ordinary fractions/exponents and inclusive endpoints
      are accepted, including numeric equality of either sign of zero.
      Constructor validation rejects NaN, infinities, and the immediately
      adjacent doubles outside the interval. JSON rounding onto endpoints,
      underflow and overflowing exponents remain untested as in questions
      7, 19, and 39. Invalid values require source, `problems.leftOpen`, and
      a reason, without prescribed wording. Duplicate keys retain question
      2's syntax-versus-validation flexibility; syntax failures require the
      failing line and a retained cause. JSON escapes are decoded before
      recognition/duplicate detection, and the existing BOM rules apply.
    - **Dependent tests:** Numeric constructor and parse/load cases,
      `invalidInputs`, `duplicateInputs`, `malformedInputs`, and
      `bomAndEscapedKeyAreAccepted`.

54. **Must existing immutability and copy rules survive the extra component?**
    - **Assumption:** Yes: the new canonical constructor must still copy and
      protect faults, validate the earlier components, and preserve argument
      positions. All configuration copies retain leftOpen unless replacing
      or clearing problems; replacing problems with a legacy-constructor
      value deliberately sets leftOpen to zero. Unchanged copies are distinct
      configurations. No identity requirement is imposed on ProblemRates.
    - **Dependent tests:** Canonical-constructor validation/snapshot tests,
      fixture member-order test, and all Amendment 9 copy tests.

### Amendment 9 build verification (2026-10-25)

- Ran the requested `.\mvnw.cmd -o -q test-compile`, followed by an `-e`
  diagnostic retry. Both reached `maven-compiler-plugin:3.15.0:testCompile`
  and failed with `java.nio.file.AccessDeniedException` for
  `.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar` while javac closed
  its archive file manager. Logs: `.codex-runs/04-amendment9-test-compile.log`
  and `.codex-runs/04-amendment9-test-compile-detail.log`.
- All four new Java files and their existing test-source dependencies compiled
  successfully with Java release 17 against the actual `target/classes`
  binaries and cached JUnit 5.11.4 API (ten source files total). The existing
  compiler-probe approach reads class entries in memory to avoid the archive
  access failure. It does not inspect production source, copy repositories,
  change permissions, or install dependencies. Probe:
  `.codex-runs/Amendment9CompileProbe.java`; result:
  `.codex-runs/04-amendment9-probe-compile.log` (`compiled=true`). This verifies
  the added sources compile, but does not make Maven successful.
- **Question:** Can the calling environment rerun the requested Maven command
  with accessible cached dependencies? **Assumption:** This is an environment
  blocker; production, build configuration, dependencies, and existing tests
  remain unchanged. **Dependent tests:** Full Maven test compilation remains
  unverified. Runtime tests were not requested and were not run. No commit
  was created.

## Amendment 10: located villages

New coverage is in `VillagesAmendment10Test`,
`SimulationConfigAmendment10ParsingTest`, and
`SimulationConfigAmendment10CopiesTest`, with
`SimulationConfigAmendment10Support` and `amendment-10-villages.json`.
Existing tests, fixtures, and questions are preserved. Expectations come only
from spec 04; no production source was opened, read, searched, or changed.

55. **What column-name grammar and definition of whitespace apply?**
    - **Assumption:** The stated nonempty/no-edge-whitespace rule is the whole
      validation rule. Names retain case, Unicode spelling (including composed
      versus decomposed forms), punctuation, quotes, backslashes, and internal
      whitespace. They are not restricted to form identifiers, conventional
      latitude/longitude names, or existing CSV headers. Distinctness compares
      decoded strings, not object identity, case-folded text, or normalized
      Unicode. A single-character name is valid. Space, tab, CR, LF, and form
      feed at either edge are rejected, following the confirmed conventions
      for id and consent names. No name-length limit is inferred.
    - **Unresolved:** The exact Unicode definition of edge whitespace is not
      specified; non-ASCII edge whitespace and other control characters are
      not tested.
    - **Dependent tests:** `acceptedNames`, `invalidNames`, their constructor
      and parse/load consumers, the decoded-equality invalid cases, and
      `constructorRejectsEqualNamesEvenWhenTheyAreDifferentStringInstances`.

56. **Where should missing members, equal names, and duplicate keys be reported?**
    - **Assumption:** Missing-member and equal-name errors may identify
      `villages` or a more specific child, since these span the object rather
      than a uniquely invalid value. A wrong-type, empty, or whitespace-invalid
      member must identify `villages.latitude` or `villages.longitude` as
      applicable. All failures require ConfigException, source attribution,
      and explanatory text, without fixing the wording. Duplicate object keys
      retain question 2's confirmed syntax-versus-schema flexibility. Syntax
      errors require the failing line and retained cause. Constructor tests
      require the documented exception type without fixing messages or the
      precedence of multiple different invalid inputs. Both-null constructor
      inputs must throw NullPointerException.
    - **Dependent tests:** `invalidVillagesReportConfigExceptionSourceLocationAndReason`,
      duplicate/unknown-key tests, `malformedVillagesJsonReportsFailingLineAndRetainsCause`,
      and constructor rejection tests.

57. **Does villages require or infer other configuration, or reserve names elsewhere?**
    - **Assumption:** No new prerequisite is specified. The two columns alone
      suffice; loading this setting requires no form, CSV, area, problems,
      consent, text pool, or id setting. Conversely these other settings do not
      infer villages. The extension is only the top-level villages object and
      its two members; arbitrary field/profile/choice/id names remain legal.
      Every earlier setting is preserved when villages is added. CSV header
      lookup, coordinate parsing, village location, and their statistical use
      belong to the consumer modules and are not tested here.
    - **Dependent tests:** Omission tests, schema-placement tests,
      `newSchemaNamesRemainLegalAsArbitraryNames`,
      `villagesAloneDoNotEnableProblemsConsentOrChangeOtherDefaults`, and
      `addingVillagesPreservesAllEarlierNondefaultSettings`.

58. **Which copies preserve villages, and is record identity significant?**
    - **Assumption:** Every existing copy API (withSeed, withSubmissions,
      withProblems) retains both presence/absence and exact component strings.
      This includes unchanged assignments, boundary values, replacing problems
      with defaults or a legacy-constructor value, and clearing problems.
      Receivers remain unchanged; copies are distinct configurations under the
      previously confirmed contract. No separate identity requirement is
      imposed on the immutable Villages record. Independently parsed configs
      must not share mutable setting state. BOM, UTF-8, JSON escapes, and
      parse/load validation retain the existing contract.
    - **Dependent tests:** All Amendment 10 copy tests, UTF-8 fixture and
      BOM/escape tests, and both-entry-point parameterizations. No new random
      generation or statistical behavior belongs to this amendment's module.

### Amendment 10 build verification (2026-10-31)

- Ran the requested `.\mvnw.cmd -o -q test-compile`; Maven reached
  `maven-compiler-plugin:3.15.0:testCompile` and failed on the cached
  `.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar`. An `-e`
  diagnostic retry confirmed `java.nio.file.AccessDeniedException` while javac
  closed its archive file manager. Logs:
  `.codex-runs/04-amendment10-test-compile.log` and
  `.codex-runs/04-amendment10-test-compile-detail.log`.
- All four new Java files and their existing test-source dependencies compiled
  successfully with Java release 17 against the actual `target/classes`
  binaries and cached JUnit 5.11.4 API (ten source files total). The existing
  compiler-probe approach reads class entries in memory to avoid the archive
  access failure. It does not inspect production source, copy repositories,
  change permissions, or install dependencies. Probe:
  `.codex-runs/Amendment10CompileProbe.java`; result:
  `.codex-runs/04-amendment10-probe-compile.log` (`compiled=true`). This verifies
  compilation of the added sources, but does not make Maven successful.
- **Question:** Can the calling environment rerun the requested Maven command
  with accessible cached dependencies? **Assumption:** This is an environment
  blocker; production, build configuration, dependencies, and existing tests
  remain unchanged. **Dependent tests:** Full Maven test compilation remains
  unverified. Runtime tests were not requested and were not run. No commit
  was created.

## Amendment 11: the team's "don't know" codes

New coverage is in `SimulationConfigAmendment11ParsingTest` and
`SimulationConfigAmendment11CopiesTest`, with
`SimulationConfigAmendment11Support` and `amendment-11-dont-know-codes.json`.
Existing tests and fixtures are preserved. Expectations come only from spec 04;
no production source was opened, read, searched, or changed.

59. **Does "exact strings" allow whitespace and alternative spellings of codes?**
    - **Assumption:** Yes. Unlike field names, codes have only a nonempty rule;
      whitespace-only strings and whitespace at either edge are valid and
      retained. No numeric interpretation, trimming, case folding, or Unicode
      normalization is permitted. Distinct decoded strings such as `-99`,
      `-099`, and `-99.0`, or composed/decomposed Unicode, remain distinct.
      JSON escapes are decoded before equality checks. No extra grammar or
      length/count limit is inferred; no arbitrary performance limit or
      unpaired-surrogate behavior is tested.
    - **Dependent tests:** `codesAreNonemptyExactStringsPreservedInFileOrder`,
      UTF-8 fixture and BOM/escape cases, and decoded duplicate rejection in
      `invalidCodesReportConfigExceptionSourceLocationAndReason`.

60. **Which location identifies an invalid element or a repeated code?**
    - **Assumption:** Invalid elements identify their zero-based bracket index,
      as illustrated by `dontKnowCodes[1]`. A duplicate identifies its second
      occurrence, following the confirmed convention for faults/consent
      arrays. Invalid containers and empty arrays identify `dontKnowCodes`.
      Diagnostics require source and explanatory text without prescribed
      wording. Duplicate object keys retain question 2's syntax-versus-rule
      flexibility; their tests do not prescribe line/path/cause. Actual JSON
      syntax errors independently require the failing line and retained cause.
    - **Dependent tests:** `invalidCodesReportConfigExceptionSourceLocationAndReason`,
      `duplicateDecodedKeysAreRejectedEvenWithIdenticalArrays`, and
      `malformedCodesJsonReportsFailingLineAndRetainsCause`, through parse/load.

61. **Does this key require other settings or change the configured fault list?**
    - **Assumption:** No. The codes need no form, specialValues, problems, or
      enabled dontKnow fault to be accepted. Neither problems nor specialValues
      imply codes; codes do not enable problems, add/remove faults, or change
      any earlier setting. Overlap with specialValues is legal, but neither
      list filters, supplements, or reorders the other. Only the exact
      top-level schema key is added; arbitrary field/profile/choice names
      remain legal. The absence rule for actual fault injection belongs to
      spec 14, so these tests inspect configuration only. No statistical or
      seed-dependent generation assertions belong to this amendment here.
    - **Dependent tests:** Omission tests, schema-placement tests,
      `theNewKeyRemainsLegalAsAFieldProfileAndChoiceName`,
      `codesAlonePreserveEveryEarlierDefaultAndDoNotEnableProblems`,
      `addingCodesPreservesAllEarlierNondefaultSettings`, and
      `specialValuesAndFaultSelectionNeitherFilterNorReplaceCodes`.

62. **Which copies preserve codes, and what collection identity is required?**
    - **Assumption:** All three copy APIs preserve exact codes and order,
      including unchanged assignments, boundary values, replacing/clearing
      problems, and chained copies. Copies are distinct configurations and
      receivers are unchanged, as already specified. No identity constraint
      is imposed on immutable lists. Mutations that would change a list or
      view throw UnsupportedOperationException, including on copies; empty
      lists are checked with additions rather than unspecified no-op changes.
      Parsing another configuration or changing an array snapshot cannot
      alter previously returned codes. Existing UTF-8/BOM/JSON input rules
      apply to the new key through both entry points.
    - **Dependent tests:** Copy, mutation/view, empty-list, array-snapshot,
      rejected-copy, and independent-configuration tests in
      `SimulationConfigAmendment11CopiesTest`; fixture and BOM parsing tests.

### Amendment 11 build verification (2026-10-31)

- Ran the requested `.\mvnw.cmd -o -q test-compile` and an `-e` diagnostic
  retry. Both reached `maven-compiler-plugin:3.15.0:testCompile` and failed
  with `java.nio.file.AccessDeniedException` for
  `.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar` while javac closed
  its archive file manager. Logs: `.codex-runs/04-amendment11-test-compile.log`
  and `.codex-runs/04-amendment11-test-compile-detail.log`.
- All three new Java files and their existing test-source dependencies
  compiled successfully with Java release 17 against the actual
  `target/classes` binaries and cached JUnit 5.11.4 API (nine source files).
  The existing compiler-probe approach reads class entries in memory to
  avoid the archive access failure. It does not inspect production source,
  copy repositories, change permissions, or install dependencies. Probe:
  `.codex-runs/Amendment11CompileProbe.java`; result:
  `.codex-runs/04-amendment11-probe-compile.log` (`compiled=true`). This
  verifies the new sources compile, but does not make Maven successful.
- **Question:** Can the calling environment rerun the requested Maven command
  with accessible cached dependencies? **Assumption:** This is an environment
  blocker; production, build configuration, dependencies, and existing tests
  remain unchanged. **Dependent tests:** Full Maven test compilation remains
  unverified. Runtime tests were not requested and were not run. No commit
  was created.

## Amendment 12: refused answers apart from "don't know"

New coverage is in `SimulationConfigAmendment12ParsingTest`,
`SimulationConfigAmendment12SeparationTest`,
`SimulationConfigAmendment12CopiesTest`, and `ProblemRatesAmendment12Test`,
with `SimulationConfigAmendment12Support` and
`amendment-12-refuse-codes.json`. Existing tests and fixtures are preserved.
Expectations come only from spec 04; no production source was opened, read,
searched, or changed.

63. **Does refusal-code equality use decoded strings, including for overlap?**
    - **Assumption:** The confirmed exact-string rules of Amendment 11 apply
      unchanged. Codes are nonempty, but can contain whitespace, punctuation,
      Unicode, or numeric-looking text. There is no trimming, case folding,
      numeric interpretation, or Unicode normalization. JSON escapes are
      decoded before checking duplicates within a list or overlap across
      lists. Different exact spellings remain distinct. No undocumented size,
      performance, or unpaired-surrogate requirements are tested.
    - **Dependent tests:** `codesAreNonemptyExactStringsPreservedInFileOrder`,
      `invalidCodesReportConfigExceptionSourceLocationAndReason`,
      `overlapComparesDecodedStringsRatherThanTheirJsonSpelling`,
      `distinctExactStringsMayBeSplitAcrossTheTwoLists`, fixture and BOM tests.

64. **Where are collisions reported, and does root-key order matter?**
    - **Assumption:** Each overlap identifies its zero-based position in
      `refuseCodes`, regardless of which top-level key comes first or which
      position holds the matching don't-know code. This is explicit in the
      amendment. Within-list duplicates identify the second occurrence, as in
      Amendment 11. The tests arrange a single distinct error and do not
      prescribe error precedence for several simultaneous overlaps or other
      failures. Diagnostics retain source, path, and explanatory text without
      fixing wording. Duplicate object keys retain question 2's flexibility;
      actual syntax errors require a line number and retained cause.
    - **Dependent tests:** `anOverlapAlwaysReportsItsRefusalIndexRegardlessOfRootKeyOrder`,
      `overlapComparesDecodedStringsRatherThanTheirJsonSpelling`,
      `invalidCodesReportConfigExceptionSourceLocationAndReason`,
      duplicate-key and malformed-JSON tests.

65. **Do either list or the new fault require, infer, or modify other settings?**
    - **Assumption:** Codes remain independent of `specialValues`, and either
      list may overlap `specialValues`. Only overlap between `dontKnowCodes`
      and `refuseCodes` is forbidden. That validation applies even when
      problems are absent or both faults are disabled. Neither code list
      populates the other, enables problems, nor adds/removes faults.
      Selecting `refuse` requires no consent or code configuration here;
      actual injection without codes belongs to the consumer module.
      Only `refuseCodes` at the top level and `refuse` as a fault name
      extend the schema. Arbitrary field/profile/choice names remain legal.
    - **Dependent tests:** All separation tests; omission, schema-placement,
      arbitrary-name, default-preservation and special-value independence tests;
      `explicitFaultSelectionKeepsOrderAndNeverAddsOrConflatesRefuseAndFakeRefusal`
      and `refuseIsAFaultNameAndDoesNotIntroduceANewRateKey`.
      No generation or statistical tests are added for this parsing module.

66. **Which constructors and defaults gain the new fault?**
    - **Assumption:** Both existing list-taking `ProblemRates` constructors
      accept exact `refuse` and keep the supplied order, including alongside
      the distinct `fakeRefusal` and `dontKnow` names. Existing duplicate,
      unknown-name, null, defensive-copy and immutability rules apply.
      Only omitted/default faults gain the fifth entry; an explicit empty
      list and the seven-rate constructor still have no faults. Default
      numerical rates are unchanged.
    - **Dependent tests:** Constructor, parsing, default and immutable-fault
      tests in `ProblemRatesAmendment12Test`.
    - **Existing-test conflict:** The amendment explicitly supersedes the
      four-fault default. This run keeps those committed tests unchanged,
      as requested, and asserts the new five-fault default in a new class.
      Adjudicating or editing old tests is left to the stated dispute process.

67. **Which copies preserve refusal codes and how is immutability checked?**
    - **Assumption:** All three copy APIs keep present or absent refusal codes,
      their exact order, the separate don't-know list, and all unrelated
      settings. This includes unchanged assignments, endpoint values,
      replacing/clearing problems and chained copies. Copies are distinct
      configurations and leave receivers unchanged under the confirmed
      contract; immutable list identity is unspecified. Mutations that would
      change lists or their views throw UnsupportedOperationException;
      empty lists are tested by adding rather than no-op mutation calls.
    - **Dependent tests:** All `SimulationConfigAmendment12CopiesTest` tests,
      `parsedFaultListsRemainUnmodifiableAfterEveryCopy`, and
      `installingConstructorSuppliedRefusePreservesRatesAndCodesWithoutChangingTheReceiver`.

### Amendment 12 build verification (2026-10-31)

- Ran the requested `.\mvnw.cmd -o -q test-compile` and an `-e` diagnostic
  retry. Maven reached `maven-compiler-plugin:3.15.0:testCompile` but failed
  with `java.nio.file.AccessDeniedException` for the cached
  `.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar` while javac
  closed its archive file manager. Logs:
  `.codex-runs/04-amendment12-test-compile.log` and
  `.codex-runs/04-amendment12-test-compile-detail.log`.
- All five new Java files and their existing test-source dependencies
  compiled successfully with Java release 17 against the actual
  `target/classes` binaries and cached JUnit 5.11.4 API (eleven source
  files total). The existing compiler-probe approach reads class entries
  in memory to avoid the archive access failure. It does not inspect
  production source, copy repositories, change permissions, or install
  dependencies. Probe: `.codex-runs/Amendment12CompileProbe.java`; result:
  `.codex-runs/04-amendment12-probe-compile.log` (`compiled=true`).
  This verifies the added sources compile, but does not make Maven successful.
- **Question:** Can the calling environment rerun the requested Maven command
  with accessible cached dependencies? **Assumption:** This is an environment
  blocker; production, build configuration, dependencies and existing tests
  remain unchanged. **Dependent tests:** Full Maven test compilation remains
  unverified. Runtime tests were not requested and were not run. No commit
  was created.

### Dispute 2 build verification (2026-11-01)

- **Question:** Can the calling environment rerun `.\mvnw.cmd -o -q test`
  with accessible cached dependencies? The command and an `-e` diagnostic
  retry failed at `testCompile` with `AccessDeniedException` for
  `.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar`.
- **Assumption:** This is an environment blocker, not grounds to change
  the tests, production code, dependency cache or build configuration.
- **Dependent tests:** Full Maven execution remains unverified. A fallback
  compiler probe successfully compiled 21 test/support sources, including
  all disputed classes, against existing production binaries. Direct JUnit
  execution of the eleven selected Amendment 7-9 test classes passed all
  1,201 tests and all 81 containers. Logs: `.codex-runs/04-dispute2-test.log`,
  `.codex-runs/04-dispute2-test-detail.log`,
  `.codex-runs/04-dispute2-probe-compile.log`, and
  `.codex-runs/04-dispute2-junit.log`.

## Amendment 13: the team's "other" codes

New coverage is in `SimulationConfigAmendment13ParsingTest`,
`SimulationConfigAmendment13RateTest`, `SimulationConfigAmendment13SeparationTest`,
`SimulationConfigAmendment13CopiesTest`, and `ProblemRatesAmendment13Test`, with
one new support class and a UTF-8 fixture. Existing tests and fixtures are kept.
Only the spec and test sources were consulted; no production source was read.

68. **Do the confirmed exact-string rules extend to other codes, including
    whitespace, numeric-looking strings, and Unicode?**
    - **Assumption:** Yes, as Amendment 13 explicitly adopts Amendment 11.
      Codes are decoded strings, without trimming, case folding, numeric
      interpretation or Unicode normalization. Nonempty whitespace strings
      are valid. Empty lists differ from an absent key and are rejected.
    - **Dependent tests:** `codesAreNonemptyExactStringsPreservedInFileOrder`,
      `invalidCodesReportConfigExceptionSourceLocationAndReason`, the UTF-8,
      BOM and escape tests, and `distinctExactStringsMayAppearAcrossLists`.
      No undocumented code length or array size limit is asserted.

69. **Where are overlap errors reported, and does disabled use relax validation?**
    - **Assumption:** An overlap with either `dontKnowCodes` or `refuseCodes`
      identifies its zero-based position in `otherCodes`, independent of root
      key order or JSON escape spelling. Repeated codes identify their second
      occurrence, following Amendment 11. A zero `otherRate`, absent problems,
      or an empty fault list does not permit otherwise invalid lists. No error
      precedence is assumed when several independent errors are present.
    - **Dependent tests:** All overlap tests in
      `SimulationConfigAmendment13SeparationTest` and duplicate-code parsing tests.

70. **What precision and extreme numeric behavior is prescribed for otherRate?**
    - **Assumption:** The existing number-valued rate rules apply: inclusive
      endpoints, ordinary fractions and exponents, and negative zero as zero
      without requiring its sign bit. Tests use representable values on either
      side of one. Exact-decimal values rounding onto an endpoint, numeric
      underflow and exponents overflowing a double remain untested, consistent
      with questions 7 and 19. NaN and Infinity tokens are invalid JSON.
    - **Dependent tests:** Acceptance, rejection and syntax tests in
      `SimulationConfigAmendment13RateTest`, and
      `allCopyOperationsAndChainsPreserveDefaultZeroOneAndPreciseRates`.

71. **Do the new settings or fault imply other settings or extend nested schemas?**
    - **Assumption:** No. `otherRate` may be supplied alone; rates have no sum
      constraint. Codes do not enable problems or change their faults. Other
      codes may overlap `specialValues`; only the stated cross-list exclusions
      apply. The two keys extend the top-level schema only, while `other` is a
      fault name, not a new problem-rate key. Arbitrary field/profile/choice
      names remain unrestricted by these new schema names.
    - **Dependent tests:** Independence and schema tests in the parsing, rate,
      separation and copies classes, and
      `otherIsAFaultNameAndDoesNotIntroduceANewRateKey`.
      Generator selection probabilities and fault injection belong to specs
      05 and 14, so this suite does not simulate draws or assert frequencies.

72. **Which fault constructors and copies are affected, and what about old defaults?**
    - **Assumption:** Both existing list-taking `ProblemRates` constructors
      accept `other`, preserve the supplied order and all rates, defensively
      copy the list, and retain the existing invalid-name/duplicate/null rules.
      Explicit selections never gain faults automatically. The seven-rate
      constructor still has no faults. Only default selections gain the sixth
      fault, in the exact order specified. Every configuration copy preserves
      both new settings, leaves its receiver unchanged, and keeps collections
      unmodifiable; list object identity is not specified.
    - **Dependent tests:** `ProblemRatesAmendment13Test` and
      `SimulationConfigAmendment13CopiesTest`.
    - **Existing tests:** The earlier five-fault default tests intentionally
      remain unchanged, as requested. Their supersession requires the separate
      dispute process specified in Amendment 13; this run does not adjudicate it.

73. **Do earlier diagnostic conventions apply to both new keys?**
    - **Assumption:** Yes: parse/load value failures report `ConfigException`,
      source, path and an explanation; malformed JSON reports its failing line
      and retains its cause. Duplicate decoded object keys are rejected, without
      choosing between the syntax-error and validation-error diagnostic forms
      permitted by question 2. Error prose is not fixed. Loading and parsing
      share UTF-8/BOM and validation behavior.
    - **Dependent tests:** Diagnostic tests in the parsing, rate, separation and
      fault classes; most input cases exercise both parse and load.

### Amendment 13 build verification (2026-11-01)

- Ran `.\mvnw.cmd -o -q test-compile` and an `-e` diagnostic retry. Maven reached
  `maven-compiler-plugin:3.15.0:testCompile` but failed with
  `java.nio.file.AccessDeniedException` for
  `.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar` while javac closed its
  archive file manager. Logs: `.codex-runs/04-amendment13-test-compile.log` and
  `.codex-runs/04-amendment13-test-compile-detail.log`.
- A fallback compiler probe compiled all six new Java files and their existing
  test-source dependencies (twelve sources total) against actual `target/classes`
  binaries and the cached JUnit 5.11.4 API with Java release 17. It uses in-memory
  class entries to avoid the archive access failure; it does not read production
  source, copy repositories, change dependency permissions, or install anything.
  Probe: `.codex-runs/Amendment13CompileProbe.java`; result:
  `.codex-runs/04-amendment13-probe-compile.log` (`compiled=true`).
- **Question:** Can the calling environment rerun the requested Maven command
  with accessible cached dependencies? **Assumption:** This is an environment
  blocker, not a reason to change production code, build settings or existing
  tests. **Dependent tests:** Full Maven test compilation remains unverified;
  the added sources compile via the fallback. Runtime tests were not requested
  and were not run. No commit was created.

### Dispute 3 build verification (2026-11-07)

- **Question:** Can the calling environment rerun `.\mvnw.cmd -o -q test`
  with accessible cached dependency JARs? The required run failed during
  `maven-compiler-plugin:3.15.0:compile` on `commons-io-2.5.jar`; an `-e`
  retry reported `AccessDeniedException` on `jackson-databind-2.13.2.1.jar`.
  Logs: `.codex-runs/04-dispute3-test.log` and
  `.codex-runs/04-dispute3-test-detail.log`.
- **Assumption:** This is an environment blocker and does not justify changing
  specification expectations, production code, dependencies or build settings.
- **Dependent tests:** The full Maven suite remains unverified. A fallback
  compiler probe compiled 23 test/support sources and a JUnit runner with
  Java release 17 against existing production binaries and cached JUnit APIs,
  without reading production source or copying repositories. The final direct
  JUnit run passed all 1,436 tests in thirteen selected Amendment 7-9 and 12
  classes, including every disputed test and related copy tests; all 100
  containers passed. Logs: `.codex-runs/04-dispute3-probe-compile.log` and
  `.codex-runs/04-dispute3-junit.log`. No commit was made.

## Amendment 14: a form update during fieldwork

New coverage is in `SimulationConfigAmendment14ParsingTest`,
`SimulationConfigAmendment14CopiesTest`, and `ProblemRatesAmendment14Test`,
with a new support class and `amendment-14-form-update.json` UTF-8 fixture.
Existing tests and fixtures are preserved. Expectations derive only from
spec 04; no production source was opened, searched, or changed.

74. **Does previousVersion have any restrictions beyond being a nonempty string?**
    - **Assumption:** No. It is preserved exactly after JSON decoding, including
      leading/trailing whitespace, whitespace-only strings, Unicode, escapes,
      case, and numeric-looking strings. No trimming, normalization, numeric
      conversion, or undocumented length limit is imposed. An absent member
      becomes Java null, but explicit JSON null remains an error under
      Strictness. Comparing with an actual form version is outside this module.
    - **Dependent tests:** `previousVersionIsANonemptyExactString`,
      `aDateAloneIsSufficientAndAbsentPreviousVersionIsNull`,
      `invalidUpdatesReportConfigExceptionSourceLocationAndReason`, fixture,
      escape/BOM, record-accessor, and copy tests.

75. **What date grammar and fieldwork relationships are required?**
    - **Assumption:** The required date is a real calendar date written with
      four-digit year, two-digit month and day, without surrounding whitespace,
      time, offset, or alternative date notation. Ordinary four-digit positive
      years (0001 through 9999) and Gregorian leap-day rules are tested. The
      spec states no restriction relative to start or fieldworkDays; dates
      before, within, or after fieldwork are accepted and timeZone does not
      shift the LocalDate. No year-zero, signed/expanded-year, chronology,
      performance, or undocumented size expectations are asserted.
    - **Dependent tests:** `aDateAloneIsSufficientAndAbsentPreviousVersionIsNull`,
      `invalidUpdatesReportConfigExceptionSourceLocationAndReason`, and
      `updateDateIsNotRestrictedToFieldworkOrShiftedByTimeZone`.

76. **Must the FormUpdate record constructor enforce the JSON validation rules?**
    - **Assumption:** Unspecified. Unlike Consent and Villages, Amendment 14
      gives no constructor rejection or exception-type contract. Tests exercise
      valid construction/accessors and the explicitly nullable previousVersion,
      but do not require rejection of null dates or empty previousVersion in
      direct construction. JSON input still has all stated validation rules.
    - **Dependent tests:** `publicRecordPreservesItsDateAndNullablePreviousVersion`
      and record equality assertions; no constructor-invalid-input tests added.

77. **Do the new setting and fault depend on each other or expand other schemas?**
    - **Assumption:** No. formUpdate can appear without problems; default or
      explicit outdatedVersion faults can appear without formUpdate. A date-only
      object needs no other configuration. Neither setting adds/removes faults
      or alters unrelated settings. Only the top-level formUpdate schema key
      and the exact fault name are added; outdatedVersion is not a rate key.
      Field/profile/choice names remain arbitrary. Fault injection and generated
      submission version behavior belong to spec 14, not these config tests.
    - **Dependent tests:** Omission, standalone/default preservation, explicit
      fault-selection, schema-placement, arbitrary-name and copy tests. No
      random draws or statistical behavior are tested for this parsing module.

78. **Which fault constructors, defaults and copies gain the new behavior?**
    - **Assumption:** Both list-taking ProblemRates constructors accept exact
      outdatedVersion, preserving supplied order, rates, defensive copying,
      and existing duplicate/invalid/null-element rules. Only omitted/default
      fault selections gain the seventh fault. Explicit empty lists and the
      seven-rate constructor still have no faults. All three configuration copy
      APIs retain present or absent formUpdate and the optional previousVersion,
      including same-value assignments, endpoint values, problem replacement
      or clearing, and chains. No identity requirement is imposed on immutable
      FormUpdate values. Copies remain distinct and leave receivers unchanged.
    - **Dependent tests:** `ProblemRatesAmendment14Test` and
      `SimulationConfigAmendment14CopiesTest`.
    - **Existing-test conflict:** The amendment explicitly supersedes the
      six-fault default. Existing committed tests are kept unchanged as
      requested; updating those assertions belongs to the separate dispute
      process. New tests assert the seven-fault default in the stated order.

79. **Which diagnostic conventions apply to the new object?**
    - **Assumption:** Earlier conventions continue: value errors name the source,
      location, and a reason; a missing required date may be reported at
      formUpdate or below. Invalid members identify their complete paths.
      Unknown members identify their paths. No wording or error precedence
      among independent invalid values is fixed. Duplicate decoded object keys
      follow question 2 (syntax or rule-error diagnostics accepted). A definite
      syntax error names its failing line and retains the underlying cause.
      UTF-8/BOM and validation behavior apply to both parse and load.
    - **Dependent tests:** Validation, duplicate-key, syntax-diagnostic,
      schema-placement, fixture/BOM, and invalid-fault tests; these run through
      both entry points. Temporary load inputs are created under `.codex-runs/`
      and removed after each invocation.

### Amendment 14 build verification (2026-11-07)

- Ran `.\mvnw.cmd -o -q test-compile` and an `-e` diagnostic retry. Both
  reached `maven-compiler-plugin:3.15.0:testCompile` but failed on the cached
  `.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar`. The detailed log
  confirms `java.nio.file.AccessDeniedException` while javac closes its archive
  file manager. Logs: `.codex-runs/04-amendment14-test-compile.log` and
  `.codex-runs/04-amendment14-test-compile-detail.log`.
- The existing fallback compiler-probe approach successfully compiled all four
  new Java files and their existing test-source dependencies (ten files total)
  with Java release 17 against actual `target/classes` binaries and cached
  JUnit 5.11.4 APIs. It reads class entries into memory to avoid the archive
  access failure; it does not inspect production source, copy repositories,
  change dependency permissions, or install anything. Probe:
  `.codex-runs/Amendment14CompileProbe.java`; result:
  `.codex-runs/04-amendment14-probe-compile.log` (`compiled=true`).
- **Question:** Can the calling environment rerun the requested Maven command
  with accessible cached dependencies? **Assumption:** This is an environment
  blocker, not grounds to alter production, build settings, dependencies, or
  existing tests. **Dependent tests:** Full Maven test compilation remains
  unverified; the added sources compile through the fallback. Runtime tests
  were not requested and were not run. No commit was made.

### Dispute 4 build verification (2026-11-07)

- **Question:** Can the calling environment rerun `.\mvnw.cmd -o -q test`
  with accessible cached dependencies? The requested run and an `-e` retry
  failed during `testCompile` with `AccessDeniedException` on the cached
  `commons-io-2.5.jar`; logs are `.codex-runs/04-dispute4-test.log` and
  `.codex-runs/04-dispute4-test-detail.log`.
- **Assumption:** This is the previously documented sandbox build blocker,
  not a reason to change requirements, dependencies or build settings.
- **Dependent tests:** The full Maven suite remains unverified. The fallback
  compiler verified 32 selected test/support sources against built production
  classes, and the direct JUnit run passed all 1,705 tests in fifteen selected
  classes, including every disputed test and related copy tests. Results:
  `.codex-runs/04-dispute4-probe-compile.log` and
  `.codex-runs/04-dispute4-junit.log`. No implementation source was read.

## Amendment 15: visit outcomes and revisits

New coverage is confined to `SimulationConfigAmendment15ParsingTest`,
`SimulationConfigAmendment15RatesTest`, `SimulationConfigAmendment15CopiesTest`,
and `VisitPlanAmendment15Test`, with a new support class and the minimal UTF-8
fixture `amendment-15-visits.json`. Existing tests and fixtures are unchanged.
Expectations come only from spec 04; no production source was opened, searched,
or modified.

80. **Which string rules apply to field, number, and available?**
    - **Assumption:** The explicit reference to the id rule includes its
      confirmed clarifications: names are nonempty exact decoded strings;
      space, tab, CR, LF, and form feed are rejected at either end. Internal
      whitespace, punctuation, Unicode, and numeric-looking names are allowed.
      No further identifier grammar, length limit, or Unicode normalization
      is imposed. Non-ASCII edge-whitespace classification remains untested.
      The two names are compared exactly, including case and decoded escapes.
      Available is a code, so only the nonempty-string rule applies; even a
      whitespace-only code is retained exactly. An omitted number becomes
      Java null, while an explicit JSON null is an error for every member.
    - **Dependent tests:** Exact-name, exact-code, case/normalization,
      invalid-string, BOM/escape, fixture, default, and copy tests in the new
      parsing and copy classes.

81. **How should individual rates, their sum, and maxVisits be validated?**
    - **Assumption:** Rates use the earlier number rules, with inclusive 0
      and 1 endpoints; an omitted rate retains its own default even if that
      makes the combined sum invalid. All-zero rates are a present plan and
      do not bypass the other validations. MaxVisits uses the confirmed exact
      JSON-integer rule before floating-point rounding, including decimal and
      exponent forms. Tiny nonzero fractions, integer overflow, and values
      outside 2 through 10 are rejected. Valid JSON numbers such as 1e400
      are outside the stated ranges and must produce ConfigException.
    - **Dependent tests:** All methods in `SimulationConfigAmendment15RatesTest`;
      zero-rate cases in copy tests.
    - **Unresolved:** Exact-decimal versus double-rounded rate comparisons at
      sub-ULP distances from an endpoint or from a sum of one, and numeric
      underflow for rates, are not prescribed. Tests avoid those distinctions.
      Signed zero is compared numerically without requiring its sign bit.
      Sum-above-one tests use excesses that remain unambiguous as doubles.

82. **Do visits introduce dependencies on other settings or form contents?**
    - **Assumption:** No. A field-only visit plan is sufficient without id,
      problems, or a form; an unrelated id or problems setting does not imply
      visits. Only field and number must differ. Available need not differ
      from field names or codes in other settings. Visit rates have no sum
      constraint with unrelated rates and maxVisits has no stated relation
      to submissions, fieldworkDays, enumerators, or interviewsPerDay. Adding
      visits must preserve every earlier setting and default. Only the stated
      schema locations gain keys; these strings remain legal field, profile,
      and choice names.
    - **Dependent tests:** Omission and schema-location tests in the parsing
      class; standalone/default preservation, nondefault preservation,
      capacity/rate independence, and code-overlap tests in the copy class.
      Visit generation, scheduling, random draws, and outcome frequencies
      belong to specs 13 and 14 and are intentionally not tested here.

83. **Does the direct VisitPlan constructor validate or normalize its inputs?**
    - **Assumption:** No, as explicitly stated by Amendment 15. It retains
      components unchanged, including null strings, empty or edge-whitespace
      strings, equal names, invalid rates (NaN and infinities included), and
      visit counts outside the JSON limits. These constructor cases do not
      relax any parser validation rule.
    - **Dependent test:** `VisitPlanAmendment15Test.recordEnforcesNothingAndPreservesEveryComponent`.

84. **Which copies must retain visits, and is record identity significant?**
    - **Assumption:** All three existing copy APIs (withSeed, withSubmissions,
      withProblems) retain absent, defaulted, fully specified, and zero-rate
      plans, including a null number. This applies to unchanged-value copies,
      boundary values, adding/replacing/clearing problems, and chains. Copies
      remain distinct configurations and leave the receiver unchanged; no
      identity requirement is imposed on the immutable VisitPlan itself.
    - **Dependent tests:** Copy matrix, chained copies, rejected-copy
      immutability, and parse-isolation tests in the new copy class.

85. **Which locations and diagnostic conventions apply to visits errors?**
    - **Assumption:** A bad supplied member names its full path. Missing field
      and equal field/number may identify visits or a more specific member,
      since the spec does not choose between them. A sum above one explicitly
      identifies the visits object itself. Unknown members identify their
      complete paths. Existing conventions apply to source attribution,
      explanatory text, decoded duplicate keys, actual syntax-error lines,
      and retained syntax causes. Duplicate keys may be classified as syntax
      or rule errors (question 2); exact wording and precedence among multiple
      independent failures are not fixed. Parse and load share validation and
      BOM handling. Temporary load inputs are under `.codex-runs/` and are
      removed after use.
    - **Dependent tests:** New invalid-object/string, invalid-rate/count,
      excessive-sum, unknown/misplaced-key, duplicate, malformed-JSON,
      BOM/escape, and UTF-8 fixture tests, exercised through both entry points.

### Amendment 15 build verification (2026-11-07)

- Ran `.\mvnw.cmd -o -q test-compile` and an `-e` diagnostic retry. Both
  reached `maven-compiler-plugin:3.15.0:testCompile` but failed with
  `java.nio.file.AccessDeniedException` on the cached
  `.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar`. Logs:
  `.codex-runs/04-amendment15-test-compile.log` and
  `.codex-runs/04-amendment15-test-compile-detail.log`.
- The existing in-memory compiler-probe approach compiled the final four new
  test classes, their new support class, and two unchanged existing test
  helpers (seven files total), with Java release 17 against actual
  `target/classes` binaries and cached JUnit 5.11.4 APIs. It reads binary
  class entries into memory to avoid javac's archive access failure; it does
  not inspect production source, copy repositories, change permissions or
  dependencies, or install anything. Probe:
  `.codex-runs/Amendment15CompileProbe.java`; result:
  `.codex-runs/04-amendment15-probe-compile.log` (`compiled=true`).
- **Question:** Can the calling environment rerun the requested Maven command
  with accessible cached dependencies? **Assumption:** This is the previously
  documented sandbox build blocker, not grounds to change production, build
  settings, dependencies, or existing tests. **Dependent tests:** Full Maven
  test compilation remains unverified in this sandbox; the added sources
  compile through the fallback. Runtime tests were not requested and were not
  run. No commit was made.

## Amendment 16: final reasons of a failed visit

New coverage is confined to `SimulationConfigAmendment16ParsingTest`,
`SimulationConfigAmendment16ValidationTest`, `SimulationConfigAmendment16CopiesTest`,
and `VisitPlanAmendment16Test`, plus the minimal UTF-8 fixture
`amendment-16-final.json`. Existing tests and fixtures are preserved; the new
classes reuse the unchanged Amendment 15 input helper and base diagnostic helper.
Expectations come only from spec 04. No production source was read or modified.

86. **Are final codes exact strings, including whitespace and numeric-looking text?**
    - **Assumption:** Yes. The stated constraints are nonempty, distinct strings
      unequal to available. No trimming, case folding, numeric conversion, or
      Unicode normalization is specified. Whitespace-only strings are nonempty;
      `01`, `1.0`, and `1e0` differ from the default available code `1`. JSON
      escapes are decoded before equality checks. The omitted list and explicit
      empty array both produce an empty list, unlike the nonempty code lists in
      earlier amendments.
    - **Dependent tests:** List acceptance, available comparison, escaped-key,
      UTF-8 fixture, duplicate-code, and collision tests in the new parsing and
      validation classes.

87. **Where should duplicates and available/final collisions be reported?**
    - **Assumption:** The examples `visits.final` and `visits.final[1]` follow the
      established array diagnostic conventions: wrong container types at
      `visits.final`; invalid elements at their zero-based index; duplicates at
      their second occurrence; available collisions at the matching final
      element. Explicit available may precede or follow final, and omitted
      available still contributes its default. Duplicate object keys retain
      question 2's flexibility about syntax-versus-rule classification. Error
      wording and precedence among multiple independent failures are not fixed.
    - **Dependent tests:** All invalid-list, invalid-element, duplicate-code,
      collision, duplicate-key, and syntax-diagnostic tests in
      `SimulationConfigAmendment16ValidationTest`, through both parse and load.

88. **What does 'the record itself enforces nothing' mean for finalValues?**
    - **Assumption:** Direct seven-argument construction retains even null lists,
      null elements, empty codes, duplicates, and codes equal to available;
      existing components also remain unchecked. The six-argument constructor
      supplies a non-null empty list and preserves its six inputs. Parser-created
      lists, including omitted/explicitly empty lists and lists exposed through
      copies, must reject changes with UnsupportedOperationException, consistent
      with question 10.
    - **Dependent tests:** All `VisitPlanAmendment16Test` methods and the list
      mutation/empty-list/copy tests in `SimulationConfigAmendment16CopiesTest`.
    - **Unresolved:** No test requires direct-constructor list identity, defensive
      copying, or mutability. The explicit unmodifiable guarantee is the parser's.

89. **Does final introduce other dependencies or change earlier visit settings?**
    - **Assumption:** No. Only visits gains the final key; it does not remove the
      required field or change the other defaults. Codes may equal field names
      or codes in other settings; no form membership check belongs here. Zero
      visit rates do not disable validation. All existing copy APIs, including
      unchanged-value copies and adding/replacing/clearing problems, keep the
      entire plan and its final list without modifying the receiver. No identity
      requirement is imposed on the VisitPlan instance itself.
    - **Dependent tests:** Default preservation, fixture, overlap, missing-field,
      schema-location, zero-rate collision, and all copy/isolation tests. Visit
      scheduling and random outcome generation belong to spec 13, so no random
      draws or statistical assertions are added to this configuration module.
    - **Unresolved:** No maximum final-list size or code length is specified;
      tests impose no additional size limits.

### Amendment 16 build verification (2026-11-08)

- Ran `.\mvnw.cmd -o -q test-compile`, corrected a string-literal typo in the
  new tests, and reran it. Maven reached testCompile but failed on the cached
  `.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar`. An `-e` retry
  confirmed `java.nio.file.AccessDeniedException`. Logs:
  `.codex-runs/04-amendment16-test-compile.log` and
  `.codex-runs/04-amendment16-test-compile-detail.log`.
- The existing in-memory compiler-probe approach compiled all four final new
  test classes plus the two unchanged test helpers (six sources) with Java
  release 17 against actual target/classes binaries and cached JUnit 5.11.4
  APIs. It reads binary class entries into memory to avoid the archive-access
  failure; it does not inspect production source, copy repositories, change
  permissions/dependencies, or install anything. Probe:
  `.codex-runs/Amendment16CompileProbe.java`; final result:
  `.codex-runs/04-amendment16-probe-compile.log` (`compiled=true`).
- **Question:** Can the calling environment rerun the required Maven command
  with accessible cached dependencies? **Assumption:** This is the previously
  documented sandbox build blocker, not grounds to change production or build
  configuration. **Dependent tests:** Full Maven test compilation remains
  unverified here; the added sources compile through the fallback. Runtime
  tests were not requested and were not run. No commit was made.

## Amendment 17 — answers corrected after the interview

90. **How should correction names and answers be compared and stored?**
    - **Assumption** — The `id` rule applies to each decoded field name.
      Space, tab, CR, LF and form feed are invalid at either end. Internal
      whitespace is allowed. Equality is case-sensitive and preserves Unicode
      distinctions. Tests leave non-ASCII edge whitespace open. An answer
      can be any nonempty string, including whitespace or numeric-looking
      text. Only omission supplies a null answer.
    - **Dependent tests** — Exact names, UTF-8, escapes and verbatim answers in
      `SimulationConfigAmendment17ParsingTest`, plus the string, whitespace
      and repeated-name cases in `SimulationConfigAmendment17ValidationTest`.

91. **Can corrections share answers, exceed a combined rate of one or name a
    question configured elsewhere?**
    - **Assumption** — Each rate independently defaults to 0.05 and accepts
      both endpoints. Zero keeps the entry and all validation rules apply.
      The tests accept signed zero without checking its sign and leave
      underflow and decimal values rounded onto an endpoint open. Only field
      names within the list must be unique. An override or survey id may name
      the same field. No other setting or form lookup is required.
    - **Dependent tests** — The field-only, shared-answer, rate, UTF-8 and
      override cases in the parsing class and the zero-rate and invalid-rate
      cases in the validation class.

92. **Which location identifies an absent field or a duplicate JSON key?**
    - **Assumption** — A missing field must identify the indexed object and
      may also identify its missing member. A repeated field across objects
      must identify the later `corrections[i].field` after decoding. For a
      duplicate key within one object, question 2 allows either syntax or
      rule diagnostics. Malformed JSON must give the line and retain the cause.
    - **Dependent tests** — Missing fields, repeated names, duplicate keys
      and malformed rates in `SimulationConfigAmendment17ValidationTest`
      through both readers.

93. **What must the constructor and collection accessors preserve?**
    - **Assumption** — Direct construction preserves even invalid arguments.
      Empty and populated configuration lists reject changes under question 10.
      All three copy methods retain order, values and defaults, including
      when adding, replacing or clearing problems. No list identity is required.
    - **Dependent tests** — `CorrectionAmendment17Test`,
      `SimulationConfigAmendment17CopiesTest` and the empty-list parsing cases.

### Amendment 17 build verification

The requested `.\mvnw.cmd -o -q test-compile` reached test compilation on
retry. Java raised `AccessDeniedException` while closing the cached
`junit-platform-engine-1.11.4.jar`. The diagnostic log is in
`.codex-runs/04-amendment17-compile.log`. The request to retry outside the
sandbox failed at approval. Full Maven verification remains open.

The local compiler check in `.codex-runs/Check17.java` compiled the four
new classes and two unchanged helpers with Java release 17 against
`target/classes` and cached JUnit 5.11.4 APIs read into memory.
It reported `sources=6 compiled=true`. No runtime tests were run.

### Amendment 18

94. **Does the configured repeat maximum limit an instance position?** I assume only the stated integer bounds apply here, even for repeated positions at different depths. `scalarPositionMayReachTheIntegerLimit` and `nestedPositionsKeepOuterToInnerOrderAndAllowRepeatedPositions` depend on this.

95. **What does a null instance list mean in a direct five-argument call?** I assume the record keeps null as supplied. The empty-list default applies to parsing an omitted key and to the three-argument constructor. `directConstructionDoesNotApplyParserDefaultsOrRejectNulls` depends on this.

96. **Does blank include Unicode whitespace?** I assume a string consisting solely of U+2003 EM SPACE counts as blank. `conditionCannotBeBlank` includes this case.

97. **How are repair names compared?** I assume exact equality after JSON decoding, including case and Unicode composition. `comparisonsUseExactDecodedStrings`, `blockerUniquenessUsesDecodedNamesAcrossNonadjacentRules`, `duplicatePreferencePointsToItsLaterDecodedOccurrence` and `selfReferenceIsCheckedEvenWhenFixComesFirst` depend on this.

98. **Can several blockers suggest the same fix?** I assume uniqueness applies within each preference list. `differentBlockersCanShareAFix` depends on this. Whether a later blocker may appear in an earlier fix list is left open and untested.

99. **Can a fix be the literal name `*`?** I assume the wildcard meaning applies only to `blocker`, since fix entries follow the unrestricted `id` name rule. `namedBlockerAllowsLiteralStarAsAFix` depends on this.

100. **What does a direct call to `new RepairRule(null, null)` store?** I assume both components stay null and only parsing supplies an empty list for an absent fix. `directConstructionKeepsNullComponents` depends on this.

101. **Where are duplicate object keys reported?** I assume the repeated key's full path is required under Amendment 19, including the rule index for nested keys. `theTopLevelRepairsKeyCannotBeRepeated`, `twoBlockerKeysAreInvalidEvenWithDistinctNames` and `twoFixKeysAreInvalidEvenWithDisjointPreferences` depend on this.

102. **Must `withExportNotes` return a distinct object when the flag is already set to the requested value?** I assume the clarification for `withSeed` and `withSubmissions` also applies to this copy. `requestingTheCurrentValueStillMakesACopy` depends on this.

103. **How should duplicate and unknown keys be identified, and how specific must the explanation be?** I assume the message includes the decoded dotted path even for duplicate and unknown keys. I check for explanatory text beyond the source and path without prescribing wording. `parseRejectsInvalidValuesDuplicatesAndMisplacedKeys` and `loadReportsTheFileAndKeyForAQuotedBoolean` use this check.

104. **Can a classified question also appear in `same` and `match`?** I assume the three type lists exclude only one another among these keys, since spec 15 treats classification and exact answers separately. `classifiedQuestionsMayAlsoBeExactAndMapped` depends on this.

105. **Can several back-check questions map to the same main question, including one named like an `own` or `backchecker` field?** I assume the exclusions compare back-check names only and `match` values need not be unique. `mainFormNamesDoNotConflictWithOwnOrBackchecker` depends on this.

106. **How is an invalid `match` key shown in an error path?** For empty names and edge whitespace, `matchKeysMustBeValidBackCheckNames` requires the `backcheck.match` prefix but leaves the spelling of the invalid segment open.

107. **What makes `id` and `enumeratorQuestion` the same name?** I assume exact equality after JSON decoding, without case folding or Unicode normalization. `similarNamesAreIndependent`, `canonicallyEquivalentNamesWithDifferentCodePointsStayDistinct` and `aDecodedIdCollisionIsReportedAtTheQuestionInEitherOrder` depend on this.

108. **Which edge whitespace is covered?** Following the clarification of `id`, `emptyNamesAndWhitespaceAtEitherEdgeAreRejectedWithoutTrimming` checks space, tab, CR, LF and form feed. It leaves other Unicode whitespace open.

109. **How should a diagnostic distinguish the path from its explanation?** I assume no fixed wording or punctuation. Tests using `assertRuleError` require the source, the complete path and additional explanatory text. For a collision they do not require a particular order for the two key names.

110. **Does setting the same language require a distinct copy?** I assume yes, following the clarifications for `withSeed` and `withExportNotes`. `settingTheCurrentLanguageStillReturnsACopy` checks object identity.

111. **Which whitespace is allowed inside a language name?** I assume consecutive ordinary spaces are preserved exactly. `parsingAndCopyingKeepNamesExactlyWithoutALanguageRegistry` and `loadReadsUtf8WithABomAndKeepsInteriorSpaces` check this. I leave internal control characters and non-ASCII whitespace unspecified.

112. **Can a language name coincide with a question name?** I assume the distinctness rule for `id` and `enumeratorQuestion` does not extend to `language`. `aLanguageMayMatchAQuestionNameWithoutResolvingItAgainstAForm` checks both cases.
