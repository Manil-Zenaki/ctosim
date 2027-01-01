# Spec 11 test questions and assumptions

Only the specifications (11 and its referenced 02/04/08/10 contracts) supplied expectations. No production implementation was opened, searched, or modified. Packaging is excluded as requested by spec 11.

## 1. Multiple simultaneous preflight errors

**Question:** Is the bullet order an error-precedence rule?

**Assumption:** No precedence is inferred. Each negative case isolates one invalid input; tests use `clear` when testing unrelated errors with changed data. The `replace`-without-`clear` case has no disk error because `replace` authorizes the existing run.

**Tests:** `test_preflight_*.do`, `test_overwrite.do`, `test_missing_*.do`.

## 2. Syntax's alternative return codes

**Question:** Which malformed option tokens may produce a `syntax` error other than 198?

**Assumption:** Numeric fractions, missing numeric values (`.`), and out-of-range counts require 198. Alphabetic tokens and empty parentheses require a nonzero error before simulator invocation, without selecting an undocumented `syntax` code. Numeric spelling variants such as `1e3` or `1.0` are not tested.

**Tests:** `test_preflight_numbers.do`.

## 3. Seed range and precision

**Question:** Does Stata's `seed()` accept the whole Java `long` range, and how should values beyond exact double precision be returned in `r(seed)`?

**Assumption:** Negative, zero, and positive integers beyond signed 32-bit bounds are valid, following the referenced CLI contract. Tests stay within exact double precision. No expectation is imposed on rounding, decimal display, or 64-bit extremes beyond 2^53 until clarified.

**Tests:** `test_preflight_numbers.do`, `test_options_paths.do`, `test_results_warnings.do`.

## 4. Report-derived results and the simulator test double

**Question:** May process-level tests substitute an executable jar through the documented `CTOSIM_JAR` override?

**Assumption:** Yes. `fixtures/SimulatorDouble.java` records argument boundaries, records the actual Java runtime, emits stdout/stderr, can exit with 1/2/17/255, and writes a spec-10-format report plus spec-08-format CSV fixtures. Its report values are controlled independently of the arguments so the tests detect results inferred from options instead of read from the report. It does not attempt to reimplement simulation or conversion. Real XML/XLSX tests separately verify config/default/override semantics. There are no assertions about production helper names, shell construction, or converter import mechanisms.

**Tests:** All non-`real` command tests; `test_real_*.do` checks the built simulator.

## 5. Message formatting

**Question:** What exact wording, indentation, or prefixes must diagnostics and warnings use?

**Assumption:** Wording and indentation are free. Simulator stdout/stderr must remain visible. Warning text must appear intact, in report order, once each and on distinct lines, following a line containing the count and the word `warning`. A prefix before an individual warning is allowed. Missing-program messages are checked for the program identity and flexible setup guidance rather than one exact sentence. This still assumes English `warning` and common English setup vocabulary; localized messages would require adapting those checks. No particular error message is required for ordinary file/numeric preflight failures.

**Tests:** `test_results_warnings.do`, `test_simulator_failures.do`, `test_dofile_success.do`, `test_missing_*.do`, `test_real_media.do`.

## 6. Paths and working directories

**Question:** Must returned absolute paths be canonical, use one slash style, or omit trailing separators? What happens if a do-file itself changes directory?

**Assumption:** No textual canonicalization is required. Stored paths must be absolute and identify the expected actual files/directories. Relative `dofile()` is resolved from the caller's original directory. The original directory is restored even when a successful or failing template itself runs `cd ..`, following "restored afterwards". Tests avoid unspecified tilde expansion, shell metacharacter escaping rules, UNC/network availability, and filesystem case sensitivity.

**Tests:** `test_options_paths.do`, `test_dofile_success.do`, `test_dofile_failure.do`, `ct_report_results` in `helpers.do`.

## 7. CSV naming/type inference

**Question:** Should tests hard-code Stata's version-dependent renamed variable names and storage types?

**Assumption:** No. The oracle is the installed Stata's exact specified `import delimited` invocation. Tests compare variable order, names, storage types, and all values. The CSV includes Unicode, commas, escaped quotes, embedded newlines, negatives, decimals, empty cells, numeric-looking text, an invalid-name character, and a long column name. A deliberately different long CSV catches importing the wrong file.

**Tests:** `test_plain_import.do`, `test_real_xml.do`.

## 8. Import failures and data preservation

**Question:** Must failed import do-files roll back their data edits? Does the command's preflight protection apply to zero-observation datasets?

**Assumption:** No rollback after a do-file error: its partial data and labels survive, as explicitly required. Before invocation and on simulator failure, values, variable count, labels, format, a dataset characteristic, and changed status survive. A zero-observation dataset with variables and `c(changed)==1` is protected just like other changed data. Errors from the plain importer itself and malformed/missing output reports are unspecified and are not assigned invented codes.

**Tests:** `test_dofile_failure.do`, `test_preflight_memory.do`, `test_simulator_failures.do`, `test_real_input_errors.do`.

## 9. Program discovery coverage limits

**Question:** How should a test safely create a Stata session with no configured Python, or a Stata Java home with no Java launcher?

**Assumption:** Tests must not damage the installed runtimes or persistently change user preferences. On this machine, Stata starts with Python 3.10 configured. `python set exec ""` is rejected; a program named `python` cannot intercept the builtin. The missing-Python test therefore configures a disposable copy of the venv launcher, removes that copy, and verifies 601 plus XML independence. Configured Python's precedence over an invalid `CTOSIM_PYTHON` is separately tested. The entirely-unconfigured fallback to `CTOSIM_PYTHON`, and the entirely-unconfigured/no-environment case with its exact `python set exec` guidance, remain unexercised here; they are not silently claimed covered.

Stata's Java-home setter validates the JVM and records a preference requiring restart; it is unsuitable for a hermetic missing-Java test. The missing-Java 601 branch likewise remains unexercised. Runtime selection is tested by comparing the child simulator's actual Java home with `c(java_home)`. The Java-home probe's original preference was restored. No permanent runtime changes are part of the delivered tests.

**Tests:** `test_runtime_selection.do`, `test_missing_python.do`, `test_xml_no_converter.do`, `test_missing_simulator.do`, `test_missing_converter.do`, `test_ado_fallback.do`, `test_ado_unset.do`. Empty and unset jar/converter overrides, ado-path fallbacks, and invalid nonempty overrides taking precedence over valid ado-path files are covered.

## 10. Help prose versus executable checks

**Question:** How should automated tests establish that free-form help text adequately explains every option, stored result, prerequisite, and both examples without prescribing its SMCL layout?

**Assumption:** A smoke test requires a discoverable `ctosim.sthlp` and a successful `help ctosim`. Semantic completeness of the prose and examples requires review; no implementation-specific text fragments or formatting are invented as contractual requirements.

**Tests:** `test_help.do`.

## 11. Harness and runtime prerequisites

**Question:** How can standalone do-files change environment variables and still run under the provided Windows batch runner?

**Assumption:** A test may start an isolated child Stata session. Windows Stata 16 ignores `shell`/`winexec` in batch, and embedding this machine's Python 3.10 crashed Stata 16. The checked-in, Java-8-compatible `stata-test-support.jar` bridges to a hidden PowerShell process. Its complete source and `build-test-fixtures.ps1` are included; it does not depend on simulator code or Stata internals. PowerShell compiles the separate simulator double with the existing `JAVA_HOME` compiler. Each child signals success only after its do-file runs to completion; failures propagate to the parent with a nonzero Stata error and a log. A three-minute child timeout is a harness safeguard, not a command performance requirement.

All harness intermediates and generated data are under `.codex-runs/stata-command/`. The required, unmodified repository runner additionally writes its own logs under `target/stata-tests/`. Source fixtures are read-only during tests; no software is installed. `STATA_EXE` is respected, matching the supplied runner.

**Tests:** All isolated command tests and `launch.do`/`launch.ps1`.

## Validation

The supplied runner successfully starts Stata 16.1. The requested command was run over the complete suite and reported **23 tests, 23 failed**. A setup-order problem found in `test_simulator_failures.do` was corrected and that test was rerun with the same runner's `-Filter` option. The latest per-test results are **22 command tests reaching `ctosim: not implemented`**, plus **`test_help.do` failing with 601 because `ctosim.sthlp` is absent**. These failures are expected for the current stub; later assertions will become reachable when the command is implemented.

All 23 do-files were also successfully parsed as Stata program definitions. Separate Stata helper checks completed successfully and exercised memory assertions, process argument checks, absolute report paths, report parsing, Unicode/multiline CSV comparison, warning-log checks, and both template fixtures. The Java fixture sources compiled successfully. The built real simulator accepted the XML/config and media fixtures, producing one submission and zero warnings for each. The missing-Python fixture setup also completed successfully before reaching the command stub.

Runner logs: `target/stata-tests/<test>/runner.log`; isolated command logs: `.codex-runs/stata-command/<test>/child.log`. Helper and syntax checks: `.codex-runs/stata-command/helper-check/check.log` and `.codex-runs/stata-command/syntax-check.log`. No production files or build configuration were changed, and no commit was made.

## Amendment 1: additional questions and assumptions

### A1. Controlling Java versions without changing installed runtimes

**Question:** May executable test launchers advertise controlled Java versions, analogous to the approved simulator jar double?

**Assumption:** Yes. The new native Windows launcher fixture reports a standard OpenJDK version on `-version`/`--version`, records simulator invocations, and delegates actual jar execution to the installed build JDK. It supplies Java 8, 11, 16, exactly 17, and newer 21/25 cases without modifying any real runtime. Tests distinguish the selected executable by its invocation record, not by the delegate's actual Java version. These doubles assume discovery uses a launcher version query; a different method, such as executing a compiled version-inspection class, would need an equivalent fixture adaptation. Tests do not prescribe a probe count or order of version probes. Both conventional stderr output and stdout version output are accepted test inputs. Early-access versions, malformed version output, permission-denied executables, and executables failing during a version probe are unspecified and are not assigned invented behavior.

**Tests:** `test_amendment_java_override.do`, `test_amendment_java_stata_fallback.do`, `test_amendment_java_home_path.do`, `test_amendment_java_unavailable.do`; fixture `AmendmentJavaLauncher.cs`.

### A2. Stata's own Java cannot be replaced hermetically

**Question:** How should both eligible and too-old Stata-Java branches be tested without changing user preferences or installed files?

**Assumption:** Use actual installed Stata editions. Unless `STATA_EXE` explicitly selects one executable, the new launcher runs each scenario against every installed executable matching the runner's Stata discovery pattern. This machine has Stata 16 with Java 11 and Stata 19 with Java 21. The embedded JVM's public `java.specification.version` property determines the conditional oracle. A valid override always wins; otherwise Stata's Java wins when eligible, and only an older Stata Java permits HOME/PATH fallback. On an installation with only eligible Stata Java, the no-eligible-Java negative branch is explicitly marked inapplicable and that scenario checks successful Stata fallback instead. It does not pretend to test missing Java there. A machine with an older Stata Java is required for complete negative and lower-priority fallback coverage.

The original question 9's Java assumption is superseded by Amendment 1. The committed `test_runtime_selection.do` still contains the original unconditional Stata-Java expectation; it is retained unchanged as explicitly requested. New tests use the amended order.

**Tests:** All four `test_amendment_java_*.do` files; `amendment-launch.ps1`, `amendment-helpers.do`.

### A3. Empty variables, unavailable candidates, and diagnostic wording

**Question:** Are empty and unset environment variables observably different on Windows, and what exact Java diagnostic is required?

**Assumption:** Both must permit fallback. Separate profiles assign an empty value and remove the variable, although Windows/PowerShell can normalize these to the same process environment. A nonempty missing executable or an old version is skipped, following "first ... that exists and is a Java 17 or newer." If no candidate qualifies, 601 must precede simulator/template execution; existing data and cwd remain intact. Version probes are necessarily allowed by this preflight rule. Wording remains free: the diagnostic checks for Java 17 plus minimum/newer language, Stata plus its Java major version, and either `CTOSIM_JAVA` or Temurin installation guidance. It does not require the full patch version, exact capitalization, or punctuation. As with the previously confirmed message assumption, these checks assume English. Only one eligible simulator invocation is expected; unsuccessful version probes are not simulator invocations.

**Tests:** `test_amendment_java_stata_fallback.do`, `test_amendment_java_home_path.do`, `test_amendment_java_unavailable.do`; `AmendmentTestSupport.diagnostic`.

### A4. Batch parity and test harness boundaries

**Question:** Does verifying batch parity require driving an interactive GUI session as well?

**Assumption:** No. New tests explicitly launch `/e do child.do` and apply the same spec-defined data, report, output, error, and template oracles in that batch process. The harness's Java bridge launches only the test process; it does not execute ctosim's simulator on behalf of production code. Tests require real simulator-double invocation and generated output, catching Windows `shell` being silently ignored. They cover plain import, quoted program/input/output paths, stored results, stdout/stderr, warning count/lines, template loading and suppression, simulator statuses 2/1/17/255, memory preservation, and template error propagation/cwd restoration. Interactive GUI automation is not added. XML fixtures isolate this amendment from Python/converter discovery; the existing XLSX batch tests remain unchanged.

New tests and helpers are separate files. The small new bridge has source, a checked-in Java-8-compatible jar, and `build-amendment-fixtures.ps1` for reproduction. Generated executables, classes, process logs, and outputs live under `.codex-runs/stata-amendment/`. The unmodified required runner continues to write its own files under `target/stata-tests/`. Child timeouts are harness safeguards, not specified performance requirements.

**Tests:** `test_amendment_batch_import.do`, `test_amendment_batch_template.do`, `test_amendment_batch_failures.do`.

### Amendment 1 validation

Ran the requested `powershell -ExecutionPolicy Bypass -File scripts/stata-tests.ps1`: **30 tests, 30 failed**, including the seven new do-files. All **42 new child scenarios** (21 profiles across Stata 16/Java 11 and Stata 19/Java 21) successfully started and reached `ctosim: not implemented`. These are expected command failures, not launcher or fixture compilation failures. Later assertions remain unreachable until production implements the command. The existing help test still fails with 601 for the absent help file. After the final harness changes, `test_amendment_batch_failures.do` was also rerun with the same runner's `-Filter` option and reached the stub on both editions with failures correctly propagated.

The new Java bridge compiled with `--release 8`; the native C# launcher compiled for each scenario. A separate fixture check passed for Java version reporting, quoted argument forwarding, stdout/stderr forwarding, statuses 1/2/17/255, embedded-JVM version reading, launcher-selection assertions, and positive/negative diagnostic assertions. All seven new test do-files were successfully parsed as Stata program definitions. This checks test infrastructure independently of the command stub; it does not claim that the unimplemented command passes any assertions.

Logs: `target/stata-tests/test_amendment_*/runner.log`, `.codex-runs/stata-amendment/<test>-<profile>-<edition>/child.log`, and `.codex-runs/stata-amendment/helper-check/check.log`. No sandbox startup blocker occurred. Existing test files, production files, specifications, and build configuration were kept unchanged; only new test/support/fixture files and this questions file were written. No commit was made.

## Dispute adjudication update (2026-10-11)

The decisions in `11-stata-command.disputes.md` supersede the historical
descriptions above where applicable. Question 9 and A2 no longer describe
an unconditional Stata-Java assertion: it has been removed, and the
amendment tests cover the current selection rule. Question 11 and A4 no
longer describe checked-in support jars: the required runner now builds
both from source into `.codex-runs/stata-support/` before launching Stata.
The distinct default-output basenames in `test_options_paths.do` now also
honor question 6's exclusion of filesystem case-sensitivity assumptions.

## Amendment 2: converter installed-name tests

### B1. Observing which converter was selected

**Question:** How can tests distinguish two discoverable, importable archives without prescribing the command's Python-path plumbing?

**Assumption:** Use small converter doubles at the public spec-10 boundary, `python -m ctosim_xlsform FORM -o OUTPUT`. Each archive records its distinct identity and copies the existing valid XML/catalog fixtures to OUTPUT. The real simulator must successfully import and invoke the chosen archive; tests do not inspect production code or assert the contents of PYTHONPATH. This follows the approved process-double approach and spec 10's converter-double clarification. One separate scenario uses the actual built converter archive, copied unchanged from `.zip` to `.jar`, with the real XLSForm fixture. Building/distributing the package and inspecting its manifest remain outside unit-test scope, as specified.

**Tests:** `test_converter_name_jar_fallback.do`, `test_converter_name_zip_precedence.do`, `test_converter_name_override.do`; fixture `build_converter_name_archives.py`.

### B2. Search priority across different ado-path entries

**Question:** Does an earlier ado-path jar outrank a zip in a later directory?

**Assumption:** No. The amended rule searches for `ctosim_converter.zip` along the ado-path first, and considers `ctosim_converter.jar` only otherwise. Tests cover zip alone, both names in one directory, and a jar in an earlier directory than the zip. Within-extension duplicate-file priority is left to normal Stata lookup and is not assigned new semantics.

**Tests:** `test_converter_name_zip_precedence.do`.

### B3. Override names and invalid overrides

**Question:** Are override files restricted to either standard basename or suffix, and may a missing override fall through to valid ado-path archives?

**Assumption:** The file explicitly named by a nonempty `CTOSIM_CONVERTER` wins, regardless of name, following "Whatever its name." Tests use custom `.jar`, `.zip`, and `.archive` names, including spaces. Relative overrides are resolved from the caller's working directory, interpreting the spec's relative-path allowance to include the named converter file. A missing nonempty override yields 601 even when both fallback archives exist, consistent with the confirmed original discovery assumption. Corrupt archives, whitespace-only overrides, and directory-valued overrides are unspecified and are not assigned new error behavior.

**Tests:** `test_converter_name_override.do`, `test_converter_name_missing.do`.

### B4. Isolating discovery without changing user settings

**Question:** How can tests guarantee no user-installed converter supplies an unintended fallback?

**Assumption:** Each profile runs in a fresh child Stata batch process, sets SITE/PLUS/PERSONAL/OLDPLACE to private empty directories for that process only, and adds controlled ado directories plus the command and test-support directories. No persistent settings or installed files are changed. Empty and unset environment profiles are separate even though Windows may normalize them. The configured Python and eligible Java are supplied to isolate Amendment 2 from other runtime-selection branches. The negative XLSForm scenarios use the existing simulator double to assert that preflight stops before simulator invocation; XML scenarios use the real simulator and assert successful import with no converter invocation.

New generated archives, compiled fixtures, subprocess temporary files, and logs are under `.codex-runs/stata-support/` and `.codex-runs/stata-converter-name/`. The mandated unmodified runner also writes its own logs under `target/stata-tests/`. A child timeout is a harness safeguard, not a performance requirement. All existing tests and helpers are retained unchanged.

**Tests:** All five `test_converter_name_*.do` files; new `converter-name-launch.do` / `.ps1`, `converter-name-helpers.do`, and `ConverterNameTestSupport.java`.

### Amendment 2 validation

The requested unmodified runner starts Stata successfully. The five new do-files execute all **15 child scenarios: 12 pass and 3 fail**, giving **4 passing do-files and 1 failing do-file**. All three failures belong to `test_converter_name_jar_fallback.do`: unset override, empty override, and the real renamed archive. Each reaches `ctosim` and receives error 601 with `the converter ctosim_converter.zip was not found; reinstall the package with net install ctosim`, even though `ctosim_converter.jar` is on the controlled ado-path. These are command discovery failures, not fixture or startup failures. Subsequent conversion assertions in these three scenarios remain unreachable.

Zip-only discovery, zip-before-jar precedence (including across directories), all four override variants, all three missing-converter cases, and both XML-independence cases pass through their final assertions. The Java bridge and simulator double compile successfully. A separate Python subprocess check also imports and executes each of the three tagged archives and the actual converter renamed to `.jar`, verifies the output catalog's form ID, and verifies each test archive's identity marker. No production source was opened or changed.

Logs: `target/stata-tests/test_converter_name_*/runner.log` and `.codex-runs/stata-converter-name/<test>-<profile>/child.log`. Independent archive-check outputs are under `.codex-runs/stata-converter-name/fixture-check/`.

The full requested command, `powershell -ExecutionPolicy Bypass -File scripts/stata-tests.ps1`, completed with **35 do-files, 8 failed** (exit status 1). Besides the new jar-fallback failure, the seven existing `test_amendment_*.do` files fail because their unchanged launcher cannot remove pre-existing `.codex-runs/stata-amendment/.../temp/hsperfdata_manil` directories (access denied). Those existing cleanup failures prevent their command assertions from running in this invocation and are not attributed to Amendment 2. The remaining 27 do-files pass. Existing tests, production files, specs, and build configuration were not modified; only new test/support/fixture files and this questions file were written. No commit was made.

## Amendment 3: help-file use cases

### C1. Automated checks of prose and SMCL presentation

**Question:** How can tests check this amendment's explicit documentation requirements without prescribing the author's exact sentences, paragraph layout, or example filenames?

**Assumption:** The named Examples, Basic examples, Advanced examples and Configuration headings are observable requirements. Tests normalize common SMCL headings, emphasis, paragraphs, character escapes and wrapped commands; examples must actually use `{cmd:}`. A preceding description may wrap physical lines, and consecutive commands may share one description. The tests check the presence of explanatory prose, not sentence length, punctuation, or writing quality. Basic and Advanced must belong to Examples; unrelated sections cannot supply their commands. English vocabulary checks for the constraint guarantee and automatic plausible texts allow several common paraphrases. These are necessarily a partial semantic check: human review is still needed to assess explanation accuracy and prose quality, and equivalent wording or other valid SMCL formatting outside the recognized vocabulary may require adapting the helper. This extends the original question 10 only for Amendment 3; the original smoke test remains unchanged.

**Tests:** All five `test_help_use_cases_*.do`; especially `structure` and `configuration`.

### C2. Running versus displaying the examples

**Question:** Must examples refer to bundled survey forms, import templates, analysis code and writable output directories, so that tests can execute every command literally?

**Assumption:** No. Amendment 3 requires examples in the help, not a collection of executable example projects. Tests inspect the displayed commands and JSON without executing the illustrative `ctosim`, `assert`, `type`, or loop commands. They impose no survey basename, field name, seed, sample size, number of examples, or exact assertion predicate. They require the listed basic options on actual `ctosim using` examples; the plain import example combines `n()`, `seed()` and `clear`, and the template example combines `dofile()` and `replace`. Stored-result/report examples must be command blocks. A loop must use its iterator in `seed()` with multiple distinct numeric seed values (ordinary `forvalues` or `foreach` examples are recognized). An assertion must refer to an answer, not merely `_N` or stored results. Whether that assertion matches the constraint of an unprovided example form remains a review item. Arbitrary Stata macro programs, indirect seed construction and all possible loop syntax are not interpreted.

**Tests:** `test_help_use_cases_basic.do`, `test_help_use_cases_advanced.do`.

### C3. Identifying complete example configurations

**Question:** Where must JSON appear, and how is a displayed object associated with a `config()` filename?

**Assumption:** A full object may appear anywhere in the help, including outside Examples. Its filename may be supplied in adjacent prose or in the adjacent, unambiguous `config()` command. The same displayed configuration may be reused by multiple calls, or explicitly labeled for multiple filenames; no particular caption or SMCL layout is required. Bare external links and ellipses are not full JSON. The helper checks every object shown in Examples and complete root-configuration objects elsewhere. Standalone nested-schema snippets outside Examples are not treated as complete configurations. Complex interleaving of multiple unlabeled objects/filenames is left ambiguous rather than guessing an association.

**Tests:** `test_help_use_cases_json.do`; the advanced feature checks reuse the parsed configurations. The positive fixture and helper checks cover JSON outside Examples and both literal and SMCL-escaped braces.

### C4. Schema scope and realistic-data examples

**Question:** Does "uses only keys of spec 04" include its amendments, nested object keys, and arbitrary question/profile/choice names? Must all realistic features be in one configuration?

**Assumption:** Spec 04 including Amendments 1–3 defines the schema: all 17 top-level keys, all 10 field-override keys, and nested rule `if` are in scope. Unknown and duplicate schema keys, truncated JSON, placeholder values, invalid object shapes, and basic type/range/conflict errors are rejected. Question, profile and choice names remain arbitrary at their documented mapping levels. The helper is independent of production parsing and does not attempt a second XPath engine or timezone database; expression syntax, timezone validity, form compatibility and simulated distributions are not re-tested here. The required fixed value, range, weights, missing rate, profiles, normal/lognormal distribution, when/if, expr, area and text pools may be demonstrated across configurations. No statistical draws or runtime determinism requirements are added to this documentation amendment.

**Tests:** `test_help_use_cases_json.do`, `test_help_use_cases_advanced.do`; schema and omission checks in `fixtures/help_use_cases_oracle_tests.py`.

### C5. Key descriptions and shared keys

**Question:** Must a description occupy exactly one source line, and must keys such as `area` and `missingRate` be repeated separately for global and field scope?

**Assumption:** "One line each on what it does" means an identifiable explanatory entry per key; physical line wrapping is free. Shared keys may have one entry explaining both uses, and paired `min`/`max` may share one entry as they do in spec 04. Merely including a key in JSON or in an unrelated sentence does not supply its reference entry. Automated checks require a named entry with explanatory words; accuracy of each description and complete explanation of both scopes remain review items. The Configuration section must also identify all four example text-question names and state both requested generation guarantees.

**Tests:** `test_help_use_cases_configuration.do`.

### C6. Test infrastructure and preservation of existing tests

**Question:** How can Stata batch tests parse JSON and inspect SMCL without depending on the command implementation or Stata's configured Python?

**Assumption:** A small Java-8-compatible fixture bridge may run the already supplied `.venv/Scripts/python.exe` as an external process. It reads only the public help artifact found by Stata `findfile`; it imports no production modules. This avoids Windows batch `shell` limitations and embedded-Python compatibility issues. The build hook compiles only test support, with outputs under `.codex-runs/stata-support/`. Assertions propagate through a nonzero Java return code to a Stata error; logs are under `.codex-runs/stata-help-use-cases/`. The 30-second helper timeout is a harness safeguard, not a command performance requirement. All five do-files and their helpers/fixtures are new. No existing test, production file, build configuration or specification was changed, and no commit was made.

**Tests:** All five new do-files; `help-use-cases-check.do`, `build-help-use-cases-fixtures.ps1`, and the fixtures alongside the independent checker.

### Amendment 3 validation (2026-10-12)

The requested `powershell -ExecutionPolicy Bypass -File scripts/stata-tests.ps1` completed with **40 do-files, 17 failed** (exit status 1). Stata starts successfully and the new Java bridge compiles. All **five new do-files** reach the documentation assertions and fail with propagated `r(9)`: the Basic/Advanced example parts are missing from Examples, no complete example JSON is shown, and the Configuration reference lacks `area`. These are missing Amendment 3 content, not test startup failures. Assertions after the first missing requirement remain pending on the actual help artifact.

The other **12 failures** are in the unchanged seven `test_amendment_*.do` and five `test_converter_name_*.do` files. Their launchers cannot delete pre-existing `temp/hsperfdata_manil` directories (access denied), preventing their command assertions. The remaining **23 do-files pass**. Existing cleanup code and file permissions were left unchanged.

The independent helper checks pass **14 unittest methods**, including per-feature/key subcases, against a synthetic help fixture and deliberately broken variants. Checks include all basic commands, omitted advanced features in otherwise valid JSON, missing descriptions, malformed/duplicate/unknown JSON keys, missing configurations, constant seeds, row-count-only assertions, and the two generation guarantees. Positive variants cover heading styles, wrapped commands, literal/escaped JSON braces, JSON outside Examples, normal/lognormal choices, and both loop forms. A separate Stata 16 batch probe runs all five new do-files to completion against the valid fixture and verifies that an invalid fixture produces a nonzero Stata error. This establishes both successful execution and failure propagation independently of the missing production documentation.

Logs: `.codex-runs/stata-help-use-cases/full-suite.log`, the five area logs in that directory, `.codex-runs/stata-help-use-cases/oracle-tests.log`, `.codex-runs/stata-help-use-cases/probe/probe.log`, and `target/stata-tests/test_help_use_cases_*/runner.log`. Only new test/support/fixture files and this questions file were written outside the permitted temporary-output locations. Production sources were not inspected; the help artifact was read only by the tests. Existing tests were retained, and no commit was made.

## Amendment 4: additional questions and assumptions

### D1. Valid reports and the meaning of the count

**Question:** Should an empty, malformed, duplicated, or zero-count section be accepted, and is the count questions or occurrences?

**Assumption:** Spec 10 Amendment 1 defines only a positive-count section, omitted when there are no unsatisfied constraints. Tests use that format and do not invent malformed-report behavior. `r(unsatisfied)` is the first-line question count, independent of submissions, warning count, number of section lines, and repeated occurrences. Fixtures cover 1, 3, and 12 questions; 25 submissions; optional row/reference lines; a 20-item truncated submission list; blank references; Unicode; and literal XPath `${limit}`. No statistical simulation expectations are added.

**Tests:** `test_unsatisfied_results.do`, `test_unsatisfied_display.do`, `test_unsatisfied_absent.do`.

### D2. Display color, layout, and ordering

**Question:** Must original indentation be retained, and does “before the warnings” also apply to the simulator's own stdout summary?

**Assumption:** Indentation and diagnostic prefixes are free. Each complete section line must occur once, in report order, on its own display line, with error styling, before step 3's warning count and individual warnings. The earlier simulator stdout count is allowed, as required by the unchanged execution step. SMCL logs expose `display as error` as error-style markup; the oracle tracks persistent error/text/result/input styles rather than requiring a color directive on every line. It does not prescribe terminal RGB values. Fixture lines fit Stata's 255-column test log, avoiding unspecified wrapping behavior. A report with no section must not fabricate one, and must return scalar zero even after a previous nonzero run.

**Tests:** `test_unsatisfied_display.do`, `test_unsatisfied_absent.do`, `test_unsatisfied_template.do`, `test_unsatisfied_template_failure.do`; `UnsatisfiedFixture.log`.

### D3. Loading and failed templates

**Question:** Does an unsatisfied section alter loading semantics, and must `r(unsatisfied)` be available after a template error?

**Assumption:** Both loading modes and all existing successful stored results remain unchanged. Plain import is compared with the specified native `import delimited` command, including blank cells and Unicode. A successful template may alter the dataset, cwd and `r()`; the command must still restore cwd and return report values. A failed template must retain its partial data and original error code after the section is shown. No stored results are asserted on an unsuccessful command, because the spec does not promise them.

**Tests:** `test_unsatisfied_plain_import.do`, `test_unsatisfied_template.do`, `test_unsatisfied_template_failure.do`.

### D4. Help prose

**Question:** How should automated checks recognize the explanation without prescribing its wording?

**Assumption:** The help test checks the stored-result name and broad English concepts: unsatisfied constraints, blank answers, impossibility, dependence on referenced answers, and checking the form. Equivalent wording may require extending the vocabulary. These are documentation smoke checks; they cannot prove the causal explanation or the “usually” qualification is correct. Semantic review remains necessary, consistent with the original question 10. No exact sentence or SMCL layout is required.

**Tests:** `test_unsatisfied_help.do`; `UnsatisfiedFixture.help`.

### D5. Independent fixtures and unchanged existing tests

**Question:** Can Amendment 4 reuse the existing process-isolation harness without modifying committed tests?

**Assumption:** Yes. The existing launcher creates a disposable simulator jar per child; a new helper replaces only that private copy with the new process fixture. The fixture writes a controlled spec-10 report and CSV and does not import or inspect production code. The new build hook compiles Java 8 compatible support into `.codex-runs/stata-support/`. The existing runner's own logs remain under its prescribed `target/stata-tests/`; all additional generated artifacts stay under `.codex-runs/`. New do-files are independent and propagate assertion/Java failures as nonzero Stata errors. Existing tests and helpers are preserved.

**Tests:** All seven `test_unsatisfied_*.do` files, `unsatisfied-helpers.do`, `build-unsatisfied-fixtures.ps1`, and new fixtures under `src/test/stata/fixtures/`.

## Amendment 5: additional questions and assumptions

### E1. Report names and empty results

**Question:** What separates filenames, what happens when the line is absent, and are spaces inside names or malformed report lines supported?

**Assumption:** The fixture follows spec 10 Amendment 2: one `Fictitious attachments:` line with comma-space-separated CSV filenames, omitted when no fictitious files were made. The returned macro preserves filename order, Unicode, and `.csv` suffixes, replacing the separators with single spaces and adding no directory prefixes. Cases cover zero, one and several names; the mixed-case names follow spec 12's natural string ordering (`Zebra`, `alpha`, `ménages`), which differs from case-insensitive alphabetic order. No behavior is invented for malformed/duplicated lines, internal spaces or commas in filenames, or unspecified size limits. The macro must come from the report, not the output directory (which also contains copied real media and stale files after `replace`). No assertion is made about `r(fakepreload)` when the option is omitted or the command fails; the amendment only promises it with the option on successful runs.

**Tests:** `test_fakepreload_results.do`, `test_fakepreload_opt_in.do`, `test_fakepreload_forwarding.do`, `test_fakepreload_real_media.do`.

### E2. Display order and styling

**Question:** Does "before the warnings" include the simulator's own warning summary, and what styling or ordering relative to unsatisfied constraints is required?

**Assumption:** As for confirmed D2, it means before step 3's count and warning details; step 2 still shows the simulator's own messages first. The report line is shown intact once, allowing indentation/prefixes, and no line is fabricated when absent. No color is required for this new line, and no relative order between this line and the unsatisfied section is imposed: both must precede warnings. All names fit within the test session's 255-column log setting. An independent text-log checker verifies report-derived content and ordering; its build-time positive/negative checks cover omission, duplication, misplaced/missing counts, reordered/missing warnings and invented lines for an absent report entry.

**Tests:** `test_fakepreload_display.do`, `test_fakepreload_opt_in.do`, `test_fakepreload_template.do`, `test_fakepreload_template_failure.do`; `FakepreloadFixture.log` and its self-checks.

### E3. Unchanged behavior with the option enabled

**Question:** Does permission to invent missing preload bypass other validation, alter loading, or change simulator/import failure handling?

**Assumption:** No, under "Everything not mentioned here is unchanged." Both XML and XLSX calls receive one valueless `--fake-attachments` argument; other simulator options retain their documented argument boundaries. Subsequent calls without `fakepreload` do not inherit it. Dirty-memory and existing-output protections, missing FORM/config/do-file checks, simulator status mappings, native CSV import, template execution/suppression, cwd restoration and partial data after template failure retain their existing contracts. Successful report results remain authoritative even when command options or the import template suggest different N/seed values. These are Amendment 5 interaction tests, not a rewrite of the existing regression suite.

**Tests:** `test_fakepreload_forwarding.do`, `test_fakepreload_opt_in.do`, `test_fakepreload_preflight.do`, `test_fakepreload_simulator_failures.do`, `test_fakepreload_plain_import.do`, `test_fakepreload_template.do`, `test_fakepreload_template_failure.do`.

### E4. Real simulation and reuse

**Question:** Which invented values should command-level integration tests expect, and how much of spec 12 belongs here?

**Assumption:** Do not prescribe invented strings, distributions, or the internal generation algorithm. A minimal existing pulldata form needs `people.csv`; enabling the option must create that file under output `attachments/`, report it, and suppress its missing-file warning. Identical options and seed must produce identical files and data. The generated directory can be edited and supplied to `media()`, with or without `fakepreload`; an existing real file must supply its actual value and must not be reported as fictitious. Different seeds need not change every invented file, so no unsupported differing-seed assertion is added. Full fake-file generation rules remain spec 12's responsibility.

**Tests:** `test_fakepreload_real_media.do`.

### E5. Help semantics and independent test infrastructure

**Question:** How can automated tests establish free-form help completeness without imposing exact wording, and can the existing isolation harness be reused?

**Assumption:** The help checker tests the option name and broad English vocabulary for unavailable preload, invented values, inference from form usage, testing, output `attachments/`, reading/editing and reuse through `media()`. These are smoke checks: semantic review is still needed to establish the "only follow the form's own use" limitation and that the concepts are causally connected. Synonyms may need extending; no exact sentence or SMCL layout is required. The help artifact is read only by the test, never inspected to derive expectations. The existing child launcher may be reused unchanged, replacing only its disposable simulator jar with a new independent fixture. All new build outputs and extra logs are under `.codex-runs/`; the prescribed unchanged runner itself writes under `target/stata-tests/`. All eleven do-files and their fixture/helper sources are new; committed tests and helpers are preserved, and production code is neither read nor changed.

**Tests:** `test_fakepreload_help.do`, all new `test_fakepreload_*.do`, `fakepreload-helpers.do`, `build-fakepreload-fixtures.ps1`, `fixtures/FakepreloadFixture.java`, `fixtures/fakepreload_import.do`.

## Amendment 6: form problems shown last, in red

### F1. Meaning and lifetime of the two problem counts

**Question:** Does the new count describe fields, records, submissions, or warning lines? Is `r()` promised after an import do-file fails?

**Assumption:** `r(formerrors)` is the report header's field count, following spec 10 Amendment 3; it is independent of submission and warning counts. `r(unsatisfied)` remains the report's question count. Both are zero for absent sections, including after earlier nonzero runs. Report-derived results survive an import template changing `r()` and the observation count. No returned-result assertion is made after command failure: only the final message's report-derived counts are checked then. No artificial zero-count section or malformed report is generated, since the referenced report format only includes nonempty sections.

**Tests:** `test_form_problems_results.do`, `test_form_problems_absent.do`, `test_form_problems_template.do`, `test_form_problems_template_failure.do`.

### F2. Section rendering and unspecified ordering

**Question:** Must the two red sections and the fictitious-attachments line appear in report order relative to one another? Does "before the warnings" include simulator stdout?

**Assumption:** Each section's lines appear once, on separate lines, in their own report order and entirely in error style, following the confirmed Amendment 4 contract. No order between the two problem sections is imposed. They precede step 3's warning count and details; the simulator's own stdout is still shown first. Indentation is free. Identical submission lines for different fields are legitimate and counted with multiplicity. Tests include optional row numbers, omitted references, repeated lines, a truncated twenty-submission list, literal XPath braces, quotes, Unicode, and the adjacent fictitious-attachments and Files sections. They do not require warning color or a particular indentation.

**Tests:** `test_form_problems_display.do`, the full-log checks in `test_form_problems_final_plain.do`, `test_form_problems_absent.do`, `test_form_problems_template.do`, `test_form_problems_template_failure.do`; `FormProblemsFixture.checkLog`.

### F3. Final message wording, line wrapping, and error trailers

**Question:** What exact words or layout identify the final diagnostic? Is Stata's own `r(459);` error trailer part of the command's "last output"?

**Assumption:** There is no mandated sentence. The checker accepts a multiline red final message identifying form problems, naming both counts (including a zero count), explaining that form errors block an enumerator, and containing the actual absolute report path. It uses broad English wording and accepts slash/case differences for Windows paths; synonyms beyond the recognized vocabulary may require extending the smoke check. The test paths fit within the 255-column log setting. Stata's own error-code trailer may follow the message; unrelated output may not. No exact count of final-message physical lines is imposed. Simulator summaries naming only `run-report.txt` cannot substitute for the post-load message. For zero/zero counts, no form-problem final message is expected, even if warnings or fictitious attachments exist.

**Tests:** `test_form_problems_final_plain.do`, `test_form_problems_absent.do`, `test_form_problems_template.do`, `test_form_problems_template_failure.do`; `FormProblemsOracleChecks.java` covers valid logs and mutations for missing/wrong counts, color, path, content, late output and misplaced error trailers.

### F4. Observable timing and unchanged failure behavior

**Question:** How can tests establish that a message follows a quiet template, and does it also appear after a simulator failure that leaves an old report on disk?

**Assumption:** Templates execute as `run` does, may change the directory, data, and `r()`, and may operate a caller-created named log. Each new template enables a second log only at its end, after its import/data edits and directory change. The final diagnostic must occur in this tail log, including when the next template command raises error 459. The full log checks report sections and warnings. Both successful and failing templates preserve the existing directory/data/error contracts. The new final message concerns a completed simulation's load stage; a simulator failure still preserves memory and its existing error mapping and must not display stale report diagnostics. Plain-import failures and malformed reports remain unspecified and untested.

**Tests:** `test_form_problems_template.do`, `test_form_problems_template_failure.do`, `test_form_problems_simulator_failure.do`; `fixtures/form_problems_import.do`, `fixtures/form_problems_import_failure.do`.

### F5. Help and test infrastructure

**Question:** What depth of help prose is required by "documents ... the section and the final message", and may existing test isolation be reused without modifying it?

**Assumption:** Help smoke checks require `r(formerrors)`, the FORM ERRORS section, its enumerator-blocking meaning, and the final red message's timing and diagnostic/report content. They do not prescribe headings or sentences; semantic review may still be needed to establish connections between these concepts. Existing `launch.do`, `launch.ps1`, and `helpers.do` are reused unchanged, substituting only the launcher's disposable simulator jar through the confirmed `CTOSIM_JAR` mechanism. All Amendment 6 tests, helper/fixture sources and build script are new. Temporary fixture build outputs and additional logs use `.codex-runs/`; the prescribed unchanged runner itself uses `target/stata-tests/`. No production implementation was opened, searched, or modified, and no existing test was rewritten.

**Tests:** `test_form_problems_help.do`, all eight new `test_form_problems_*.do` files; `build-form-problems-fixtures.ps1`, `form-problems-helpers.do`, `fixtures/FormProblemsFixture.java`, `fixtures/FormProblemsOracleChecks.java`.

## Amendment 7: additional questions and assumptions

### G1. The meaning of a single word

**Question:** Does `id(name)` impose Stata variable-name restrictions, allow a quoted word, or trim outer whitespace? Are punctuation, duplicate options, Unicode whitespace, or names over 32 characters defined?

**Assumption:** The amendment requires one nonempty word, not a varlist or an existing Stata variable. Tests accept a one-character name, mixed case, underscores/digits, a 32-character name, and an accented Unicode name, preserving the name exactly as a separate `--id` argument. Quoting a single word is ordinary Stata string-option syntax and does not become part of the name. Empty parentheses, an empty quoted string, whitespace-only content, and two or more words separated by spaces, a tab, or a newline require exactly 198 before simulator invocation. The amendment gives no alternative syntax-error code for `id()`. No expectation is imposed on trimming outer whitespace around an otherwise valid word, punctuation, repeated `id()` options, Unicode whitespace classification, or an undocumented maximum length. If "word" is intended to mean a narrower ASCII identifier grammar, the Unicode expectation needs clarification.

**Tests:** `test_id_forwarding.do`, `test_id_empty.do`, `test_id_multiple_words.do`; helpers `a7_id_argument` and `a7_reject_id`.

### G2. Configuration fallback and limits on distinctness

**Question:** Does the option replace a configured id, and does the unconditional wording about distinct ids supersede spec 13's unavailable/exhausted-pool warnings?

**Assumption:** Follow the explicitly referenced contracts: spec 10 Amendment 4 makes the option replace configuration `id`; without it the original configuration applies. No CLI override is invented on omission or retained from an earlier call. Spec 13 qualifies uniqueness: tests asserting distinct ids supply enough possible values; an unknown question and an exhausted finite pool produce warnings and still load data. Optional id questions are populated even when their missing rate is 1, per spec 13's clarification. The other optional question stays blank, making override versus fallback observable without probabilistic duplicate assumptions. No specific randomized permutation or generated string format is required.

**Tests:** `test_id_omission.do`, `test_id_real_config.do`, `test_id_real_xlsx.do`, `test_id_real_warnings.do`, `test_id_real_determinism.do`.

### G3. Scope of fieldwork-plan integration checks

**Question:** Which plan guarantees belong in the Stata tests, and how can one village a day be observed when village centres are not exported?

**Assumption:** Command integration tests inspect exported start/end, username and GPS fields using spec 13's public consequences, without checking internal scheduling or random-number algorithms. Fixed-seed visits must not overlap (including across days), must start between 08:00 and 17:00 for the fixture, and must be separated by at least ten minutes. Pairwise GPS distances on the same enumerator/day may be up to 3,060 metres: two 1.5 km household offsets plus two 30 m answer offsets; a 0.1 metre allowance covers exported coordinate precision. The test requires multiple visits on at least one enumerator/day so this is not vacuous. This follows the current spec 13, including its default daily quota amendment, without hard-coding a quota value. It does not require interviews to end within working hours. The overflow case requests 60 visits per enumerator in one planned day, which cannot fit even on minimum travel time alone, and requires data for all submissions and the plan warning to reach Results. Times are parsed from the spec 08 export format. Same-seed outputs are compared in full, including after `replace`; no single-value different-seed inequality is assumed.

The schedule test deliberately omits id from both the command and configuration, so it also checks that planning is unconditional.

**Tests:** `test_id_real_schedule.do`, `test_id_real_overflow.do`, `test_id_real_determinism.do`; `fixtures/id_plan.xml`, `.fields.json`, `.json`, and `id_plan_schedule.json`.

### G4. Unchanged command behavior with id enabled

**Question:** Does the new option relax checks or change importing, results, failure codes, or interaction with `fakepreload`?

**Assumption:** No, under "Everything not mentioned here is unchanged." New interaction tests cover XML/XLSX argument forwarding with all valued simulator options; dirty memory and output protections; missing files; status 2 versus other simulator failures; successful/failing import templates; report-derived results; and simultaneous `id()`/`fakepreload`. Invalid id cases use valid files, clean output paths and `clear`, so they do not assume precedence among unrelated errors. The successful simulator double deliberately reports a different N/seed from requested options, and does not pretend to allocate ids; real-simulator tests establish the data behavior.

**Tests:** `test_id_forwarding.do`, `test_id_preflight.do`, `test_id_failures.do`, `test_id_template.do`, `test_id_fakepreload.do`.

### G5. Help prose and independent infrastructure

**Question:** How should help completeness be tested without prescribing exact English sentences, and can the committed isolation harness be reused?

**Assumption:** New help smoke checks strip SMCL and look for the option, its survey-id/question meaning, distinct ids, enumerator interviews without overlap, starts within working hours, one village a day, and extension beyond `fieldworkDays` when interviews do not fit, with a warning. Broad English alternatives are accepted, but semantic review remains necessary and equivalent vocabulary may require extending the checker. No exact heading or sentence is prescribed. Positive and per-clause omission tests exercise the oracle independently. The committed launcher/helpers are reused unchanged. A small new Java adapter supports the valueless fake-attachments flag while delegating ordinary report production to the existing test double and recording the original arguments. Build outputs and additional logs live under `.codex-runs/`; the required unchanged runner writes its own logs under `target/stata-tests/`. No production implementation or help text was read to derive expectations; the help artifact is read only by the automated checks. Existing tests and fixtures remain untouched.

**Tests:** `test_id_help_option.do`, `test_id_help_plan.do`, `id-help-check.do`, `fixtures/IdTestSupport.java`, `build-id-fixtures.ps1`; all new `test_id_*.do` files.

## Amendment 8: injected fieldwork problems

### H1. Enabled injection with no affected submissions

**Question:** Does "when problems are injected" mean that injection is enabled, or that at least one target actually received a problem?

**Assumption:** It means enabled, including configuration-only activation and an all-zero rates object. Spec 10 Amendment 5 writes the key and `Problems:` line for an enabled run, and spec 04 Amendment 6 explicitly treats all-zero rates as present. Such a run returns scalar `r(problems)=0`, an absolute `r(answerkey)`, and displays zero and the key path. This differs from a disabled run, for which neither result is set. Tests cover a fresh disabled run and an enabled-to-disabled transition in the same session, including a stale answer key left in a reused output directory. No requirement is imposed on deleting stale files; the current report determines whether to return/announce the key.

**Tests:** `test_injected_problems_results.do`, `test_injected_problems_absent.do`, `test_injected_problems_real_zero.do`.

### H2. Count, paths, and report authority

**Question:** Is the reported count submissions or key rows, and must the displayed path be absolute as the returned path must be?

**Assumption:** The count is distinct affected submissions, exactly as the report's `Problems:` line specifies, not observations currently in memory, requested n(), or answer-key records. The fixture supplies two records per target and different requested/report N and seed values. The returned key path must be absolute and resolve to output/answer-key.csv, including default output paths, spaces and Unicode. The display requirement does not explicitly require an absolute path, so the display checker accepts the filename (a valid path relative to the output directory), relative paths or absolute paths. No behavior is invented for malformed report lines, missing keys, duplicate lines, or an undocumented size limit.

**Tests:** `test_injected_problems_results.do`, `test_injected_problems_forwarding.do`, `test_injected_problems_template.do`, `test_injected_problems_real_config.do`, `test_injected_problems_real_defaults_determinism.do`.

### H3. Message timing and unchanged failure/loading behavior

**Question:** Does "after the warnings" mean after step 3's details, and is the summary promised when a later import do-file fails? Are returned results promised after failure?

**Assumption:** Following earlier amendments' confirmed distinction, the command's new summary follows step 3's warning count and all warning lines, irrespective of the simulator's own stdout summary. With zero warnings it follows the zero count. Wording, color and wrapping are free; the smoke checker recognizes problem/injection vocabulary, a standalone count, and the key filename, allowing a short multiline message. No order relative to later form-problem final diagnostics is added. The summary is treated as the new post-warning reporting step, before loading, so it is also shown when the import template subsequently fails. No r() values are required after an error. Existing protections, simulator error mapping, memory preservation on simulation failure, import suppression, caller-directory restoration and partial data after template failure still apply with `problems`. A failed simulation must not announce a stale key/report. Native import is compared for names, types, values, row order and observation count, so an automatic key merge or replacement cannot pass.

**Tests:** `test_injected_problems_display.do`, `test_injected_problems_config.do`, `test_injected_problems_plain_import.do`, `test_injected_problems_template.do`, `test_injected_problems_template_failure.do`, `test_injected_problems_preflight.do`, `test_injected_problems_simulator_failures.do`.

### H4. Command integration versus problem-generation tests

**Question:** How much of spec 14 should the Stata tests repeat, and what happens to configured rates when `problems` is also supplied?

**Assumption:** This run tests Amendment 8's public command boundary rather than reimplementing spec 14's statistical/scheduling algorithms. The new valueless `--problems` must be forwarded exactly once for XML and XLSX together with other options, omitted on ordinary/configuration-only calls, and not retained from an earlier invocation. Real runs verify configuration-only activation; the flag uses configured rates rather than replacing them with defaults (spec 10 Amendment 5); absent configured rates use defaults; all-zero rates are honored; the report count matches distinct KEYs; and key rows match actual submission KEYs. A fixed-seed short-duration-only case has exactly five targets out of twenty and avoids scheduling fallback assumptions. Same-seed files and data are compared across directories and on replace. No different-seed inequality for an individual random value is prescribed. The existing small plan form is reused read-only.

**Tests:** `test_injected_problems_forwarding.do`, `test_injected_problems_absent.do`, `test_injected_problems_config.do`, `test_injected_problems_real_config.do`, `test_injected_problems_real_zero.do`, `test_injected_problems_real_defaults_determinism.do`.

### H5. Help completeness and independent infrastructure

**Question:** How can free-form documentation be checked without requiring specific prose or imposing a unique merge direction?

**Assumption:** Help smoke checks recognize the option and intentional injection, its stored results, all seven problems using broad alternatives, all ten answer-key column names, a CSV-loading example and a `merge` on KEY. They accept 1:1, 1:m or m:1 because the example may select one record per target or load either data/key as master; they do not execute an example or prescribe its temporary-file names. These lexical checks cannot replace semantic review; synonyms may require extending them. The help artifact is read only by automated checks and was not inspected to derive expectations. Java log/help oracles have independent positive and negative self-checks. Existing launchers, helpers and tests are reused without edits; only the disposable child simulator jar is replaced via the approved CTOSIM_JAR boundary. New support builds and probes live under `.codex-runs/`; the prescribed unchanged runner itself writes under `target/stata-tests/`. No production implementation was opened or changed.

**Tests:** `test_injected_problems_help_option.do`, `test_injected_problems_help_families.do`, `test_injected_problems_help_key.do`; `fixtures/InjectedProblemsFixture.java`, `build-injected-problems-fixtures.ps1`, and all sixteen new `test_injected_problems_*.do` files.

## Amendment 9: faulty enumerators and outliers in the help

### I1. Free-form help prose

**Question:** How can tests check the new documentation without prescribing sentences, headings, or SMCL markup?

**Assumption:** As with the earlier help amendments, use English lexical smoke checks with alternative vocabulary and nearby related concepts. Strip SMCL formatting, preserve visible nested text, ignore SMCL comments, normalize line wrapping and curly apostrophes, and check the discoverable `ctosim.sthlp` only through the automated oracle. No production help or command implementation was read to choose expectations. These checks cannot establish all prose semantics; equivalent vocabulary outside the accepted alternatives may require extending the checker. Positive wording variants and clause-by-clause omissions exercise the oracle independently, along with empty/comment-only help and selected incorrect descriptions. The tests do not require a particular help section, example, capitalization of prose, or exact explanation sentence.

**Tests:** All four new `test_faulty_enumerators_help_*.do` files, `faulty-enumerators-help-check.do`, and `fixtures/FaultyEnumeratorsHelpChecks.java`.

### I2. How much of spec 14 Amendment 1 belongs in this amendment's help tests?

**Question:** Does "documents the problems" require the full fault-selection formula, probabilities, warnings, and algorithmic details from spec 14 in the Stata help?

**Assumption:** Test the topics expressly listed in spec 11 Amendment 9: enumerators going too fast, answering No to filter questions to skip modules, declaring fewer repeat instances (including equivalent roster wording), abusing don't-know codes, one enumerator per fault when enough are available, at least half staying clean, increasing the enumerator count to obtain one per fault, and unusual numeric outliers accepted by constraints. Do not require the exact `min(|F|, floor(E/2))` formula, an example with six enumerators, probabilities, numerical outlier fences, additional warnings, or new command behavior. The allocation check accepts either a clean-half guarantee or the equivalent at-most-half-faulty statement; no simulation/statistical assertions are added because this amendment explicitly leaves the command unchanged.

**Tests:** `test_faulty_enumerators_help_behaviors.do`, `test_faulty_enumerators_help_allocation.do`, `test_faulty_enumerators_help_outliers.do`.

### I3. Configuration documentation format and test infrastructure

**Question:** Must the help add a runnable JSON example for `outliers` and `faults`, or a prescribed table or nesting notation?

**Assumption:** Amendment 9 requires the two exact key spellings in help that discusses configuration; it does not prescribe an additional JSON example, table, defaults, or full key paths. Tests require the visible words `outliers` and `faults` plus configuration/JSON/settings context and nearby descriptions of their roles: an outlier rate and a selection/list of enumerator faults, as specified by the expressly referenced spec 14 Amendment 1. This avoids treating unexplained names alone as documentation. The other areas check the associated concepts. The new source-only Java oracle follows the existing help-test `javacall` pattern and is compiled for Java 8 by a new `build-*.ps1` script discovered by the unchanged runner. Build products and diagnostics are under `.codex-runs/stata-support/`; the prescribed runner itself writes logs under `target/stata-tests/`. Any `findfile` or oracle error propagates from the do-file. No existing tests, helpers, fixtures, production code, or build configuration are rewritten.

**Tests:** `test_faulty_enumerators_help_configuration.do`, `build-faulty-enumerators-help-fixtures.ps1`, and the common new help checker.

## Amendment 10: consent and fake refusals in the help

### J1. Free-form documentation and lexical coverage

**Question:** How should tests check the amendment's prose without prescribing wording, headings, or SMCL layout?

**Assumption:** As in previous help amendments, use lexical smoke checks of visible English prose with alternative wording and nearby related concepts. The checker strips SMCL comments and directives, preserves nested visible text, and normalizes whitespace and typographic punctuation. Configuration/fault/check identifiers retain their documented case; prose is case-insensitive. No heading, exact sentence, JSON example, or particular markup is required. These checks do not prove prose semantics: equivalent wording or unusually separated explanations may require adapting the checker. Independent synthetic positives, clause omissions, empty/comment-only documents, and incorrect descriptions validate the oracle without reading production help to derive expectations.

**Tests:** All seven new `test_consent_help_*.do` files; `fixtures/ConsentHelpChecks.java`.

### J2. Depth of the referenced configuration and injection specifications

**Question:** Does referencing spec 04 Amendment 8 and spec 14 Amendment 2 require documenting every nested key, validation rule, formula, probability, warning, and injection algorithm in the Stata help?

**Assumption:** Require the topics expressly enumerated in spec 11 Amendment 10: the exact `consent` configuration key, user-named consent questions, the consent rate with a 90 percent (or 0.9) default, per-interview consent simulation only with named questions, the exact `fakeRefusal` fault name and refusals to avoid interviews, approximately twice the other enumerators' refusals, detection through `ipacheckenumdb`'s consent rate, shortening add-another rosters, and outliers accepted by constraints even when those depend on other answers. No new JSON example, `fields`/`rate`/`yes`/`no` table, probability formula, 80 percent example, roster probability, answer-key format, or placement algorithm is required. The doubling is documented as approximate/on average, rather than an exact finite-sample guarantee. The command is expressly unchanged, so no runtime, statistical, or configuration-validation tests are added in this run.

**Tests:** `test_consent_help_configuration.do`, `test_consent_help_rate.do`, `test_consent_help_activation.do`, `test_consent_help_fake_refusals.do`, `test_consent_help_detection.do`, `test_consent_help_rosters.do`, `test_consent_help_outliers.do`.

### J3. Test infrastructure and failure propagation

**Question:** Can the existing help-test infrastructure pattern be used without rewriting any committed tests or helpers?

**Assumption:** Add a separate Java 8-compatible help oracle, a new build script discovered by the existing runner, and a new Stata helper. Each test finds `ctosim.sthlp` on the ado-path, calls the oracle via `javacall`, and rethrows its nonzero result after showing a diagnostic. Missing help or Java failures also stop the do-file. The source-only fixture is under `src/test/stata/fixtures`; generated classes, jar, and diagnostics use `.codex-runs/stata-support/`. The prescribed unchanged runner writes its own logs under `target/stata-tests/`. Production code and help were not opened or searched to derive expectations. Existing tests, helpers, fixtures and build configuration remain unchanged.

**Tests:** `consent-help-check.do`, `build-consent-help-fixtures.ps1`, `fixtures/ConsentHelpChecks.java`, and all seven new test do-files.

**Validation (2026-10-25):** Ran `powershell -ExecutionPolicy Bypass -File scripts/stata-tests.ps1`: Stata started successfully; 109 tests ran, with 18 failures (6 new Amendment 10 help checks and 12 existing tests). The new configuration check passed. The six new failures are content assertions for per-interview consent, the consent rate, fake-refusal naming/meaning, its connection to `ipacheckenumdb`, add-another rosters, and dependent constraints; they are not compilation or launch failures. The Java oracle compiles for Java 8 and passes its synthetic wording/SMCL checks, 17 clause omissions, and semantic counterexamples. After broadening accepted activation wording, the final code was rebuilt and all seven new do-files were rechecked in fresh Stata working directories under `.codex-runs/stata-consent-recheck-20261025-095248/`, with the same 1 pass / 6 failures. Existing tests were not changed.
## Amendment 11: forms left open in the help

### K1. Free-form prose and the help oracle

**Question:** How should tests establish the amendment's documentation requirements without prescribing sentences, headings, or SMCL layout?

**Assumption:** Follow the earlier help-test infrastructure and use lexical smoke checks of visible English text. Strip SMCL comments/directives, retain nested visible text, normalize wrapping and typographic punctuation, and accept alternative vocabulary within a 240-character proximity window. Prose matching is case-insensitive; the identifiers `leftOpen`, `duration`, `starttime`, and `endtime` retain their documented spelling. The proximity window is a test heuristic, not a specification limit. Equivalent prose outside the vocabulary or with more separated explanations may need an oracle adjustment. These tests cannot prove arbitrary prose semantics or reliably detect negations/contradictions; semantic review remains necessary. Synthetic positive variants, independent clause omissions, empty/comment-only help, and selected incorrect descriptions check the oracle without using production help to derive expectations.

**Tests:** All seven new `test_left_open_help_*.do` files; `fixtures/LeftOpenHelpChecks.java`.

### K2. Documentation depth and the comparison check

**Question:** Does the reference to spec 14 Amendment 3 and spec 07 Amendment 12 require documenting every scheduling rule, a particular check command, or an executable example?

**Assumption:** Require the topics explicitly listed in Amendment 11: the `leftOpen` problem and configuration key; interruption, another interview in between, and finishing the original; next-morning completion both for late interruptions and when no interview follows; screen-only `duration`; the elapsed interval between `starttime` (first opening) and `endtime` (final completion); and a check comparing that interval with duration. The endpoint meanings and exclusion of pauses follow the expressly referenced specifications. Defining duration as screen time suffices without requiring the word "only" or a separate pause-exclusion sentence. No default rate, JSON example, exact nested configuration path, pause fraction, travel-time range, answer-key columns, command-name requirement, numerical detection threshold, or executable checking code is imposed. In particular, the referenced problem table calls the check `custom`, so the test accepts a prose comparison instead of inventing an `ipacheck` command. Each next-morning branch has its own test so one cannot substitute for the other. The command is unchanged; no simulator behavior or statistical tests are added.

**Tests:** `test_left_open_help_problem.do`, `test_left_open_help_configuration.do`, `test_left_open_help_late_day.do`, `test_left_open_help_no_following.do`, `test_left_open_help_duration.do`, `test_left_open_help_interval.do`, `test_left_open_help_detection.do`.

### K3. Infrastructure and failure propagation

**Question:** Can new tests reuse the established Java help-oracle pattern while keeping every committed test unchanged?

**Assumption:** Add an independent Java 8-compatible oracle and a new `build-*.ps1` script discovered by the unchanged runner. Each standalone do-file finds the public `ctosim.sthlp` artifact and calls the new oracle through a shared new helper. `findfile`, Java errors, and nonzero oracle results propagate as Stata errors; content failures print a short requirement diagnostic. The source fixture lives under `src/test/stata/fixtures`; build products and diagnostics live under `.codex-runs/stata-support/`. The required unmodified runner also creates its normal working directories/logs under `target/stata-tests/`. Existing tests, helpers, fixtures, production code, build configuration, and specifications remain unchanged; this questions file is the only existing file edited.

**Tests:** `left-open-help-check.do`, `build-left-open-help-fixtures.ps1`, `fixtures/LeftOpenHelpChecks.java`, and the seven new do-files.

## Amendment 12: villages in the help

### L1. Free-form prose and lexical assertions

**Question:** How can automated tests check the documentation without requiring particular sentences, headings, or SMCL formatting?

**Assumption:** Follow the established help-test pattern: check visible English prose with alternative vocabulary, strip SMCL comments/directives, preserve nested visible text, and normalize line wrapping and typographic punctuation. The exact identifiers `villages` and `travel` are checked where they are documented as a configuration key and problem name; prose matching is case-insensitive. Related concepts must occur within a 300-character window, a test heuristic rather than a specification limit. Equivalent wording outside the vocabulary or more widely separated explanations may need an oracle adjustment. Lexical checks cannot prove arbitrary prose semantics or reliably detect every negation or contradiction; semantic review remains necessary. Synthetic positive variants, clause omissions, empty/comment-only help, and selected incorrect descriptions check the oracle independently. Production help was not read or searched to derive expectations.

**Tests:** All seven new `test_villages_help_*.do` files; `fixtures/VillagesHelpChecks.java`.

### L2. Depth of the referenced amendments and the travel check

**Question:** Does Amendment 12 require the help to repeat every algorithm, validation rule, threshold, and warning from specs 04, 13, and 14, or prescribe a named checking command?

**Assumption:** Require the topics explicitly listed in spec 11 Amendment 12: each enumerator declares one village per day; household exhaustion triggers moving to the nearest village with free households; `villages` configures user-named latitude and longitude columns of a preloaded village list; interviews use the villages' coordinates; `travel` can be seen without GPS, through a declared village too far from the previous interview's village for the available time; and detection compares village-coordinate distance with the time between successive interviews of an enumerator. Accept a prose check, with no invented command name or executable example. Interview locations at or near the village coordinates both satisfy the help requirement, consistent with the referenced spec 13's 1.5 km vicinity. Do not demand exact equality of GPS and village coordinates, a JSON example, defaults, full nested-key paths, coordinate ranges, tie-breaking, travel speeds, warning rules, answer-key rows, or injection formulas. The command is unchanged, so no simulation, statistical, or new option tests are added.

**Tests:** `test_villages_help_daily_village.do`, `test_villages_help_relocation.do`, `test_villages_help_configuration.do`, `test_villages_help_coordinates.do`, `test_villages_help_travel.do`, `test_villages_help_no_gps.do`, and `test_villages_help_detection.do`.

### L3. Existing tests and standalone failure propagation

**Question:** How can new checks run independently while keeping every committed test and helper unchanged?

**Assumption:** Add a separate Java 8-compatible help oracle, a new `build-*.ps1` script discovered by the unchanged runner, and a new Stata helper. Each standalone test finds the public `ctosim.sthlp` artifact on the ado-path, then calls the oracle through `javacall`; missing help, Java failures, and content assertion failures stop the do-file with an error. Content failures print a requirement diagnostic. Source fixtures are under `src/test/stata/fixtures`; all new generated classes, jar, and diagnostics are under `.codex-runs/stata-support/`. The prescribed unmodified runner writes its usual logs under `target/stata-tests/`. No production code, existing tests/helpers/fixtures, specifications, or build configuration are changed; this questions file is the only existing file edited.

**Tests:** `villages-help-check.do`, `build-villages-help-fixtures.ps1`, `fixtures/VillagesHelpChecks.java`, and the seven new test do-files.

**Independent validation (2026-10-31):** The Java fixture compiled for Java 8 and passed its seven-area self-check: 33 independent clause omissions, alternative wording, nested SMCL, wrapped lines, typographic punctuation, empty/comment-only help, and selected incorrect descriptions. A separate Stata batch probe ran all seven delivered do-files against complete synthetic help (all ran to the end), then against incomplete synthetic help (all seven propagated nonzero errors). Probe files and its success marker are in `.codex-runs/villages-help-probe/probe.log`. These checks validate the test infrastructure independently of the production help; they do not claim that production satisfies the new amendment.

## Amendment 13: the help on user-named don't-know codes

### M1. Free-form help prose

**Question:** How can tests check the documentation without prescribing sentences, headings, or SMCL formatting?

**Assumption:** Follow the established help-test pattern: lexical smoke checks of visible English prose, with alternative wording, comment/directive stripping, nested visible text, whitespace normalization, and typographic punctuation normalization. The exact identifiers `dontKnowCodes` and `dontKnow` retain their documented case; prose is case-insensitive. Related concepts must occur within a 300-character window, a heuristic rather than a specification limit. Equivalent wording outside the accepted vocabulary or unusually separated explanations may require adjusting the oracle. These checks cannot prove arbitrary prose semantics or detect all contradictions; semantic review remains necessary. Synthetic positive variants, independent clause omissions, comment-only/empty help, and selected incorrect descriptions validate the checker without reading production help to derive expectations.

**Tests:** All six new `test_dont_know_codes_help_*.do` files; `fixtures/DontKnowCodesHelpChecks.java`.

The fault-source check additionally looks for an active or passive use/draw/select phrase within one sentence, with up to 100 characters between its parts. This keeps a nearby statement that the *team* uses codes from substituting for documentation that the *fault* uses them. This is another lexical heuristic, not a required prose format; a different but equivalent grammatical construction may need an oracle adjustment.

### M2. Required documentation depth and conditional injection

**Question:** Does the reference to spec 04 Amendment 11 and spec 14 Amendment 5 require every validation, code-selection, warning, and enumerator-allocation detail in the help?

**Assumption:** Require only the topics expressly listed in spec 11 Amendment 13: the exact configuration key `dontKnowCodes`; values for both don't-know and refused answers; users naming their team's values; the exact fault `dontKnow` using those configured codes; and injection only when codes are named. A necessary-condition statement (only when/if, requires) or its equivalent absent-codes statement (without codes, no fault) suffices; do not require both. Merely saying injection happens "when" codes are supplied does not establish "only when". Do not require a JSON example, array syntax, numeric examples, `specialValues` independence, validation rules, fallback algorithms, warning wording, or enumerator-allocation details. The command is unchanged, so no new simulation, statistical, or command-option tests are added.

**Tests:** `test_dont_know_codes_help_configuration.do`, `test_dont_know_codes_help_unknown_answers.do`, `test_dont_know_codes_help_refused_answers.do`, `test_dont_know_codes_help_user_values.do`, `test_dont_know_codes_help_fault_source.do`, and `test_dont_know_codes_help_activation.do`.

### M3. Standalone tests and unchanged existing infrastructure

**Question:** How can the new tests propagate failures while leaving all committed tests and helpers intact?

**Assumption:** Add a separate Java 8-compatible oracle, a new build script discovered by the unchanged runner, and a new Stata helper. Each standalone test finds the public `ctosim.sthlp` artifact on the ado-path and invokes the oracle using `javacall`. Missing help, Java failures, and content assertion failures propagate as Stata errors; the latter display a requirement diagnostic. Source fixtures live under `src/test/stata/fixtures`; new generated classes, jar, logs, and probes use `.codex-runs/`. The prescribed unchanged runner writes its usual working directories/logs under `target/stata-tests/`. No production code, committed tests/helpers/fixtures, specifications, or build configuration are changed; this questions file is the only existing file edited.

**Tests:** `dont-know-codes-help-check.do`, `build-dont-know-codes-help-fixtures.ps1`, `fixtures/DontKnowCodesHelpChecks.java`, and all six new do-files.

**Independent validation (2026-10-31):** The Java fixture compiles for Java 8 and passes its six-area self-check: 19 independent clause omissions, alternative wording, active/passive code-source descriptions, nested SMCL, wrapped lines, typographic punctuation, empty/comment-only help, and selected incorrect descriptions. A separate Stata batch probe ran all six delivered do-files against complete synthetic help (all reached the end), then against incomplete synthetic help (all six propagated nonzero errors). The probe and its completion marker are under `.codex-runs/dont-know-codes-help-probe/`. These checks validate the test infrastructure independently of whether production help satisfies Amendment 13.

**Required suite validation (2026-10-31):** Ran `powershell -ExecutionPolicy Bypass -File scripts/stata-tests.ps1` to completion: 129 tests, 111 passed, 18 failed (exit 1). Stata started successfully. All six new Amendment 13 tests failed with help-content assertions: the exact `dontKnowCodes` configuration key, its unknown/refused answer meanings and user-supplied values, its use by `dontKnow`, and the named-codes prerequisite for injection. These are expected missing-documentation failures, not compilation or launch failures. The other 12 failures are in existing tests; they were left unchanged. The full runner output is `.codex-runs/stata-amendment13-run.log`, with per-test logs under the runner's normal `target/stata-tests/` directory. `git diff --check` passed; no commits were made.

## Amendment 14: separate refused-answer codes and faults

### N1. Free-form prose and the superseded definition

**Question:** How can automated tests check this documentation without prescribing exact sentences, SMCL layout, or an explicit word "only"?

**Assumption:** Follow the established help-test infrastructure with lexical checks of visible English prose. Normalize whitespace and typographic punctuation, retain nested visible SMCL, and discard comments (including nested markup inside comments). Require the documented identifier spelling for configuration and fault names. Related concepts generally occur within 300 characters; fault-to-code relationships use a sentence-local phrase, and fault-to-rate relationships use up to 180 characters without crossing a sentence boundary or the other fault's name. These are oracle heuristics, not specification limits. Synonymous prose outside the vocabulary, widely separated explanations, or more complex grammar may require adjusting the checker; lexical checks cannot prove arbitrary prose semantics.

Separate definitions identifying `dontKnowCodes` as the team's don't-know codes and `refuseCodes` as refused-answer codes suffice without a literal "only". Also reject positive combined-code definitions, including stale prose elsewhere in otherwise updated help. Accept explicit exclusions (for example, "not refused answers" and "no longer holds refused codes") and either order of the two separate definitions. This negative check recognizes ordinary forward definitions and passive included/stored/listed-in definitions, rather than claiming universal natural-language contradiction detection. Synthetic complete descriptions, independent clause omissions, comment-only/empty help, wrong code sources, swapped rates, obsolete combined definitions, and negation/wording variants validate the oracle independently of production help.

**Tests:** All nine `test_refused_answers_help_*.do` files and `fixtures/RefusedAnswersHelpChecks.java`.

### N2. Required documentation depth and refusal semantics

**Question:** Does Amendment 14 require all implementation, validation, allocation, or sampling details of the referenced spec 04 Amendment 12 and spec 14 Amendment 6? Must the help provide an executable checking example?

**Assumption:** Require only the topics expressly listed in spec 11 Amendment 14: the team's don't-know codes belong to `dontKnowCodes` only; `refuseCodes` is a configuration key holding the team's user-named refused-to-answer values; the `refuse` fault makes the enumerator answer with those codes; injection requires named codes; `ipacheckenumdb` detects `refuse` by refusal rate and `dontKnow` by don't-know rate. A necessary-condition statement or equivalent absent-codes statement suffices; merely saying "when codes are named" does not establish "only when". A prose statement or a meaningful fault/rate mapping suffices for detection, with no prescribed command invocation. The refusal-to-answer rate must not be replaced by the consent rate of `fakeRefusal`. Do not require JSON examples, array syntax, validation errors, numeric codes, warning text, allocation algorithms, or injection probabilities. The command is unchanged; no simulator, command-option, or statistical tests are added.

**Tests:** `test_refused_answers_help_dont_know_scope.do`, `test_refused_answers_help_no_combined_codes.do`, `test_refused_answers_help_configuration.do`, `test_refused_answers_help_refused_answers.do`, `test_refused_answers_help_user_values.do`, `test_refused_answers_help_fault_source.do`, `test_refused_answers_help_activation.do`, `test_refused_answers_help_refusal_detection.do`, and `test_refused_answers_help_dont_know_detection.do`.

### N3. Existing tests and standalone error propagation

**Question:** How should the Amendment 13 refused-code test be handled, and how can new checks run without rewriting existing infrastructure?

**Assumption:** Keep every committed test and helper unchanged, as explicitly requested. Amendment 14 supersedes M2's earlier requirement that `dontKnowCodes` hold refused codes; the old `test_dont_know_codes_help_refused_answers.do` remains historical and is not an oracle for the new requirement. Add separate standalone Stata wrappers, a Java 8-compatible help checker, and a build script discovered by the unchanged runner. Each do-file finds the public `ctosim.sthlp` artifact on the ado-path and invokes the checker through `javacall`. Missing help, Java errors, and content failures stop execution; content failures display the unmet requirement. Tests read the help as the public artifact under test, never command implementation. All new fixture source is under `src/test/stata/fixtures`; generated jars/classes, diagnostics, probes, and captured output are under `.codex-runs/`. The required unchanged runner writes its usual working directories/logs under `target/stata-tests/`. This questions file is the only existing tracked file edited. No production, specs, existing tests, or build configuration are modified; no commit is made.

**Tests:** `refused-answers-help-check.do`, `build-refused-answers-help-fixtures.ps1`, `fixtures/RefusedAnswersHelpChecks.java`, and the nine new test do-files.

**Independent validation (2026-11-01):** The final Java fixture compiles with `--release 8` and passes nine-area self-checks, including 30 independent clause omissions, alternate and passive wording, nested SMCL, wrapped lines, typographic punctuation, empty/comment-only help, wrong code sources, insufficient activation conditions, wrong faults, consent-rate confusion, swapped rate mappings, and stale combined-code claims appended to otherwise valid help. A Stata batch probe ran all nine delivered do-files against complete synthetic help (all reached the end) and then invalid help (all nine propagated nonzero errors). Probe code, output, and the completion marker are under `.codex-runs/refused-answers-help-probe/`. These checks validate the test infrastructure independently of the production help. An intermediate checker revision failed its own counterexample self-check before suite tests began; it was corrected and the prescribed full runner restarted.

**Required suite validation (2026-11-01):** Ran `powershell -ExecutionPolicy Bypass -File scripts/stata-tests.ps1` to completion: **138 tests, 111 passed, 27 failed** (exit 1). Stata started successfully. All nine new Amendment 14 tests reached help-content assertions and failed: the current help lacks the required `refuseCodes`/`refuse` documentation, `dontKnowCodes` definitions, or the `dontKnow` rate mapping. In particular, the no-combined-codes check currently fails because `dontKnowCodes` itself is absent, rather than establishing that an obsolete combined definition is present. These are expected missing-documentation failures, not Java compilation, fixture-launch, or Stata syntax failures. The other 18 failures belong to existing tests, which were kept unchanged. Full output: `.codex-runs/stata-amendment14-run.log`; per-test logs: `target/stata-tests/test_refused_answers_help_*/runner.log`. `git diff --check` passed. Only new test/support/fixture files and this questions file were written; no commit was made.

## Amendment 15: codes in text questions and ipacheckenumdb

### O1. Free-form help and lexical relationships

**Question:** How can automated tests establish these prose requirements without fixing wording, headings, line wrapping, or SMCL layout?

**Assumption:** Follow the established help-test infrastructure: check visible English text, discard nested SMCL comments, preserve visible nested markup, and normalize whitespace and typographic punctuation. Require the documented identifier spelling (`dontKnow`, `refuse`, `ipacheckenumdb`, and the lower-case `dontknow()` option). Accept text/string questions, fields, variables, answers, or responses, and several verbs for writing the team's configured codes. Each fault's relationship to text questions must appear in a sentence containing the fault, the writing action, and the team's/configured codes; a joint sentence about both faults suffices. Other relationships generally use 300-character proximity, with the two representations connected by `and`, `as well as`, or `plus`. These are lexical heuristics, not specification limits. Equivalent descriptions spread over sentences, different vocabulary, or more complex SMCL may need an oracle adjustment. Lexical checks cannot prove arbitrary natural-language semantics or catch every contradiction. Independent synthetic examples, clause omissions, explicit text exclusions, and incorrect descriptions validate the checker without consulting production help for expectations.

**Tests:** All six new `test_text_codes_help_*.do` files and `fixtures/TextCodesHelpChecks.java`.

### O2. Example values and required documentation depth

**Question:** Is `dontknow(-999, "-999")` mandatory verbatim, and does the reference to spec 14 Amendment 7 require runtime simulation tests or tests of ipacheckenumdb itself?

**Assumption:** Require only Amendment 15's listed help topics: both faults also write the team's codes in text questions; ipacheckenumdb should receive codes in both numeric and string form; a `dontknow()` example illustrates the same code in both forms; numeric-only codes stop the check with type mismatch once the data contain a text variable. Treat -999 as illustrative, accepting another signed or unsigned integer (including zero), quoted identically in the second argument, with arbitrary whitespace or visible SMCL styling. Do not require a complete ipacheckenumdb invocation, a separate refusal-option example, error number 109, JSON examples, new command options, simulation probabilities, or implementation details from the referenced spec. No third-party checking package is invoked or installed. The command is expressly unchanged, so these additions test documentation only. The number-alone failure and text-variable trigger are separate areas so omission of either condition is reported independently.

**Tests:** `test_text_codes_help_dont_know.do`, `test_text_codes_help_refuse.do`, `test_text_codes_help_representations.do`, `test_text_codes_help_example.do`, `test_text_codes_help_number_alone.do`, and `test_text_codes_help_text_trigger.do`.

### O3. Independent do-files and preservation of existing tests

**Question:** How can each new test run independently and propagate failure without editing committed tests or helpers?

**Assumption:** Add a separate Java 8-compatible help checker, a new build script discovered by the unchanged runner, and a new Stata helper. Each new do-file locates the public `ctosim.sthlp` artifact on the ado-path and calls the checker via `javacall`. Missing help, Java errors, and failed assertions stop the do-file; content failures display the unmet requirement. Production implementation is never opened, searched, or changed. All source fixtures are under `src/test/stata/fixtures`; new generated jars, classes, logs, and probes are under `.codex-runs/`. The prescribed unmodified runner writes its usual logs/working directories under `target/stata-tests/`. All existing tests and helpers are kept unchanged; this questions file is the only existing tracked file edited. No commit is made.

**Tests:** `text-codes-help-check.do`, `build-text-codes-help-fixtures.ps1`, `fixtures/TextCodesHelpChecks.java`, and all six new standalone do-files.

**Independent validation (2026-11-01):** The Java fixture compiled with `--release 8` and passed six-area self-checks: 24 independent clause omissions, alternative/combined/passive wording, nested SMCL, wrapped lines, typographic punctuation, empty/comment-only help, numeric-only and string-only guidance, a fault documented for numeric questions only, explicit exclusions of text questions, wrong error/trigger descriptions, and examples with missing, unquoted, differently signed, or unequal paired codes. A Stata batch probe ran all six new do-files against complete synthetic help (all reached the end), then incomplete synthetic help (all six propagated nonzero errors). Its log and completion marker are under `.codex-runs/text-codes-help-probe/`. These checks validate the test infrastructure independently of production. An initial checker self-test caught a verb match inside the identifier `refuse`; word boundaries fixed it before the full suite began.

**Required suite validation (2026-11-01):** Ran `powershell -ExecutionPolicy Bypass -File scripts/stata-tests.ps1` to completion: **144 tests, 126 passed, 18 failed** (exit 1). Stata started successfully. All six new Amendment 15 tests reached help-content assertions and failed with r(9): documentation of each fault writing the team's codes in text questions, string-code guidance for ipacheckenumdb, a matching numeric/string `dontknow()` example, numeric-only type-mismatch failure, and its text-variable trigger. These are expected documentation failures, not compilation, launch, or Stata syntax failures. The other 12 failures are in existing tests, which were left unchanged. Full runner output: `.codex-runs/stata-amendment15-run.log`; individual new-test logs: `target/stata-tests/test_text_codes_help_*/runner.log`. The independent positive/negative Stata probes and Java checker self-tests passed. `git diff --check` passed. Only the new test/support/fixture files and this questions file were written; no commit was made.

## Amendment 16: Other codes, honest selection rates, and Other abuse

### P1. Free-form help prose and lexical relationships

**Question:** How can automated tests check the new help topics without prescribing sentences, headings, or SMCL formatting?

**Assumption:** Follow the established help-test infrastructure: lexical smoke checks of visible English help, with nested SMCL comments removed, nested visible formatting retained, whitespace normalized, and typographic punctuation normalized. Require the documented spelling of `otherCodes`, `otherRate`, and `ipacheckspecify` in their identifier checks. Related concepts use sentence-local checks or up to 300 characters of proximity. The fault is identified by a phrase such as `other fault`, `fault other`, or `fault called other`, so an ordinary occurrence of the word "other" does not stand in for naming the fault. Each action and its subject are checked in the same sentence; a joint sentence about choosing Other and writing in specify is accepted. These are lexical heuristics, not specification limits. Equivalent wording outside the vocabulary, pronouns relying on earlier sentences, or table layouts may need an oracle adjustment. These checks cannot prove arbitrary prose semantics or detect every contradiction; semantic review remains necessary. Synthetic positive variants, independent clause omissions, comment-only/empty help, and incorrect descriptions validate the oracle without consulting production help to derive expectations.

**Tests:** All ten new `test_other_abuse_help_*.do` files; `fixtures/OtherAbuseHelpChecks.java`.

### P2. Documentation depth, numeric equivalence, and conditional injection

**Question:** Do the referenced specs require runtime sampling or every underlying validation rule in the help? Must the default be written literally as `0.03`, and must both the positive and absent-codes activation rules be stated?

**Assumption:** Require only Amendment 16's listed help topics: the configuration's `otherCodes` key holds the team's user-named Other values; `otherRate` describes how often honest enumerators choose Other and defaults to 0.03; the `other` fault selects Other and types an offered choice in specify; injection requires named codes; `ipacheckspecify` finds this fault and lists specify texts by enumerator. Equivalent proportion/percentage spellings, including `.03`, `0.0300`, and `3%`, suffice for the default. An explicit default is required; an example setting alone does not establish it. A necessary-condition statement or equivalent absent-codes statement suffices for injection; merely "when codes are named" does not establish "only when". Do not require a JSON example, numeric example codes, a command invocation, case-matching rules, warning text, validation errors, fault allocation details, or additional simulation probabilities. No third-party checking package is invoked or installed. The command is expressly unchanged, so these additions test documentation rather than simulation, Stata options, or statistical behavior.

**Tests:** `test_other_abuse_help_configuration.do`, `test_other_abuse_help_codes_meaning.do`, `test_other_abuse_help_user_values.do`, `test_other_abuse_help_rate.do`, `test_other_abuse_help_default.do`, `test_other_abuse_help_selection.do`, `test_other_abuse_help_specify.do`, `test_other_abuse_help_activation.do`, `test_other_abuse_help_detection.do`, and `test_other_abuse_help_listing.do`.

### P3. Standalone execution and existing tests

**Question:** How can new do-files propagate failures while all committed tests and helpers remain unchanged?

**Assumption:** Add a separate Java 8-compatible help checker, a build script discovered by the unchanged runner, and a new Stata helper. Each standalone do-file locates the public `ctosim.sthlp` artifact on the ado-path and invokes the checker with `javacall`. Missing help, Java errors, and content assertion failures stop the do-file; content failures display the unmet requirement. The public help is the artifact under test, not an implementation oracle. No production implementation is opened, searched, or changed. New fixture source is under `src/test/stata/fixtures`; generated classes, jars, logs, and probes are under `.codex-runs/`. The prescribed unmodified runner writes its usual working directories and logs under `target/stata-tests/`. Existing tests and helpers are unchanged; this questions file is the only existing tracked file edited. No commit is made.

**Tests:** `other-abuse-help-check.do`, `build-other-abuse-help-fixtures.ps1`, `fixtures/OtherAbuseHelpChecks.java`, and the ten new standalone do-files.

**Independent validation (2026-11-07):** The Java fixture compiled with `--release 8` and passed its ten-area self-check: 34 independent clause omissions, alternative wording, passive wording, nested SMCL, wrapped lines, typographic punctuation, empty/comment-only help, incorrect identifiers, honest/faulty-rate confusion, incorrect default values, wrong selected answers, arbitrary text instead of offered choices, wrong specify destinations, insufficient or unrelated activation conditions, wrong checking commands, and pooled/village-grouped/count-only output. A separate Stata batch probe ran all ten delivered do-files against complete synthetic help (all reached the end), then incomplete synthetic help (all ten propagated nonzero errors). Its log and completion marker are under `.codex-runs/other-abuse-help-probe/`. These checks validate test infrastructure independently of production help.

**Required suite validation (2026-11-07):** Ran `powershell -ExecutionPolicy Bypass -File scripts/stata-tests.ps1` to completion: **154 tests, 132 passed, 22 failed** (exit 1). Stata started successfully. All ten new Amendment 16 tests reached help-content assertions and failed with r(9): the `otherCodes` configuration key, its Other-value meaning and user-supplied values; `otherRate` and its default; the `other` fault's selection, specify text, and activation prerequisite; and `ipacheckspecify` detection and per-enumerator text listing. The diagnostics explicitly identify missing `otherCodes`, `otherRate`, and `ipacheckspecify` identifiers. These are expected documentation failures, not compilation, launch, or Stata syntax failures. The other twelve failures belong to existing tests, which were kept unchanged. Full runner output: `.codex-runs/stata-amendment16-run.log`; individual new-test logs: `target/stata-tests/test_other_abuse_help_*/runner.log`. Independent positive/negative Stata probes and the Java oracle self-checks passed. `git diff --check` passed. Only new test/support/fixture files and this questions file were written; no commit was made.

## Amendment 17: honest specify texts and realistic recoding

### Q1. Free-form help and lexical relationships

**Question:** How can tests check these prose requirements without prescribing exact wording or SMCL layout?

**Assumption:** Follow the existing help-test infrastructure with lexical checks of visible English help. Strip nested SMCL comments, retain visible formatting and literal JSON braces, normalize whitespace and typographic punctuation, and accept synonyms such as write-in/specify, interviewer/enumerator, and plausible/realistic. Generation, default-placeholder, override, and recoding relationships are checked within sentences; some contextual links allow up to 300 characters. These are test heuristics, not specification limits. Equivalent prose using other vocabulary, pronouns across sentences, or unusual markup may require an oracle adjustment. The tests do not claim to prove arbitrary prose semantics or detect every contradiction. The placeholder check requires an explicit default description, a field/question name and a numeric component, without fixing punctuation, a separator, the number's distribution, or an example suffix. Expectations come from the spec; production code and help were not inspected to construct them.

**Tests:** All five new `test_honest_specify_help_*.do` files; `fixtures/HonestSpecifyHelpChecks.java`.

### Q2. Example format, answer count, and documentation depth

**Question:** What counts as a few answers, must the example be a complete configuration, and does "for instance" require an executable recoding workflow?

**Assumption:** A few means at least two nonempty string answers, without requiring particular answers, a particular field name, or exactly three entries. Accept a JSON field-override fragment or complete configuration using the documented `texts` key. The example's field is identified as specify by its name or nearby prose, so it need not literally contain `specify`. A generic text-pool example for an unrelated question is insufficient. This format follows the configuration-example convention in spec 11 and the `fields`/`texts` structure of spec 04; alternative non-JSON examples remain a clarification point. Plausibility of arbitrary example answers needs human review, so tests check supplied strings rather than impose an occupation vocabulary. Treat the realistic recoding exercise with `ipacheckspecify` as a help topic, not a demand for a full Stata command sequence. No runtime sampling, new command option, third-party checking package, precise placeholder algorithm, or additional Amendment 16 behavior is tested: Amendment 17 expressly leaves the command unchanged.

**Tests:** `test_honest_specify_help_generation.do`, `test_honest_specify_help_placeholder.do`, `test_honest_specify_help_override.do`, `test_honest_specify_help_example.do`, and `test_honest_specify_help_recoding.do`.

### Q3. Standalone tests and failure propagation

**Question:** How can the new do-files run independently and stop on unmet expectations while all committed tests remain unchanged?

**Assumption:** Add a separate Java 8-compatible lexical checker, a build script discovered by the unchanged runner, and a new Stata helper. Each do-file locates the public `ctosim.sthlp` artifact with `findfile` and calls the checker with `javacall`. Missing help, Java errors, and failed assertions propagate a nonzero Stata error; assertion failures display the unmet requirement. All new source fixtures are under `src/test/stata/fixtures`; generated classes, jars, probes, and supplementary logs are under `.codex-runs/`. The prescribed unmodified runner retains its own logs under `target/stata-tests/`. Existing tests/helpers and production files are unchanged; this questions file is the only existing tracked file edited. No commit is made.

**Tests:** `honest-specify-help-check.do`, `build-honest-specify-help-fixtures.ps1`, `fixtures/HonestSpecifyHelpChecks.java`, and all five new standalone do-files.

**Independent validation (2026-11-07):** The Java checker compiled with `--release 8` and passed self-checks for all five areas: complete and independently omitted topics, missing clauses, alternate wording, wrapped lines, nested SMCL, Unicode/escaped-quote answers, empty/comment-only help, faulty instead of honest enumerators, the wrong selected answer or generation type, incorrect override keys, unnamed/unrelated example fields, empty/singleton/non-string/malformed answer lists, and the wrong checking command. A Stata 16 batch probe ran all five delivered do-files against complete synthetic help (all reached the end), then incomplete synthetic help (all five propagated error 9). Its completion marker and log are under `.codex-runs/honest-specify-help-probe/`. These checks validate the new test infrastructure independently of production help.

## Amendment 18: outdated form versions

### R1. Free-form help and relationships between topics

**Question:** How can automated checks assess these help requirements without prescribing exact prose or SMCL formatting?

**Assumption:** Follow the established help-test approach: lexical checks of visible English help, removing nested SMCL comments, preserving visible nested formatting, and normalizing whitespace and typographic punctuation. Require the documented identifiers `formUpdate`, `date`, `previousVersion`, `formdef_version`, `outdatedVersion`, and `ipacheckversions` where relevant. Require related concepts in the same sentence, accepting common synonyms such as interviewer/enumerator, prior/previous, and deployment/update. Accept numbers in words or digits. Sentence locality and bounded phrase matching are test heuristics, not specification limits: equivalent wording, tables, or pronouns across sentences may require adjusting the oracle. These checks cannot prove arbitrary prose semantics or detect every contradiction. No production code or help was inspected to derive expectations.

**Tests:** All ten new `test_outdated_version_help_*.do` files; `fixtures/OutdatedVersionHelpChecks.java`.

### R2. Date boundary, defaults, activation, and scope

**Question:** Does "the others" include submissions started on the deployment date? What documentation depth is required by the referenced specs, and must a particular date/example be shown?

**Assumption:** Yes: "before" excludes the deployment date, so the remaining submissions use the form's version on that date and afterwards. Accept either explicit inclusive language or the spec's complement wording (others/otherwise). Start time is relevant, not completion time. The previous-version default must both describe form version minus one and qualify it as applying to a numeric form version; an example setting alone does not establish a default. The outdatedVersion fault must retain the previous version after deployment and require named `formUpdate`; an equivalent absent-setting/no-fault statement suffices. The enumerator-count topic explicitly needs seven faults, fourteen enumerators, and one enumerator per fault. Require only Amendment 18's help topics, not executable examples, particular dates or version numbers, JSON examples, nonnumeric-version fallback behavior, date validation, timezone rules, new command options, simulation sampling, or additional rules from the referenced specs. No checking package is installed or invoked: the command is expressly unchanged.

**Tests:** `test_outdated_version_help_configuration.do`, `test_outdated_version_help_date.do`, `test_outdated_version_help_previous.do`, `test_outdated_version_help_default.do`, `test_outdated_version_help_before.do`, `test_outdated_version_help_after.do`, `test_outdated_version_help_fault.do`, `test_outdated_version_help_activation.do`, `test_outdated_version_help_detection.do`, and `test_outdated_version_help_staffing.do`.

### R3. Standalone execution and preservation of committed tests

**Question:** How can new do-files stop on failed expectations without modifying existing tests or helpers?

**Assumption:** Add a separate Java 8-compatible help checker, a build script discovered by the unchanged runner, and a new Stata helper. Each do-file locates the public help artifact with `findfile` and calls its checker through `javacall`. Missing help, Java errors, and failed content assertions propagate nonzero Stata errors; content failures display the unmet requirement. New source fixtures live under `src/test/stata/fixtures`; generated jars, classes, probes, and supplementary logs are under `.codex-runs/`. The prescribed runner retains its existing output directories under `target/stata-tests/`. All committed tests and helpers remain unchanged; this questions file is the only existing tracked file edited. No production implementation, specifications, or build configuration is changed, and no commit is made.

**Tests:** `outdated-version-help-check.do`, `build-outdated-version-help-fixtures.ps1`, `fixtures/OutdatedVersionHelpChecks.java`, and the ten new standalone do-files.

**Independent validation (2026-11-07):** The Java checker compiled with `--release 8` and passed all ten areas against complete synthetic help, individually omitted topics, empty/comment-only text, nested SMCL, wrapped lines, typographic punctuation, alternative phrasing, and 34 clause mutations. Mutations cover wrong identifiers, deployment versus withdrawal, previous versus current versions, incorrect arithmetic and missing numeric qualification, completion instead of start dates, excluding the deployment date, unrelated faults/settings/checks, insufficient activation conditions, and wrong fault/enumerator counts. Self-checks caught and corrected substring matches inside identifiers and an old/older synonym error before the suite run. A Stata 16 batch probe ran all ten delivered do-files against complete synthetic help (all reached the end), then incomplete help (all ten propagated error 9). Its log and completion marker are under `.codex-runs/outdated-version-help-probe/`. These checks validate test infrastructure independently of production help.

**Required suite validation (2026-11-07):** Ran `powershell -ExecutionPolicy Bypass -File scripts/stata-tests.ps1` to completion: **169 tests, 147 passed, 22 failed** (exit 1). Stata started successfully. All ten new Amendment 18 tests reached help-content assertions and failed with r(9). Diagnostics identify missing `formUpdate`, `previousVersion`, `formdef_version`, `outdatedVersion`, and `ipacheckversions`, plus the numeric previous-version default and the seven-fault/fourteen-enumerator explanation. These are expected documentation failures, not compilation, launch, or Stata syntax failures. Twelve other failures belong to existing tests, which were kept unchanged. Full output: `.codex-runs/stata-amendment18-run.log`; individual new-test logs: `target/stata-tests/test_outdated_version_help_*/runner.log`. The independent Java self-check and positive/negative Stata probes passed. `git diff --check` passed. Only the new tests/support/fixture files and this questions file were written; no commit was made.

## Amendment 19: visit outcomes and revisits

### S1. Free-form prose and lexical relationships

**Question:** How can automated tests assess the help's meaning without prescribing wording, layout, or examples?

**Assumption:** Follow the established help-test approach: check visible English help lexically, remove nested SMCL comments, unwrap visible formatting, and normalize whitespace and typographic punctuation. Require exact configuration/checking identifiers, but accept common alternatives such as interviewer/enumerator, reached/found, and coordinates/location/place. Related concepts must occur in one sentence; defaults and meanings may be established by separate sentences that name the relevant key. Sentence locality, supported synonyms, and bounded phrase matching are oracle heuristics, not spec requirements. Equivalent prose with cross-sentence pronouns, tables, or other vocabulary may need an oracle adjustment. These checks cannot prove arbitrary natural-language semantics or detect every contradiction. No production implementation or help was inspected to derive the expectations.

**Tests:** All 23 new `test_visits_help_*.do` files and `fixtures/VisitOutcomesHelpChecks.java`.

### S2. Defaults, final outcomes, and documentation depth

**Question:** Do the referenced simulator/configuration amendments require runtime tests or executable examples here? Must the final-outcome example specifically be a moved household, and how should the numerical defaults be written?

**Assumption:** Test only Amendment 19's enumerated help topics. Accept equivalent decimal/percentage spellings for 10% and 2.5%, and words or digits for defaults 1 and 3; the documentation must identify a default, not merely show an example setting. Explain the optional visit-number question, user-specified availability field (never guessed), failed visits using another value of that question, and the rest of the form following its own logic. Final values are optional terminal reasons: moving is an illustrative example, not required wording; their two separate consequences are no further visit and exclusion from households eventually found. Later day, same enumerator, same survey id, and same location are separate obligations; the same village alone does not establish the same place. Explain a warning for households pending at simulation end, without inventing warning text or counts. The tracking topic requires `ipatracksurvey`, `outcome()`, completed interviews, and both availability arguments, but no literal availability field name or executable command. Explain repeated ids across submissions, `ipacheckids` flagging them, and filtering to found visits, without prescribing Stata filter syntax. Interpret "the answer key does not list them" as excluding these planned revisits/repeated ids, not excluding every revisited household that might independently have an injected problem. State that replacement households are not simulated. No JSON example, third-party installation, new command option, runtime probabilities, visit scheduling algorithm, or additional validation errors are imposed.

**Tests:** Configuration: `test_visits_help_configuration.do`, `test_visits_help_field.do`, `test_visits_help_available.do`, `test_visits_help_number.do`, `test_visits_help_revisit_rate.do`, `test_visits_help_unreached_rate.do`, `test_visits_help_max_visits.do`, and `test_visits_help_explicit_field.do`. Outcomes: `test_visits_help_failed_value.do`, `test_visits_help_form_logic.do`, `test_visits_help_final_values.do`, `test_visits_help_final_stops.do`, and `test_visits_help_final_exclusion.do`. Revisits: `test_visits_help_later_day.do`, `test_visits_help_same_enumerator.do`, `test_visits_help_same_id.do`, `test_visits_help_same_place.do`, and `test_visits_help_pending.do`. Analysis/limits: `test_visits_help_tracking.do`, `test_visits_help_duplicate_ids.do`, `test_visits_help_ids_filter.do`, `test_visits_help_answer_key.do`, and `test_visits_help_replacements.do`.

### S3. Standalone execution and existing test preservation

**Question:** How should the additions run independently and propagate assertion failures without changing any existing tests?

**Assumption:** Add a separate Java 8-compatible checker, a build script automatically discovered by the unchanged runner, and a Stata helper. Every new do-file locates the public `ctosim.sthlp` artifact on the ado-path and invokes the checker through `javacall`. Missing help, Java errors, and failed content assertions stop the do-file; content failures display the unmet requirement and return error 9. The help artifact is the object under test, never the source of expectations. New fixture source lives under `src/test/stata/fixtures`; generated classes, jars, synthetic help, probes, and supplementary logs live under `.codex-runs/`. The required unmodified runner retains its own output directories under `target/stata-tests/`. Existing tests/helpers remain unchanged; this questions file is the only existing tracked file edited. No production files, specs, build configuration, or other documentation are changed, and no commit is made.

**Tests:** `visits-help-check.do`, `build-visits-help-fixtures.ps1`, `fixtures/VisitOutcomesHelpChecks.java`, and the 23 standalone do-files.

**Independent validation (2026-11-08):** The checker compiled with `--release 8` and passed all 23 areas against complete synthetic help, individually omitted topics, empty/comment-only help, nested SMCL, wrapped lines, alternative wording, typographic quotes, and 63 clause mutations. Mutations include wrong identifiers, missing/incorrect defaults (including percentage-versus-proportion mistakes), wrong rates/populations, mandatory instead of optional settings, guessing availability, arbitrary failed-visit values, incorrect form logic, continued visits after final outcomes, final values for eventually found households, same-day revisits, changed enumerators/ids/locations, submission KEY instead of survey id, village instead of place, missing pending warnings, attempted instead of completed interview counts, incorrect tracking arguments/checking commands, missing found-only filters, and listing revisits as injected problems. A Stata 16 batch probe ran all 23 delivered do-files against complete synthetic help (all reached the end), then unrelated help (all 23 propagated error 9). Its log and completion marker are under `.codex-runs/visits-help-probe/`. These checks validate test infrastructure independently of production help.

## Amendment 20: repeated answers on revisits

### T1. Free-form prose and the revisit section

**Question:** How should tests check this prose requirement without fixing the section title, wording, layout, or sentence structure?

**Assumption:** Follow the earlier help-test approach: lexical checks of visible English help, stripping nested SMCL comments and formatting and normalizing whitespace and typographic punctuation. Find paragraphs discussing household revisits and copied/repeated answers; accept the explanation across sentences within a paragraph, including pronouns referring to the preceding rule. Do not require a literal heading or a particular position among Amendment 19's topics. Common synonyms for revisits, repetition, first visits, and identification are accepted. Paragraph locality, supported vocabulary, and the bounded exception-clause matching are test heuristics, not contractual limits; semantically equivalent prose using other words, tables, or separate paragraphs may need an oracle adjustment. The tests do not prove arbitrary prose semantics or detect every contradiction. Expectations come only from Amendment 20; production code and help were not inspected to construct them.

**Tests:** All eight new `test_revisit_answers_help_*.do` files and `fixtures/RevisitAnswersHelpChecks.java`.

### T2. Scope, exceptions, and identification example

**Question:** Does this amendment require simulation tests, an executable example, a particular district field, or guarantees that the excepted values change on every revisit?

**Assumption:** No. Test only the help's explanation: a revisit repeats household answers from the first visit, limited to answers before the availability question, with dates, times, locations, and media files excepted. 'Before' excludes the availability question; 'first' cannot be replaced by the immediately preceding/latest visit. Each exception has its own test and must be described as an exclusion, not merely mentioned. Being excepted from copying does not promise different values, nor does it contradict Amendment 19's same-place scheduling rule. The help must explain preservation of household identification across visits. District is an illustrative example, not a mandatory identifier or required word; a general identification explanation suffices. Do not require a new command option, JSON example, field name, data type list, runtime sampling, or additional behavior from the referenced simulator spec.

**Tests:** `test_revisit_answers_help_repeated.do`, `test_revisit_answers_help_before_availability.do`, `test_revisit_answers_help_first_visit.do`, `test_revisit_answers_help_dates.do`, `test_revisit_answers_help_times.do`, `test_revisit_answers_help_locations.do`, `test_revisit_answers_help_media.do`, and `test_revisit_answers_help_identification.do`.

### T3. Standalone execution and failure propagation

**Question:** How can new do-files run independently and stop on unmet expectations without altering any committed test or helper?

**Assumption:** Add a separate Java 8-compatible checker, a build script discovered by the existing runner, and a new Stata helper. Each do-file locates the public `ctosim.sthlp` artifact through `findfile` and calls the checker using `javacall`. Missing help and Java errors propagate nonzero errors; content failures display the unmet requirement and stop with error 9. Source fixtures are under `src/test/stata/fixtures`; generated classes, jars, synthetic help, probes, and supplementary logs are under `.codex-runs/`. The required unmodified runner retains its own logs under `target/stata-tests/`. All committed tests and helpers are preserved. This questions file is the only existing tracked file edited; no production code, spec, build configuration, or other documentation is changed, and no commit is made.

**Tests:** `revisit-answers-help-check.do`, `build-revisit-answers-help-fixtures.ps1`, `fixtures/RevisitAnswersHelpChecks.java`, and the eight standalone do-files.

**Independent validation (2026-11-08):** The checker compiled with `--release 8` and passed positive and negative self-checks for all eight areas: the spec's prose, alternate/passive wording, adjacent sentences, nested SMCL, wrapped lines, typographic punctuation, empty/comment-only help, Amendment 19 content without repeated answers, negated repetition, the wrong availability cutoff, the wrong source visit, each omitted exception, included instead of excepted types, unrelated exclusions, and missing/changed identification. The checker accepts identification without a literal district example. A Stata 16 batch probe ran all eight delivered do-files against complete synthetic help (all reached the end), then unrelated help (all eight propagated error 9). Its completion marker and log are under `.codex-runs/revisit-answers-help-probe/`. These checks validate the new infrastructure independently of production help.

**Oracle robustness follow-up (2026-11-08):** Added counterexamples distinguishing 'repeated visits' from 'repeated answers'. They exposed an overly broad repetition match, which was corrected by linking the copying/repetition phrase to the answers within a clause and excluding 'repeat(ed) visits' as the copying verb. This bounded phrase matching is another lexical heuristic under T1, not a spec wording requirement. The final checker again passed all self-checks and the Stata probe's eight positive and eight error-propagation cases. A focused rerun uses byte-identical copies of the eight final do-files and their helper under `.codex-runs/revisit-answers-runner-tests/`, through the unchanged runner's `-TestDir` option, using the freshly built checker. This avoids rebuilding unrelated fixtures; no existing test or runner is changed.

**Required suite and final focused validation (2026-11-08):** Ran `powershell -ExecutionPolicy Bypass -File scripts/stata-tests.ps1` to completion: **200 tests, 181 passed, 19 failed** (exit 1). The full run had seven Amendment 20 help-content failures and twelve failures in existing tests. After the oracle robustness correction above, rebuilt its fixture and reran all eight finalized do-files through `powershell -ExecutionPolicy Bypass -File scripts/stata-tests.ps1 -TestDir .codex-runs/revisit-answers-runner-tests`: **8 tests, 1 passed, 7 failed** (exit 1). The general repeated-answers check passes; the cutoff before availability, first-visit source, dates/times/locations/media exceptions, and consistent-identification checks each fail with error 9 and a topic-specific diagnostic. These are content assertion failures, not Stata syntax, compilation, or launch failures. Do not infer missing simulation behavior from these documentation checks. Full output: `.codex-runs/stata-amendment20-run.log`; final focused output: `.codex-runs/stata-amendment20-focused-run.log`; final per-test logs: `target/stata-tests/test_revisit_answers_help_*/runner.log`. The final Java self-checks and positive/negative Stata probe passed. `git diff --check` passed. Existing tests/helpers and production files were kept unchanged; no commit was made.

## Amendment 21: corrected answers

### U1. What counts as documenting a correction?

**Assumption** Follow the earlier help tests and check the visible English text of `ctosim.sthlp` on the ado-path. Ignore nested SMCL comments, unwrap formatting, and allow line wrapping, typographic punctuation and common synonyms. A nearby mention of corrections can introduce several sentences. Check related concepts together so that, for example, an explanation of forms left open elsewhere does not establish how a correction affects duration. The sentence and proximity checks are heuristics. Equivalent prose split across sections, unusual wording or tables may require adjusting the tests. These checks cannot resolve every negation or contradiction.

**Tests** All 25 `test_corrections_help_*.do` files, via `corrections-help-check.do` and `fixtures/CorrectionsHelpChecks.java`.

### U2. How complete must the example be, and what establishes the default?

**Assumption** A JSON configuration fragment showing a nonempty `"corrections"` list with at least one named question suffices. Each entry needs a nonblank string `"field"`. No particular name, number of entries, property order, explicit `value` or explicit `rate` is required. The example check covers simple scalar examples and does not validate all of spec 04. The prose must explain the settings, including the per-interview probability and its default. Accept equivalent percentages and proportions such as `5%`, `five percent`, `.05` and `0.05`. A sample rate alone does not establish the default. Drawing an alternative when `value` is missing and making no corrections unless the user names questions are separate rules.

**Tests** The `configuration`, `field`, `value`, `rate`, `default_rate`, `example`, `draw` and `opt_in` do-files in the corrections group.

### U3. What do the timing and exclusion statements require?

**Assumption** Check only the explanations listed in Amendment 21. Any enumerator may reopen the form, with no requirement that the enumerator change. Other interviews may fall within the elapsed interval, but are not required. Both sessions contribute to duration and the intervening gap does not. The answer key excludes the correction itself, with no inference about unrelated problems in that submission. Each protected question type must be covered, including both visit questions. The amendment adds no Stata command option, runtime simulation test or specific validation error.

**Tests** The `after_interview`, `same_day`, `before_sending`, `enumerator`, `logic`, `cleared`, `answered`, `start`, `end`, `sessions`, `gap`, `interval`, `answer_key`, `survey_id`, `consent`, `availability` and `visit_number` do-files in the corrections group.

### Amendment 22

**V1. What counts as “in one place”?** All five `test_rankings_help_*.do` files look within 90 words either side of a visible `custom-rankingchoices` in the same SMCL title section. Adjacent paragraphs and bullets can contribute. The `together` test requires one such passage to cover every point, allowing other mentions elsewhere.

**V2. Which wording establishes the ranking rules?** The `plugin`, `answer`, `default`, `weights` and `together` tests expect the literal identifiers, the named SurveyCTO plug-in and nearby English phrases conveying each rule. They allow common paraphrases and formatting. Randomness alone does not establish equal probabilities for whole orders, and a guaranteed first place does not establish a tendency. These patterns may miss unusual wording or contradictions.

**V3. Is the prebuilt Stata package available?** All five ranking help tests assume the package required by the runner is present. The runner could not start Stata because `target/stata-package/ctosim.jar` was missing.

### Amendment 23

**W1. What counts as part of the corrected answers section?** All `test_correction23_*.do` tests use visible text within an SMCL title or dialog tab section that mentions corrections or corrected answers. The prose checks allow nearby sentences, formatting and common English paraphrases. They may miss unusual wording or contradictions.

**W2. Must the example repeat the entire configuration?** The `example` test accepts a JSON object naming a question and giving both a positive position or list of positions and a nonblank condition, in any key order. The surrounding list may be omitted. Two separate corrections do not illustrate using both keys together.

**W3. How should the help describe skipped interviews?** The `missing` and `false` tests allow both reasons to share a single statement that nothing is corrected. The `report` test looks for a count of those interviews near both reasons. It requires neither separate totals nor specific warning text.

**W4. Is the prebuilt package available?** All Amendment 23 tests assume the runner's package is present. Stata could not start because `target/stata-package/ctosim.jar` was missing.

**X1. What counts as one section?** The Amendment 24 tests treat SMCL titles and dialog tabs as section boundaries and match related phrases close together in visible text, allowing wrapping and varied wording. `test_repairs24_section.do` requires all explanations and the example in one such section, with no prescribed heading.

**X2. What must the example include?** `test_repairs24_example.do` and `test_repairs24_section.do` assume a JSON example following spec 04 Amendment 19. A single rule suffices, including a wildcard rule alone. A named rule may omit `fix`. No complete configuration or particular field names are required.

**X3. Is the prebuilt package available?** All `test_repairs24_*` files assume the runner has its prebuilt package. The runner could not start Stata because `target/stata-package/ctosim.jar` was missing.

**Y1. Does the switch override an explicit false?** I read “sets” in spec 10 Amendment 7 as enabling notes even with `exportNotes: false`. Both ways of enabling notes together also work. `test_notes25_option.do` and `test_notes25_config.do` use this interpretation.

**Y2. How should the help explain notes?** `test_notes25_help_option.do` looks for the lowercase Stata spelling in visible text. `test_notes25_help_section.do` treats SMCL titles and dialog tabs as section boundaries and checks related phrases together within one section, allowing varied wording and no prescribed heading.

**Y3. How are repeated report lines distinguished?** `test_notes25_red_*` counts identical submission lists once per red section that contains them. A matching list in a repair section must add no copy in any color. The tests ignore indentation and allow either order between red sections.

**Y4. Is the prebuilt package available?** All `test_notes25_*` files assume the runner's package is present. Stata could not start because `target/stata-package/ctosim.jar` was missing.

**Z1. How are the new paths and counts returned?** The `test_bc26_*` result checks assume scalar counts and path macros, accept absolute paths or paths relative to the caller, and treat an omitted result as absent from the returned names, even for a zero-count run.

**Z2. What output qualifies as the summary?** `test_bc26_display` and `test_bc26_empty` accept labelled counts and the simulator's output-relative path, with either slash. A command line must include `do` or `run` and `ipabcstats.do`. The color checks allow the report section to be omitted or shown without error styling.

**Z3. How should the help be organized?** `test_bc26_help_*` assumes the general stored-results documentation rule applies, and looks for the explanations together between SMCL section headings, with percentages or decimal rates and a JSON example containing at least one back-check setting.

**Z4. Is the prebuilt package available?** The `test_bc26_*` files assume the runner's prebuilt package is present. Stata could not start because `target/stata-package/ctosim.jar` was missing.

**AA1. How should the added explanation be recognized?** `test_eq27_help` looks for related wording in one visible SMCL section about back-checks that mentions `differences.csv` or `ipabcstats.do`. It accepts a consistent answer across an enumerator's interviews without requiring distinct answers for different enumerators.

**AA2. What must the example show?** `test_eq27_help` assumes a JSON fragment pairing `enumeratorQuestion` with a nonempty question name, as in spec 04 Amendment 22, suffices. It does not require a second example for `backchecker`.

**AA3. Is the prebuilt package available?** `test_eq27_help` assumes the standard runner has its prebuilt package. Stata could not start because `target/stata-package/ctosim.jar` was missing.

**AB1. What counts as a template conversion?** The `test_dates28_*` imports assume the published SurveyCTO conversion loops suffice without the rest of the generated script, including for numbered field lists and wildcards. `test_dates28_no_conversions` assumes declarations, comments, corrections and user expressions alone do not qualify.

**AB2. How do the orders interact?** `test_dates28_wide`, `_long`, `_orders` and `_month_first` assume both native clock masks take precedence over an MDY retry, with the template's year cutoff. They treat MDY as the export order even for MYD templates and make no assumption about a MYD notice.

**AB3. How should the notice be recognized?** The log tests assume the actual template order is named even for YMD, accept paraphrases and check for repeated comparisons or identical explanatory lines. `test_dates28_notice` uses the end of the import as the loading boundary. `test_dates28_failure` leaves notice behavior on failure open.

**AB4. How much detail belongs in help?** `test_dates28_help` looks near visible `dofile()` text for the reading rules, scope, file preservation, notice, real-export risk and direction of the edit. It leaves exact wording, mask suffixes and layout open.

**AB5. Is the prebuilt package available?** The `test_dates28_*` files assume the standard runner has its package. Stata could not start because `target/stata-package/ctosim.jar` was missing.

**AC1. What constitutes a saved result?** The `test_ta29_*` command tests follow Amendment 26's convention. The count is a scalar, the absolute path a macro, and an absent result has no entry. `test_ta29_omitted` assumes configuration alone can produce files without exposing either Stata result.

**AC2. Which files count on replacement?** `test_ta29_zero` counts only files written by the current survey run, regardless of any files left from an earlier run. It accepts either Stata missing type for an entirely blank audit column.

**AC3. How should the summary look?** `test_ta29_single`, `test_ta29_partial` and `test_ta29_backcheck` look for a non-red count and survey directory, together or separately. The displayed path may be relative or absolute. No summary wording or zero-file display is assumed.

**AC4. How is the help organized?** `test_ta29_help` expects the switch in syntax and options and both returns among stored results. `test_ta29_guide` looks for the explanations in one visible section and a numeric assignment illustrating `goBackRate`. Both allow paraphrases.

**AC5. Is the prebuilt package available?** All `test_ta29_*` files assume the standard runner has its package. Stata could not start because `target/stata-package/ctosim.jar` was missing.

**AD1. How are the counts stored?** `test_fp30_survey`, `test_fp30_backcheck` and `test_fp30_import` assume numeric scalars, with `bcformproblems` entirely absent without the option, as in Amendment 26.

**AD2. How should the sections appear?** `test_fp30_display` follows Amendments 4 and 6. Each line appears once in red, in order within its section, with indentation and the order between sections left free.

**AD3. Which counts does the final message give?** `test_fp30_final` and `test_fp30_import` expect each applicable count, including zeros, identifiable by its label in the final red message. They allow multiple lines and varied wording.

**AD4. Where should the help explain the problems?** `test_fp30_help` expects the returns alongside `r(formerrors)` and `r(unsatisfied)`, and both explanations in the visible form errors section. One shared description of the report details suffices.

**AD5. Is the prebuilt package available?** All `test_fp30_*` files assume the standard runner has its package. The missing `target/stata-package/ctosim.jar` prevented Stata from starting.

**AE1. How closely must the help follow the wording?** The `test_erase31_*` files assume each rule is explained in a short passage under form errors or answers erased by the form. They allow paraphrases and SMCL formatting and require the related claims to appear together.

**AE2. Must the help give the village example?** `test_erase31_search` treats it as illustrative. A statement that the data can be inconsistent suffices. The test also expects the text to make clear that erasure requires a return to the question.

Answers to AE1 and AE2: confirmed; the example is only one way to say it.

**AF1. Which labels identify the new count in the final message?** `test_notes32_final*` and `test_notes32_template*` accept a count next to a label such as “blocking notes”, “notes that block the form” or “notes”, in either order. They apply Amendment 30’s zero-count rule to survey notes even when only the back-check has problems.

**AF2. How should the help group and word these explanations?** `test_notes32_help_result` expects a description of the count in the same help section as another form-problem result. The other `test_notes32_help_*` tests look for related terms together in a short passage, allowing paraphrases, SMCL formatting and either spelling of “finalised”.

**AG1. When does the notice appear, and how is one entry worded?** `test_follow33_notice`, `_absent`, `_hidden` and `_boundaries` expect one notice only for a nonempty survey section, with a numeric count and the literal phrase “do not follow a correction” even for one entry. They use a wide log so the full path fits on one line.

**AG2. What counts as an unchanged final message?** `test_follow33_final`, `_no_final`, `_template` and `_failure` compare the visible red ending of paired runs, allowing for different output directory names, path separators and line wrapping.

**AG3. How closely must the help group the explanations?** `test_follow33_help_*` looks for related wording near `r(notfollowing)`, `read only` or `index()` within a help section. It allows paraphrases and assumes no particular section title or order.

**AH1. How literal are the help examples?** `test_a3436_help_*` assumes the specified `index() <= ${persons}` example appears with the advice about `begin repeat`. It accepts other bracket examples or a description, and looks for related claims near each term without prescribing headings or order.

**AI1. What carries over from Amendment 33?** `test_a3436_blank`, `_unknown`, `_absent` and `_boundaries` assume one separate notice per nonempty survey section, with the given words even for a single entry. `_final`, `_template` and `_failure` compare the red ending with the output directory normalized and equal path lengths to preserve wrapping.

**AJ1. Must a language with spaces be quoted?** `test_a3436_language` assumes both quoted and unquoted names inside the option are accepted as one argument, preserving case and accents. `_configuration` assumes omission leaves the configuration in charge without an explicit `--language`. No Stata-specific validation of malformed names is assumed.

Answers to AH1, AI1 and AJ1: confirmed. The help may give the examples in other words, except
`index() <= ${persons}` (AH1); the notices follow Amendment 33 (AI1); a language is accepted
with or without quotes, and the simulator checks its name (AJ1).

**AK1. Does Amendment 37 inherit the single-entry wording and final-message comparison of Amendment 33?** `test_a37_single` expects “never asked” even for one entry. `test_a37_final`, `_bc_final`, `_template` and `_failure` assume the red message stays the same apart from the path and wrapping, including after an import error.

**AK2. How closely must the help follow the wording of the amendment?** `test_a37_help_*` allows paraphrases and any section order. It looks for related claims near one another, including the five function names together, and retains the literal `index() <= ${persons}` example from Amendment 34.

**AL1. Does Amendment 38 inherit the earlier single-entry and final-message clarifications?** `test_a38_single` keeps the listed words for one entry. `test_a38_final`, `_bc_final`, `_template` and `_failure` assume the same red message apart from paths and wrapping, including after an import error.

**AL2. How literal are the corrections in the help?** `test_a38_help_*` allows paraphrases and any order, looks for each case and its remedy together, and expects both alternatives for a missing value. `test_a38_help_single` assumes the two expressions use the specified field name and value, allowing changes in spacing and formatting.
