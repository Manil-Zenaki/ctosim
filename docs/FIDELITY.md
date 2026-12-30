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
(text audits), `samples/essai_terrain` (answers no longer offered, protections),
`samples/essai_fidelite` (audio audits, calculated questions, rosters that change).

## Gaps

| Feature | Forms | SurveyCTO | ctosim |
|---|---|---|---|
| `audio audit`: names | 12 | `AA_<uuid>-<field>_AFTER_<s>S.m4a` or `-<field>_<start question>.m4a` (verified with several audits) | the same name, `AFTER_0S`, for all |
| `audio audit`: `p=` below 100, audits by time that exclude each other, start never reached | 12 | blank cell (verified) | always recorded |
| `device-info()` | 11 | `brand\|model\|Android version\|SurveyCTO Collect version (build)` (verified) | `ctosim` |
| Question with a calculation, not read only | 12 | calculated once, not again when its base changes (verified) | calculated again |
| 0/1 columns of a `select_multiple` with `search()` | 6 | one for each value present in the export (verified) | one for the row of the choices sheet |
| `<repeat>_count` after the count went down | 30 | the new count, the extra instances staying in the data (verified) | the old count |
| `month-year` on a `datetime` | 2 | the day of the interview (verified) | a day at random |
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
| File name when the form has a single audio audit that does not start at 0 | 7 | with the name of the field or not |
| `background` on `date` and `time` | 4 | documented for `geopoint` only; ctosim draws a value at random. Shown as an ordinary question, hidden, or filled in with the current time? |
| A calculated answer that the enumerator changed, when its base changes afterwards | 12 | whether the change stays |
| `text audit` with `p=` below 100 | 0 | the cell of a submission without a file |
| `index()`, `position(..)` after an instance is removed | 30 | seen twice: 1 and 3 for the two that remain. Not simulated: ctosim removes no instance |
| Reference to one instance (`${q}[n]`) | 2 | whether SurveyCTO accepts it |
| `or_other` | 1 | names and columns of the extra question |
| `acknowledge` (not in the documentation) | 2 | the stored value |
| `area()` of a geopoint repeated for each corner of a plot | 1 | the value, also with fewer than three corners |
| `geoshape`, closed `geotrace` | 0 | whether the first point is repeated at the end; `area()` of both (an open `geotrace` is verified) |
| `distance-between()`, `short-geopoint()` | 0 | the values |
| Order of the calculations | 48 | whether an answer can be erased by it on a phone: kept 7 times of 7 |
| Removing an instance, or shortening a roster, on purpose | 30 | not simulated |
| iPhone | – | everything |

Appearances that only change the display according to the documentation, or are not
mentioned there, are not listed: `quick`, `new`, `annotate`, `placement-map`,
`show_formatted`, `label-side`, `table-list`, `horizontal`, `multiline`.

## Verified

- The other field types, and 41 of the 49 functions of the 48 forms, are in a reference form of the
  first five trials
  (`true()` and `false()` are not, but leave no doubt).
  `subscriberid`, `simserial` and `caseid` were always blank there.
- Wide and long exports: columns, order, names in up to four levels of repeats, 0/1 columns,
  attachment addresses, `instanceName`, form versions.
- Choice filters, `search()` on `select_one`, pre-filled answers that are not offered,
  blocking notes, required questions at finalisation (Android).
- Text audits, with `eventlog;choices` and without any appearance but `p=100`; corrections after finalisation (Android).

## Next

1. Correct the verified gaps: audio audits, calculated questions, `search()` columns, count
   columns, `month-year`, `device-info()`.
2. The two other trial forms of `samples/essai_fidelite` (doubtful settings, GPS).
3. Compare the same answers in SurveyCTO and in ctosim, question by question.
