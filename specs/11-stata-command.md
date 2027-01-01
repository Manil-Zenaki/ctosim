# Spec 11 — Stata command `ctosim`

## Purpose

Let Stata users simulate a SurveyCTO form without leaving Stata: one
command runs the simulator (spec 10) with the Java that Stata ships and
the Python that Stata is configured with, then loads the simulated data,
either with a plain import or with the form's SurveyCTO import do-file,
so that the data arrives exactly as the real data will.

Language: Stata (ado-file), Stata 16 or newer. Files under `stata/`:
`ctosim.ado` (the command), `ctosim.sthlp` (its help), `ctosim.pkg` and
`stata.toc` (for `net install`).

## Syntax

```
ctosim using FORM [, n(#) seed(#) config(filename) saving(dirname)
                     media(dirname) server(name) dofile(filename)
                     replace clear]
```

`FORM` is a SurveyCTO XLSForm (`.xlsx`) or a converted XForm (`.xml`,
with its `.fields.json` beside it), as for the command line (spec 10).
Paths may be relative to the current working directory and may contain
spaces (quoted).

| Option | Meaning | Default |
|---|---|---|
| `n(#)` | number of submissions, an integer from 1 to 1 000 000 | the configuration's |
| `seed(#)` | seed, an integer | the configuration's |
| `config(filename)` | simulation configuration (spec 04) | none (defaults) |
| `saving(dirname)` | output directory | `ctosim-out/<FORM's file name without extension>`, relative to the current working directory |
| `media(dirname)` | attached files (CSV files read by `pulldata()`) | FORM's directory |
| `server(name)` | server name in attachment URLs | `example` |
| `dofile(filename)` | a SurveyCTO import do-file to load the data with (below) | none: plain import |
| `replace` | allow writing into an output directory that already holds a run | |
| `clear` | allow replacing the data in memory | |

The options are passed to the simulator as the command line's `-n`,
`-s`, `-c`, `-o`, `-m` and `--server` (spec 10).

## What the command does

1. **Checks, before running anything**, and stops with the error code
   given:
   - the data in memory have changed since last saved (`c(changed)` is 1)
     and `clear` is not given: error 4 (Stata's usual "no; dataset in
     memory has changed since last saved");
   - FORM does not exist: error 601; it ends neither in `.xlsx` nor in
     `.xml` (any case): error 198;
   - `config()` or `dofile()` names a file that does not exist: error 601;
   - the output directory already contains a `run-report.txt` and
     `replace` is not given: error 602;
   - `n()` or `seed()` is not an integer, or `n()` is outside 1 to
     1 000 000: error 198 (or the error `syntax` gives for a malformed
     option);
   - the simulator, Java or (for an `.xlsx` FORM) the converter or Python
     cannot be found (below): error 601, with a message saying what is
     missing and how to provide it.
2. **Runs the simulator** with the resolved Java, FORM and options, and
   shows its messages in the Results window. When the simulator exits with
   status 2 the command stops with error 198; with any other non-zero
   status, with error 498. In both cases the simulator's own error
   messages are shown first, and the data in memory are unchanged.
3. **Shows the run's warnings**: the number of warnings, then each
   warning line of `run-report.txt` (spec 10), one per line.
4. **Loads the data**, replacing the data in memory:
   - **without `dofile()`**: the wide CSV file (spec 08) is imported as
     `import delimited` does with `varnames(1)`, `encoding("utf-8")` and
     `bindquotes(strict)`: one observation per submission, one variable
     per column, Stata's default variable naming and type guessing;
   - **with `dofile()`**: the do-file is run (as `run` does: its output is
     not shown) with the output directory as the current working
     directory, so that a SurveyCTO import template finds the CSV file it
     names. The current working directory is restored afterwards, also
     when the do-file fails; an error in the do-file stops the command
     with that error's code. The data in memory are then what the
     do-file left.
5. **Returns** in `r()`:
   - `r(N)`: the number of submissions simulated;
   - `r(warnings)`: the number of warnings;
   - `r(seed)`: the seed used (a scalar);
   - `r(form_id)`: the form id;
   - `r(outdir)`: the output directory, as an absolute path;
   - `r(wide)`: the wide CSV file's absolute path;
   - `r(report)`: `run-report.txt`'s absolute path.

The values of `r(N)`, `r(warnings)`, `r(seed)` and `r(form_id)` are those
of the run report.

## Finding the programs

- **Simulator.** The file named by the environment variable
  `CTOSIM_JAR` when it is set and not empty; otherwise `ctosim.jar`
  found along the ado-path (where `net install` puts it).
- **Java.** The Java that Stata uses (`java query` gives its home): its
  `bin/java` (`bin\java.exe` on Windows).
- **Converter** (`.xlsx` FORM only). The file named by the environment
  variable `CTOSIM_CONVERTER` when it is set and not empty; otherwise
  `ctosim_converter.zip` found along the ado-path. It is an archive of the
  converter and its libraries, made importable by the simulator's Python.
- **Python** (`.xlsx` FORM only). The Python that Stata is set to use
  (`python query`), or, when Stata has none set, the one named by
  `CTOSIM_PYTHON`. When none is found the command stops with error 601
  and says to run `python set exec`.

## Determinism

Two runs with the same FORM, options, configuration and attached files
write the same files and load the same data (as the command line
guarantees, spec 10).

## Help file

`ctosim.sthlp` documents the syntax, every option, the two ways of
loading the data, the stored results, the programs needed (Stata's Java;
a Python for XLSForms), one example of each loading mode, and how to
report a problem: by e-mail to `mzenaki@alum.mit.edu`, with a subject
starting with `[ctosim]`, giving the command typed, the Stata version
(`about`), ctosim's version (the help file's) and the run report when
there is one.

## Packaging (not covered by unit tests)

- `scripts/build-stata-package.ps1` builds `target/stata-package/` with
  `ctosim.ado`, `ctosim.sthlp`, `ctosim.pkg`, `stata.toc`, `ctosim.jar`
  (the simulator in one file, with its dependencies) and
  `ctosim_converter.zip` (the converter and its libraries, all pure
  Python).
- That directory is published on the branch `stata-package` of the
  project's public GitHub repository; users install with
  `net install ctosim, from("https://raw.githubusercontent.com/Manil-Zenaki/ctosim/stata-package/") replace`
  and update with `ado update ctosim, update`.

## Tests

Tests are do-files under `src/test/stata/`, run in batch mode by
`scripts/stata-tests.ps1` with `stata/` on the ado-path and
`CTOSIM_JAR` / `CTOSIM_CONVERTER` pointing to the files built by
`scripts/build-stata-package.ps1`. A test passes when its do-file runs to
the end without error.

## Clarifications (answers to `11-stata-command.questions.md`)

The eleven points were reviewed one by one. Assumptions 1–8, 10 and 11 are
confirmed; in particular a simulator test double reached through
`CTOSIM_JAR` is a valid way to test the command (4), and relative
`dofile()` paths are resolved from the caller's directory (6). Point 9 is
superseded by Amendment 1 for Java.

## Amendment 1: which Java, and batch mode

The simulator needs **Java 17 or newer**. Stata 18 and later ship one;
Stata 16 and the first releases of Stata 17 ship Java 11. The "Java" rule
of "Finding the programs" is replaced by:

- **Java.** The first of these that exists and is a Java 17 or newer:
  1. the executable named by the environment variable `CTOSIM_JAVA`, when
     it is set and not empty (it is then used only if it is Java 17 or
     newer);
  2. the Java that Stata uses (`java query`);
  3. `bin/java` (`bin\java.exe` on Windows) under the environment
     variable `JAVA_HOME`, when it is set and not empty;
  4. `java` found on the system path.

  When none is found, the command stops with error 601 before running
  anything, with a message saying that ctosim needs Java 17 or newer, the
  version of Stata's own Java, and how to provide one (install a free Java
  17 such as Eclipse Temurin, or set `CTOSIM_JAVA` to its `java`
  executable).

In addition:

- **Helper.** The command also uses its helper `ctosim_bridge.jar`,
  installed with it and found along the ado-path. It is not the
  simulator: `CTOSIM_JAR` does not replace it. When it is missing, the
  command stops with error 601 saying to reinstall the package.
- **Batch mode.** The command works the same in an interactive session
  and in a do-file run in batch mode (`stata /e do file.do`), on Windows
  included (where Stata ignores `shell` in batch mode).

Clarification (Amendment 1): the questions recorded for Amendment 1
(A1–A4) are reviewed one by one and confirmed.

## Amendment 2: the converter's installed name

`net install` copies only the file types Stata knows (ado-files, help
files, jars, Python files, ...) and silently skips a `.zip` file. The
converter archive is therefore installed as `ctosim_converter.jar` (a jar
is a zip archive, and Python imports from it the same way). The
"Converter" rule of "Finding the programs" becomes:

- **Converter** (`.xlsx` FORM only). The file named by the environment
  variable `CTOSIM_CONVERTER` when it is set and not empty; otherwise
  `ctosim_converter.zip` found along the ado-path; otherwise
  `ctosim_converter.jar` found along the ado-path. Whatever its name, it
  is made importable by the simulator's Python.

The package lists `ctosim_converter.jar` (the same archive).

Clarification (Amendment 2): the questions recorded for Amendment 2
(B1–B4) are reviewed one by one and confirmed.

## Amendment 3: use cases in the help file

The help file is where Stata users learn the command; it now shows what
the simulator can do, from the simplest call to realistic data. The
rules of "Help file" above still apply; this amendment adds to them.

### Examples

The section **Examples** holds two parts, titled **Basic examples** and
**Advanced examples**. Each example is a short sentence saying what it
does, followed by the command(s) in `{cmd:}` form. Together they show:

- Basic: simulating a form and importing the data as plain data (`n()`,
  `seed()`, `clear`); loading them with SurveyCTO's import do-file
  (`dofile()`, `replace`); choosing the output directory (`saving()`);
  a form with attached CSV files (`media()`); reading the stored results
  (`return list`, `r(N)`, `r(warnings)`) and opening the run report
  (`type "\`r(report)'"`).
- Advanced: a configuration file (`config()`) that fixes a value,
  restricts a range, weights the choices of a question and changes the
  missing rate; realistic data with household **profiles**, a
  **distribution** (normal or lognormal), **conditional rules** (`when`
  with `if`), a computed answer (`expr`), a survey **area** and **text
  pools**; several data sets with different seeds in a loop, to test
  analysis code on more than one sample; and checking with `assert` that
  an answer respects the form's constraint.

Every configuration used in an example is shown in full, as JSON, in
the help file, and uses only keys of spec 04.

### Configuration

The section **Configuration** names every top-level key and every
field-override key of spec 04 (including `profiles`, `area`,
`textPools`, `distribution`, `when`, `if` and `expr`), with one line each
on what it does, and says that generated answers always satisfy their
question's constraint when it can be satisfied, and that text questions
named like `resp_name`, `phone_number`, `email` or `other_specify` get
plausible answers without any setting.

## Amendment 4: unsatisfied constraints

The run report may now hold a section `Unsatisfied constraints:` (spec
10, Amendment 1): questions that no answer could satisfy, usually a
mistake in the form. The command makes it stand out. Everything not
mentioned here is unchanged.

- Before the warnings of step 3, when the report holds that section,
  the command shows each line of it (its first line included), one per
  line, in red (`display as error`), without stopping: the command goes
  on and loads the data as before.
- Step 5 also returns `r(unsatisfied)`: the number on the section's
  first line, or 0 when the report has no such section.
- The help file documents `r(unsatisfied)` among the stored results and
  says what the section means: those questions were left blank because
  no answer met their constraint, which usually means a constraint that
  cannot hold given the answers it refers to, and the form should be
  checked.

Clarification (Amendment 4): assumptions D1–D5 of the questions file are
reviewed one by one and confirmed. In particular, `r(unsatisfied)` counts
questions, as the section's first line does (D1); indentation is free,
each section line is shown once, in report order, in the error style,
before the warning count (D2); loading and a failing do-file behave as
before (D3); the help file is checked for its content, not an exact
sentence (D4).

## Amendment 5: option `fakepreload`

The option `fakepreload` runs the simulator with `--fake-attachments`
(spec 10, Amendment 2): missing preloaded files are replaced by
fictitious ones. Everything not mentioned here is unchanged.

- Without the option, the command is as before.
- With it, the command also returns `r(fakepreload)`: the file names of
  the report's `Fictitious attachments:` line, separated by spaces (an
  empty macro when the line is absent), and shows that line before the
  warnings.
- The help file documents the option: what it does, that the values are
  invented and only follow the form's own use of the files, that it is
  meant for testing a form or analysis code when the real preload is not
  available, and that the files are written under `attachments/` in the
  output directory, where they can be read or edited and reused with
  `media()`.

Clarification (Amendment 5): assumptions E1–E5 of the questions file are
reviewed one by one and confirmed. In particular, `r(fakepreload)` holds
the names exactly as the report lists them, separated by single spaces,
and is empty without the line (E1); the line is shown in the text style,
before the warning count (E2); the option changes nothing else in the
command's checks, loading or failures (E3).

## Amendment 6: form problems shown last, in red

Form errors (spec 10, Amendment 3) and unsatisfied constraints
(Amendment 4) are problems of the form, and the user must not miss them
among the other messages. Everything not mentioned here is unchanged.

- When the report has the `FORM ERRORS` section, the command shows each
  of its lines in red (`display as error`) before the warnings, as for
  the unsatisfied constraints, and returns `r(formerrors)`, the number
  on the section's first line (0 when the section is absent).
- **After the data are loaded** (and after the do-file has run, with
  `dofile()`), when `r(formerrors)` or `r(unsatisfied)` is not 0, the
  command shows a final message in red, as the last output of the
  command: it says that the form has problems, gives the number of form
  errors (that would block an enumerator) and of unsatisfied
  constraints, and gives the run report's absolute path. When the
  do-file fails, the message is shown before the command stops with the
  do-file's error.
- The help file documents `r(formerrors)`, the section and the final
  message.

Clarification (Amendment 6): assumptions F1–F5 of the questions file are
reviewed one by one and confirmed. In particular, `r(formerrors)` is the
section's field count, 0 without the section, and no result is promised
after a failure (F1); the two red sections keep their own line order and
precede the warning count, without an order between them (F2); the final
message has no prescribed wording, names both counts and the report's
absolute path, and only Stata's error trailer may follow it (F3); it is
shown after a do-file that ran, or failed, and never after a simulator
failure (F4); the help is checked for `r(formerrors)`, the section and the
final message (F5).

## Amendment 7: the fieldwork plan, and option `id()`

The simulator now plans the fieldwork (spec 13, spec 10 Amendment 4):
each enumerator works days of interviews one after the other, in one
village a day, so that data-quality checks such as `ipacheck` find no
overlap, impossible travel or interview outside working hours that was
not put there. Everything not mentioned here is unchanged.

- Option `id(name)` names the question holding the survey id; the command
  runs the simulator with `--id name`, so that each submission gets its
  own value of that question. `name` is a single word; anything else is
  an error of the command (status 198) before the simulator runs.
- Without `id()`, the configuration's `id`, if any, applies.
- The help file documents the option, and says what the plan guarantees
  (no overlap between an enumerator's interviews, interviews started
  within working hours, one village a day per enumerator, distinct survey
  ids when `id()` is given) and that the fieldwork may last longer than
  `fieldworkDays` when the interviews do not fit, with a warning.

Clarification (Amendment 7): assumptions G1–G5 of the questions file are
reviewed one by one and confirmed: `id()` takes one non-empty word, kept
exactly and passed as one `--id` argument, with no Stata name rule (G1);
it replaces the configuration's `id`, and distinct ids are qualified by
spec 13's warnings when the possible values run out (G2); the plan is
checked through the exported times, usernames and GPS values, with or
without `id()` (G3); nothing else in the command changes (G4); the help
is checked for the option and each guarantee of the plan, without fixed
wording (G5).

## Amendment 8: option `problems`

The command can inject problems into the fieldwork and list them in an
answer key (spec 14, spec 10 Amendment 5). Everything not mentioned here
is unchanged.

- Option `problems` runs the simulator with `--problems`.
- When problems are injected (option `problems`, or `problems` in the
  configuration), the command shows, after the warnings, the number of
  submissions with an injected problem and the answer key's path, and
  returns `r(problems)`, that number (the one of the run report's
  `Problems:` line), and `r(answerkey)`, the absolute path of
  `answer-key.csv`. Without problems, neither is set.
- The data in memory are loaded as before: the answer key is a separate
  file, never merged into them.
- The help file documents the option, lists the problems (spec 14) and
  the answer key's columns, and shows how to load the key and merge it
  with the data on `KEY`.

Clarification (Amendment 8): assumptions H1–H5 of the questions file are
reviewed one by one and confirmed: "when problems are injected" means the
run had injection enabled, so all-zero rates return `r(problems)` 0 and
`r(answerkey)`, while a run without injection sets neither, even when an
older key remains in the directory (H1); the count is the report's, and
the returned path is absolute while the displayed one is free (H2); the
summary follows the warnings and comes before the data are loaded, so it
is shown even when the import do-file then fails, and the earlier
failure behaviour is unchanged (H3); the command is tested at its
boundary, `problems` forwarding `--problems` once and configured rates
taking precedence (H4); the help is checked lexically for the option,
the problems, the columns and a merge on `KEY` (H5).

## Amendment 9: the help on faulty enumerators and outliers

The command is unchanged; its help file documents the problems of spec
14 Amendment 1: faulty enumerators (too fast, "No" to filter questions
to skip modules and fewer repeat instances declared, "don't know" codes), how many enumerators are faulty
(one per fault while at least half stay clean; more enumerators for one
per fault), outliers within the constraints, and the configuration keys
`outliers` and `faults`.

## Amendment 10: the help on consent and fake refusals

The command is unchanged; its help file documents the configuration's
`consent` key (spec 04, Amendment 8: the consent questions, named by the
user, and the consent rate, 90 % by default; consent is simulated per
interview only when the questions are named), the fault `fakeRefusal`
(spec 14, Amendment 2: refusals declared to avoid interviews, about twice
the others', found by `ipacheckenumdb`'s consent rate), the shortening of
rosters built by "add another" questions, and outliers placed where the
form's constraint, even one that depends on other answers, accepts them.

Clarification (Amendment 10): assumptions J1–J3 of the questions file are
reviewed one by one and confirmed: the help is checked lexically for the
topics the amendment lists, without fixed wording (J1); the depth required
is the amendment's list (J2); the help oracle follows the earlier help
tests' infrastructure (J3).

## Amendment 11: the help on forms left open

The command is unchanged; its help file documents the problem `leftOpen`
(spec 14, Amendment 3: a form interrupted, another interview done
meanwhile, the form finished afterwards, or the next morning when the
interruption comes late in the day or no interview follows), the
configuration key `leftOpen`, and the difference between `duration`,
the time on the screen, and the interval from `starttime` to `endtime`
(spec 07, Amendment 12), with the check that compares them.

Clarification (Amendment 11): assumptions K1–K3 of the questions file
are reviewed one by one and confirmed: lexical checks of the help without
fixed wording (K1); the topics the amendment lists, the comparison check
being described in prose since its `check` is `custom` (K2); the help
oracle follows the earlier infrastructure (K3).

## Amendment 12: the help on villages

The command is unchanged; its help file documents the village of the
day (spec 13, Amendment 4: an enumerator declares one village a day,
moving to the nearest village with free households when its village has
none left), the configuration's `villages` key (spec 04, Amendment 10:
the latitude and longitude columns of the preloaded village list, named
by the user; the interviews then take place at the villages'
coordinates), and the problem `travel` without GPS (spec 14, Amendment
4: an interview declared in a village too far from the previous one for
the time between them), with the check that finds it: the distance
between the coordinates of the villages of an enumerator's successive
interviews compared with the time between them.

Clarification (Amendment 12): assumptions L1–L3 of the questions file
are reviewed one by one and confirmed: lexical checks of the help without
fixed wording (L1); the topics the amendment lists, the check being
described in prose, without a command or an executable example (L2); the
help oracle follows the earlier infrastructure (L3).

## Amendment 13: the help on "don't know" codes

The command is unchanged; its help file documents the configuration's
`dontKnowCodes` key (spec 04, Amendment 11: the values the team uses for
"don't know" and "refused", named by the user) and that the fault
`dontKnow` uses those codes and is injected only when they are named
(spec 14, Amendment 5).

Clarification (Amendment 13): assumptions M1–M3 of the questions file are
reviewed one by one and confirmed: lexical checks of the help without fixed
wording (M1); the topics the amendment lists, an "only when" or "without
codes, no fault" statement sufficing (M2), the refused answers among them
being superseded by Amendment 14; the help oracle follows the earlier
infrastructure (M3).

## Amendment 14: the help on refused answers

The command is unchanged; its help file documents that `dontKnowCodes`
holds the team's "don't know" codes only (spec 04, Amendment 12), the
configuration's `refuseCodes` key (the values the team uses for "refused
to answer", named by the user), and the fault `refuse` (spec 14,
Amendment 6: the enumerator answers with those codes, injected only when
they are named), found by the refusal rate of `ipacheckenumdb` as the
fault `dontKnow` is by its "don't know" rate. The topic "refused" of
Amendment 13 is superseded: the help no longer says that `dontKnowCodes`
holds refused codes.

Clarification (Amendment 14): assumptions N1–N3 of the questions file are
reviewed one by one and confirmed: lexical checks of the visible help
without fixed wording, separate definitions of the two keys sufficing
without a literal "only", and any remaining sentence putting refused codes
in `dontKnowCodes` failing (N1); the topics the amendment lists only, the
refusal rate of `refuse` not to be confused with the consent of
`fakeRefusal` (N2); the Amendment 13 test of the "refused" topic is
superseded and goes through a dispute, the new tests following the earlier
infrastructure (N3).

## Amendment 15: the help on codes in text questions

The command is unchanged; its help file documents that the faults
`dontKnow` and `refuse` also write the team's codes in text questions
(spec 14, Amendment 7), and that `ipacheckenumdb` should therefore be
given each code both as a number and as a string, as in
`dontknow(-999, "-999")`; with the number alone it stops on a type
mismatch as soon as the data hold a text variable.

Clarification (Amendment 15): assumptions O1–O3 of the questions file are
reviewed one by one and confirmed: lexical checks of the visible help
without fixed wording, each fault's link with text questions stated in a
sentence (O1); the topics the amendment lists only, -999 being an example
of a code given in both forms (O2); the help oracle follows the earlier
infrastructure (O3).

## Amendment 16: the help on "Other" abused

The command is unchanged; its help file documents the configuration's
`otherCodes` key (spec 04, Amendment 13: the values the team uses for
"Other", named by the user) and `otherRate` (how often honest
enumerators choose "Other", 0.03 by default; spec 05, Amendment 4), and
the fault `other` (spec 14, Amendment 8: the enumerator ticks "Other" and
types an offered choice in the "specify" question, injected only when
the codes are named), found with `ipacheckspecify`, which lists the
"specify" texts by enumerator.

Clarification (Amendment 16): assumptions P1–P3 of the questions file are
reviewed one by one and confirmed: lexical checks of the visible help
without fixed wording, the fault named as a fault so that the ordinary
word "other" does not stand for it (P1); the topics the amendment lists
only, the default stated explicitly in any equivalent spelling, and an
"only when" or "without codes, no fault" statement for activation (P2);
the help oracle follows the earlier infrastructure (P3).

## Amendment 17: the help on honest "specify" texts

The command is unchanged; its help file says that the "specify" text an
honest enumerator writes after choosing "Other" is drawn as for any text
question, so that, without more, it is a placeholder made of the field's
name and a number, and that a field override with `texts` in the
configuration gives that question plausible answers instead (with an
example naming a "specify" field and a few answers), for instance to make
a recoding exercise with `ipacheckspecify` realistic.

Clarification (Amendment 17): assumptions Q1–Q3 of the questions file are
reviewed one by one and confirmed: lexical checks of the visible help
without fixed wording (Q1); a JSON example naming a "specify" field with
at least two answers, the recoding exercise being a topic, not a command
sequence (Q2); the help oracle follows the earlier infrastructure (Q3).

## Amendment 18: the help on an outdated form version

The command is unchanged; its help file documents the configuration's
`formUpdate` key (spec 04, Amendment 14: the `date` a new version of the
form is deployed, and the `previousVersion` used before it, by default
the form's version minus one when it is a number), that submissions
started before that date have the previous version in `formdef_version`
and the others the form's version, and the fault `outdatedVersion`
(spec 14, Amendment 9: the enumerator keeps the previous version after
the update, injected only when `formUpdate` is named), found with
`ipacheckversions`. With seven faults, one enumerator per fault needs
fourteen enumerators.

Clarification (Amendment 18): assumptions R1–R3 of the questions file are
reviewed one by one and confirmed: the help is checked lexically, related
facts in one sentence (R1); submissions started on the update date have
the form's version, the default previous version applies to a numeric
form version, and only the topics of Amendment 18 are required (R2); the
checks run as standalone do-files through the unchanged runner (R3).

## Amendment 19: the help on visit outcomes and revisits

The help file documents visit outcomes and revisits (spec 04 Amendments
15 and 16, spec 13 Amendments 5 and 6, spec 14 Amendment 10):

- the `visits` key of the configuration file: the availability question
  (`field`) and its available value (`available`, `"1"` by default),
  the optional visit number question (`number`), the share of households
  found only after failed visits (`revisitRate`, 10 % by default), the
  share never found (`unreachedRate`, 2.5 % by default) and the most
  visits made to one household (`maxVisits`, 3 by default); the
  simulator never guesses which question holds availability;
- that a failed visit answers the availability question with another of
  its values, the rest of the form following the form's own logic;
- the optional final values (`final`, spec 04 Amendment 16, spec 13
  Amendment 6): reasons such as a household that has moved, after which
  the household is not visited again, and which a household found later
  never gets;
- that a household is revisited on a later day by the same enumerator,
  with the same survey id and at the same place, and that households
  still waiting at the end of the simulation are reported in a warning;
- that IPA's `ipatracksurvey` counts completed interviews through its
  `outcome()` option, given the availability question and its available
  value;
- that a revisited household's id appears in several submissions, which
  `ipacheckids` flags unless the check keeps only the visits where the
  household was found; the answer key does not list them;
- that replacement households are not simulated.

Clarification (Amendment 19): assumptions S1–S3 of the questions file are
reviewed one by one and confirmed: the help is checked for its meaning,
with the exact key and command names, not for wording or layout (S1); only
the listed topics are required, defaults may be written as decimals or
percentages, moving is an example of a final reason, and "the answer key
does not list them" means the revisits and their repeated ids, not a
problem injected into a revisited household (S2); the tests read the
installed help and need no change to earlier tests (S3).

## Amendment 20: the help on a revisit's repeated answers

The help file's section on visit outcomes and revisits (Amendment 19) also
says that a revisit repeats the household's answers given before the
availability question at its first visit (spec 13, Amendment 7), dates,
times, locations and media files excepted, so that the household keeps
the same identification, such as its district, from one visit to the next.

Clarification (Amendment 20): assumptions T1–T3 of the questions file are
reviewed one by one and confirmed: the help is checked for its meaning, not
its wording, title or place in the section (T1); only the help's
explanation is required, the excepted answers are not promised to change,
and the district is an example of identification, not a required word (T2);
the tests run on their own against the installed help (T3).

## Amendment 21: the help on corrected answers

The help file documents the answers corrected after the interview (spec 04
Amendment 17, spec 13 Amendment 8):

- the `corrections` key of the configuration file: a list of questions,
  each with its name (`field`), an optional new answer (`value`) and the
  probability that an interview's answer is corrected (`rate`, 5 % by
  default), with an example;
- that without `value` another answer is drawn, and that the user names the
  questions: none is corrected otherwise;
- that the form is reopened the same day, before it is sent, by any
  enumerator, and that the form's logic follows the new answer: questions no
  longer relevant are emptied, and those that become relevant are answered;
- that the start time does not change, the end time is the last
  finalisation, and the duration counts both sessions but not the time
  between them, so that the interval from start to end of a reopened form
  can contain other interviews;
- that corrections are not listed in the answer key;
- that the survey id, the consent questions and the availability and visit
  number questions cannot be corrected.

Clarification (Amendment 21): assumptions U1–U3 of the questions file are
reviewed one by one and confirmed: the help is checked for its meaning
(U1), any example that names a question suffices (U2), and only the listed
explanations are required (U3).

## Amendment 22: the help on rankings

The help file says, in one place, that:

- a `select_multiple` question with SurveyCTO's *Ranking choices* plug-in
  (appearance `custom-rankingchoices`) is answered with all of its choices,
  in the order of their ranks;
- without further settings every order is equally likely, and `weights` for
  the question makes the choices with larger weights tend to rank first.

No option or behaviour of the command changes.

Clarification (Amendment 22): assumptions V1–V3 of the questions file are
reviewed one by one: one passage of a section covers every point (V1,
confirmed), common paraphrases suffice (V2, confirmed), and the tests need
the built package like every Stata test (V3, confirmed).

## Amendment 23: the help on corrections of one instance or under a condition

The section on corrected answers (Amendment 21) also says that:

- `instance` names the repeat instance to correct (1 is the first), and a
  list of positions, from the outermost repeat, serves nested repeats;
- `if` limits the correction to the interviews that meet a condition,
  written as in the `when` rules, on the answers before the correction; in
  a repeat, the condition is checked for each instance;
- without a matching instance or when the condition is false, nothing is
  corrected, and the run report gives the number of such interviews.

It gives an example with both keys. No option or behaviour of the command
changes.

Clarification (Amendment 23): assumptions W1–W4 of the questions file are
reviewed one by one and confirmed: the explanations stand in the section on
corrected answers (W1); one element with both keys is the example (W2); both
reasons may share one statement, and the count needs no separate totals
(W3); the tests need the built package, like every Stata test (W4).

## Amendment 24: the help on repaired blocks

The help file has a section that explains the `repairs` key of the
configuration (spec 07, Amendment 14): it is for questions that block the
enumerator because no answer meets their constraint, such as a check with
the constraint `1=0`; `blocker` names the blocked question, or `*` for all
the others; `fix` lists the questions to change, in order of preference;
without `fix`, they are found from the constraint and the relevance of the
blocked question. It says that the form is then gone through again, that
without `repairs` the question is left blank and listed as an unsatisfied
constraint, and that the run report tells how many interviews were repaired
and which answers were changed. It gives an example. No option or behaviour
of the command changes.

Clarification (Amendment 24): questions X1–X3 were reviewed one by one and
confirmed: one section holds all the explanations and the example (X1), a
single rule is enough as an example (X2), and the package is built before the
tests run (X3).

## Amendment 25: option `exportnotes`

`ctosim using ..., exportnotes` runs the simulator with `--export-notes` (spec
10, Amendment 7): the data in memory and the files have, for each note, the
variables `<note>__shown` and `<note>__final`. Without the option, and unless
the configuration sets `exportNotes`, nothing changes.

The help file documents the option and has a section on the notes, which
explains: the two variables and the difference between them (displayed during
the interview; displayed in the form as sent, after a correction if any); the
values 1, 0 and missing (never reached, because a group or repeat around the
note is not relevant); that it serves to check that an alert appears when it
should and only then; that the run report counts, for each note, the interviews
where it was displayed, including the notes never displayed; that the
configuration key `exportNotes` does the same; and that SurveyCTO's own exports
have no such columns.

**Sections of the report shown in red.** The command shows in red the sections
of the report on form errors and unsatisfied constraints. The lines of the
sections that may follow them, on repaired blocks and on notes, are not part of
them and are not displayed.

Clarification (Amendment 25): questions Y1–Y4 were reviewed one by one and
confirmed; the option turns the notes on even with `exportNotes: false` in the
configuration (Y1).

## Amendment 26: option `backcheck()`

`ctosim using "main.xlsx", backcheck("bc.xlsx") ...` runs the simulator with
`--backcheck` (spec 10, Amendment 8). The path is relative to the working
directory, like `config()`; a file that does not exist is error 601, before
anything runs, and one that is neither `.xlsx` nor `.xml` is error 198. The
survey's data are loaded in memory, as without the option; the back-check's
stay in their files.

After the run, the command displays the number of interviews checked and of
differences and the path of `differences.csv`, and, when `ipabcstats.do` was
written, a line with the command to run it. It does not run it. It saves:

| Result | Content |
|---|---|
| `r(backchecks)` | number of interviews checked |
| `r(bcdifferences)` | number of differences of the compared questions |
| `r(bcwide)` | path of the back-check's wide file |
| `r(differences)` | path of `differences.csv` |
| `r(bcdofile)` | path of `ipabcstats.do`, absent when it was not written |

Without the option none of these results exist. The section of the report on
the back-check is not shown in red.

The help file documents the option and has a section on back-checks, which
explains: that the back-check form is a form of its own, whose questions are
linked to the survey's by their names or by `match`; the three types and their
default rates; that a question that is not classified is of type 3 and is
listed in the run report; that the configuration key `backcheck` changes the
share of interviews, the days, the back-checkers, the types, the rates and the
questions that never differ (`same`) or are the back-check's own (`own`,
`backchecker`), with an example; that an answer falsified by an injected
problem (`problems`) is found out by the back-check; what `differences.csv`
holds; and that `ipabcstats.do` needs IPA's `ipabcstats` and a survey id
(`id()`).

Clarification (Amendment 26): questions Z1–Z4 were reviewed one by one and
confirmed: the counts are scalars and the paths macros (absolute, like the
other paths the command returns), and a result that is not saved is absent
(Z1); the display gives both counts, the path and, when there is a do-file, a
`do` command (Z2); the help holds the explanations in one section, and
documents the option and the results where the others are (Z3); the package is
built before the tests run (Z4).

## Amendment 27: help on `enumeratorQuestion`

The help file's section on back-checks also says that a form without a
`username` field needs the configuration key `enumeratorQuestion` (the
survey's question that holds the enumerator) or the setting `backchecker` (the
back-check's), that the simulator then gives this question one answer per
enumerator, and shows an example. The options and results are unchanged.

Clarification (Amendment 27): questions AA1–AA3 were reviewed one by one and
confirmed: the wording is free, in the section on back-checks (AA1); one
example with `enumeratorQuestion` is enough (AA2); the package is built before
the tests run (AA3).

## Amendment 28: dates of a do-file that reads the day first

SurveyCTO's import template turns the text of each date into a Stata date with
an order written in the do-file: `clock(..., "DMYhms", ...)`,
`clock(..., "DMYhm", ...)` and `date(..., "DMY", ...)` in most of them. The
export, and the simulator's CSV files, write the month first
(`Dec 29, 2026 11:13:34 AM`). Stata then gives missing values without an error,
and the template drops the text: every date is lost.

With `dofile()`, the variables that the template converts, those of its
`datetime_fields#` and `date_fields#` macros, are filled in whatever the order
of the day, the month and the year in the template's conversions:

- a text that the do-file's own order can read gets the value it gives;
- a text that it cannot read and that is written month first gets the value of
  that reading, with the same type, format and precision;
- an empty text, or one that neither order can read, stays missing.

Only the template's own conversions of these variables are concerned, in
do-files for the wide and for the long format. Everything else in the do-file,
including statements that the user added with `clock()` or `date()` and the
template's section on corrections, does what it does when the do-file is run
without ctosim. The file named by `dofile()` is never changed, and nothing is
added to the output directory. The working directory and the error codes are as
before.

When the template's conversions do not read the month first, the command says
so after the data are loaded, in plain text (not red): the do-file reads dates
in another order than the simulated export writes them, ctosim read them all the
same, and a real export written this way would lose its dates with this do-file.
The message names the do-file's order (`DMY`) and the export's (`MDY`). It is
shown once, not once per variable, and never for a do-file whose conversions
read the month first or that has none. The stored results are unchanged.

The help file says all this where it explains `dofile()`, with the remedy:
replace `DMY` with `MDY` in the do-file when the real CSV file writes the month
first.

Clarification (Amendment 28): questions AB1–AB5 were reviewed one by one. The
template's conversions are its loops over the `datetime_fields#` and
`date_fields#` macros; a comment, a user's statement or the section on
corrections is not one (AB1). All the readings of the do-file come first, with
seconds then without, and the month-first reading after them, with the same
limit for years of two digits; for an unusual order such as `MYD`, whether the
message is shown is not prescribed (AB2). The message names the do-file's actual
order (`YMD`, ...); after an error of the do-file it is not prescribed (AB3). The
wording of the help is free (AB4). The package is built before the tests run
(AB5).

## Amendment 29: option `textaudits`

`ctosim using "form.xlsx", textaudits ...` runs the simulator with
`--text-audits` (spec 16). The data loaded are the same as without the option,
except the form's `text audit` variable, which holds `media\TA_<uuid>.csv`, or
nothing for a submission without an audit.

When at least one file was written, the command displays their number and the
path of their directory, in plain text, and saves:

| Result | Content |
|---|---|
| `r(textaudits)` | number of text audit files of the survey |
| `r(mediadir)` | path of the directory that holds them, absolute like the other paths |

Without a file, `r(textaudits)` is 0 and `r(mediadir)` is absent. Without the
option neither exists. Both concern the survey, not its back-check.

The help file documents the option and the results where the others are, and has
a section on text audits, which explains: that the form needs a field of type
`text audit`, whose appearance decides the content (`eventlog`, `choices`,
`p=#`); that the visits follow the simulated interview, with its pauses and its
corrections; that enumerators go back to earlier questions, with the
configuration key `goBackRate` (default 0.05, 0 for never), with an example;
that a question then has several lines in an event log and that its time is the
sum of its visits; that the questions of one screen each have the whole screen's
duration, so that adding them up counts it several times; and that the data do
not change otherwise.

Clarification (Amendment 29): questions AC1–AC5 were reviewed one by one and
confirmed: the count is a scalar and the path a macro; files that the
configuration alone asks for are written, but without the option neither result
exists (AC1); only the files of this run are counted, whatever an earlier run
left in the directory (AC2); the wording of the display and of the help is free
(AC3, AC4). The package is built before the tests run (AC5).

## Amendment 30: every problem of the form

The report has two more sections on the form's problems, and those of the
back-check's form (spec 10, Amendment 10).

- The command shows all of them in red before the warnings, every line included,
  like `FORM ERRORS` (Amendment 6). `Repaired blocks` is still not displayed.
- It saves `r(emptychoices)`, the number of questions without any choice,
  `r(lostanswers)`, the number of questions whose answers the form erases or may
  erase, both for the survey and 0 without the section; and, with `backcheck()`
  only, `r(bcformproblems)`, the sum of the numbers in the titles of the
  back-check form's sections, without its `Repaired blocks`.
- The final message in red (Amendment 6) is also shown when one of these results
  is not 0, and gives their numbers.
- The help file documents the results where the others are, and explains both
  problems where it explains form errors: what an enumerator would see, what the
  data have, and that the report gives the row, the expression, the values and
  what to correct.

Clarification (Amendment 30): questions AD1-AD5 were reviewed one by one and
confirmed. In particular, the final message gives every count, zeros included
(AD3), and one description of the report's details is enough in the help (AD4).

## Amendment 31: the help on answers that are no longer offered

The help file's explanation of "Answers erased by the form" follows spec 07,
Amendment 19. It says that:

- with a choice filter, an answer that is no longer offered is erased when the
  form is finalised, and that a required question is then asked again;
- with `search()`, the answer is kept, so the data can be inconsistent (for
  example a village of another region), and that it is erased only if the
  enumerator comes back to the question;
- a pre-filled answer that is not offered is not selected;
- some answers may be erased depending on the order of the calculations;
- a filter that uses `random()` is not checked, and a warning says so.

The command and its results do not change.

## Amendment 32: notes that block the form

The report has a section `NOTES THAT BLOCK THE FORM` (spec 10, Amendment 13).

- The command shows it in red with the other problems, every line included.
- It saves `r(blockingnotes)`, the number of such notes in the survey, 0 without the
  section. Those of the back-check's form count in `r(bcformproblems)`.
- The final message in red is also shown when `r(blockingnotes)` is not 0, and gives its
  number with the others.
- The help file documents the result where the others are. It explains that a required
  note blocks the enumerator, that `ctosim` goes back to the `search()` question that
  the note is about, that for the other notes it changes the data only with the option
  that repairs blocked questions, and that otherwise the report says that the form could
  not be finalised.

Clarification (Amendment 32): questions AF1 and AF2 were confirmed. The final message
gives all its counts, zeros included, as in Amendment 30 (AF1); the wording and the
grouping of the help are free (AF2).

## Amendment 33: what does not follow a correction

The report has a section `ANSWERS THAT DO NOT FOLLOW A CORRECTION` (spec 10, Amendment
14): places of the form at risk, not problems met in the run.

- When the section exists, the command displays one line, not as an error, that starts
  with `ctosim: `, gives the number of its entries, says `do not follow a correction` and
  gives the absolute path of the run report. The section itself is not displayed.
- It saves `r(notfollowing)`, that number for the survey's form, 0 without the section.
- The section of the back-check's form (`Back-check form: ANSWERS THAT ...`) is not
  displayed and does not count in `r(bcformproblems)`.
- These entries do not make the final message in red appear, nor change it.
- The help file documents `r(notfollowing)`. It explains both cases, a question filled in
  by a calculation that is not read only and a repeat whose count goes down, with the
  protections: `read only`, and a group inside the repeat with a relevance on `index()`,
  which has not yet been tried on SurveyCTO.

Clarification (Amendment 33): questions AG1-AG3 were reviewed one by one and confirmed:
one line, only when the survey's form has entries, with the same words for a single one
(AG1); the final message is unchanged apart from paths and line breaks (AG2); the wording
and the grouping of the help are free (AG3).

## Amendment 34: a relevance on the repeat itself protects it

The help file recommends, for a repeat whose count goes down, the relevance
`index() <= ${persons}` on the `begin repeat` row itself (spec 10, Amendment 15), instead
of a group inside the repeat, and no longer says that the protection has not been tried on
SurveyCTO. It says that, with a group inside the repeat instead, `count()` of the repeat
still counts the extra instances. The rest of Amendment 33 is unchanged.

## Amendment 35: what always stays blank

The report has a section `WHAT ALWAYS STAYS BLANK` (spec 10, Amendment 16): settings of the
form that always give a blank, not problems met in the run. It is treated as the section of
Amendment 33:

- when it exists, the command displays one line, not as an error, that starts with
  `ctosim: `, gives the number of its entries, says `always blank` and gives the absolute
  path of the run report. The section itself is not displayed;
- it saves `r(alwaysblank)`, that number for the survey's form, 0 without the section;
- the section of the back-check's form (`Back-check form: WHAT ALWAYS STAYS BLANK: ...`) is
  not displayed and does not count in `r(bcformproblems)`;
- these entries do not make the final message in red appear, nor change it;
- the help file documents `r(alwaysblank)` and explains both cases: a `date` or `time`
  question with the appearance `background`, which is never displayed, and a reference to
  one instance with brackets, such as `${age}[2]`, to replace with `indexed-repeat()`.

## Amendment 36: the language, and filters on an unknown column

- `ctosim using ..., language(name)` runs the simulator with `--language name` (spec 10,
  Amendment 17); the name may contain spaces and accents. Without the option, the
  configuration decides. The help file documents it.
- The section `CHOICE FILTERS ON AN UNKNOWN COLUMN` (spec 10, Amendment 17) is treated as
  the one of Amendment 35: one line that starts with `ctosim: `, gives the number of its
  entries, says `unknown column` and gives the path of the run report; `r(unknowncolumns)`,
  0 without the section; nothing for the back-check's form; no change to the final message
  in red. The help file documents `r(unknowncolumns)` and explains the case, with the
  protection: copy the values into another column of `choices`, and filter on it.

## Amendment 37: instances that are never asked, and filters that change by themselves

- The section `REPEAT INSTANCES THAT MAY NEVER BE ASKED` (spec 10, Amendment 19) is treated as
  the one of Amendment 35: one line that starts with `ctosim: `, gives the number of its
  entries, says `never asked` and gives the path of the run report; `r(neverasked)`, 0 without
  the section; nothing for the back-check's form; no change to the final message in red.
- The help file documents `r(neverasked)` and explains the case: with a relevance on the
  `begin repeat` row that hides an instance before others, the next ones are never asked; the
  protection is a group inside the repeat with this relevance, and `count()` of the repeat then
  counts the hidden instances too. The relevance `index() <= ${persons}` of Amendment 34, which
  hides only the last instances, stays right on that row.
- The help file no longer says that a filter with `random()` is not checked. It says that the
  list of a filter that uses `now()`, `today()`, `duration()`, `random()` or `uuid()` is made
  again each time the question is asked and when the form is finalised, so that the answer can
  be erased (spec 07, Amendment 28), and gives the protection: keep the value in a `calculate`
  with `once()`, and use that field in the filter.

Clarification (Amendment 37): questions AK1 and AK2 were reviewed one by one and confirmed: the
same words for a single entry and an unchanged final message, also after an import error (AK1);
free wording and order of the help (AK2).

## Amendment 38: conditions that do not do what they say

Each of the four sections of spec 10, Amendment 21, is treated as the one of Amendment 35: one line
that starts with `ctosim: `, gives the number of its entries and the path of the run report, and has
the words below; a stored result, 0 without the section; nothing for the back-check's form; no change
to the final message in red. The lines come after the one of Amendment 36, in this order.

| Section | Words | Stored result |
|---|---|---|
| `QUESTIONS THAT CAN NEVER BE DISPLAYED` | `never be displayed` | `r(neverdisplayed)` |
| `CHOICES THAT SHARE A VALUE` | `share a value` | `r(sharedvalues)` |
| `RELEVANCES THAT DEPEND ON A LATER QUESTION` | `later question` | `r(laterquestions)` |
| `CONDITIONS THAT EXPECT A SINGLE TICKED CHOICE` | `single ticked choice` | `r(singlechoice)` |

The help file documents the four results and explains the cases, each with its correction: correct the
value in the relevance or add the choice; give each choice its own value; move the question after the
one that decides; write `selected(${question}, '8')` instead of `${question} = 8`.

Clarification (Amendment 38): AL1 is confirmed: one entry keeps the same words, and the message in red is
the one of a run without these sections. AL2 is confirmed: the prose of the help is free, with the cases and
corrections above; the example `${question} = 8` and its replacement are given as written there.
