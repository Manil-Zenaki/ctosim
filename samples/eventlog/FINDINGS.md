# What real `eventlog;choices` text audits hold

Read on 2026-12-29 from four submissions of `ctosim_eventlog.xlsx`: two filled
in with the web application (desktop browser), two with an Android phone. The
files themselves are in `samples/private/eventlog/` (not versioned).

## The file

- UTF-8 without byte-order mark, lines ending with LF (the last one too), every
  cell in double quotes, empty cells included.
- Header: `Device time`, `Form time (ms)`, `Field name`, `Event`,
  `Duration (ms)`, `Choice values`, `Choice labels`.
- Device time: `2026-12-29T17:07:15.539+0100`. The phone writes local time with
  its offset, the web application writes UTC (`+0000`). The CSV export shows
  local time in both cases.
- Form time: milliseconds the form has been open, from a few ms to half a second
  at the first row. Device and form time differ by the same amount from row to
  row (within 1 ms) while the form is open.

## Events

| Event | Field name and duration |
|---|---|
| `Start form`, `Exit form`, `Reopen form`, `Finalize form` | both empty |
| `Visit field` | both filled in |

- One `Visit field` row per visit, in time order. Going back, or jumping with the
  list of questions, only shows as a new visit.
- Visits follow each other without a gap: form time + duration is the form time
  of the next row. The exception is the time after the last question (end screen),
  which belongs to no field: 10 to 36 seconds here before `Exit form`.
- The questions of a field list have one row each, with the **same** form time
  and duration: adding up durations counts that screen several times.
- Notes have rows. Calculated fields, groups, repeats and questions that are not
  relevant have none.
- Names: `ecran[1]/riz_kg` in a group, `membre[2]/m_nom` in a repeat, and the
  bare name outside groups.
- A refused answer (constraint, required) has no event: the visit is only longer.
  So does time spent in another application (20 seconds, on both devices).
- `minimum_seconds` did not hold the enumerator back: visits of 0.9 and 1.8
  seconds to a question with a minimum of 8.
- Saving and leaving gives `Exit form`; finalising gives `Exit form` then
  `Finalize form` at the same time. Reopening a saved or a finalised form gives
  `Reopen form`: form time goes on from where it stopped (8 to 32 ms later),
  device time includes the time the form was closed.

## Choices

- Values and labels joined with `]|[`, in the order **displayed**: a randomised
  list keeps its order through one submission and differs between submissions; a
  filtered list has only the choices shown. Empty for other kinds of field.
- When a filtered list changes, every line of the question has the choices of its
  **last** display (`samples/essai_terrain/FINDINGS.md`).
- **Not explained**: one of the two phone submissions has no choices at all, on
  every row. The other phone submission, a few minutes later, has them.

## The submissions

- `starttime` is `Start form` and `endtime` the **last** `Finalize form`,
  corrections after the first finalisation included.
- `duration()` is the final form time in seconds, closed time left out: 362.482
  gave 362, 268.946 gave 269, 168.130 gave 168, 109.015 gave 109.
- The server's do-file reads dates with `DMYhms` although this export writes
  `Dec 29, 2026 11:19:53 AM`: `submissiondate`, `starttime` and `endtime` are
  missing in all four rows after the import (checked in Stata), without an error.
- Only the phone let the user change a finalised form.
