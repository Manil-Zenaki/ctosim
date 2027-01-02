# Project status and hand-over notes

Last updated: 2026-12-29. Read `CLAUDE.md`, `docs/WORKFLOW.md` and
`docs/ARCHITECTURE.md` first; this file records where the work stands and
what was learnt along the way.

## Modules

| # | Module | State |
|---|---|---|
| 01 | FormLoader | done |
| 02 | XLSForm converter (Python, `converter/`) | done; Amendment 2 (`calculate_here` as a question computed when reached) |
| 03 | SurveyCTO functions | done; Amendment 3 (`pulldata()` reads attached CSVs from a media directory) |
| 04 | SimulationConfig | done; Amendment 1 (`timeZone`, `enumerators`) |
| 05 | AnswerGenerator | done |
| 06 | Simulated sessions | done; Amendment 2 (per-session device properties) |
| 07 | FormWalker | done; Amendment 1 (time zone, enumerators, `calculate_here`, final `duration()`) |
| 08 | SurveyCtoExporter | done: wide and long CSV, checked byte for byte against real exports of the coverage form |
| 09 | Constraint hints | done |
| 10 | CLI | done: `ctosim.cmd FORM [options]` / `java -jar target/ctosim.jar` (build with `mvnw package`) |
| 11 | Stata command | done: `ctosim using FORM, ...` (`stata/`), 35 Stata tests; published on the `stata-package` branch |
| 12 | Fictitious attachments (`fakepreload`) | done 2026-10-17: `--fake-attachments`, Stata `fakepreload`; disputes adjudicated |
| 13 | Fieldwork plan (`Fieldwork`) | done 2026-10-23: Amendments 1-3 (quota, cascade ids, steering); CLI `--id`, Stata `id()`; Amendment 4 2026-10-31 (village of the day, located villages) |
| 14 | Injected problems (`AnswerKey`) | phase 2a 2026-10-23 (duplicates, durations, off hours, overlaps, travel; CLI `--problems`, Stata `problems`); phase 2b 2026-10-25 (Amendments 1-2: faulty enumerators, outliers within constraints, consent and fake refusals); Amendment 3 (form left open, `duration()` as screen time); Amendment 4 2026-10-31 (travel through located villages, without GPS) |
| 15 | Back-check (`BackCheck`) | done 2026-12-29: `--backcheck`, Stata `backcheck()` |
| 16 | Text audits (`TextAudit`) | done 2026-12-29: `--text-audits`, Stata `textaudits` |

Suite (2026-10-18): 1083 Python, 7919 Java and 66 Stata tests, all green.

## Next step

All planned modules are done, and the second real export
(`samples/coverage2/`) is reproduced byte for byte: geopoints and
select_multiple dummies in nested repeats, nested count columns,
`instanceName`, audio audit URLs, upload times (`SubmissionDate`),
speed violations (minimum times kept by the converter, `speedViolationRate`
in the config), Android-style 16-hex device ids.

The third real export (`samples/coverage3/`, four submissions: Collect
on Android and the web, two form versions) was compared with the
simulator on 2026-10-11 and led to amendments of specs 03 (Amendment 4),
05 (Amendment 1), 06 (Amendment 3), 07 (Amendments 3 and 4) and 08
(Amendment 2), all implemented: conditional repeat functions (`count-if`
...), MD5 `hash()`, English `format-date-time`, `decimal-time()` of
text, calculations storing dates only (`now()` stores the date, as
SurveyCTO documents), counted repeats with count 0, `search()` choices
from attached CSV files, `numbers_decimal`, `month-year` and table
header (`label`) appearances, zeros for blank relevant select_multiples,
trimmed `instanceName`, comments file URLs. 65 of the 73 `oracle`
functions now give SurveyCTO's exact result; the other 8 depend on the
date, chance, the form version or the phone's language.

Spec 07 Amendment 5 (2026-10-12): no answer in a submission violates its
question's constraint; the walker re-checks every answered question at
the end of the form, as Collect does when finalising. A question whose
constraint is a disjunction (`(. >= 0 and . <= 10) or . = 99`) gives no
hints, so 50 random draws can still fail and leave it blank (a few per
hundred submissions in the IPA and migration forms); hints for
disjunctions would be a spec 09 amendment.

2026-10-12, constraints and realism: spec 09 Amendment 2 (hints from
`or`, `if()`, `not()`, select rules and prefixes; candidate values),
spec 05 Amendment 2 and spec 07 Amendment 6 (systematic search for an
accepted answer before leaving a question blank), spec 04 Amendment 3,
spec 05 Amendment 3 and spec 07 Amendment 7 (distributions, conditional
rules `when`, expressions `expr`, household profiles, survey area,
plausible texts by field name). All implemented and adjudicated. The
Stata help file now shows basic and advanced use cases (spec 11
Amendment 3).

The four disputes these amendments raised (specs 03, 06, 07, 08) were
adjudicated on 2026-10-11: all upheld. Codex had stopped on its usage
limit before writing the spec 08 questions file for Amendment 2 (its
tests were committed by hand). Two engine limits are written in spec 03
Amendment 4: a predicate on the repeat's own step inside a condition is
not restricted to the instance, and a `NaN` result stores no value.

2026-10-17, validation on a real form (the team's own forms stay in
`samples/private/`, ignored by git): converter Amendments 4 and 5 (long
runs of empty rows, translations with ctosim's bind columns), then
**unsatisfied constraints** (spec 07 Amendment 8, spec 10 Amendment 1,
spec 11 Amendment 4): a question that no answer could satisfy, usually a
mistake in the form, is listed in its own section of the run report and
of the command line, in red in Stata, with its XLSForm row, its
constraint as written, the submissions and the values it referred to;
`r(unsatisfied)` counts them. In Stata, report lines are now shown through
a small Mata printer: `display` expanded `${name}` in them, even through
`macval()` inside the report loop. Then the six CIV Land forms (also private): all simulate and their
SurveyCTO import do-files run, after spec 02 Amendment 6 (`or_other`
gives the choice `other` and a field `<name>_other`, as SurveyCTO does;
library messages no longer leak into the warnings) and spec 07
Amendment 9 (an integer that sets a repeat count is drawn from the
`repeats` range, so nested repeats stay small). With fictitious attachments for
them (kept with the forms), two more fixes: spec 03 Amendment 5 (a number
as the second argument of `selected()`) and spec 09 Amendment 3 (answers
drawn from a `regex()` pattern use letters, digits and spaces; a `${` in
a generated text broke the engine's labels). Performance, on the
3 400-row CIV form: conversion 215 s to 21 s (pyxform compared repeat
sections by serialising them; compared by identity while it runs), load
8.9 s to 6 s (live DOM lists), 0.9 s to 0.35 s per submission (the
parsed form is serialised once and each session reads its own copy, as
ODK Collect does; constraint texts then come from the binds). Next possible step (owner, later):
simulating several form versions in one data set, as SurveyCTO exports
data collected while the form changed.

2026-10-17 night, GIL forms (33 real forms of 8 projects, private): with
`fakepreload`, all simulate after spec 02 Amendment 7 (typographic quotes
kept; labels and hints of hidden calculates ignored), spec 09 Amendment 4
(patterns with lookaround assertions) and spec 02 Amendment 8 (`disabled`
applies row by row, as a test form on SurveyCTO showed), except forms
whose own expressions fail in the engine.

2026-10-18, form errors: spec 02 Dispute 6 adjudicated (Python green).
Spec 07 Amendment 10, spec 10 Amendment 3 and spec 11 Amendment 6 are
implemented: an expression the engine cannot evaluate leaves the question
blank, is recorded and reported first (`FORM ERRORS` section, last line
on the command line, red sections and a final red message in Stata,
`r(formerrors)`); a submission whose walk cannot get past a point is cut
short. Spec 07 Dispute 7 (answer counts around a form error) and spec 11
Dispute 5 (`r()` read after `log close`, which clears it) were both
accepted. GIL bench: the last 4 forms (Centers_takeup x3, Mauritania
epoux) now simulate and import; Centers_takeup shows its two form errors
(rows 42 and 300). Then: package republish and push (owner).

2026-10-18 evening, realism step 3 (data-quality checks), phase 1: a
coherent fieldwork plan, the default from now on (owner's choice), so
that `ipacheck` and custom checks find only problems put there on
purpose. Spec 13 (each enumerator's interviews follow one another within
working hours, in one village a day; distinct survey ids) and spec 04
Amendment 4 (`id`) are implemented and green. Checked with ipacheck
4.3.1 on the IPA household form (scratchpad probe): 0 overlap and 0
impossible trip, against 4-16 per 100 interviews before. That check led
to spec 13 Amendment 1 and spec 04 Amendment 5 (`interviewsPerDay`, 4 by
default, instead of a quota derived from `fieldworkDays`; ids from a
`search()` list), specs and stub committed. **Next** (Codex): tests for
13 A1 and 04 A5, a dispute for the spec 13 tests of the old quota, spec
10 Amendment 4 again (Codex's partial tests, which do not compile, are in
`git stash` "codex partial: spec 10 Amendment 4 tests"; drop the stash
once Codex has rewritten them) and spec 11 Amendment 7; then the code,
and the ipacheck check again. Phase 2 (injected problems with an answer
key) follows.

2026-10-23: the Codex tests of 13 A1, 04 A5, 10 A4 and 11 A7 are in and
implemented (quota `interviewsPerDay`, `--id`, Stata `id()`); disputes 13/1,
10/6 and 11/6 accepted. An end-to-end check on the IPA household form
(district, village, household chosen in cascade from a preloaded file)
led to spec 13 Amendment 2 (an id from a `search()` list filtered by an
answer is given at the question, among the offered choices not yet
received) and spec 12 Amendment 1 (the id's level of a fictitious file
gets a code for every submission), both implemented: ipacheckids went
from 97 to 21 duplicated observations (11 ids reused, in villages drawn
more often than others); 0 overlap, 0 impossible trip. Open: disputes
13/2 and 12/2 (tests superseded by these rules), and the CLI's part of
the sizing (spec 10, "Clarification of Amendment 4"): Codex's tests
stopped on its usage limit (partial work in `git stash`), code to follow.
Java 8700 tests, only the 9 disputed cases fail.

2026-10-23 afternoon, phase 1 done: spec 13 Amendment 3 (the upper
questions of a survey-id cascade, district and village, are steered to
choices that still lead to a household not yet interviewed) and the
CLI's sizing of fictitious files are implemented; disputes 13/2 and 12/2
accepted. End-to-end check with the Stata command on the IPA household
form (100 submissions, `fakepreload id(hhid)`): 100 distinct ids,
`ipacheckids` 0 duplicate, 0 overlap, 0 impossible trip, 0 start outside
working hours, 4 interviews per enumerator a day over 5 days. Suites:
Java 8805 and Stata 82, all green (spec 13 Dispute 3 accepted).
**Next**: phase 2, problems injected on purpose with an answer key
(faulty enumerators, duplicate ids, outliers within constraints,
abnormal durations, impossible travel; named after ipacheck's checks),
to be designed with the owner before any spec.

2026-10-23 evening, phase 2a (problems injected on purpose, with an
answer key), designed with the owner: opt-in (`problems` in the
configuration, `--problems`, Stata `problems`); injected while walking,
never by editing the CSV; the key is a separate `answer-key.csv`. A
duplicate is two submissions with the same survey id, whatever their
times; an overlap is two interviews of one enumerator with different ids
(owner's rule). Spec 14, spec 04 Amendment 6, spec 10 Amendment 5 and
spec 11 Amendment 8 are implemented. Java 9574 tests, only the 2 tests of
dispute 14/1 fail (their form has no instanceID, so no KEY); Stata 98 tests, only the
display test of dispute 11/7 fails (its directory name contains
"warnings"). Codex hit its usage limit; both disputes wait for a run.
End-to-end check on the IPA household form (200 submissions, `--id hhid
--fake-attachments --problems`), deterministic checks in Stata: duplicate
ids 8 flagged, all explained by the key; off hours 4/4, overlaps 2/2,
impossible trips 4/4, no false alarm; the 8 abnormal durations are all IQR
outliers, among natural ones (the form's durations are bimodal). Two
overlaps were not injected: the IPA form's interviews often last under
five minutes. 2026-10-24: disputes 14/1 (the cascade fixture gets an
instanceID) and 11/7 (the warning-count cursor no longer matches the
key's path) accepted; Java 9574 and Stata 98 tests, all green. **Next**:
republish the package, then phase 2b (faulty
enumerators: too fast, "No" to filter questions of modules of 3 or more
questions, don't-know codes declared in the configuration, rounded
numbers; outliers within constraints, detected automatically). Later
problem types agreed with the owner: a form left open (long and
overlapping) and a wrong survey id (typo); located villages from a
preloaded file for travel.

2026-10-24/25, phase 2b (problems in the answers), designed with the
owner: spec 14 Amendments 1 and 2, spec 04 Amendments 7 and 8, spec 07
Amendment 11, spec 11 Amendments 9 and 10. Faults are carried by
enumerators (`tooFast`, `skipModules`, `dontKnow`, `fakeRefusal`), one per
fault while at least half the enumerators stay clean; outliers are
placed where the engine's constraint accepts them; consent is simulated
per interview only for the questions the configuration names (owner: the
simulator must not guess them), 90 % by default; rounding of numbers was
dropped (owner: round amounts are normal). Disputes 04/1, 10/7,
11/8 and 14/2-4 accepted (superseded tests; a roster fixture whose positional
count JavaRosa never recomputes; 11 ids for 12 submissions). Java 10767
tests and Stata 109 tests, all green. End-to-end check on the IPA household form (20
enumerators, 400 submissions, consent questions named): the too-fast
enumerator's median duration 31 min against about 78, the "don't know"
enumerator 10 % codes against 2 %, outliers 8 of 8 placed (one an age of
196, which the form's constraint allows for the first member), the fake
refusals 70 % consent against 75-100 % (weak with 20 interviews each, as
the owner's mild dosage implies), rosters 1.25 persons against 1.4-2.6.
Without consent weights, the IPA form's three consent questions give 11 %
consent, hence its bimodal durations seen in phase 2a. **Next**: owner's
choice; agreed later problem types: a form left open (long and
overlapping), a wrong survey id, located villages for travel.

2026-10-25 afternoon, a form left open (owner: interruption only; never
skipped: the form stays open overnight when the pause comes late, and is
finished the next morning when no interview follows), with `duration()`
as screen time (spec 07 Amendment 12, spec 14 Amendment 3, spec 04
Amendment 9, spec 11 Amendment 11). The wrong-survey-id problem was
dropped (owner). Disputes 10/8 and 11/9 (configurations without
`leftOpen`) accepted; Java 11138 and Stata 116 tests, all green. IPA check: the 8 forms left open are exactly those whose
`endtime - starttime` exceeds `duration` by more than ten minutes, and
every overlap of different ids is explained by the key. **Next**:
located villages (owner to say how the
teams' preload files hold coordinates).

2026-10-31, located villages (owner: the coordinates are in the same
preloaded list as the villages; teams do not check travel without GPS
today; the owner accepted every proposal). Spec 13 Amendment 4 (the
cascade's village question follows the enumerator's village of the day,
moving to the nearest village with free households, +2 min per km;
interviews within 1.5 km of the village's coordinates), spec 14
Amendment 4 (travel through located villages, with or without GPS; a
reinterview's original in the village of the day), spec 04 Amendment 10
(`villages`: the latitude and longitude columns, named by the user) and
spec 11 Amendment 12 (help, the check in prose). Spec 13 Dispute 4 (a
reuse count that depended on an ordinary draw) upheld: the test now fixes
the district. Java 11645 and Stata 123 tests, all green; package
republished and pushed. IPA check (9 villages added to
`household_preloads.csv` with coordinates): a no-GPS check (successive
interviews of an enumerator in villages more than 20 km apart at more
than 60 km/h) flags the 8 injected trips and nothing else; every GPS
answer is within 1.5 km of its declared village.

2026-11-01, the teams' forms (owner). The simulator was run on the 41
team forms in `samples/private/`; it drew `dontKnow` from `specialValues`,
so a "97" could stand for "Other", and a "-888" in LLRP's B04 made B04_a
and B04_b impossible. The owner chose that the user names the codes and
that "don't know" and "refused" are distinct: spec 04 Amendments 11-12
(`dontKnowCodes`, `refuseCodes`, disjoint; default faults now five),
spec 14 Amendments 5-6 (`dontKnow` from its codes; a fifth fault
`refuse`, drawn apart, on answers `dontKnow` left unchanged; without its
codes a fault is not injected and a warning says so), spec 11 Amendments
13-14 (help). Disputes 04/2 and 14/5-6 (tests predating the codes and the
fifth fault; survey ids that repeat) upheld. Java 12540 and Stata 138
tests, all green. LLRP spouse form: without codes the dead end is gone;
with `"dontKnowCodes":["-888"]` B04_a and B04_b cannot be answered after
a "don't know" in B04; LLRP does not use -888 (its MSE form uses -99, the
spouse form no code), so this was the simulator's doing. With each team's
codes read from its choices sheets, the 41 forms add no new dead end.
IPA check (IPA household form, 20 enumerators, 400 submissions,
`dontKnowCodes` ["-999"], `refuseCodes` ["-888"]): `ipacheckenumdb` with
`dontknow(-999, "-999") refuse(-888, "-888")` (both values are needed: with
a number only it compares text variables to it and stops on a type
mismatch) gives the faulty enumerators 2.76 % "don't know" and 1.84 %
refusals, against at most 0.29 % and 0.16 % for the other 19.

2026-11-01, codes in text questions (owner: teams use the same codes in
text questions, hence IPA's double check). Spec 14 Amendment 7: `dontKnow`
and `refuse` also write the team's codes in text questions; dates and
times, GPS, barcodes, media, sliders (`range`, which used to receive
codes as numbers) and rankings are never changed, nor any question that
controls a repeat count, whatever its type (a text question feeding a
count through a calculation was not protected). Spec 11 Amendment 15
(help: both forms of a code for `ipacheckenumdb`). Disputes 14/7-8 (tests
predating the codes in text; a text survey id without a list of values)
upheld. Java 12647 and Stata 144 tests, all green. IPA check rerun: the
faulty enumerators have 3.05 % "don't know" and 1.98 % refusals, against
at most 0.27 % and 0.17 % for the others. Teams' codes read from their
choices sheets (Mauritania, whose codes differ by question, and SARGIL
ASSET, in Bengali, left out).

2026-11-07, "Other" abused (owner's choice among the next steps). Honest
enumerators drew "Other" as often as any choice (22 % for the IPA form's
religion), which hid an enumerator who abuses it. Spec 04 Amendment 13
(`otherCodes`, disjoint from the other code lists; `otherRate` 0.03; six
default faults), spec 05 Amendment 4 ("Other" at `otherRate`), spec 14
Amendment 8 (fault `other`: "Other" ticked on a quarter of the selects
with a "specify" text question, the replaced choice's label typed there,
lower case, no accents, half the time a letter missing; one record on the
select; check `ipacheckspecify`), spec 11 Amendment 16 (help). Disputes
04/3, 05/1, 14/9-10 upheld. Java 13560 and Stata 154 tests, all green.
IPA check (`otherCodes` ["-666"]): the faulty enumerator answers "Other"
24.7 % of the time against 0.5-8.6 % (mean 3.7 %) for the 19 others, and
`ipacheckspecify` lists its texts ("elctricity", "cement/conrete/slab").
Honest "specify" texts are placeholders (`e_hhh_relig_osp 1276`); the owner
chose to document a `texts` override for them rather than widen the
plausible-text rule (spec 11 Amendment 17, help and guide). Stata 159
tests, all green.

2026-11-07, outdated form version (owner's choice). A form update during
fieldwork is named by its date (`formUpdate`, spec 04 Amendment 14); the
previous version is the form's version (settings sheet) minus one unless
`previousVersion` gives it. Only `formdef_version` changes: submissions
started before the date have the previous version (spec 08 Amendment 3:
the instance's root `version` wins over the catalog's). Fault
`outdatedVersion` (spec 14 Amendment 9, seven default faults): a faulty
enumerator keeps the previous version after the date; check
`ipacheckversions`. Spec 11 Amendment 18 (help), guide updated. Disputes
04/4, 08/3, 14/11 (tests assuming one interview a day) upheld. Java 14111
and Stata 169 tests, all green. IPA check (20 enumerators, 400
submissions, update on 4 March): 168 submissions on 2206191527, 232 on
2206191528; `ipacheckversions` finds 11 outdated submissions, all
enumerator16's, matching the answer key.

2026-11-08, visit outcomes and revisits (owner's choices: availability
question named in the configuration, about 2-3 % never found, no
replacement households, one success value and several failure values,
optional final values). Key `visits` (spec 04 Amendments 15-16:
`field`, `available` "1", `number`, `revisitRate` 0.1, `unreachedRate`
0.025, `maxVisits` 3, `final`); households found late are revisited on a
later day by the same enumerator with the same id and place, failed
visits answer another offered value and the form's logic stops them
(spec 13 Amendments 5-6); problem targets are found first visits and
duplicate originals found visits (spec 14 Amendment 10); help (spec 11
Amendment 19). Java 15198 and Stata 192 tests, all green. IPA check
(1000 submissions, 853 households, 27 never found): 14 failed visits with a final
value; no final value on a household found later;
every revisit on a later day, same device, numbered 1, 2, 3;
`ipacheckids` flags 245 submissions on all visits, none after
`keep if avail == 1`; `ipatracksurvey` with `masterdata()` needs one
row per household (keep each household's last visit); with
`trackingdata()` it fails inside IPA's `ipacolformat` (varlist not
allowed), with or without `outcome()`.

2026-11-08, a revisit repeats the household's identification (owner's
choice): the answers given before the availability question at the first
visit are given again at each revisit, outside repeats, except dates,
times, locations and media, without faults or answer-key records (spec 13
Amendment 7, Dispute 5 upheld; help spec 11 Amendment 20). Java 15245 and
Stata 200 tests, all green. IPA check: 0 of 147 revisits change district
(92 before), none changes enumerator.

Still not observed: speed-violation fields when no violation occurred,
`review_*` columns. Known differences left for later (realism, not
correctness): web submissions (`deviceid` `(web)`, no audio audit,
sensors or media), sensor values, comments, Collect's media file names
(`1791745516219.m4a`), seconds in typed times, phone-language
`format-number` and phone-zone `decimal-date-time`.


**Answers corrected after the interview** (2026-12-22): an enumerator
reopens a finalised form the same day, before sending, and changes an
answer. The configuration names the questions: `corrections`, a list of
`field`, optional `value`, `rate` 0.05 (spec 04 A17); reopening, form logic
and times are spec 13 A8 (Dispute 6 upheld), the help spec 11 A21. The
owner chose honest corrections by any enumerator, **not in the answer
key**: only a run with the same seed and no `corrections` shows which
interviews changed. The reopening is a second pass over the form in
`FormWalker` (`Reopening`), planned by `Fieldwork.reopen`. Checked on
exports: over 12 seeds of 2,000 interviews, 10.4 % and 4.9 % corrected for
rates of 10 % and 5 %. Java 15543 and Stata 225 tests green (two navigation
limit tests take a minute alone and can exceed their 120 s when the suite
runs in five processes; rerun them alone). **Next**: text audits (they will
show the second session), then back-checks (`ipabcstats`).

**Rankings** (2026-12-22): a `select_multiple` question with SurveyCTO's
plug-in *Ranking choices* (appearance `custom-rankingchoices`) is answered
with all its offered choices, in rank order (`Ranking`, spec 05 A5); faults
leave it alone and a correction changes its order (spec 07 A13); help spec
11 A22. Format taken from the plug-in's README and source, and checked on
its sample form; not yet compared with a real export. Java 15692 and Stata
230 tests green (three navigation limit tests rerun alone). Other plug-ins are
still treated as ordinary questions.

**Targeted corrections** (2026-12-22): an element of `corrections` can name
the repeat instance (`instance`, a position or a list for nested repeats)
and a condition (`if`, evaluated on the first finalisation, for each
instance); without a match nothing is corrected and the run report counts
the interviews (spec 04 A18, 13 A9, 11 A23). Checked on a roster form with
the owner's two cases, 600 interviews each: the forms reopened are exactly
those expected. A question is still named by one element only. Java 15804
and Stata 242 tests green (Dispute 7 upheld).

**Repaired blocks** (2026-12-22): with `repairs`, a question whose
constraint no answer meets (`1=0` checks above all) makes the walk change an
earlier answer, as an enumerator does, then go through the form again (spec
04 A19, 07 A14, 10 A6, 11 A24). `fix` names the questions to change; without
it, or with the blocker `*`, they come from the constraint and relevance.
Without the key, the behaviour is as before. The run report counts the
interviews repaired and the answers changed. Bench on a form with the owner's
`check_total`, 300 interviews: 294 blocked before, none after, only `n_total`
changed. Limits: a total whose only possible value is a special code (such as
99) is not repaired by changing it alone; the engine does not evaluate
`row[3]` in a relevance (`position()=3` works). Java 15956 and
Stata 249 tests green (disputes 04/5 and 07/8 upheld).

**Display of notes** (2026-12-22): with `exportNotes` (configuration),
`--export-notes` or the Stata option `exportnotes`, each note has two columns,
`<note>__shown` (displayed during the interview) and `<note>__final` (displayed
in the form as sent, after a correction), in the wide, main and repeat files;
both blank when a group or repeat around it is not relevant. The run report
counts the interviews per note, those never displayed included (spec 04 A20, 07
A15, 08 A4, 10 A7, 11 A25). Off by default; the other columns do not change.
Bench on the owner's alert, 400 interviews with corrections: `__final` equals
the condition recomputed from the data everywhere, 1,008 roster rows included.
The Stata command no longer shows the "Repaired blocks" lines in red after an
unsatisfied constraint. Java 16062 and Stata 261 tests green (dispute 11/10
upheld). Three Java tests of the walk limit take 66 to 110 s for a limit of 120:
run them alone, on a quiet computer.

**Back-checks** (2026-12-29): `--backcheck FORM` / Stata `backcheck()` simulates
the back-check with its own form (`BackCheck`, spec 15; settings `backcheck`,
04 A21; files and report 10 A8; 11 A26). It writes `backcheck/` with the
export, `differences.csv` and `ipabcstats.do` (`BackCheckDoFile`). Unclassified
shared questions are type 3 (owner's choice). Bench on five pairs of real
forms; on the two with a `username` field, IPA's `ipabcstats` finds exactly the
non-blank differences of `differences.csv` (45 of 98, 37 of 182). Three pairs
have no `username`: `enumeratorQuestion` (04 A22, 07 A16, 10 A9, 11 A27) names
the question that holds the enumerator, gives it one answer per enumerator, its
team included, and the do-file uses it. The bench also showed a
pattern whose check never ended: the work is now bounded (09 A5), in characters
read, so results stay reproducible. Java 16684 and Stata 275 tests green
(disputes 10/9 and 11/11 upheld).

**Dates of the do-file** (2026-12-29): SurveyCTO's templates read `DMYhms` while its
CSV files write `Dec 29, 2026`: every date was lost without an error. With
`dofile()`, the Stata command reads both orders in a temporary copy of the do-file
(11 A28).

**Text audits** (2026-12-29): `--text-audits` / Stata `textaudits` /
`textAudits` writes `media/TA_<uuid>.csv` in the format of four real files
(`samples/eventlog/FINDINGS.md`), going back included (`goBackRate`, 0.05):
spec 16, 02 A9, 11 A29. Bench on 26 forms, 60 interviews, `goBackRate` 1: the data
are the same with and without audits, except on the form of the next paragraph.
Java 16789, Stata 297 and Python 1102 tests green.

2026-12-29, **every problem of the form in the report** (specs 06 Amendments 4-7,
07 Amendments 17-18, 10 Amendment 10, 11 Amendment 30). It started from the DRC
endline (household), whose data changed from run to run: choice 14 of
`relation_new` has a blank `filter` cell, so the engine erased the answer or not
depending on the order of its calculations.

- Two runs now give the same data. The engine had four leaks: the order of the
  calculations (fixed: the form's), `randomize=true` without a seed (LLRP
  `K00_prov`), `uuid(length)` (SARGIL e-commerce `uniqueID`), both now drawn from
  the seed, and the `today` field, which had the computer's date (10 forms).
  Check with `-XX:+UnlockExperimentalVMOptions -XX:hashCode=0`, which makes a
  dependence on identity hash codes visible in a few runs.
- The report has the sections `QUESTIONS WITHOUT ANY CHOICE` and `ANSWERS ERASED
  BY THE FORM`, and each problem has its expression, values and a `to correct:`
  line, also for the back-check's form. Stata: `r(emptychoices)`,
  `r(lostanswers)`, `r(bcformproblems)`.
- The 74 forms under `samples/` run with the version before and after, 40
  submissions each: 65 convert. Data identical for 60; the five others are DRC
  (one submission), LLRP MSE and the three SARGIL e-commerce forms, only in the
  fields above. The `today` fields changed after this comparison. Up to 20 %
  slower on DRC.
- Not watched then: questions with `search()`, filters with `random()`, defaults
  no longer offered (see the next paragraph).

Java 16970, Stata 303 and Python 1102 tests green (disputes 06/3-4, 07/9, 10/10-11
upheld).

2026-12-30, **answers that are no longer offered, as on a real phone** (specs 06
Amendment 8, 07 Amendment 19, 10 Amendment 11, 11 Amendment 31, 13 Amendment 10,
16 Amendment 1). The owner filled in a small form three times on a phone
(`samples/essai_terrain/FINDINGS.md`).

- Choice filter: erased at finalisation, asked again when required. `search()`:
  kept, unless its own constraint fails. Pre-filled and not offered: not
  selected. `jr:choice-name()` no longer erases (it kept the answer in the three
  submissions). `today` with a calculation that is not a date: the date. Text
  audits: the choices of the last display. The report names each cause.
- 48 private forms, 30 submissions each, before and after: 44 with the same
  sections. DRC endline and its back-check: `relation_new` is a risk, no longer a
  loss. Mauritania (2 forms): pre-filled values that are not offered.
- Not known: whether the order of the calculations matters on a phone (3
  submissions kept the answer).

Java 17072, Stata 308 and Python 1102 tests green (disputes 07, 10/12-13, 13 and 16
upheld).

2026-12-30, **the report suggests the protection that suits each problem** (specs
10 Amendment 12, 07 Amendment 20). A second form filled in on a phone showed which
ones work (`samples/essai_terrain/FINDINGS_PROTECTIONS.md`): required for a choice
filter; a `pulldata()` constraint or a blocking note for `search()`, where required
alone does not help. A required question left with nothing to choose at finalisation
is now in `QUESTIONS WITHOUT ANY CHOICE`: a phone does not finalise such a form.

- Limits: no formula for `select_multiple`, nor for a `search()` other than
  `matches`. The two others are lifted below.

Java 17121, Stata 308 and Python 1102 tests green (disputes 07 and 10/14-15 upheld).

2026-12-30, **ctosim stops at the notes that block the form, and checks the codes of the
attached files** (specs 07 Amendments 21-22, 10 Amendment 13, 11 Amendment 32).

- A required note about an answer kept by `search()` sends ctosim back to this question,
  as on the phone. Other blocking notes change the data only with a rule in `repairs`;
  the answers changed are those that the note's own relevance is about, not a consent
  that opens the group around it. Otherwise the section `NOTES THAT BLOCK THE FORM` and
  `r(blockingnotes)` say that the form could not be finalised.
- When a code of the attached file goes with several values, the report names it instead
  of giving a `pulldata()` constraint.
- The 48 private forms, 30 submissions each, before and after: data identical without
  `repairs`; 12 forms have the new section. With the rule `*`, 11 of these 12 have
  corrected answers. On the form tried on a phone, `produit_b` is answered again.
- Limits: with `*`, one answer is changed at a time, so a check that needs several
  changes stays in the report. The survey id can be changed too when `id` does not
  name it.

Same day, **the same rule for the questions blocked by a constraint** (spec 07
Amendments 23-24): the relevances of the groups around a blocked question are used only
when nothing else says what it is about, as with `1=0`. With `*` on the 48 forms, no
consent is changed any more; four forms differ from the version before (DRC providers,
DRC midline, MSE, Mauritania).

Java 17259, Stata 324 and Python 1102 tests green (disputes 07 and 10/16 upheld).

2026-12-30, **fidelity to SurveyCTO** (owner's priority): inventory of what the 48 private forms use,
and what each behaviour rests on, in `docs/FIDELITY.md`. Only submissions filled in by the owner are
used, never collected data. Gaps found: audio audits (file names, `p`, `s`, `d`), `device-info()`.

2026-12-31, **six corrections from these submissions** (specs 02 A10, 05 A6, 06 A9, 07 A25, 08 A5):
audio audits, questions filled in once by a calculation, 0/1 columns with `search()`, count columns,
`month-year` on a `datetime`, `device-info()`. The two trial forms give the same results as the real
submissions on these points. The report also names what does not follow a correction (specs 10 A14,
11 A33). Its protection for repeats is still to be tried on SurveyCTO.

Java 17388, Stata 338 and Python 1119 tests green (disputes 02, 03, 05, 07, 08 and 10 upheld).

2026-12-31, **what the doubtful settings and the roster trials showed** (specs 03 A6, 04 A23, 05, 07
A26-27, 08, 10 A15-18, 11 A34-36):

- `background` dates and times stay blank, integers have nine digits at most, the conversation stream has
  its file, `phone-call-log()` its two lines, `version()` the version of the submission, `coalesce()` any
  number of arguments. Default dates of a form no longer move by a day with the time zone.
- `language` in the configuration, `--language`, `language()` in Stata: the language of `choice-label()`.
- The report recommends the relevance on `begin repeat` itself, tried on SurveyCTO, and names what always
  stays blank, the filters on an unknown column (`value` included) and the repeats whose instances
  move to another choice. (Protection corrected later the same day, below.)

Java 17739, Stata 358 and Python 1134 tests green (disputes 03, 05, 06, 07, 09, 10 and 11 upheld).

Same day, **two defects found while checking** (specs 06 A10, 02 A12): `today()`, `now()`, `random()` and
`uuid()` in a choice filter now follow the simulated clock and the seed; `today()` gave the real
date there. The converter accepts media columns that name a language (`media:image:Amharic`). The
engine keeps a list of choices until a field of its filter changes: time alone does not renew it,
except when the form is finalised (not compared with SurveyCTO: added to the "suivi" trial). On 12 private forms, data identical before and after.

Java 17806, Stata 358 and Python 1176 tests green (disputes 02 and 06 upheld).

Same day, evening, **after the "suivi" and "suivi2" trials** (specs 07 A28, 10 A19-20, 11 A37;
`samples/essai_fidelite/FINDINGS.md`):

- A choice filter that changes by itself (`now()`, `today()`, `duration()`, `random()`, `uuid()`)
  has its list made again each time the question is asked and when the form is finalised, also
  with `random()`: an answer that is no longer offered is erased.
- The protection of repeats whose instances move to another choice is a group inside the repeat,
  not a relevance on `begin repeat`, which loses the instances after a hidden one.
- New section `REPEAT INSTANCES THAT MAY NEVER BE ASKED`, and `r(neverasked)` in Stata.
- The report no longer says that a choice is missing from its list when the filter uses no column.
- The `once()` protection that the report advises holds on SurveyCTO, phone and web (tried on 2027-01-01,
  `ctosim_essai_once.xlsx`).

On 64 forms (two others are invalid as published), data identical before and after, except the two trial forms, as expected.

Java 17907, Stata 376 and Python 1176 tests green (disputes 07, 10 and 11 upheld).

2027-01-01, **conditions that do not do what they say** (specs 10 A21, 11 A38): four new sections of the
report, read from the form itself and not counted as problems: questions that can never be displayed,
choices that share a value, relevances that depend on a later question, conditions that expect a
single ticked choice. In Stata: one line each, `r(neverdisplayed)`, `r(sharedvalues)`,
`r(laterquestions)`, `r(singlechoice)`. On 67 forms (two of them are invalid as published), the data are
identical before and after, and the sections agree with a separate inventory of the XLSForms.
Not settled: a required question that becomes relevant through a later answer is exported blank;
SurveyCTO probably sends the enumerator back to it at finalisation (to be tried).

Java 17923, Stata 394 and Python 1176 tests green (two disputes on spec 10 upheld).

2027-01-02, **47 real submissions replayed** (`docs/FIDELITY.md`), and the three gaps found corrected
(specs 08 A7, 07 A29): whole numbers of `decimal` questions without `.0`, no space at the end of a
value, no instance in a repeat to which the enumerator adds nothing (`repeats` with a `min` of 0). On
67 forms with the default settings, only 122 cells change, all of the first two kinds.

Java 18034, Stata 394 and Python 1176 tests green (one dispute on spec 08 upheld).

## Waiting on the project owner

- **Published** on 2026-10-11: https://github.com/Manil-Zenaki/ctosim
  (public; history cleaned of the IOM addresses before the first push).
  `net install` from GitHub checked in Stata 19. To update the package:
  `scripts/publish-stata-package.ps1`, then
  `git push origin main stata-package` (from a terminal where you are
  signed in to GitHub).

- Later: more XLSForms in `samples/forms/` to cover more cases.

## Developer guide

`docs/DEVELOPER_GUIDE.md` (install, run, configuration, path from XLSForm
to simulated data, workflow, glossary). Keep it in step with the specs.

## How to work here

- Java: `JAVA_HOME="/c/Program Files/StataNow19/utilities/java/windows-x64/zulu-jdk21.0.13" MAVEN_USER_HOME="$PWD/.tools/maven-home" ./mvnw -o -q test`.
  Maven's repository is `.tools/m2` (`.mvn/maven.config`). `.tools/` is not
  versioned; a fresh clone needs one online build to fill it.
- **Check Maven's exit code before committing** (a chained command once
  committed with a failing test).
- Python: `.venv/Scripts/python -m pytest converter/tests -q`; the package is
  installed editable (`pip install -e "converter[test]"`).
- Run Stata and the scripts from PowerShell: Git Bash rewrites Stata's
  `/e /q` switches into paths, and Windows PowerShell 5.1 turns native
  stderr redirected with `2>&1` (or `2>$null`) into a terminating error
  under `$ErrorActionPreference = 'Stop'`, so do not redirect it.
- Codex: `scripts/codex-tests.ps1 specs/NN-x.md` (fresh session; commits
  with `Test-Author: codex`), `-Dispute` to adjudicate, `-Focus "<section>"`
  for an amendment. The tree must be clean; do not edit the repository
  while it runs (the script reverts out-of-scope changes).
- Codex runs on the owner's ChatGPT plan and hits usage limits (reset after
  a few hours). The machine may sleep during long waits: a sleeping
  `Start-Sleep` does not fire on time. If a session stops on the limit after writing its work,
  review it and commit it by hand with the `Test-Author: codex` and
  `Codex-Session` trailers, saying so in the message.
- Codex sandbox build: `mvnw.cmd` now finds Maven under
  `.tools/maven-home/wrapper/dists/apache-maven-3.9.16/0daed3be...`. Its
  Maven build may still hit `AccessDeniedException` on JARs (Java zip
  filesystem); Codex works around it with an in-memory `JavaCompiler`
  under `.codex-runs/`. Not blocking.
- Review each Codex question on its own merits, and probe JavaRosa before
  confirming anything doubtful.
- Probes: throwaway programs in `samples/_probe/` (ignored). Classpath:
  `./mvnw -o -q dependency:build-classpath -Dmdep.outputFile=cp.txt`, then
  `java -cp "target/classes;<cp>"`. `samples/_probe/f07/Demo.java` and
  `Prof.java` walk real forms; `migration.json` forces consent.
- Project lives at `C:\Users\manil\code\SurveyCTO_data_simulation`, outside
  OneDrive on purpose (OneDrive placeholders broke the Codex sandbox). The
  old OneDrive copy is stale.

## Engine facts learnt the hard way (JavaRosa 6.0.0)

- Unknown XPath functions fail at evaluation; SurveyCTO functions are
  stubbed or implemented (specs 01, 03).
- Body control `ref` predicates are verified at parse time in a context
  with no custom functions: a stub there makes the form unloadable.
- Binds with **identical expressions are merged** and evaluated once at the
  common ancestor: `index()`, `random()`, `uuid()` are rewritten to
  numbered internal calls (`EngineExpressions`).
- Evaluation order differs between parses of the same form: random draws
  are keyed by seed, call site, node and count (`SessionEnvironment.Draws`).
- `IAnswerData.wrapData` stores whole-number results as `IntegerData` even
  in string fields; the native `selected()` then fails on numbers, hence
  the `string()` wrapping of select functions' first argument.
- Dates compare as **whole days** since 1970 (`now() > date(today)` is
  false on the same day).
- `XFormSerializingVisitor` **omits non-relevant elements**: the exporter
  must take its columns from the field catalog.
- An itemset's `valueRef` keeps the choice filter's predicate: to list a
  filtered select's choices, expand the nodeset without predicates and read
  the value child below each item.
- Counted repeats (`jr:count`) are created by the engine; only
  enumerator-controlled repeats raise "new repeat" prompts.
- Two published sample forms are invalid as published (missing choice
  list `region`; unmatched `end group` at row 186); the converter rejects
  them with the row.
