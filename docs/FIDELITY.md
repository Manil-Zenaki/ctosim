# Fidelity to SurveyCTO

What the forms of the teams use, and what ctosim's behaviour rests on for each
feature. Inventory of 2026-12-30 over 48 private forms, disabled rows left out.
Counts are numbers of forms.

## How to read it

The tests of this repository check ctosim against its specs. Only a submission
filled in on SurveyCTO checks the specs. Real data collected by the teams are never
used: every submission below was filled in by the project owner on a test form.

- **Verified**: in a test form with real submissions. The usual case is verified, not
  every combination.
- **Documented**: follows SurveyCTO's documentation, never compared.
- **Unverified**: neither observed nor documented.
- **Gap**: known to differ.

References: `samples/coverage`, `coverage2`, `coverage3` (exports), `samples/eventlog`
(text audits), `samples/essai_terrain` (answers no longer offered, protections).

## Gaps

| Feature | Forms | SurveyCTO | ctosim |
|---|---|---|---|
| `audio audit`: several in a form | 5 | audits that start and end on questions can all be recorded (documented) | the same file name for all of them, so one submission has several cells with one file |
| `audio audit`: `p=` below 100 | 2 | that percentage of the submissions (documented) | always recorded |
| `audio audit`: `s=`, `d=` | 12 | start and end, in seconds or on a question (documented) | ignored; the name always says `AFTER_0S`, seen only with `s=0` |
| `device-info()` | 11 | `brand\|model\|Android version\|SurveyCTO Collect version (build)` (documented) | `ctosim` |
| `sensor_stream` | 4 | a CSV file per submission, Android only (documented) | blank |
| `phone-call-log()`, `phone-call-duration()` | 1 | the calls made during the interview (documented) | blank, `0` |
| Plug-in `custom-table-grid` | 1 | the cells row by row, each followed by `\|` (README) | an ordinary text |
| Plug-in `custom-specify-other` | 1 | the text typed is in the plug-in's metadata (README) | no metadata |
| Encrypted forms (`public_key`) | 4 | only fields with `publishable` are readable without the private key (documented) | the decrypted export |
| `geo-scatter()` | 0 | moves the point at random (documented) | the point unchanged |
| Corners of a plot | 1 | – | often fewer than three, and sides that cross: implausible areas |
| Web submissions | – | `deviceid` is `(web)`, no audio audit (verified) | always a phone |
| Comments | 17 | the address of a CSV file when a comment was made (verified) | always blank |

## Unverified

| Feature | Forms | What to find out |
|---|---|---|
| File name of an audio audit that starts elsewhere than at 0, and the cell when nothing was recorded | 12 | the name; blank or not |
| `background` on `date` and `time` | 4 | documented for `geopoint` only; ctosim draws a value at random. Shown as an ordinary question, hidden, or filled in with the current time? |
| Visible question with a calculation, or read only | 12 | when it is calculated again; the value stored when it is read only. Seen: an enumerator's change to a calculated integer is kept |
| `select_multiple` with a calculation, or read only | 3 | the value and its 0/1 columns |
| `search()` on a `select_multiple` | 6 | the 0/1 columns; whether an answer no longer offered is kept, as for `select_one` |
| `text audit` without `eventlog`, after going back or removing an instance | 6 | the totals and the order of the lines |
| `text audit` with `p=` below 100 | 0 | the cell of a submission without a file |
| Repeats in repeats, three and four levels | 3 | column names |
| `position(..)` | 10 | the values after an instance is removed |
| Reference to one instance (`${q}[n]`) | 2 | whether SurveyCTO accepts it |
| `month-year` on a `datetime` | 2 | the day and the time stored |
| `or_other` | 1 | names and columns of the extra question |
| `acknowledge` (not in the documentation) | 2 | the stored value |
| `format-date()` | 3 | the value |
| `area()` of a geopoint repeated for each corner of a plot | 1 | the value, also with fewer than three corners |
| `geoshape`, closed `geotrace` | 0 | whether the first point is repeated at the end; `area()` of both (an open `geotrace` is verified) |
| `distance-between()`, `short-geopoint()` | 0 | the values |
| Order of the calculations | 48 | whether an answer can be erased by it on a phone |
| Enumerator's moves: going back, changing `repeat_count`, removing an instance | 30 | what happens to the answers already given |
| iPhone | – | everything |

Appearances that only change the display according to the documentation, or are not
mentioned there, are not listed: `quick`, `new`, `annotate`, `placement-map`,
`show_formatted`, `label-side`, `table-list`, `horizontal`, `multiline`.

## Verified

- The other field types, and 41 of the 49 functions of the 48 forms, are in a reference form
  (`true()` and `false()` are not, but leave no doubt).
  `subscriberid`, `simserial` and `caseid` were always blank there.
- Wide and long exports: columns, order, names in two levels of repeats, 0/1 columns,
  attachment addresses, `instanceName`, form versions.
- Choice filters, `search()` on `select_one`, pre-filled answers that are not offered,
  blocking notes, required questions at finalisation (Android).
- Text audits, with `eventlog;choices` and without any appearance but `p=100`; corrections after finalisation (Android).

## Next

1. Correct the documented gaps that touch the data: audio audits, `device-info()`.
2. The trial forms of `samples/essai_fidelite`, filled in on a phone and on the web.
3. Compare the same answers in SurveyCTO and in ctosim, question by question.
