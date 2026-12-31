# Spec 02 test questions and assumptions

These tests were derived from `02-xlsform-converter.md` without reading the
production implementation. Workbook fixtures are generated with `openpyxl` in
pytest temporary directories; cached formula values are inserted into the test
workbook's OOXML. No persistent workbook fixtures or published forms are needed.

## 1. Original type text versus whitespace normalization

- **Question:** Does the catalog's type "as written" retain original whitespace,
  despite the instruction to trim and collapse type whitespace?
- **Assumption:** The catalog retains the SurveyCTO type after the specified
  whitespace normalization, rather than its replacement ODK type. Warnings for
  normalized inputs must identify that type; warning whitespace for irregular
  source text is not asserted.
- **Tests:** `test_type_whitespace_is_trimmed_and_collapsed`,
  `test_surveycto_metadata_types_become_empty_calculates`.

## 2. What constitutes an omitted block?

- **Question:** Does an individually disabled question count as a block, and do
  independently disabled descendants of an omitted group add warnings?
- **Assumption:** A single omitted row emits one warning. An omitted outer group
  or repeat emits one warning for the entire block, with no descendant warnings
  (including type-conversion warnings). Only an exact trimmed, case-insensitive
  `yes` disables a row.
- **Tests:** `test_disabled_yes_omits_a_single_row_and_warns`,
  `test_disabled_block_skips_through_its_matching_end`,
  `test_only_yes_disables_a_row`,
  `test_converted_and_disabled_warnings_follow_sheet_order`.

## 3. Malformed disabled blocks and disabled closing rows

- **Question:** Must structural validation happen before disabled-row removal?
  What happens when a disabled opener has no matching closer, or an end row
  itself has `disabled=yes`?
- **Assumption:** No precedence is inferred. Structural-error tests use enabled
  rows, and disabled-block tests use balanced structures. An ordinary disabled
  question with an otherwise unsupported type is removed before conversion.
- **Tests:** `test_disabled_invalid_type_is_excluded_before_pyxform_conversion`;
  malformed disabled structures and disabled closing rows are intentionally
  untested.

## 4. Language suffixes on nontext columns

- **Question:** Although renaming explicitly includes `relevance:Amharic`, what
  runtime meaning should translated relevance or read-only expressions have?
- **Assumption:** No localized binding semantics are invented. Unsuffixed
  relevance/read-only aliases and both suffixed/unsuffixed message aliases are
  covered through observable XML. Rename behavior for language-suffixed
  relevance/read-only columns has no independently specified XML assertion.
- **Tests:** `test_surveycto_column_aliases_produce_runtime_bindings`,
  `test_unsuffixed_message_aliases_are_retained`,
  `test_translated_message_aliases_are_linked_to_the_correct_bind`.

## 5. Translation fallback and conflicting columns

- **Question:** How should missing translated cells be filled? What wins when
  the default language also has an explicit suffix, or when both an alias and
  its ODK equivalent occur? Are choices-sheet translations included by the same
  rule?
- **Assumption:** Tests require each explicitly named survey language, the
  unsuffixed default, and preservation of the supplied translated text. They do
  not prescribe missing-cell fallback, collision precedence, translation order,
  or choices-sheet translation behavior.
- **Tests:** `test_translations_include_every_language_and_unsuffixed_default`,
  `test_translation_language_names_are_case_sensitive_and_kept_as_written`.

## 6. Numeric literal grammar and expression formatting

- **Question:** Are `+1`, `.5`, `1.`, or scientific notation bare numeric literals
  under this rule? Does "nothing else changes" apply before or after pyxform's
  expansion of XLSForm references?
- **Assumption:** Tests cover only the stated optional minus sign and decimal
  part with digits on both sides. They preserve expression content, including
  inner whitespace, after XML decoding, while allowing trimming at the outside
  and pyxform's required expansion of `${q}` references. Numeric expressions
  such as `1 + 2` are not bare literals. Extended numeric spellings are untested.
- **Tests:** `test_numeric_selected_argument_is_quoted_in_every_expression_column`,
  `test_selected_rewriting_preserves_surroundings_literals_and_nonliteral_arguments`,
  `test_selected_rewrite_handles_xlsform_reference_syntax`.

## 7. Duplicate choice preservation and column collisions

- **Question:** Does accepting duplicate choices mean retaining all original
  entries? Which column wins if both `name` and `value` are present?
- **Assumption:** Duplicate entries and their order remain part of the form;
  silently deduplicating them would discard labels. Tests use either `name` or
  `value`, and do not assert precedence when both occur.
- **Tests:** `test_choices_accept_name_or_value_and_duplicates_within_a_list`,
  `test_choice_lists_remain_separate_when_values_overlap`.

## 8. Empty workbooks and settings

- **Question:** Is a survey with valid headers but zero fields a valid form?
  Are settings with headers only, no columns, or no form-id column equivalent to
  empty settings values? Do whitespace-only settings values count as empty?
- **Assumption:** Empty/missing settings values use the specified defaults,
  including a settings sheet without data. A completely empty survey is an
  error because the required headers are absent. Header-only surveys with valid
  headers, and whitespace-only settings values, have no success/failure
  expectation. Synthetic result records cover writing an empty field catalog.
- **Tests:** `test_empty_settings_produce_filename_defaults`,
  `test_completely_empty_survey_sheet_is_reported`,
  `test_catalog_represents_absent_version_as_null_and_empty_fields_as_array`.

## 9. File suffix versus workbook contents

- **Question:** Must a valid XLSX archive with a different filename extension be
  rejected, and is `.XLSX` accepted?
- **Assumption:** Tests use `.xlsx` for workbooks and test unreadable, missing,
  malformed, and nonworkbook inputs. Extension-only rejection is not asserted.
- **Tests:** The file-input cases in `test_converter_errors.py`; alternate
  extensions on input are intentionally untested.

## 10. Diagnostic wording, ambiguous rows, and exception causes

- **Question:** Must diagnostics contain a full input path, and which row should
  be named when two rows conflict? Does an error detected by explicit validation
  need an artificial underlying cause?
- **Assumption:** The filename plus a description and the relevant row number
  are sufficient; exact prose is not prescribed. Either conflicting row can
  identify duplicate names or mismatched boundaries. No artificial cause is
  required for preflight validation. A deliberately injected filesystem
  exception must remain in the cause chain. Unsupported types passed unchanged
  to pyxform must preserve the resulting underlying exception as a cause.
- **Tests:** `test_read_permission_failure_is_wrapped_and_kept_as_cause`,
  `test_unsupported_type_is_reported_and_sensor_prefixes_require_a_whole_word`,
  `test_duplicate_field_names_are_reported`, and structural-error tests.

## 11. Serialization details not specified by the JSON example

- **Question:** Must non-ASCII JSON characters be literal or escaped, and must
  file newlines be LF even on Windows?
- **Assumption:** Both Unicode escaping styles and LF/CRLF are accepted. UTF-8
  decoding, object/field key order, two-space indentation, the terminal newline,
  exact catalog content, and XML text preservation are asserted. Warnings are
  excluded from the catalog because they are absent from its specified schema.
- **Tests:** All `write` and successful CLI tests in `test_converter_output.py`.

## 12. Write-path edge cases and failures

- **Question:** What should happen with a path lacking an extension, missing
  parent directories, a catalog path equal to the XML path, or write failures?
- **Assumption:** Replacing an absent extension appends `.fields.json`; replacing
  an existing extension replaces only its final suffix. Ordinary strings and
  `Path` values are accepted. Parent directories exist in all tests. No directory
  creation policy, collision policy, or output-I/O exception type is invented.
- **Tests:** `test_write_uses_default_catalog_path_and_exact_xml`,
  `test_write_accepts_explicit_catalog_path`.

## 13. CLI failure with preexisting outputs

- **Question:** Does "writes no file" also prohibit truncating or deleting
  existing outputs when conversion fails? Is stdout constrained?
- **Assumption:** Existing outputs remain byte-for-byte intact on a conversion
  error. The CLI emits warnings as individual stderr lines, and emits the API
  error message without a traceback. No success stdout format is prescribed.
- **Tests:** `test_cli_conversion_failure_preserves_existing_output_files`,
  `test_cli_conversion_error_prints_message_exits_one_and_writes_no_file`,
  `test_cli_prints_each_warning_on_its_own_stderr_line_in_order`.

## 14. Module 01 integration from pytest

- **Question:** Which public Python-to-Java entry point should pytest use to
  prove that the generated XML loads with module 01's `FormLoader`?
- **Assumption:** Spec 02 provides no such bridge. These Python unit tests parse
  the complete XML and check the primary instance, bindings, repeat template
  paths, controls, and translations. They do not claim to verify actual Java
  `FormLoader` acceptance or inspect Java production code.
- **Tests:** `test_output_is_complete_xform_with_data_primary_root`,
  `test_catalog_follows_sheet_order_including_groups_repeats_and_metadata`,
  and XML assertions throughout `test_converter_normalization.py`.

## 15. Size and statistical requirements

- **Question:** Is there a workbook-size limit or a probabilistic behavior to
  test for this module?
- **Assumption:** None is stated. Fixtures stay small and focused; determinism
  is tested by repeating conversion of the same workbook. No invented capacity
  limit or statistical distribution is imposed.
- **Tests:** `test_conversion_is_deterministic_and_never_modifies_input`.

## Amendment review

The spec's Clarifications confirm points 1-13 and 15 above and place the
Java-loader check in a later integration suite. Those decisions are retained.
The current suite also incorporates Amendments 1-3. In particular, the two
older assertions that expected a `calculate` attribute on `calculate_here`
now expect `{urn:ctosim:xforms}calculate-here` instead. No production code or
public stub bodies were read while updating the tests.

## 16. Namespace settings syntax and prefix collisions

- **Question:** What column and value syntax declares the form's own namespaces
  in settings? What happens if settings already assign `ctosim` to another URI?
- **Assumption:** The required `ctosim` prefix must be declared on the document
  root and resolve to `urn:ctosim:xforms`. The spec does not define the input
  syntax for additional namespace declarations or collision precedence; no
  guessed settings syntax or collision policy is tested. Preservation of
  user-declared namespaces remains an explicit coverage gap pending that syntax.
- **Tests:** `test_calculate_here_declares_the_required_prefix_on_the_root`,
  `test_form_without_calculate_here_has_no_custom_attribute_or_namespace`.

## 17. Empty and disabled calculate_here rows

- **Question:** Must an empty-calculation row still add the namespace? Does a
  disabled `calculate_here` count as a row that requires that declaration?
- **Assumption:** An enabled row with no calculation is still a read-only text
  question, so it declares `ctosim` but has neither calculation attribute.
  Missing columns, empty cells, and uncached formulas all supply no calculation.
  A disabled row is removed before conversion, produces only its omission
  warning, and does not introduce the namespace. Whitespace-only calculations
  are not assigned an empty/nonempty interpretation.
- **Tests:** `test_empty_or_uncached_calculation_is_an_empty_read_only_question`,
  `test_calculate_here_without_a_calculation_column_is_an_empty_question`,
  `test_disabled_calculate_here_adds_only_an_omission_warning`.

## 18. calculate_here reference expansion and discarded columns

- **Question:** What formatting and relative/absolute paths should its custom
  expression use inside groups/repeats? What happens with translated labels and
  hints when the row's label and hint columns are discarded?
- **Assumption:** A normal `calculate` in the same scope is the public-output
  reference for pyxform's expansion, as Amendment 2 explicitly requires.
  Tests also independently check numeric quoting and absence of `${...}`.
  Unsuffixed discarded columns must not change the result; changing `label`
  cannot replace the field-name label. Translated-column removal and translated
  name-label fallback remain untested because their interaction with the
  global translation rule is not explicit.
- **Tests:** `test_calculate_here_expands_references_exactly_like_a_normal_calculate`,
  `test_calculate_here_discards_each_other_column`,
  `test_calculate_here_source_label_does_not_override_the_name_label`,
  `test_calculate_here_relevance_is_retained_and_rewritten`.

## 19. Row-2 settings versus ignoring empty rows

- **Question:** If settings row 2 is completely blank and row 3 contains values,
  does ignoring empty rows promote row 3 into the settings record?
- **Assumption:** The explicit requirement to read settings from row 2 takes
  precedence. The converter falls back to the filename/default values rather
  than selecting a later physical row.
- **Tests:** `test_blank_settings_row_two_does_not_promote_row_three`.

## 20. Translated secondary choice labels

- **Question:** What XML tag contains a secondary item's translation reference?
- **Assumption:** Amendment 1 requires retaining the label or its itext reference
  but does not name the reference child. Tests locate the corresponding
  translation ID in the item's text/attributes without imposing a child tag.
  The fixture declares both languages on the survey as well as the choices
  sheet, so it does not decide the earlier open question about languages found
  exclusively on the choices sheet. Missing translations and duplicate values
  combined with translations remain unspecified.
- **Tests:** `test_translated_choices_keep_separate_secondary_items_and_label_references`.

## 21. Amendment 3 supersedes the ignored minimum_seconds column

- **Question:** Does the earlier rule ignoring `minimum_seconds` still apply,
  and is the timing information limited to visible questions?
- **Assumption:** Amendment 3 takes precedence. Every enabled survey row that
  produces a node can carry its own minimum-seconds bind attribute, including
  metadata, calculates, notes, and group/repeat openers. No inherited timing is
  inferred for children or siblings. The obsolete `minimum_seconds` case was
  removed from `test_nonruntime_columns_have_no_effect`. Timing cells on end
  rows or otherwise node-less rows are not tested: no bind target is specified.
- **Tests:** `test_minimum_seconds_is_a_namespaced_bind_attribute`,
  `test_minimum_seconds_applies_to_each_node_producing_row`,
  `test_minimum_seconds_on_container_and_child_uses_their_own_paths`.

## 22. Timing numeric grammar and formatting

- **Question:** Does numeric text retain leading/trailing zeros as version text
  does? Are exponent notation, signed zero, nonfinite values, booleans, and
  locale-specific numbers accepted? Is numeric text with surrounding whitespace
  serialized trimmed or as originally written?
- **Assumption:** Only ordinary nonnegative Excel numbers and unambiguous numeric
  strings (`0`, `10`, `2.5`) are asserted. Whole numeric cells have no decimal
  part; fractional values retain their fraction. Blank/whitespace-only cells
  produce no attribute. Negative values and clearly nonnumeric text/expressions
  are rejected. No precision limit or additional numeric grammar is invented;
  the other spellings above are intentionally not assigned expectations.
- **Tests:** `test_minimum_seconds_is_a_namespaced_bind_attribute`,
  `test_empty_or_uncached_minimum_seconds_changes_nothing`,
  `test_invalid_minimum_seconds_raises_conversion_error_with_file_and_physical_row`,
  `test_minimum_seconds_uses_cached_formula_value`,
  `test_invalid_cached_minimum_seconds_is_rejected`.

## 23. Invalid timing in disabled rows

- **Question:** Is an invalid minimum_seconds cell in a disabled row validated
  before that row or its enclosing block is removed?
- **Assumption:** The spec explicitly removes disabled timing attributes but
  does not explicitly settle invalid-value validation precedence. Disabled
  fixtures therefore use valid numeric minima, including nested speed fields;
  tests do not require either accepting or rejecting invalid disabled minima.
- **Tests:** `test_disabled_timing_and_speed_fields_leave_no_custom_attributes`.

## 24. Namespace rule versus an empty calculate_here

- **Question:** Amendment 3 says the namespace is declared only when a custom
  attribute exists, but the confirmed Amendment 2 clarification requires it for
  an enabled calculate_here with no calculation. Which takes precedence there?
- **Assumption:** Retain the explicitly confirmed empty-calculate_here behavior
  (point 17), since Amendment 3 also says everything else is unchanged. For
  forms without calculate_here, any enabled minimum or speed attribute requires
  the root `ctosim` declaration, and empty/disabled timing or ordinary audit
  fields alone do not. An empty calculate_here with a minimum has the namespace
  under either reading. Existing tests for empty calculate_here are retained;
  the apparent textual conflict remains recorded for clarification.
- **Tests:** `test_empty_or_uncached_calculation_is_an_empty_read_only_question`,
  `test_minimum_seconds_is_a_namespaced_bind_attribute`,
  `test_speed_violation_fields_are_tagged_empty_hidden_calculates`,
  `test_other_empty_calculate_types_do_not_acquire_speed_attributes`,
  `test_timed_empty_calculate_here_keeps_minimum_and_readonly_attributes`,
  `test_namespace_does_not_leak_between_conversions`.

## 25. Warnings, serialization, and cross-amendment behavior

- **Question:** Does a timing attribute add warnings or new catalog keys, and
  can the new attributes coexist with calculate_here on the same row?
- **Assumption:** Amendment 3 changes only the specified XML attributes and
  numeric validation. Minima create no new warnings or catalog entries. Speed
  types retain their original type and one conversion warning per row. A minimum
  can coexist with either calculate_here or a speed tag. Speed audit remains
  an ordinary empty calculate without a speed tag. The existing JSON schema,
  CLI behavior, deterministic output, and input immutability still apply.
- **Tests:** `test_minimum_seconds_adds_no_warning_or_catalog_entry`,
  `test_all_custom_attributes_coexist_without_changing_catalog_or_warning_order`,
  `test_custom_attributes_are_deterministic_and_do_not_modify_input`,
  `test_cli_writes_timing_attributes_and_original_speed_types`,
  `test_cli_invalid_minimum_seconds_preserves_existing_outputs`, and the
  `invalid_minimum` case of
  `test_cli_conversion_error_prints_message_exits_one_and_writes_no_file`.

## 26. Amendment 4: equivalence after inserting skipped rows

- **Question:** Does "converts the same" require identical result objects when
  inserting empty or disabled rows changes physical row numbers and warnings?
- **Assumption:** With the same filename and settings, the XForm text and form
  metadata stay identical. The catalog retains the same names, types, paths,
  and order, but its row numbers refer to the padded sheet. Each independently
  disabled row or outer disabled block adds its specified warning; empty rows
  add none. Warning wording is not prescribed. Nested disabled descendants
  produce no additional warnings, consistent with confirmed point 2.
- **Tests:** `test_long_row_runs_anywhere_preserve_the_complete_form`,
  `test_long_omitted_blocks_anywhere_leave_later_fields_intact`,
  `test_long_runs_preserve_enclosing_container_and_sibling_paths`,
  `test_long_disabled_block_skips_nested_blocks_until_its_own_closing_row`,
  `test_multiple_long_runs_preserve_warning_order_and_physical_rows` in the new
  `converter/tests/test_converter_long_row_runs.py`.

## 27. Amendment 4: size examples and the reported real form

- **Question:** Are 100 and 1,000 limits, and does the reported 1,448-row form
  count the header? Does a 136-row disabled group include its boundaries?
- **Assumption:** The stated lengths are examples, not limits or performance
  guarantees. Tests exercise 99/100/101 and 999/1,000/1,001 single-row omissions,
  plus one-row controls, and 100/136/1,000-row block and mixed gaps. The synthetic
  reproduction has 1,448 physical rows including its header and a 136-row
  disabled group including its opener and closer. No claim is made to reproduce
  the unavailable real workbook's exact layout. No timing threshold is imposed.
- **Tests:** The first three parameterized tests named in point 26 and
  `test_1448_row_survey_with_136_row_disabled_group_keeps_every_later_row`.

## 28. Amendment 4: empty cells and other sheets

- **Question:** Does the amendment cover empty choice rows and formula-only
  rows, and may it change the special rule for settings row 2?
- **Assumption:** The existing input rules still apply: uncached formulas count
  as empty cells, and completely empty rows on the choices sheet are ignored.
  Long runs therefore cannot truncate later survey fields or choice entries.
  No new interpretation of whitespace-only cells, partially populated rows,
  or disabled flags on choices is introduced. Settings still come from physical
  row 2, as confirmed in point 19; there is no new settings behavior to test.
- **Tests:** `test_long_run_of_uncached_formula_rows_counts_as_empty`,
  `test_long_empty_choice_runs_do_not_truncate_choices_or_drop_duplicates`.

## 29. Amendment 4: errors beyond gaps and disabled validation precedence

- **Question:** Does ignoring arbitrarily long gaps hide later errors, or settle
  validation precedence for malformed or invalid disabled content?
- **Assumption:** Enabled errors beyond a gap still raise ConversionError naming
  the original survey row and input filename. An unclosed enabled group before
  a long blank tail still fails. Existing ambiguities about malformed disabled
  structures and invalid disabled timing values (points 3 and 23) remain open;
  new disabled blocks are balanced and do not contain invalid minima. Diagnostic
  prose remains flexible, and underlying pyxform exceptions retain their cause.
- **Tests:** `test_errors_after_long_runs_report_the_original_survey_row`,
  `test_unclosed_group_before_a_long_empty_tail_is_still_an_error`.

## 30. Amendment 5: labels on calculate_here itself versus other rows

- **Question:** Does preserving translated columns change Amendment 2's rule
  discarding the source label and hint of a calculate_here row? Which language
  receives its generated field-name label when every source label is suffixed?
- **Assumption:** Amendment 5 guarantees that other rows retain their explicit
  translated labels, hints, and messages regardless of custom bind features.
  New fixtures leave calculate_here source labels and hints empty; they do not
  prescribe its generated label's language placement or a new precedence rule.
  The earlier open part of point 18 remains unasserted. Both nonempty and empty
  calculate_here rows must coexist with translated-only ordinary rows.
- **Tests:** `test_first_note_and_later_question_keep_all_translated_labels`,
  `test_one_translated_language_is_sufficient_with_custom_binds`,
  `test_translated_hints_and_message_aliases_keep_their_field_links`, and
  `test_custom_attributes_on_the_same_row_do_not_erase_other_rows_translations`
  in `converter/tests/test_converter_translations_with_ctosim.py`.

## 31. Amendment 5: default translation and missing language cells

- **Question:** With only suffixed label columns, must an otherwise empty default
  translation exist, and how are absent translated cells filled?
- **Assumption:** Each supplied value must be reachable through its own field's
  itext reference in the specified language. Tests of translated-only forms do
  not constrain an empty default translation or missing-cell fallback. Tests
  explicitly supplying unsuffixed labels, hints, and messages still require the
  specified default translation and its `default="true()"` marker, for absent,
  empty, and named default_language settings. Translation order and generated
  itext ID spelling are not prescribed. Language case and Unicode spelling are
  preserved; a language named `ctosim` is not the XML namespace prefix.
- **Tests:** `test_first_note_and_later_question_keep_all_translated_labels`,
  `test_unsuffixed_default_and_languages_found_only_in_hints_or_messages_survive`,
  `test_language_case_and_unicode_names_are_not_confused_with_bind_namespaces`,
  and `test_nested_translations_and_all_custom_binds_keep_their_own_paths`.

## 32. Amendment 5: media representation and language fallback

- **Question:** What XML representation and URI scheme does "kept" require for
  media:image, media:audio, and media:video? Must an unsuffixed media value be
  replicated into every language, and are language-suffixed media columns covered?
- **Assumption:** Following the specified delegation to pyxform, media is an
  itext value with form=image/audio/video attached to the owning field's label
  reference. Tests accept the supplied filename or a URI ending in that filename
  and find it across translations, without prescribing the URI scheme or language
  fallback. The three media keys must not create languages named image/audio/video.
  Tests use only the explicitly named unsuffixed media headers. They do not require
  media files to exist locally, test payload playback, or invent an additional
  colon syntax for translated media. Two distinct fields and filenames catch
  dropped or incorrectly associated media values.
- **Tests:** `test_media_columns_stay_attached_to_their_translated_labels`.

## 33. Amendment 5: scope of unchanged bind, error, and output behavior

- **Question:** Does coexistence with translations alter minimum-time validation,
  disabled-block removal, catalog paths, warnings, or deterministic conversion?
- **Assumption:** Amendment 5 changes none of those rules. Tests check each custom
  feature separately and all features together, including multiple attributes
  on one row, nested groups/repeats, zero and fractional minima, and an enabled
  invalid minimum after a translated-only note. Disabled blocks use valid minima
  and balanced boundaries, leaving the earlier precedence ambiguities untouched.
  No media-language fallback, performance limit, or new warning is inferred.
  Workbook fixtures use the existing factory in pytest temporary directories;
  existing test files are unchanged and production code was not inspected.
- **Tests:** `test_disabled_custom_rows_do_not_break_surviving_translations`,
  `test_nested_translations_and_all_custom_binds_keep_their_own_paths`,
  `test_translated_question_keeps_its_own_minimum_and_its_labels`,
  `test_custom_attributes_on_the_same_row_do_not_erase_other_rows_translations`,
  `test_invalid_minimum_in_translated_form_reports_the_timing_row`, and
  `test_combined_translations_are_deterministic_and_do_not_modify_the_workbook`.

## 34. Amendment 6: appended choice representation and shared lists

- **Question:** Must the extra Other choice live in the original secondary
  instance, a new instance, or an inline item? May adding it change an ordinary
  select that uses the same list?
- **Assumption:** No augmented-instance ID or storage strategy is prescribed.
  Tests follow each select's actual itemset and accept an appended inline item
  as well. Each opted-in question offers all original entries, including
  duplicates in order, followed by exactly one Other. Ordinary questions using
  the same list retain their original choices: the amendment says everything
  else is unchanged. Reusing a list for multiple opted-in questions must not
  append Other repeatedly. These fixtures have no choice filters.
- **Tests:** `test_or_other_appends_exactly_one_choice_after_every_original_choice`,
  `test_shared_list_has_one_other_per_opted_in_question_and_none_for_plain_selects`,
  and `test_disabled_or_other_adds_neither_companion_nor_choice_to_surviving_list`
  in `converter/tests/test_converter_or_other.py`.

## 35. Amendment 6: collisions, filters, and inherited question properties

- **Question:** What happens when the source list already contains value
  `other`, or a survey row already uses the generated `<name>_other` name?
  Should Other bypass a choice filter? Does the companion inherit required,
  constraint, default, appearance, minimum_seconds, or other source columns?
- **Assumption:** These cases are not specified and no collision-resolution,
  filtering, or inheritance policy is invented. The specified name suffix is
  literal even when the source name itself ends in `_other`. Original question
  timing remains attached to that original question; tests do not assert whether
  it is copied to the companion. Empty or missing source lists are not made
  valid by inference: the explicitly specified missing-list error is retained,
  while an existing but empty list is left untested.
- **Tests:** `test_source_name_ending_in_other_still_gets_the_literal_other_suffix`,
  `test_generated_field_does_not_shift_later_catalog_rows_or_conversion_warnings`,
  and `test_or_other_does_not_make_a_missing_choice_list_valid`. Collision and
  choice-filter cases, and companion property inheritance, remain coverage gaps
  pending clarification.

## 36. Amendment 6: relevance semantics versus XPath spelling

- **Question:** Is a particular relevance expression required, and does
  "the question is relevant" include inherited group/repeat relevance?
- **Assumption:** Effective relevance includes enabled ancestors. The companion
  must be relevant exactly when the source question is relevant and its answer
  contains the token `other`; a substring such as `another` or `otherness` is
  insufficient. No literal whitespace, parentheses, or conjunction order is
  required. Small truth tables cover no condition, a comparison, and a
  disjunction (to catch precedence errors), with empty/single/multiple answers
  and all parent relevance states. Separate questions must use their own answers.
  A test-only restricted AST interpreter handles selected(), boolean operations,
  comparisons, absolute and parent-relative paths, and the equivalent
  contains/concat/normalize-space token idiom. It fails explicitly on other
  XPath syntax; an equivalent spelling beyond this subset would require extending
  the test helper, not changing the production expression to match the test.
  Values absent from the list are used only in these expression truth tables,
  not submitted as form responses.
- **Tests:** `test_companion_relevance_is_question_relevance_and_token_membership`
  and `test_each_companion_depends_on_its_own_question`.

## 37. Amendment 6: generated labels and translated-only forms

- **Question:** Does "every language" include languages introduced only by
  hints/messages and an otherwise empty default translation? Should generated
  text be translated into the language or stay the specified English string?
- **Assumption:** The explicit labels are exactly `Other` and `Specify other.`
  in every emitted form language, including languages introduced only by a hint.
  A literal label shared across languages is also acceptable. For translated-only
  forms no empty default translation is required, consistent with point 31;
  however, any emitted translation must supply the generated labels. Source
  choices retain their supplied translations. Language order and itext ID
  spelling are not prescribed. Translated-only forms also exercise coexistence
  with calculate_here without assigning a new policy to its own generated label.
- **Tests:** `test_generated_labels_are_english_in_every_form_language` and
  `test_translated_only_form_with_calculate_here_keeps_generated_labels`.

## 38. Amendment 6: catalog rows, disabled inputs, and warnings

- **Question:** Does the generated field shift subsequent physical row numbers,
  add a conversion warning, or survive a disabled source question/block?
- **Assumption:** The generated entry has type `text`, the source question's
  physical row, its own absolute path, and immediately follows the source in the
  catalog. Its input control immediately follows the select in the same body
  container. It does not renumber later rows. No new warning is described for
  or_other, so existing conversion/disabled warnings remain the only ones.
  Disabled sources produce neither a companion nor an extra choice for a
  surviving ordinary select. Existing type whitespace normalization, Unicode
  labels, duplicate choices, deterministic output, input immutability, writing,
  and CLI behavior remain applicable. Unknown trailing words are still errors;
  that includes `OR_OTHER`, since case-insensitivity is not specified for types.
- **Tests:** `test_companion_is_immediate_in_the_same_scope_and_catalog_uses_source_row`,
  `test_type_whitespace_is_normalized_before_recognizing_or_other`,
  `test_generated_field_does_not_shift_later_catalog_rows_or_conversion_warnings`,
  `test_disabled_or_other_adds_neither_companion_nor_choice_to_surviving_list`,
  `test_unrecognized_trailing_words_raise_conversion_error_with_physical_row`,
  `test_or_other_is_deterministic_does_not_modify_workbook_and_adds_no_warning`,
  and `test_cli_and_write_include_generated_companion_in_xml_and_json`.

## 39. Amendment 6: scope and mechanisms of stderr suppression

- **Question:** Is library suppression limited to the CLI or Python warnings,
  and should diagnostics instead appear in ConversionResult.warnings? Does
  suppression persist after conversion or swallow the converter's own errors?
- **Assumption:** Library diagnostics must not reach stderr during either API
  or CLI conversion, whether emitted through Python warnings, stderr printing,
  or a logging handler. Only the already specified converter messages belong
  in the result's warnings tuple. The spec does not require the API to print
  its own warnings, so tests allow silence or lines from its own warnings;
  the CLI must print each warning exactly once in order. ConversionError and
  its CLI diagnostic remain observable. Suppression ends on both successful
  and exceptional exits, so later caller prints/warnings remain visible.
  No stdout format or policy for external subprocess/native diagnostics is
  inferred.
- **Tests:** All tests in `converter/tests/test_converter_library_stderr.py`.
  The real XLSX fixture adds an unsupported worksheet extension and independently
  checks that openpyxl warns when loading it. Additional tests inject warning,
  print, and logging messages at the standard-library ZipFile.open boundary for
  the input workbook, asserting that the injection actually ran; they neither
  patch nor inspect converter internals. All generated fixtures are temporary;
  no existing tests or production files were changed.

## 40. Amendment 7: quotes in valid cells versus invalid identifiers or XPath

- **Question:** Does preserving typographic quotes also require accepting them
  as XPath string delimiters or in otherwise invalid field names? How can the
  catalog preserve them when labels and calculations are not catalog fields?
- **Assumption:** U+2018, U+2019, U+201C and U+201D remain ordinary characters.
  Tests put them inside ASCII-delimited XPath strings (including unpaired curly
  punctuation), and do not infer acceptance of syntactically invalid XPath or
  XML names. Catalog coverage uses the title and the original type of a
  `sensor_statistic` row: the spec permits any type with that first word, so its
  qualifiers can contain these characters without inventing identifier rules.
  Preservation is checked after XML/JSON decoding; character escaping is not
  normalization. Existing type whitespace normalization still applies.
- **Tests:** All tests in `converter/tests/test_converter_typographic_quotes.py`,
  especially `test_each_curly_quote_is_ordinary_text_inside_either_ascii_string_delimiter`,
  `test_spec_apostrophe_example_preserves_string_and_expands_field_reference`,
  and `test_quotes_survive_title_original_type_catalog_and_utf8_output`.

## 41. Amendment 7: languages introduced only by discarded text

- **Question:** Must a language whose only nonempty cell is a hidden calculate's
  label or hint disappear, or can an empty translation remain because its
  column header still exists?
- **Assumption:** No new empty-language policy is inferred. The explicit
  "as if those cells were empty" requirement is tested by comparing conversion
  with identical headers, filename, settings and row positions, changing only
  the hidden text cells to empty. Most translated fixtures also have visible
  text in every tested language, avoiding missing-translation fallback questions.
- **Tests:** `test_language_used_only_by_hidden_text_behaves_as_an_empty_cell`,
  `test_each_hidden_type_ignores_missing_references_in_each_label_and_hint`, and
  `test_all_hidden_text_cells_are_absent_even_when_their_references_exist` in
  `converter/tests/test_converter_hidden_calculate_text.py`.

## 42. Amendment 7: which rows are hidden calculates?

- **Question:** Does the reference to converted hidden calculates include
  calculate_here or enumerator, or change their display rules?
- **Assumption:** Amendment 2 makes calculate_here a visible read-only text
  question, and enumerator is also visible. Amendment 7's hidden set consists
  of ordinary calculate, caseid, comments, text audit, audio audit, all three
  speed-violation types, and both sensor first-word families. Removing hidden
  texts must retain their nodes, catalog types/rows, original warnings,
  calculation/relevance processing, and timing/speed attributes. Other visible
  rows still validate references in labels and hints. No new behavior for
  calculate_here's own translated source text, media, or message columns is
  inferred; its existing display and custom calculation behavior is retained.
- **Tests:** `test_each_hidden_type_ignores_missing_references_in_each_label_and_hint`,
  `test_discarding_text_preserves_calculation_relevance_timing_scope_and_following_rows`,
  `test_discarding_speed_field_text_keeps_custom_bind_attributes`,
  `test_visible_rows_still_validate_references_in_their_text`,
  `test_hidden_text_is_discarded_after_type_whitespace_normalization`, and
  `test_hidden_text_removal_does_not_remove_calculate_here_question`.

## 43. Amendment 7: discarded references versus remaining errors and cached cells

- **Question:** Does ignoring labels/hints suppress validation of other columns,
  or change how formula cells are read? Must diagnostics exclude all discarded
  label text even when they quote the entire input row?
- **Assumption:** Other columns and formula caching follow the existing rules.
  Missing references in calculation/relevance and invalid minimum_seconds still
  raise ConversionError with the physical row and input filename. No diagnostic
  format or prohibition on quoting row context is inferred. Cached label/hint
  strings are discarded just like literal cells; cached expression and visible
  label strings retain typographic quotes. The input remains unchanged, and
  repeated conversion remains deterministic. All workbooks are generated in
  pytest temporary directories; existing tests and production code are untouched.
- **Tests:** `test_ignored_label_reference_does_not_hide_errors_in_other_columns`,
  `test_cached_hidden_label_and_hint_references_are_discarded`,
  `test_cached_formula_text_keeps_typographic_quotes`, and
  `test_quotes_survive_title_original_type_catalog_and_utf8_output`.

## 44. Amendment 8: superseded block-removal tests

- **Question:** How should the existing committed tests that require removal of
  every descendant of a disabled container be handled?
- **Assumption:** Amendment 8 replaces that requirement. This run explicitly
  requires keeping existing tests and adding new files/classes only, so no old
  test is edited, removed, skipped, or marked xfail. Earlier assumptions about
  dropping whole blocks (including points 2, 23, 33, and 38) do not apply to
  independently enabled descendants under Amendment 8. Consequently, a future
  conforming implementation can fail old block-removal tests even while passing
  these new tests; collection alone does not resolve that intentional conflict.
- **Tests:** All tests in `test_converter_disabled_rows_amendment8.py` and
  `test_converter_disabled_rows_amendment8_boundaries.py` are additive. In
  particular, `test_enabled_text_and_calculate_survive_disabled_container`
  requires precisely the text and calculate survival in the amendment's example.

## 45. Amendment 8: warnings for automatically removed closing rows

- **Question:** Does "each row left out" require a separate warning for the
  automatically removed matching end row, which commonly has no name? Does
  that depend on its own disabled flag?
- **Assumption:** Every disabled opener and independently disabled ordinary row
  must have exactly one omission warning; every surviving converted type retains
  its own conversion warning, all in physical sheet order. The amendment gives
  explicit group/repeat opener wording, which is checked verbatim. Tests allow
  an additional warning identifying an automatically removed closer's physical
  row, without requiring or forbidding it or prescribing its unnamed-field
  format. No other extra warnings are accepted in warning-focused tests.
- **Tests:** `test_each_disabled_opener_uses_the_amendment_warning_text`,
  `test_nested_omission_and_surviving_conversion_warnings_follow_physical_rows`,
  `test_enabled_text_and_calculate_survive_disabled_container`,
  `test_independently_disabled_children_leave_no_node_control_or_conversion_warning`,
  and long-gap warning assertions use the new `assert_warnings` helper.

## 46. Amendment 8: malformed disabled boundaries and validation precedence

- **Question:** What happens when a disabled opener has no matching end, or an
  enabled opener's end row alone is disabled? Are invalid minimum times on a
  removed opener validated before removal?
- **Assumption:** No new precedence is inferred for these unresolved cases.
  Disabled containers in new fixtures are balanced. Their matching ends are
  removed regardless of the end's own disabled value, as explicitly required.
  Removed opener labels and relevance are absent, including missing references
  in those discarded properties. Disabled timing cells use valid values; invalid
  minima on independently enabled children still fail. An unmatched enabled end
  or unclosed enabled opener outside a balanced removed container remains an
  error, with the original physical row. Duplicate names exposed by flattening,
  explicit references to a removed container, and all-disabled/empty entire
  forms are left untested rather than assigning new policies.
- **Tests:** `test_matching_end_is_removed_regardless_of_its_disabled_cell`,
  `test_removed_container_text_and_relevance_references_are_not_validated`,
  `test_errors_in_enabled_children_are_not_suppressed_by_disabled_parent`,
  `test_unmatched_enabled_end_after_removed_container_still_reports_its_physical_row`,
  and `test_enabled_unclosed_container_after_flattening_is_still_rejected`.

## 47. Amendment 8: equivalence to deleting boundaries and surviving features

- **Question:** Does "as if ... begin and end rows were not there" permit
  inherited relevance, labels, timing, appearance, repeat-count nodes, or stale
  references to the removed container? Which row numbers survive flattening?
- **Assumption:** It does not: a control workbook containing only the retained
  rows, with the same filename, settings and choices, must produce identical
  XForm text. The spec already requires deterministic conversion. Catalog
  content matches that control except for the original physical sheet rows;
  warnings are checked separately. This checks primary instances, controls,
  bindings, reference expansion and repeat settings through public outputs,
  without prescribing converter internals. Empty cells and non-yes flags still
  leave children enabled, and yes matching remains trimmed/case-insensitive.
  Enabled nested containers, metadata, translated texts/media, generated
  or_other companions, custom bind attributes and child type conversions retain
  their existing specified behavior in the flattened scope. All fixtures are
  generated in pytest temporary directories; no persistent workbook is needed.
- **Tests:** `test_nested_boundaries_match_by_nesting_and_keep_nearest_enabled_scope`,
  `test_disabled_container_properties_are_not_inherited_or_emitted`,
  `test_disabled_repeat_settings_do_not_remove_enabled_nested_repeat_settings`,
  `test_row_by_row_rule_preserves_every_node_producing_child_type`,
  `test_retained_expressions_and_custom_binds_use_flattened_paths`,
  `test_surviving_or_other_companion_uses_flattened_scope_and_source_row`,
  `test_translated_children_keep_labels_hints_and_media_after_parent_is_removed`,
  `test_cached_disabled_flags_are_evaluated_independently_per_row`,
  `test_removed_repeat_count_does_not_require_its_referenced_field`, and
  `test_written_xml_catalog_and_cli_warnings_reflect_independent_disabled_rows`.

## 48. Amendment 8: long-run coverage

- **Question:** Do Amendment 4's long runs now include both independently
  disabled children and enabled children inside removed containers?
- **Assumption:** Enabled children always survive; only independently disabled
  or empty rows are skipped. Counts 100, 136, 1000 and 1001 exercise the stated
  examples, the original regression size and an above-example boundary without
  introducing a capacity or timing limit. Repeated adjacent removed containers
  also retain their enabled children, and neither their closing rows nor long
  gaps end traversal or corrupt enclosing paths. Errors after a long empty gap
  within a removed container retain the physical input row.
- **Tests:** `test_long_gaps_inside_disabled_container_keep_enabled_children_and_later_rows`,
  `test_long_run_of_enabled_children_is_not_discarded_with_its_parent`,
  `test_adjacent_disabled_containers_do_not_hide_each_others_enabled_children`,
  and `test_errors_in_enabled_children_are_not_suppressed_by_disabled_parent`.

49. Does spec 16's handling of unfamiliar tokens, case and blanks affect conversion? I assume only the audit reader interprets the settings. The converter trims the ends and preserves all interior text, including unknown options and repeated separators, for every enabled text audit. `test_only_outer_whitespace_is_removed`, `test_header_and_type_normalization_do_not_collapse_setting_spaces` and `test_each_audit_keeps_its_own_settings_across_disabled_rows` depend on this.

50. Does an unchanged XForm require identical XML text when only an audio audit's appearance changes? I assume so for the same input path and otherwise identical workbook, since conversion is deterministic and the setting belongs only in the catalog. `test_audio_settings_leave_the_hidden_calculate_and_xform_unchanged` depends on this.

51. How should the first-word boundary be tested when a lookalike such as `sensor_streaming` has no specified conversion? I assume no particular outcome for unsupported types. `test_only_the_first_type_word_selects_a_stream_among_other_catalog_rows` uses a supported `sensor_statistic` row with `sensor_stream` as its second word and expects no appearance on that row.

52. How should tests identify a translated file in the XML? Following Amendment 1, I assume pyxform uses the label’s itext entry, with a value whose form is the media kind. Tests using `_file` in `test_translated_media.py` follow the control or itemset reference and compare the entire filename after any `jr://…/` prefix.

53. What happens when a language has media but no translated label, or lacks a file for one media kind? I assume no particular fallback for missing cells. The multilingual and `or_other` cases in `test_translated_media.py` check supplied values and the two generated labels only.
