# Spec 16 — Text audits

## Purpose

A form with a `text audit` field makes SurveyCTO attach to each submission a
CSV file that tells which fields were visited, when and for how long. Teams
check interviews with it (time per question, per enumerator, hours of work).
On request, the simulator writes these files, in the format the form asks for.

The format is that of real files (`samples/eventlog/FINDINGS.md`,
`samples/coverage3/media`). The visits tell the interview that the walker
(spec 07) simulates; the walker's answers, times and warnings are the same with
and without text audits.

Language: Java. Package `ctosim`.

## Settings

Two top-level keys of the configuration (spec 04; "Strictness", "Errors" and
the copies apply as for the others):

| Key | Type | Default | Meaning |
|---|---|---|---|
| `textAudits` | boolean | `false` | Whether text audits are written. |
| `goBackRate` | number, 0 to 1 | `0.05` | Probability, at each screen, that the enumerator goes back to earlier ones before leaving it. |

```java
// added to SimulationConfig:
public boolean textAudits();
public double goBackRate();
public SimulationConfig withTextAudits(boolean textAudits);   // a copy; the original is unchanged
```

`goBackRate` without `textAudits` has no effect.

## Events

```java
public record AuditEvent(
        Type type,
        java.time.LocalDateTime at,             // device time, to the millisecond
        long formTime,                          // milliseconds the form has been open
        String field,                           // "" unless VISIT
        long duration,                          // milliseconds; 0 unless VISIT
        java.util.List<String> choiceValues,    // empty unless a select's VISIT
        java.util.List<String> choiceLabels) {
    public enum Type { START, VISIT, EXIT, REOPEN, FINALIZE }
}

// added to Submission:
public java.util.List<AuditEvent> audit();   // unmodifiable, in time order
```

`audit()` is empty without `textAudits` and for a submission built with
`Submission.of`. Otherwise:

### Times

- The first event is `START`, with a form time below 1000. The last two are
  `EXIT` and `FINALIZE`, at the same times.
- `at` is `start()` plus the form time plus the time the form was closed
  before the event. So `start()` and `end()` are the `at` of the first and last
  events without their milliseconds, and the last form time, in whole seconds
  rounded down, is the submission's screen time (spec 07, Amendment 12), the
  value of `duration()` at the end of the interview.
- A **screen** is a question or note alone, or all the fields displayed
  together by a group with the appearance `field-list` or `table-list` (the
  outermost one, in one instance of the repeats around it). Each visit of a
  screen gives one `VISIT` for each of its fields that the enumerator is shown,
  in form order, all with the same `at`, form time and duration.
- Durations are above 0. While the form is open, a visit begins when the
  previous one ends, with two exceptions that belong to no field: the form's
  opening (after `START`, or after `REOPEN`) and the end of the form (before
  `EXIT`), at most 40 seconds each, apart from what "Reopened forms" says.

### Fields

- Questions have visits, left blank or not, and so do notes and other read-only
  questions. Fields without a control, `calculate_here` fields, groups and
  repeats have none, nor has a question that the walker never came to.
- `field` is the path of the field below the form's root: the names of its
  groups and repeats, each followed by its position in brackets (`[1]` for a
  group), and its own name without a position, separated by `/`: `age`,
  `ecran[1]/riz_kg`, `membre[2]/m_age`.
- Without going back, repairs and corrections, each screen is visited once, in
  form order.

### How long

- The total time of a question, over its visits, comes from the time that the
  walker gives it (spec 07, rule 7 of "Questions" and its amendments). The time
  of a screen of several questions is the sum of theirs. A note takes a part of
  the time of the question that follows it, or of the one before when none
  follows. The opening and the end of the form take a part of the time of the
  first and of the last screen. The visits to other screens made when going
  back are taken from the time of the screen that the enumerator goes back from.
- A question alone on its screen with a minimum time (spec 07, Amendment 2) is
  visited for at least that time in all, unless a speed violation is recorded
  for it: it is then visited for less than that time in all.
- An interview without any answerable question is not prescribed.

### Going back

At each screen after the first, with probability `goBackRate`, the enumerator
goes back: from this screen, to the previous one, and so on for 1 to 3 screens
(fewer near the beginning), then forward again through the same screens, and
stays on the screen they came from before going on. Each step is a visit of its
own. Visits made this way change no answer. A screen whose time is too short
for it, under 6 seconds, is not gone back from, nor is one where the time left
would break the rule on minimum times. Nobody goes back while a form is
reopened, nor to a question that a repair made irrelevant.

With `goBackRate` 0 nobody goes back.

### Repaired questions, pauses, reopened forms

- **Repair** (spec 07, Amendment 14). The blocked question is visited, then
  each question changed for it, then the questions that this makes the
  enumerator answer again, then the blocked question again if it is still
  relevant.
- **Pause** (spec 07, Amendment 12): the form is saved and closed. The pause
  gives `EXIT` then `REOPEN`, between the screen after which it comes and the
  next one; a pause that comes inside a screen of several questions takes place
  after that screen. The form time of both is the same within 1 second, and the
  device time between them is the length of the pause within 1 second.
- **Reopened forms** (spec 13, Amendment 8). After the first `EXIT` and
  `FINALIZE` come `REOPEN`, the visits of the questions answered during the
  reopening, `EXIT` and `FINALIZE`. The time to open the form and find the
  question (30 to 180 seconds) comes before the first of these visits and
  belongs to no field. The device time between `FINALIZE` and `REOPEN` is the
  time between the two, within 1 second.
- An interview sent twice (spec 14) has the same events in both submissions.

### Choices

A visit of a `select_one` or `select_multiple` question has the values and the
labels of the choices offered at that moment, in the order displayed: those
left by the choice filter, or loaded by `search()` (spec 07, Amendment 3; their
labels are read from the file's label column, spec 12). The two lists have the
same length. Labels are those of the form's default language, as the engine
displays them; the value stands for a label that is empty or cannot be read.
Rankings (spec 07, Amendment 13) are select_multiple questions like others.

The order is the form's, except with the appearance `randomized`, alone or
beside others:

| Appearance | Order |
|---|---|
| `randomized` | random |
| `randomized(x, y)` | random, except the first `x` and the last `y` choices, which keep their places |
| `randomized(s)`, `randomized(s, x, y)` | likewise, the order depending only on the seed `s` (a number or a field) and the choices offered |

A random order is drawn for each submission and each question of the form
(by path, with its positions) and stays the same at each visit while the
choices offered are the same. Every order is possible.

## Files

```java
public final class TextAudit {
    public static java.util.Optional<TextAudit> of(FieldCatalog catalog, SimulationConfig config);
    public boolean eventLog();
    public boolean choices();
    public double share();                              // 0 to 1
    public String fileName(Submission submission);      // TA_<uuid>.csv
    public String csv(Submission submission);
    public java.util.SortedMap<String, String> files(java.util.List<Submission> submissions);
}

// FieldInfo gets a fifth component, String appearance ("" when the catalog has none);
// the constructor with the four others remains and gives "".

// added to SurveyCtoExporter:
public SurveyCtoExporter withTextAudit(TextAudit audit);   // a copy; the original is unchanged
```

- `of` is empty without `textAudits`, or when the catalog has no field of type
  `text audit`. With several such fields, the first one's appearance counts.
- The **appearance** (key `appearance` of the catalog, spec 02, Amendment 9) is
  a list separated by `;`, blanks and case ignored: `eventlog`, `choices`, and
  `p=<number>` from 0 to 100, the percentage of submissions audited. Without
  `p`, or when it cannot be read, all are. Anything else is ignored.
- Whether a submission is audited is drawn with probability `share()` from
  `config.seed()` and the submission's number alone.
- `files` has an entry, name to content, for each audited submission whose
  instance has a `text audit` field that is relevant. The name is `TA_`, the
  instance ID without `uuid:`, `.csv`.
- With `withTextAudit(audit)`, the exports (wide and long) hold in `text audit`
  columns `media\TA_<uuid>.csv` for the submissions that have a file and an
  empty cell for the others. All else is unchanged.
- `null` arguments throw `NullPointerException`.

### Format

UTF-8 without byte-order mark. Every cell is in double quotes, `"` doubled
inside; cells are separated by `,` and every line, the last included, ends with
LF.

With `eventlog`, one line per event:

```
"Device time","Form time (ms)","Field name","Event","Duration (ms)"
"2026-12-29T17:07:15.539+0100","319","","Start form",""
"2026-12-29T17:07:19.135+0100","3915","age","Visit field","6754"
"2026-12-29T17:09:38.571+0100","109015","","Exit form",""
```

The device time has the UTC offset of `config.timeZone()` at that moment
(`+0000` for UTC). The names of the events are `Start form`, `Visit field`,
`Exit form`, `Reopen form` and `Finalize form`.

Without `eventlog`, one line per field visited, in the order of the first
visits:

```
"Field name","Total duration (seconds)","First appeared (seconds into survey)"
"person[1]/p_age","5","326"
```

The total of the durations of its visits, and the form time of the first one,
in seconds rounded to the nearest (half up).

With `choices`, two more columns, `Choice values` and `Choice labels`: the
values and the labels, each joined with `]|[`; empty when there are none. A line
that stands for several visits has the choices of the first.

## Command line

`--text-audits` (without a value; giving it twice is a usage error) turns the
setting `textAudits` on. The usage text names it. When the setting is on:

- the files are written in the directory `media` of the output directory, which
  is created if needed; its other files are left alone;
- the exports hold their paths;
- `Files:` in the report has one line for them all, just before
  `run-report.txt` and the files of the back-check: `media/TA_*.csv (<k> files)`,
  absent when there are none;
- a form without a `text audit` field gives one warning that says that text
  audits were asked for and that the form has none. The run goes on;
- with `--backcheck` (spec 10, Amendment 8), the back-check's submissions get
  theirs in the same way, in `backcheck/media`, with a line
  `backcheck/media/TA_*.csv (<k> files)` after the other files of the
  back-check. The warning on a form without the field is given for the survey's
  form only.

Without the setting, nothing changes: the column holds a URL, as in spec 08.

## Randomness

Events and files depend only on the form, the attached files and the
configuration, and are reproducible. The draws of this module change nothing
else: with and without `textAudits`, and whatever `goBackRate`, submissions
have the same instance, times, warnings and records, and the exports differ
only in the `text audit` columns.

## Clarifications

Answers to the questions of `specs/16-text-audits.questions.md`:

1. Without pauses, repairs and adjustments for minimum times, a screen begins in
   the second (of form time) that a `calculate_here` `duration()` placed just
   before it shows; a note and the question whose time it shares begin and end
   together with that question's time. The limit of 6 seconds applies to the
   time that the walker gives the screen, before the end of the form or any
   other visit is taken from it.
2. In a converted form the seed is an expression of the XForm, so a field is an
   absolute path (`/data/seed`). A field that holds the integer 5 gives the same
   order as the literal `5`.
3. A `p` outside 0 to 100, or not a finite number, cannot be read: all
   submissions are audited.
4. A submission built with `Submission.of` gets a file like any other: only the
   draw and the relevant field count. Its content is not prescribed.
5. A `null` element of the list throws `NullPointerException` too.
6. Yes: the survey's line comes after its other files and before those of the
   back-check; the back-check's line is the last before `run-report.txt`.
7. A question to which the walker gives no time (it keeps a default value, or it
   was blocked and repaired) takes a part of another question's time, as a note
   does.
8. "The draws of this module change nothing else" (Randomness) also holds for a
   select whose answer is no longer among the choices that its filter leaves,
   for instance after an earlier answer was repaired or corrected: whether that
   answer is kept, emptied or given again, and what is computed from it, is the
   same with and without text audits.
9. Yes (question 7): going back to a select whose filter now leaves other
   choices shows these choices and changes neither its answer nor anything
   computed from it.

## Amendment 1: the choices of the last display

In real files (`samples/essai_terrain/FINDINGS.md`), every line of a question has
the choices of its last display. So all the `VISIT` events of a field (the same
path, with its positions) have the values and labels of its last visit in the
submission, in the order displayed then: visits made when going back, during a
repair and during a reopening count. Without `eventlog`, a line that stands for
several visits has them too. This replaces "offered at that moment" and "the
choices of the first" above, and clarification 9 as far as the lines of the
earlier visits are concerned. The two submissions of an interview sent twice
still have the same events.
