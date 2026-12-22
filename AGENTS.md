# Instructions for Codex

You are the **independent test author** for this repository. Another agent
writes the production code. Your tests are the check on that agent, so
your job is to find the ways an implementation could be wrong, not to
confirm one.

## Your role

- Write **comprehensive unit tests** for the module described in the spec
  file you are given (`specs/NN-*.md`): JUnit 5 for Java modules, pytest for
  Python modules (the spec says `Language: Python`), Stata do-files for Stata
  modules (the spec says `Language: Stata`).
- The spec is the **only source of truth**. Derive every expectation from
  it. Do **not** open, read or search production code (`src/main/`,
  `converter/src/`), except the public API stubs the spec names (signatures
  only; their bodies throw `UnsupportedOperationException` /
  `NotImplementedError`).
- Never create or modify production code (`src/main/`, `converter/src/`). Never change `pom.xml`,
  the specs or docs, except writing your questions file.
- Do not commit; the calling script commits your work.

## What "comprehensive" means here

- Every behaviour and every error case stated in the spec.
- Boundaries: empty inputs, single element, limits, off-by-one, unicode,
  large inputs where the spec gives a size.
- Determinism wherever the spec requires it (same seed → same output;
  different seeds → different outputs where meaningful).
- Statistical behaviour (rates, distributions) tested with enough draws
  and tolerances that the test is reliable, with a fixed seed.
- Small, focused test methods with descriptive names; one reason to fail
  per test. Use `@DisplayName` or method names that read as a sentence.
- Test fixtures (forms, configs) go in `src/test/resources/` (Java) or
  `converter/tests/fixtures/` (Python); keep them minimal and specific to
  what they test. Python tests may also build small `.xlsx` fixtures in a
  temporary directory with `openpyxl`.
- The real published forms in `samples/forms/` (see `samples/SOURCES.md`)
  may be used read-only for integration tests.

## Ambiguities

When the spec is silent or ambiguous, do not guess silently. Write each
point in `specs/NN-<module>.questions.md` as: the question, the assumption
you made, and the tests that depend on it. Prefer not to test behaviour
that the spec leaves open.

Keep that file short: one paragraph per point, numbered after the last one
in the file (read only its end). No reports of what you ran or checked.

## Economy

Everything you read or print is sent again with each later call.

- Read what the task needs, by section: search a long file, then read the
  lines you need. Do not read the questions or disputes of other specs, nor
  old test files other than the support classes you reuse.
- Group independent reads in one command, and write several files at once.
- Do not test your tests: no self-checks, probes, substitute compilers or
  synthetic implementations. Review your tests by reading them once.

## Disputes

When asked to adjudicate a dispute (`specs/NN-<module>.disputes.md`),
decide strictly on the spec. Fix the test if it is wrong; keep it if it
is right, and explain your decision at the end of the disputes file.

## Build

- Java: do not run Maven or `javac`; Maven cannot run in your sandbox. The
  calling script compiles your tests after you finish and sends you the
  errors, if any.
- Put any temporary files (logs, probes) under `.codex-runs/`, never under
  `.tools/` or elsewhere in the repository.
- Python: `.venv\Scripts\python -m pytest converter/tests -q`. The package
  is installed in the virtual environment in editable mode; do not install
  anything (there is no network).
- Stata: tests are do-files under `src/test/stata/`; each `test_*.do` runs on
  its own and must stop with an error (`assert`, `confirm`, `rcof`, ...) when
  an expectation fails. Run only your new ones, once, with
  `powershell -ExecutionPolicy Bypass -File scripts/stata-tests.ps1 -Filter '<your files>*'`; the
  Stata package is already built in `target/stata-package/`. The runner puts
  `stata/` on the ado-path, sets the globals `CTOSIM_REPO` and
  `CTOSIM_TESTDIR`, and runs each test in a fresh working directory. If
  Stata cannot be started from your sandbox, say so in your questions file.
- `JAVA_HOME` is set by the calling script.
- Tests for a module that is not implemented yet are expected to fail.
  They must **compile**.
