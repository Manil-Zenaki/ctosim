# Spec 10 — Command line

## Purpose

One command turns a SurveyCTO form into simulated data: it converts the
XLSForm (spec 02), loads the form with its attached files (specs 01, 03),
reads the configuration (spec 04), walks the requested number of
submissions (spec 07), writes the SurveyCTO wide and long exports (spec
08) and a run report.

Language: Java. Package `ctosim`.

## Public API

```java
public final class Cli {
    public static int run(String[] args, java.io.PrintStream out, java.io.PrintStream err);
    public static void main(String[] args);   // System.exit(run(args, System.out, System.err))
}
```

`run` never calls `System.exit` and never throws for any input: every
failure is reported on `err` and in the returned exit status. A null
argument throws `NullPointerException`.

## Usage

```
ctosim FORM [options]
```

| Option | Value | Default | Meaning |
|---|---|---|---|
| `-c`, `--config` | file | none: `SimulationConfig.defaults()` | Simulation configuration (spec 04). |
| `-n`, `--submissions` | integer, 1 to 1 000 000 | the configuration's `submissions` | Number of submissions; replaces the configuration's value. |
| `-s`, `--seed` | integer (Java `long`) | the configuration's `seed` | Seed; replaces the configuration's value. |
| `-o`, `--output` | directory | `ctosim-out/<FORM's file name without extension>`, relative to the working directory | Where every output file is written. |
| `-m`, `--media` | directory | the directory containing FORM | Attached files (CSV files read by `pulldata()`). |
| `--server` | name | `example` | Server name in attachment URLs (spec 08). |
| `--python` | executable | environment variable `CTOSIM_PYTHON` when set and not empty, otherwise `python` | Python used to convert an XLSForm. |
| `-h`, `--help` | | | Print the usage on `out` and exit with status 0, ignoring every other argument. |

- Options may come before or after FORM; each option takes the next
  argument as its value. An option given twice keeps its last value.
- FORM is required, and exactly one non-option argument is allowed.

### FORM

- A file ending in `.xlsx` (any case) is a **SurveyCTO XLSForm**. It is
  converted by running `<python> -m ctosim_xlsform FORM -o <output>/form.xml`
  (spec 02, "Command line"), which writes `form.xml` and
  `form.fields.json` in the output directory. The converter's standard
  error lines are its warnings when it exits with status 0.
- A file ending in `.xml` (any case) is an **XForm already converted**;
  its field catalog is the file of the same path with the extension
  replaced by `.fields.json`. Neither file is copied to the output
  directory.

## What a run does

1. Read the configuration, then apply `-n` and `-s`.
2. Create the output directory (and its missing parents).
3. For an XLSForm, convert it as above.
4. Load the XForm with the media directory (`FormLoader.load(xform,
   media)`) and the field catalog (`FieldCatalog.load`).
5. Walk submissions 1 to N with one `FormWalker` (spec 07).
6. Write the exports with `SurveyCtoExporter(catalog, form, server)`
   `.writeAll(submissions, output)` (spec 08).
7. Write the run report `run-report.txt` in the output directory.
8. Print on `out` one line saying how many submissions of which form id
   were written to which directory, and one line giving the number of
   warnings and the report's file name.

Files in the output directory that the run does not write are left
alone; files it writes replace existing ones.

## Run report

`run-report.txt`, UTF-8 without byte-order mark, lines separated by LF,
ending with one LF:

```
ctosim run report
Form: <title> (<form id>, version <version>)
Source: <FORM's file name>
Configuration: <configuration file's name, or "defaults">
Seed: <seed>
Submissions: <N>
Fieldwork: <start, ISO yyyy-MM-ddTHH:mm:ss> for <fieldworkDays> days, time zone <time-zone ID>
Enumerators: <enumerators>
Files:
  <file name>
  ...
Warnings: <count>
  <warning>
  ...
```

- `<version>` is `none` when the form has no version.
- `Files:` lists the file names written, one per line indented by two
  spaces, in this order: the wide file, the long files in the exporter's
  order, then `form.xml` and `form.fields.json` when FORM is an XLSForm,
  then `run-report.txt`.
- `Warnings:` gives their number, then one line per warning, indented by
  two spaces, in this order:
  1. the converter's warnings, in its order;
  2. one per name in `LoadedForm.missingAttachments()`, in its order:
     `attached file <name>.csv not found`;
  3. one per name in `LoadedForm.stubbedFunctions()`, in its order,
     except `duration` and `username`, which simulated sessions implement
     (spec 06):
     `function <name>() is not implemented by the simulator; it returns a fixed value`;
  4. `FormWalker.configWarnings()`, in its order;
  5. each submission's warnings, by submission number then in order.
  A warning that contains line breaks has each replaced by a space.
- The report holds no absolute path and no wall-clock time.

## Determinism

Two runs with the same FORM (and catalog), configuration, attached
files and options write byte-identical files, whatever the machine's
time zone or the working directory.

## Exit status and errors

| Status | When |
|---|---|
| 0 | the run completed (warnings do not change the status), or `--help` |
| 1 | an input or output problem: the configuration cannot be read or is invalid; FORM does not exist; the converter cannot be started or exits with a non-zero status; the catalog of an `.xml` FORM is missing or invalid; the form cannot be loaded; the media directory is invalid; a walk fails; a file cannot be written |
| 2 | a usage problem: no FORM or more than one; an unknown option; an option without its value; a `-n` or `-s` value that is not an integer in range; a FORM whose name ends neither in `.xlsx` nor in `.xml` |

- For status 2, `err` receives a message naming the problem followed by
  the usage. For status 1, `err` receives a message naming the file or
  step that failed (with the converter's own error output when the
  converter failed, and the executable's name when it could not be
  started). Nothing is printed on `out` for statuses 1 and 2.
- Usage problems are detected before any file is read or written.
- When status 1 occurs, files already written may remain; the run report
  is written only by a run that completes.

## Packaging (not covered by unit tests)

- `mvnw package` builds `target/ctosim.jar`, runnable with
  `java -jar target/ctosim.jar FORM [options]`, with `ctosim.Cli` as its
  main class; its dependencies are copied to `target/lib/`, which the
  jar's manifest puts on its class path.
- `ctosim.cmd` at the repository root runs that jar with the Java of
  `JAVA_HOME` (or `java` on the `PATH`), passing its arguments through
  and returning the jar's exit status. It switches the console to the
  UTF-8 code page for the run and restores the previous one afterwards.

## Clarifications (answers to `10-cli.questions.md`)

All twelve assumptions were reviewed one by one and are confirmed. In
particular, the usage text and messages are free apart from what the spec
states (1); the converter may be replaced by a test double reached
through `--python` and `PYTHONPATH` (10); the CLI is checked against the
public pipeline it composes (11). In addition, `main` writes `out` and
`err` in UTF-8, so that file names with accents reach a calling program
intact.

## Amendment 1: unsatisfied constraints in the report and on `out`

A question that no answer could satisfy is almost always a mistake in
the form, and the user must see it without reading every warning. The
run now reports these questions in a section of their own, built from
`Submission.unsatisfiedConstraints()` (spec 07, Amendment 8). Everything
not mentioned here is unchanged; the warnings still list every case.

### In the run report

When at least one submission has an unsatisfied constraint, the report
holds a section placed after the `Enumerators:` line and before
`Files:`:

```
Unsatisfied constraints: <F>
  <field>, row <row>: <constraint>
    submissions (<k> of <N>): <s1>, <s2>, ...
    in submission <s1>: <name> = <value>; <name> = <value>
  ...
```

- The records of all submissions are grouped by question: two records
  concern the same question when their paths are equal once repeat
  indices are removed. `<F>` is the number of questions. The questions
  are listed in the order of their first record (by submission number,
  then in the order of that submission's records).
- `<field>` is the question's name. `, row <row>` gives the question's
  row in the XLSForm, from the field catalog entry whose `xpath` is the
  question's path without repeat indices; it is left out when the
  catalog has no such entry. `<constraint>` is the record's
  `constraint`, from the question's first record.
- `<k>` is the number of distinct submissions with a record for the
  question and `<N>` the number of submissions of the run. The
  submission numbers follow in increasing order, separated by `, `;
  after the twentieth, the list ends with `, ...`.
- The `in submission` line gives the `references` of the question's
  first record, in their order, as `<name> = <value>` separated by `; `,
  a value being written `(blank)` when it is the empty string. The line
  is left out when that record has no references.
- In every line of the section, each line break is replaced by a space.

When no submission has an unsatisfied constraint, the report has no
such section and is as before.

### On `out`

When the section is present, the run prints a third line on `out`,
after the two of "What a run does": it gives `<F>`, says that their
constraints could not be satisfied, names the questions in the order of
the section, separated by `, `, and names `run-report.txt`.

Clarification (Amendment 1): assumptions 13–17 of the questions file are
reviewed one by one and confirmed. In particular, the third line on `out`
has no exact sentence, only the stated content (13); questions are
grouped by their path without repeat indices, so equal names at
different paths stay distinct, and the catalog row is looked up by that
full path (14); isolated CR and LF both become spaces (15); a run
without records is unchanged in every respect (17).

## Amendment 2: fictitious attached files (`--fake-attachments`)

A run can replace the attached files the form reads but the media
directory lacks by fictitious ones (spec 12). Everything not mentioned
here is unchanged; without the option, a run is as before.

| Option | Value | Meaning |
|---|---|---|
| `--fake-attachments` | none | Build fictitious files for the attached files that are missing. |

With the option, after loading the form (step 4 of "What a run does"):

1. `FakeAttachments.of(form, seed)` is built with the run's seed.
2. When its `files()` is not empty, each file is written as
   `<output>/attachments/<name>.csv`, the CSV files of the media
   directory are copied there too (a file of the same name is not
   overwritten by a fictitious one, since only missing files are
   built), and the form is loaded again with that directory as its
   media directory.
3. Each question of `keyAnswers()` that the configuration does not name
   in `fields` is answered as if the configuration gave it
   `{"texts": <its keys>}`; when its keys are row numbers (`1` to `N`,
   a key looked up with an `int` field, spec 12), as if it gave it
   `{"min": 1, "max": N}` instead, since `texts` does not apply to an
   integer question (spec 05).

The run report then has, after the `Enumerators:` line (and before the
section of spec 10 Amendment 1, when there is one), the line
`Fictitious attachments: <name>.csv, <name>.csv` listing the files of
`files()` in their order, and the `Files:` list includes
`attachments/<name>.csv` for each, after the long files. The warning
`attached file <name>.csv not found` is not given for those files, and
`out` receives one more line, after the others, naming them and saying
that their content is invented.

Clarification (Amendment 2): assumptions 18–24 of the questions file are
reviewed one by one. 18, 19, 20, 22, 23 and 24 are confirmed; in
particular any entry naming a question in `fields` prevents its key
answers (22), and a write or copy failure is an output problem, status 1
(24). Assumption 21 raised a real gap: `texts` has no effect on an
integer question, so integer keys would never match their rows. Step 3
now gives such a question the range `1` to `N` of its keys; the test that
checked the `texts` semantics for integer keys is disputed accordingly.

## Amendment 3: form errors, made impossible to miss

Form errors (spec 07, Amendment 10) are mistakes in the form that would
block an enumerator. The run must make them obvious, so that the user
opens the report. Everything not mentioned here is unchanged.

### In the run report

When at least one submission has a form error, the report holds, right
after the `Enumerators:` line and before every other optional section
(Amendments 1 and 2), a section:

```
FORM ERRORS (an enumerator would be blocked): <F>
  <field>, row <row>: <message>
    submissions (<k> of <N>): <s1>, <s2>, ...
  ...
```

built as the section of Amendment 1: records grouped by the field's path
without repeat indices, `<F>` the number of fields, in the order of their
first record; `, row <row>` from the field catalog, left out when the
catalog has no entry; `<message>` the first record's message; the
submission list as in Amendment 1 (twenty numbers, then `, ...`).

### On `out`

When the section is present, `out` receives, after every other line, a
line starting with `FORM ERRORS:` that gives `<F>`, says that the form has
errors that would block an enumerator, names the fields in the order of
the section, separated by `, `, and names `run-report.txt`.

The exit status is still 0: the data are written.

Clarification (Amendment 3): assumptions 25–29 of the questions file are
reviewed one by one and confirmed. In particular, the `FORM ERRORS:` line
is checked for its prefix, the standalone count, the field names in
order, `run-report.txt` and the words "block" and "enumerator", and is
the last line of `out` (25); the report reproduces the first record's
message verbatim, records grouped by unindexed path in order of first
occurrence (26, 27); the submission lists hold only submissions with a
record, sorted numerically (28); the other sections, warnings, exports
and the exit status are unchanged, and a rerun without errors has no
section (29).

## Amendment 4: the fieldwork plan, and `--id`

A run now simulates its submissions through the fieldwork plan
(spec 13): step "Walk" of "What a run does" builds
`new Fieldwork(form, config)` and calls `walkAll()`, instead of calling
`FormWalker.walk(k)` for each `k`. The configuration warnings of the run
are those of `Fieldwork.configWarnings()`, and the plan's `warnings()`
are added after the submissions' own warnings. Everything else is
unchanged: the exports, the report and `out` are built from the
returned submissions as before.

| Option | Value | Meaning |
|---|---|---|
| `--id` | a question name | The question holding the survey id; replaces the configuration's `id` (spec 04, Amendment 4). |

- `--id` takes a non-empty name without leading or trailing white space;
  otherwise, or without a value, it is a usage error (status 2), as for
  the other options. Given twice, it is a usage error too.
- With `--fake-attachments`, the key answers (Amendment 2) are set before
  the plan is built, so that a key question named by the id takes its
  possible values from them (spec 13, "Survey ids").

Clarification (Amendment 4): assumptions 30–34 of the questions file are
reviewed one by one and confirmed: `--id` follows the name rule of spec
04 Amendment 4 and is checked before any input is read (30); the run is
compared with the public `Fieldwork` API on the same inputs (31); `--id`
changes nothing else, and the plan's configuration warnings take the
place of the walker's while its other warnings come last (32); key
answers of Amendment 2 are set before the plan is built, and an assigned
id is never blanked by the missing rate (33); runs are deterministic
across directories and time zones (34).

### Clarification of Amendment 4: fictitious files sized for the survey ids

With `--fake-attachments`, step 1 of Amendment 2 now builds
`FakeAttachments.of(form, seed, id, N)`, with the run's survey id
question (`--id` or the configuration's `id`, null when none) and number
of submissions (spec 12, Amendment 1).

Clarification of the sizing (Clarification of Amendment 4): assumptions
35–38 of the questions file are reviewed one by one and confirmed: the
effective seed, number of submissions and id (after `-n`, `-s` and `--id`)
are passed (35); sizing follows spec 12 Amendment 1 and its Clarification
(36); the CLI infers no id and resizes no existing media (37); the larger
files are those the run uses (38).

## Amendment 5: injected problems, `--problems`

A run can inject problems into the fieldwork and write their answer key
(spec 14). Everything not mentioned here is unchanged.

| Option | Value | Meaning |
|---|---|---|
| `--problems` | none | Inject problems: at the configuration's `problems` rates when it has them, at `ProblemRates.defaults()` otherwise (spec 04, Amendment 6). |

- Problems are injected when `--problems` is given or the configuration
  has `problems`. Given twice, `--problems` is a usage error (status 2).
- When problems are injected, the run writes `answer-key.csv` in the
  output directory: `AnswerKey.csv(fieldwork.problems())` (spec 14), as
  UTF-8 without byte-order mark. The `Files:` list of the run report
  names it right after the long files (and before the fictitious
  attachments, if any). Without problems, the file is not written.
- The run report holds, after the `Enumerators:` line and after the
  sections of Amendments 1 to 3, a line
  `Problems: <P> injected, listed in answer-key.csv`, where `<P>` is the
  number of distinct submissions in `problems()`; without problems, no
  such line.
- When problems are injected, `out` receives, after the line giving the
  number of warnings and before the lines of Amendments 1 to 3, one line
  that gives `<P>` and names `answer-key.csv`.

Clarification (Amendment 5): assumptions 39–44 of the questions file are
reviewed one by one and confirmed: problems are injected when the flag or
the configuration's `problems` is present, so all-zero rates still write
a header-only key and report 0, and the flag does not replace configured
rates (39); the `Problems:` line comes after the optional sections and
before `Files:`, and the `out` line is the third, with free wording around
the count and the file name (40); the run is compared with the public
`Fieldwork` and `AnswerKey` API (41); a run without problems leaves an
earlier `answer-key.csv` alone, and a key that cannot be written is
status 1 with no new report (42); the flag follows the stated parsing
rules only (43); conversion, warnings, UTF-8 and determinism rules extend
to the key, which follows spec 08's CSV text (44).

## Amendment 6: repaired blocks in the report

The report tells which blocked questions were repaired (spec 07, Amendment
14), and how, from `Submission.repairs()`. Everything not mentioned here is
unchanged.

When at least one submission has a repair, the report holds a section placed
before `Files:`, after the section of unsatisfied constraints when there is
one:

```
Repaired blocks: <F>
  <blocker>, row <row>
    submissions (<k> of <N>): <s1>, <s2>, ...
    <field> changed in <c> submissions; in submission <s>: <before> -> <after>
    ...
  ...
```

- Records are grouped by blocked question, as in Amendment 1 (paths without
  repeat indices); `<F>` is the number of these questions, in the order of
  their first record. `, row <row>`, `<k>`, `<N>` and the list of
  submissions follow the rules of Amendment 1.
- There is one line for each question changed for it (paths without repeat
  indices), in the order of their first record: `<c>` is the number of
  distinct submissions where it was changed; `<s>`, `<before>` and `<after>`
  are those of its first record, an empty value being written `(blank)`. It
  is always `submissions`, even for one.
- In every line of the section, each line break is replaced by a space.

Without a repair, the report has no such section. What the run prints on
`out` does not change.

Clarification (Amendment 6): questions 45 and 46 were reviewed one by one. The
names of the records are printed, and their paths without repeat indices serve
to group them and to find the row (45). CRLF, CR and LF each become one space
(46).

## Amendment 7: `--export-notes`

`--export-notes` (without a value; giving it twice is a usage error) sets
`exportNotes` (spec 04, Amendment 20), which the configuration file can also
set. The usage text names it. When the setting is on:

- the exports have the columns of the notes (spec 08, Amendment 4);
- the report has a section placed before `Files:`, after those of unsatisfied
  constraints and repaired blocks when they are there, provided the catalog has
  at least one `note` field:

```
Notes: <F>
  <note>, row <row>
    interview: shown in <k> of <N> submissions: <s1>, <s2>, ...
    final form: shown in <k> of <N> submissions: <s1>, <s2>, ...
  ...
```

- `<F>` is the number of `note` fields of the catalog. All are listed, in
  catalog order, including those that were never displayed; two notes of the
  same name at different places are two entries. `<row>` is the catalog's row.
- The first line counts the submissions where the note was `shown` at least
  once, the second those where it is `atEnd` at least once. The list of numbers
  follows the rules of Amendment 1; with `<k>` equal to 0, the line ends after
  `submissions`, without a colon.
- For a note inside a repeat, `submissions` is followed by
  ` (<i> of <m> repeat instances)`, where `<m>` is the number of records of the
  note over all submissions and `<i>` those that are true:
  `interview: shown in 3 of 50 submissions (4 of 131 repeat instances): 2, 7, 31`.

What the run prints on `out` does not change. Without the setting, the exports
and the report are as before.

Clarification (Amendment 7): questions 47 and 48 were reviewed one by one and
confirmed: a note in a repeat keeps its counts of instances when they are zero
(47); `--export-notes` turns the setting on whatever the configuration says, and
only two occurrences of the option are an error (48).

## Amendment 8: `--backcheck`

`--backcheck FORM` names the form of a back-check (`.xlsx`, or `.xml` with its
field catalog, as FORM of "Arguments"); giving it twice, or a name with another
extension, is a usage error. The usage text names it. The run then also
simulates the back-check (spec 15) of the submissions, after writing the
survey's own exports, which are the same as without the option.

- The back-check form is converted and loaded like the main form, with the
  same attached files: those of the media directory, or, with
  `--fake-attachments`, those of the output's `attachments` directory, to which
  the files that only the back-check form reads and that are missing are added.
  A failure is reported as for the main form, with exit status 1.
- Its files go to the directory `backcheck` of the output directory: the wide
  and long exports (spec 08), named after the back-check form's title;
  `form.xml` and `form.fields.json` when it was converted; `differences.csv`
  (`BackCheck.csv`); and, when possible, `ipabcstats.do` (below). They are
  listed in `Files:` as `backcheck/<name>`, in this order (wide, long,
  `differences.csv`, `ipabcstats.do`, `form.xml`, `form.fields.json`), just
  before `run-report.txt`.
- The report has a section placed just before `Files:`, after the others:

```
Back-check: <k> of <N> interviews checked, <title> (<form_id>, version <version>)
  compared: <q> questions, <c> differences
  type 1 (<q1>): <name>, <name>, ...
  type 2 (<q2>): ...
  type 3 (<q3>): ...
  type 3 because not classified (<u>): <name>, ...
  not compared (<x>): <name>, ...
  differences: <a> drawn, <b> from injected problems, <d> blank on one side, <e> other
```

  `<N>` is the number of submissions, `<q>` the number of shared questions
  that are not `exact` or are classified, other than the survey id: these are
  the **compared questions**. Each `type` line gives those of that type, by
  their name in the back-check form, in the form's order; `type 3` leaves out
  those that are not classified, which have their own line. `not compared`
  lists the other questions of the back-check form an enumerator answers,
  those that are not read-only nor computed. A line with a number of 0 ends
  after the parenthesis, without a colon. `<c>` counts the records of
  `differences` for the compared questions, and the last line shares them out
  by reason: `rate`, the problems, `blank`, `unplanned`.
- The warnings of `BackCheck` (configuration, then run), and those of the
  form's conversion and loading, come after the survey's own, each preceded by
  `back-check: `.
- `out` has one more line, after the one on warnings:
  `Back-check: <k> interviews checked, <c> differences; see backcheck/differences.csv`.

Without the option nothing changes. When the configuration has the `backcheck`
key and the option is not given, there is one warning that says that the
back-check needs its form (`--backcheck`).

### `ipabcstats.do`

A Stata do-file, in UTF-8, that compares the two wide exports with IPA's
command `ipabcstats`. Run with `backcheck` as the working directory, it:

- imports the two wide files, all variables as strings except those it
  computes; the survey's file is found from the do-file's place
  (`../<name>`);
- keeps, when several interviews have the same survey id, the first of the
  file;
- gives the main form's variables the names of the back-check's when they
  differ;
- makes numeric enumerator and back-checker variables, labelled with the
  usernames, and the `%tc` dates of submission;
- calls `ipabcstats` with the compared questions in `t1vars()`, `t2vars()` and
  `t3vars()` (each present only if it is not empty), `excludemissing`,
  `filename("ipabcstats.xlsx")`, `replace`, and the id, enumerators and dates;
- leaves the caller's working directory unchanged and writes nothing else in
  the output directory than `ipabcstats.xlsx`.

The variables given are the wide columns that both files have: one for each
instance in repeats. A column that Stata cannot import under its own name in
lower case, or that `ipabcstats` refuses (more than 29 characters), is left
out and named in a comment. The do-file is not written, with a warning that
says why, when the configuration has no survey id or no shared question
corresponds to it, when one of the forms has no `username` field, or when
there is nothing to compare.

Clarification (Amendment 8): questions 49–53 were reviewed one by one.
Confirmed: the survey id is never a compared question, so it is in `not
compared` even when it is classified, as are the unclassified exact questions,
those of `own` and the back-checker's (49); the four sources of warnings come
after the survey's, the configuration's before the run's, and nothing else is
fixed on their order (50); the do-file uses literal import paths and option
lists and direct renames (52); when the id has no match, the warning on the
missing do-file comes in addition to that of spec 15 (53). Decided: a file
invented only for the back-check is listed like the others, in the section on
fictitious attachments and in `Files:` (51).

## Amendment 9: `ipabcstats.do` without a `username` field

When one of the two forms has no `username` field, `ipabcstats.do` (Amendment
8) uses a question in its place: in the survey, `config.enumeratorQuestion()`
(spec 04, Amendment 22); in the back-check, the question `backchecker` of the
`backcheck` settings. The numeric variable is then labelled with that
question's values. A form with a `username` field is treated as before,
whatever the settings.

The question must be a column of the wide export that Stata imports under its
own name in lower case, outside repeats. The do-file can compare it as well
when it is also a compared question.

When a form has neither, the do-file is not written, and the warning also
names the setting that would help: `enumeratorQuestion` for the survey,
`backcheck.backchecker` for the back-check.

`enumeratorQuestion` applies to the survey only: it changes no answer of the
back-check, even when its form has a question of that name.

A back-check without an answer to the question that corresponds to the survey
id (left blank or not asked) is left out of the comparison made by
`ipabcstats.do`, as an interview without a survey id is.

Clarification (Amendment 9): questions 54–58 were reviewed one by one and
confirmed: a setting that names no usable question counts as absent (54); the
limit of 29 characters is for the compared variables only (55); the forms of
the commands that the tests recognize are `encode` or `egen group()` (56), and
`drop if` or `keep if` (57); an id that the back-check form does not accept is
answered as usual, so it can be blank (58).

## Amendment 10: a report that is enough to correct the form

Whoever corrects the form must find in the report, for each problem, where it
is, the expression at fault, the values that show it and what to change. This
amendment adds two problems (spec 07, Amendments 17 and 18), completes the
sections that exist, and covers the back-check's form. What is not mentioned
does not change; the lines added below come after those that each entry already
has, in the order given.

### Two new sections

They come right after `FORM ERRORS`, or in its place without one, in this
order. Grouping, rows, `<k>`, `<N>`, the lists of submissions, `(blank)` and line
breaks follow Amendment 1.

```
QUESTIONS WITHOUT ANY CHOICE: <F>
  <field>, row <row>: required, an enumerator would be blocked
    submissions (<k> of <N>): <s1>, <s2>, ...
    choice filter: <filter>
    search: <search>
    in submission <s>: <name> = <value>; ...
    to correct: <advice>
ANSWERS ERASED BY THE FORM: <F>
  <field>, row <row>: <value> is not always offered
    erased in submissions (<k> of <N>): <s1>, ...
    may be erased, depending on the order of calculations, in submissions (<k> of <N>): <s1>, ...
    would be erased if the enumerator came back, in submissions (<k> of <N>): <s1>, ...
    choice filter: <filter>
    in submission <s>, answer <answer>: <name> = <value>; ...
    choice <value>: <column> = <value>; ...
    choices read again by: <name>, row <row>; ...
    to correct: <advice>
```

- `QUESTIONS WITHOUT ANY CHOICE`: a question that was never required when it had
  no choice has `not required, left blank` instead. The details are those of its
  first record, or of its first required record when it has one. The `choice
  filter`, `search` and `in submission` lines are left out when they would be
  empty.
- `ANSWERS ERASED BY THE FORM`: the details are those of the question's first
  `ERASED` record, else its first `ORDER` record, else its first `RETURN`
  record; `<value>` is the first of its `lost`. Each of the three lists of
  submissions is there only when it has a submission. The `choice` and `choices
  read again by` lines are left out when they would be empty.

### Lines added to the existing sections

- `FORM ERRORS`: one line for each expression that the form has for the field, in
  this order and only for those it has: `    calculation: `, `    relevance: `,
  `    constraint: `, `    required: ` and `    read only: ` (these two only when
  they are not a constant), `    choice filter: `, `    repeat count: `; then
  `    to correct: <advice>`.
- `Unsatisfied constraints`: `    to correct: <advice>`.
- `Repaired blocks`: `    constraint: <constraint>` when the blocked question has
  one, then `    to correct: <advice>`.

Expressions are written as in the XLSForm, fields as `${name}` (spec 07,
Amendment 17), also in the `constraint` lines added here. The wording of the advice is free; it is one line, in English, that
names the field and says what to look at in the XLSForm. When the run has
fictitious attachments, the advice of `QUESTIONS WITHOUT ANY CHOICE` says that the
invented content of these files may be the cause.

### The back-check's form

With `--backcheck`, the problems found while simulating the back-check have the
same sections (`FORM ERRORS`, the two above, `Unsatisfied constraints`,
`Repaired blocks`), in this order, right after the `Back-check:` section. Their
first line starts with `Back-check form: `, for example
`Back-check form: Unsatisfied constraints: 2`. Rows are those of the back-check's
XLSForm, submission numbers and `<N>` those of the back-check's submissions.

### On `out`

- When there is a section `QUESTIONS WITHOUT ANY CHOICE`, one more line starts
  with that title and a colon, gives `<F>`, names the questions in the order of
  the section, and names `run-report.txt`; likewise for `ANSWERS ERASED BY THE
  FORM`. They come just before the `FORM ERRORS:` line, which stays the last, or
  at the end without one.
- When the back-check's form has at least one of these sections, one line that
  starts with `Back-check form:` says that it has problems and names
  `run-report.txt`, before the lines above.

Clarification (Amendment 10): questions 59-63 were reviewed one by one and
confirmed: the wording of the advice is free (59); any one of the five sections
is enough for the line about the back-check's form, which is given once (60);
choice columns are in the order of the filter, blanks as `(blank)` (61); the
cause is that of the recorded losses, and a repeat count that refers to a field
is shown as `${field}` (62); a repair always comes from a constraint, so its
line is always there today (63).

## Amendment 11: answers that are no longer offered

`ANSWERS ERASED BY THE FORM` (Amendment 10) follows spec 07, Amendment 19.

- The lists of submissions are, in this order and only when they have one:

```
    erased when the form is finalised, in submissions (<k> of <N>): <s1>, ...
    pre-filled but not offered, in submissions (<k> of <N>): <s1>, ...
    may be erased, depending on the order of calculations, in submissions (<k> of <N>): <s1>, ...
    kept although no longer offered (erased if the enumerator comes back), in submissions (<k> of <N>): <s1>, ...
```

- The details are those of the question's first record of the first of these
  causes that it has.
- The line `    search: <search>` comes after `choice filter`; either is left out
  when it would be empty.
- The advice says what fits the cause and stays free (Amendment 10).

## Amendment 12: the protection that suits each problem

The report also says how to program the form so that the problem cannot happen,
with text to copy into the XLSForm. A trial on a phone
(`samples/essai_terrain/FINDINGS_PROTECTIONS.md`) showed which protections work.

The entries below have, after `to correct:`, the lines that apply, in this order.
Expressions are written as in Amendment 10; `<field>` is the question.

```
    protection, choices sheet: fill in column <column> of choice <value>
    protection, required: yes
    protection, constraint: <constraint>
    protection, or a blocking note: calculate <field>_check with calculation <calculation>, then a note with required yes and relevance <relevance>
    protection, choices sheet: at least one choice for every value of <name>, <name>, ...
    protection, attached file: at least one row of <file> for every value of <name>, ...
```

### `ANSWERS ERASED BY THE FORM`

- `fill in column`: one line for each column that the entry's `choice <value>`
  line shows as `(blank)`.
- `required`: the question has an `erased`, `pre-filled` or `kept` list and is not
  always required (a `required` that is a condition, or none).
- `constraint` and `blocking note`: the question has a `kept` list, is not a
  `select_multiple`, and its `search()` has the form
  `search(<file>, 'matches', <column>, <value>)`, or the same with
  `, <filter column>, <filter value>` at the end.

The test of a searched answer `<x>` is

```
pulldata(<file>, <column>, '<key>', <x>) = <value>
```

- `<file>`, `<column>` and `<value>` are the arguments as written in the
  `search()` call; `<key>` is the column that the choices sheet gives as the
  value of the searched list.
- `<value>` is put in brackets unless it is one field, one number or one quoted
  text.
- With a filter column, ` and pulldata(<file>, <filter column>, '<key>', <x>) =
  <filter value>` follows.
- When the list also has ordinary choices, which `search()` always offers, ` or
  <x> = '<choice>'` follows for each, in the order of the list.

`<constraint>` is this test with `.` for `<x>`. When the question already has a
constraint, it is `(<present constraint>) and (<test>)`.
`<calculation>` is `if(<test>, 1, 0)` and `<relevance>` is
`${<field>} != '' and ${<field>_check} = 0`, with `${<field>}` for `<x>`.

### `QUESTIONS WITHOUT ANY CHOICE`

An entry that is `required` and whose `in submission` line has at least one field
and none that is `(blank)` has the line `at least one choice` when it has a choice
filter without `search()`, or `at least one row` when it has a `search()`. The
names are those of the `in submission` line, in its order; `<file>` is as in the
call, without its quotes.

The two sections of the back-check's form have the same lines. The advice after
`to correct:` stays free; when there is a `constraint` line, it says that being
required is not enough.

Clarification (Amendment 12): questions 67-69 were reviewed one by one and
confirmed: blank cells in the order of the `choice` line (67); the rule on brackets
applies to the value and to the filter value (68); the wording on required is free
(69).

## Amendment 13: blocking notes, and a check of the attached file

### `NOTES THAT BLOCK THE FORM`

The records of spec 07, Amendment 21 have a section right after `ANSWERS ERASED BY THE
FORM`, or in its place without one. Grouping, rows, counts, `(blank)` and line breaks
follow Amendments 1 and 10.

```
NOTES THAT BLOCK THE FORM: <F>
  <note>, row <row>: required and still shown at the end, the form cannot be finalised
    submissions (<k> of <N>): <s1>, <s2>, ...
    relevance: <relevance>
    in submission <s>: <name> = <value>; ...
    to correct: <advice>
```

The details are those of the note's first record; `relevance` and `in submission` are
left out when they would be empty. The wording of the advice is free (Amendment 10).

- The back-check's form has the same section, at the same place among its own.
- On `out`, one more line, like those of Amendment 10 for the two other sections, starts
  with `NOTES THAT BLOCK THE FORM:`, gives `<F>`, names the notes and names
  `run-report.txt`. It comes right after the line `ANSWERS ERASED BY THE FORM`, or in its
  place. The section counts for the line `Back-check form:`.

### Codes that go with several values

`pulldata()` reads the first row that has a code. The test of Amendment 12 is right only
when all the rows of the file that have the same `<key>` also have the same value in
`<column>`, and in `<filter column>` when there is one. Rows with a blank `<key>` do not
count. When this does not hold, the lines `constraint` and `or a blocking note` are
replaced by one line for each of these columns that has several values, in this order:

```
    protection, attached file: give each <key> one value of <column> only; <code> has <value>, <value>
```

`<key>` and the column names have no quotes; `<code>` is the first one, in the order of
the file, that has several values in this column, and the values are its first two
different ones in the same order, a blank as `(blank)`. The advice then says why there is
no constraint to copy, and still that being required is not enough.

The lines of Amendment 12 stay when the file cannot be checked: it is one of the
fictitious attachments, whose content is invented (the advice then says to check with the
real file that each code has one value only), or its name or a column is not a quoted
text in the call.

Clarification (Amendment 13): questions 70-72 were reviewed one by one and confirmed.
The first code is the one whose first row comes first in the file, whatever `sortby`
says, which only orders the choices displayed (70). A name or a column that is not a
quoted text can change during the interview: the whole search is then not checked and
keeps the lines of Amendment 12 (71). The wording of the advice stays free (72).

## Amendment 14: what does not follow a correction

Two ways of writing a form leave the data wrong when the enumerator changes an
earlier answer, without any message (`samples/essai_fidelite/FINDINGS.md`): a
question filled in by a calculation that is not read only keeps its first value,
and a repeat whose count goes down keeps its extra instances, which are still
displayed and counted by `sum()` and `join()`. The report names every place of the
form at risk, whether or not it happened in the run, with the protection to use.

A new section comes right after `NOTES THAT BLOCK THE FORM`, or in its place
without one. Rows, line breaks and the writing of expressions follow Amendments 1
and 10. It is absent when nothing is at risk.

```
ANSWERS THAT DO NOT FOLLOW A CORRECTION: <F>
  <question>, row <row>: filled in once from other answers, and can be changed
    calculation: <calculation>
    depends on: <name>, row <row>; <name>, row <row>; ...
    protection, read only: yes
    to correct: <advice>
  <repeat>, row <row>: its extra instances stay when the count goes down
    repeat count: <count>
    depends on: <name>, row <row>; ...
    protection, inside the repeat: a group around all its questions with relevance index() <= <count> (not yet tried on SurveyCTO)
    to correct: <advice>
```

- **Questions**: those of spec 07, Amendment 25 (a calculation, and not always read
  only), when `depends on` is not empty.
- **Repeats**: those with a count, when `depends on` is not empty. Two kinds are left
  out: a repeat whose count depends on a question inside it, and a repeat already
  protected, that is, one where each question that is not read only has a relevance
  that calls `index()` or `position()`, its own or that of a group around it inside
  the repeat.
- `depends on`: the questions that the enumerator can answer and that the expression
  refers to, directly or through fields that follow their calculation (`calculate`,
  `calculate_here`, read-only questions), in form order, each once. A question with
  a calculation that can be changed is listed itself and not followed further.
- `<F>` is the number of entries. Questions and repeats are together, in form order.
- In the protection, `<count>` is in brackets unless it is one field or one number.
- The wording of the advice is free (Amendment 10).

The back-check's form has the same section, at the same place among its own. This
section says what may happen, not a problem met in the run: it adds no line on `out`
and does not count for the line `Back-check form:`.

Clarification (Amendment 14): questions 73-77 were reviewed one by one and confirmed:
the brackets are ordinary ones around the whole count, in the protection line only, and
a field of the survey that holds the count is one field (73); a question that is read
only under a condition can be changed (74); a repeat without any question to answer is
left out, and any call of `index()` or `position()` in these relevances is enough (75);
questions are told apart by their paths, so a name can appear twice with two rows (76);
the wording of the advice is free (77).

## Amendment 15: a relevance on the repeat itself protects it

Two protections were tried on SurveyCTO, on a phone and on the web
(`samples/essai_fidelite/FINDINGS.md`). With the group of Amendment 14 inside the repeat,
the extra instance is no longer displayed and its answers are blank, but `count()` of the
repeat still counts it. With the same condition in the relevance of the repeat itself, the
extra instance is no longer displayed, exported nor counted, and its answers come back if
the count goes up again. The report now recommends the second one.

For a repeat, the line of the protection becomes:

```
    protection, relevance of the repeat: index() <= <count>
```

- `<count>` is written as in Amendment 14. The words `(not yet tried on SurveyCTO)` are no
  longer anywhere in the report.
- A repeat whose own relevance calls `index()` or `position()` is protected too, and left
  out. Those that Amendment 14 leaves out still are; the relevance of a group around the
  repeat protects nothing.
- When the repeat already has a relevance, the advice says to add the condition to it with
  `and`.
- Nothing else of Amendment 14 changes, the back-check's form included.

## Amendment 16: what always stays blank

Two settings are accepted by SurveyCTO's server but always give a blank, without any
message (`samples/essai_fidelite/FINDINGS.md`). A new section names every place of the
form that has one, whether or not it was met in the run. It comes right after `ANSWERS THAT
DO NOT FOLLOW A CORRECTION`, or in its place without one, and is absent when there is
nothing to say. Rows, line breaks and the writing of expressions follow Amendments 1
and 10.

```
WHAT ALWAYS STAYS BLANK: <F>
  <question>, row <row>: never displayed, so the enumerator never answers it
    appearance: <appearance>
    to correct: <advice>
  <field>, row <row>: refers to one instance with brackets, which gives a blank
    <column>: <expression>
    to correct: <advice>
```

- **Never displayed**: questions of type `date` or `time` whose appearance contains the
  word `background`, without a calculation (spec 07, Amendment 26).
- **Brackets**: fields, groups and repeats with an expression where a reference to a field
  inside a repeat, not to a group or a repeat, is directly followed by brackets that hold
  only a whole number or only a name: `${age}[2]`, `${age}[position]`. Blanks around the
  brackets and inside them are ignored, and texts between quotes are not read. There is one
  line `<column>: <expression>` for each such expression, with the names and the order of
  Amendment 10.
- `<F>` is the number of entries, in form order. A question that is in both cases has
  two entries, the first kind first.
- The advice for brackets names `indexed-repeat()`. Its wording is otherwise free, as is
  the other one.

The back-check's form has the same section, at the same place among its own. As in
Amendment 14, the section adds no line on `out` and does not count for the line
`Back-check form:`.

In the section `Unsatisfied constraints`, the advice for an `integer` question also says
that at most 9 digits can be typed in such a question, and names the type `text` for
longer numbers.

Clarification (Amendment 16): questions 78-80 were reviewed one by one and confirmed: `0`
and `member_2` count (78); the expression of a count belongs to the repeat only (79); the
advice of the new section need not repeat the name (80).

## Amendment 17: the language, and filters on an unknown column

### `--language NAME`

`--language NAME` sets `language` (spec 04, Amendment 23), and replaces that of the
configuration file. An invalid name, a missing one or the option given twice is a usage
error. The usage text names it. It applies to the back-check's form too, each form being
compared with its own languages. When the language is set, the run report has a line
`Language: <name>` right after the line `Seed:`.

### Choice filters on a column that does not exist

SurveyCTO accepts a `choice_filter` that names a column absent from the `choices` sheet,
`value` included, which cannot be used in a filter (tried on SurveyCTO). Such a column is
always blank: `value != ${crop}` keeps every choice, `value = ${crop}` keeps none. A new
section names every such filter of the form, whether or not it was met in the run. It comes
right after `WHAT ALWAYS STAYS BLANK`, or in its place without one, and is absent when there
is nothing to say.

```
CHOICE FILTERS ON AN UNKNOWN COLUMN: <F>
  <question>, row <row>: <column>, <column> cannot be used in a filter and is always blank
    choice filter: <expression>
    to correct: <advice>
```

- A column is a name that the filter uses as such: not a `${field}`, a function, an
  operator or a text between quotes. It is unknown when no row of the question's list has
  it in the converted form. Columns are listed once each, in the order of the filter.
- `<F>` is the number of questions, in form order. Rows, line breaks and the writing of
  expressions follow Amendments 1 and 10.
- The advice for `value` says to copy the values into another column and to filter on that
  one. Its wording is otherwise free.
- The back-check's form has the same section, at the same place among its own. As in
  Amendment 14, the section adds no line on `out` and does not count for the line
  `Back-check form:`.

Clarification (Amendment 17): question 82 is confirmed: `Language:` gives the name as it was
asked for, and each form that lacks the language has its own warning.

## Amendment 18: repeat instances that change subject

In a form filled in on SurveyCTO, a repeat asks questions about each product ticked in an
earlier question, found with `selected-at(${products}, index() - 1)`. When a product is
unticked, the next one takes its instance and the answers already given there. ctosim does
the same; the report now says it.

The section `ANSWERS THAT DO NOT FOLLOW A CORRECTION` (Amendment 14) has one more kind of
entry:

```
  <repeat>, row <row>: its answers move to another choice when a choice is unticked
    <column> of <field>, row <row>: <expression>
    depends on: <name>, row <row>; ...
    protection, one instance for each choice of the list: relevance selected(${<name>}, <code of the instance>) (not yet tried on SurveyCTO)
    to correct: <advice>
```

- It concerns a repeat with at least one question that the enumerator can answer, and at
  least one expression of the repeat, or of a field or group inside it, where
  `selected-at()` has a `select_multiple` question outside the repeat as its first argument,
  and a call of `index()` or `position()` in its second one.
- There is one line `<column> of <field>` for each such expression, in form order, with the
  names of Amendment 10. An expression of an inner repeat belongs to that repeat only.
- `depends on` names these `select_multiple` questions, in form order, each once. The
  protection line uses the first one, and `<code of the instance>` is written as it stands.
- A repeat can also have the entry of Amendment 14, which then comes first. `<F>` counts
  both.
- The advice says to repeat over all the choices of the list, with an instance code that
  depends on `index()` only. Its wording is otherwise free.
- The back-check's form is treated as in Amendment 14.

Clarification (Amendments 15 and 18): questions 81, 83 and 84 were reviewed one by one. "No
longer anywhere in the report" in Amendment 15 is about the protection of a count: the
protection of Amendment 18, not tried yet, does have the words `(not yet tried on
SurveyCTO)` (81). The expressions of one row are in the order of Amendment 10, one line for
each expression (83); the advice is free prose with the content required (84).

## Amendment 19: instances that are never asked

Trials on a phone and on the web (`samples/essai_fidelite/FINDINGS.md`): SurveyCTO makes the
instances of a repeat one after the other, and stops at the first one that the relevance of the
repeat hides. The next ones are never made, so their questions are never asked, without any
message.

### The protection of Amendment 18

It put the condition on the repeat, which loses answers in this way. Its line becomes:

```
    protection, inside the repeat: a group around all its questions with relevance selected(${<name>}, <code of the instance>)
```

The words `(not yet tried on SurveyCTO)` are gone. The advice still says to repeat over all the
choices of the list, with an instance code that depends on `index()` only. It also says that the
condition must not be on the `begin repeat` row, and that `count()` of the repeat then counts all
the choices, ticked or not. The protection of a count (Amendment 15) does not change: it hides
only the last instances.

### A new section

It comes right after `ANSWERS THAT DO NOT FOLLOW A CORRECTION`, or in its place without one, and
is absent when there is nothing to say. Rows, line breaks and the writing of expressions follow
Amendments 1 and 10.

```
REPEAT INSTANCES THAT MAY NEVER BE ASKED: <F>
  <repeat>, row <row>: the instances after a hidden one are never asked
    relevance: <expression>
    protection, inside the repeat: a group around all its questions with this relevance
    to correct: <advice>
```

- It concerns a repeat with a count and at least one question that the enumerator can answer,
  whose own relevance depends on the instance: it calls `index()` or `position()`, or refers to a
  field inside the repeat.
- A relevance that can only hide the last instances is left out: one comparison `index() <= X`,
  `index() < X`, `X >= index()` or `X > index()`, where `X` does not depend on the instance, alone
  or joined with `and` to conditions that do not depend on the instance or are such comparisons.
  `position(...)` counts as `index()`; brackets around a comparison or around the whole do not
  matter.
- `<F>` is the number of entries, in form order. A repeat can also have an entry in the section
  before.
- The advice says that `count()` of the repeat then counts the hidden instances too. Its wording is
  otherwise free.
- The back-check's form has the same section, at the same place among its own. As in Amendment 14,
  the section adds no line on `out` and does not count for the line `Back-check form:`.

### Answers erased by a filter that changes by itself

In `ANSWERS ERASED BY THE FORM`, for a question whose filter changes by itself (spec 07, Amendment
28), the advice says to keep the value in a calculated field with `once()` and to use that field in
the filter. The other lines of the entry do not change.

Clarification (Amendment 19): questions 85 and 86 were reviewed one by one and confirmed. The
check is made on the form, whatever the count and the answers of the run (85); tests may look for
the subjects that the advice must cover, not for its sentences (86). A relevance of a repeat that
refers to the repeat itself (`.`) or to a field inside it is refused by the form engine as a cycle:
such a form is not simulated, so the section never has to show one.

## Amendment 20: an answer that its list has

In `ANSWERS ERASED BY THE FORM`, the advice says that the choice list has no choice `<value>`, and
to add it, only when no row of the question's list has this value. When a row has it, the advice is
the one for the cause of the entry, also when the filter uses no column of the list, such as
`random() < 0.5` or `${consent} = 'yes'`; the entry then has no `choice <value>` line. The advice
of Amendment 19 on filters that change by themselves is added in both cases. The other lines do not
change.

Clarification (Amendment 20): questions 87 and 88 were reviewed one by one and confirmed. The
advice stays free: tests look for its subjects (87). With several values lost, the first one, which
the entry names, decides (88).

## Amendment 21: conditions that do not do what they say

A review of 53 forms found conditions that the form accepts without any message and that lose
questions or answers. Four new sections name them. Each is about the form itself, whether or not
it was met in the run, and is absent when there is nothing to say. They come in the order below,
right after `CHOICE FILTERS ON AN UNKNOWN COLUMN`, or in its place without one. Rows, line breaks
and the writing of expressions follow Amendments 1 and 10; `<F>` is the number of entries, in form
order.

The first, third and fourth are about the relevance of an **element that is displayed**: a
question, a note, a group or a repeat with at least one question or note inside. Only the element's
own relevance is read, not that of the groups around it. Calculated fields and hidden ones have no
entry.

### A question that is never displayed

```
QUESTIONS THAT CAN NEVER BE DISPLAYED: <F>
  <element>, row <row>: its relevance is never true
    relevance: <expression>
    no choice <value> in <question>, row <row>: its choices are <value>, <value>, ...
    to correct: <advice>
```

- The relevance **expects a missing choice** where `${question} = <value>` (in either order) or
  `selected(${question}, <value>)` has a fixed value, a text between quotes or a number, that the
  question cannot hold. The question is a `select_one` or a `select_multiple` with its choices in
  the `choices` sheet, without `search()` and without a calculation, and no row of its list has this
  value, whatever its choice filter; `1` and `1.0` are the same value. An empty text is never
  missing, nor a value that the question has as its default. With `=`, a text of several words is
  missing when one of its words is.
- An element has an entry when its relevance cannot be true because of the missing choices it
  expects, whatever the value of everything else in it, `and`, `or`, `not()` and brackets being read
  as usual. So `${a} = 9 or ${b} = 1` has no entry when only `9` is missing, and neither has a
  relevance that is never true for another reason, such as `false()` or `1 = 2`.
- There is one line `no choice` for each question and missing value of the relevance, in its order,
  each once. The choices are the distinct values of the list, in its order, at most ten; `...` follows
  when there are more.
- The advice says to correct the value in the relevance or to add the choice to the list. When the
  missing value is the label of a choice of the list, in any language, upper and lower case being the
  same, it gives the value of this choice, to be used instead. Its wording is otherwise free.

### Choices that share a value

```
CHOICES THAT SHARE A VALUE: <F>
  <list>, used by <question>, row <row>; ...
    value <value>: <label> | <label>
    to correct: <advice>
```

- It concerns a list of the `choices` sheet with a value that several of its rows have, when at least
  one `select_one` or `select_multiple` question uses it without a choice filter and without
  `search()`. These questions are named, in form order, at most five; `and <n> more` follows, as the
  last one, when there are more.
- There is one line `value` for each such value, in the order of the list, with the labels of its rows
  in the form's default language, in order. A reference to a field is written `${name}`, and a row
  without a label has an empty one. When all the labels of a value are the same, the line is
  `value <value>: <label> (<n> times)`.
- Entries are in the order of the first question named.
- The advice says, when a value has different labels, that these answers cannot be told apart in the
  data and that each choice needs its own value; when a value has the same label several times, that
  the choice is displayed several times and that the extra rows are to be removed. It says both when
  both are met. Its wording is otherwise free.

### A relevance that depends on a later question

```
RELEVANCES THAT DEPEND ON A LATER QUESTION: <F>
  <element>, row <row>: decided by an answer that is given after it
    relevance: <expression>
    depends on: <question>, row <row>; ...
    to correct: <advice>
```

- It concerns an element whose relevance refers, directly or through calculated fields, to a question
  that the enumerator can answer and that comes after the element in the form. `depends on` names
  these later questions only, in form order, each once.
- A later question is left out when it has a default or a calculation; when it is in the same group
  displayed on one screen (appearance `field-list` or `table-list`) as the element; and when the
  expression that refers to it does so only inside `indexed-repeat()`, which reads another instance.
- The advice says that the element is passed before the answer is known, and to move it after this
  question. Its wording is otherwise free.

### `=` on a question with several answers

```
CONDITIONS THAT EXPECT A SINGLE TICKED CHOICE: <F>
  <element>, row <row>: compares a select_multiple question with one value
    relevance: <expression>
    depends on: <question>, row <row>; ...
    instead of ${<question>} = <value>: selected(${<question>}, '<value>')
    to correct: <advice>
```

- It concerns a relevance that compares a `select_multiple` question with a fixed value of one word,
  with `=` or `!=`, in either order.
- A comparison is left out when no row of the question's list has the value (the first section is
  about these), or when the value can only be ticked alone: the question's own constraint calls
  `count-selected()` and has this value, as a number or as a text.
- There is one line `instead of` for each different comparison, in the order of the relevance, written
  with the question first and the value as it stands. For `!=`, it gives
  `not(selected(${<question>}, '<value>'))`.
- `depends on` names the questions compared, in form order, each once.
- The advice says that the comparison is false (`=`) or true (`!=`) as soon as another choice is ticked
  too, and that it is right when this is what is wanted. Its wording is otherwise free.

The back-check's form has the same four sections, at the same place among its own. As in Amendment
14, they add no line on `out` and do not count for the line `Back-check form:`.

Clarification (Amendment 21): questions 89 to 92 were reviewed one by one and confirmed. A `no choice`
line gives the value without quotes, and only the words that are missing (89). `'b' = ${x}` and
`${x} = 'b'` are the same comparison, `=` and `!=` are not, and the value is written on the left as in
the form (90). Two questions with the same name at different places are two questions (91). The advice
is free prose with the content required (92).
