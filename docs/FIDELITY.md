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
| Plug-in `custom-table-grid` | 1 | the cells row by row, each followed by `\|` (README) | an ordinary text |
| Plug-in `custom-specify-other` | 1 | the text typed is in the plug-in's metadata (README) | no metadata |
| Encrypted forms (`public_key`) | 4 | only fields with `publishable` are readable without the private key (documented) | the decrypted export |
| `geo-scatter()` | 0 | moves the point at random (documented) | the point unchanged |
| Corners of a plot | 1 | – | often fewer than three, and sides that cross: implausible areas |
| Web submissions | – | `deviceid` is `(web)`, no audio audit, no conversation stream, `phone-call-log()` blank (verified) | always a phone |
| Comments | 17 | the address of a CSV file when a comment was made (verified) | always blank |

## Unverified

| Feature | Forms | What to find out |
|---|---|---|
| File name when the form has a single audio audit that does not start at 0 | 7 | with the name of the field or not |
| `text audit` with `p=` below 100 | 0 | the cell of a submission without a file |
| `index()`, `position(..)` after an instance is removed | 30 | seen twice: 1 and 3 for the two that remain. Not simulated: ctosim removes no instance |
| `area()` of a geopoint repeated for each corner of a plot | 1 | the value, also with fewer than three corners |
| `once()` to keep the value of a filter that changes by itself | 0 | advised by the report, documented for `calculate` and `calculate_here`; holds on the phone and on the web before finalisation (`ctosim_essai_once.xlsx`); exports awaited |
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
  blocking notes, required questions at finalisation (Android); constraints checked again at
  finalisation (Android and web).
- Since 2026-12-31: audio audits (names, blank cells; ctosim leaves the field's name out when the
  form has a single one, seen with `s=0` only), questions filled in once by a calculation, 0/1
  columns of a `select_multiple` with `search()`, `<repeat>_count` after the count went down,
  `month-year` on a `datetime`, `device-info()` on a phone.
- Since 2026-12-31, on a phone and on the web: a group with relevance `index() <= ${count}` around the
  questions of a repeat hides the extra instances when the count goes down (`ctosim_essai_roster.xlsx`).
- `or_other` (names, columns, text audit), `acknowledge` on a phone (`OK`; not supported by web forms, blank),
  `${question}[2]` (accepted by the server, always blank), `area()` of a single point (0),
  `phone-call-duration()` without a call on a phone (0) (`ctosim_essai_douteux.xlsx`).
- `background` on `date` and `time` (never displayed, blank), at most nine digits in an `integer`,
  `phone-call-log()` without a call on a phone, `sensor_stream conversation` with a period
  (`ctosim_essai_douteux.xlsx`).
- The relevance `index() <= ${count}` on `begin repeat`: the extra instances are neither displayed,
  exported nor counted (`ctosim_essai_roster2.xlsx`).
- `version()`, the language of `choice-label()`, a filter `value != ${x}`, instances that take another choice
  when one is unticked (`samples/essai_fidelite/FINDINGS.md`).
- A choice filter with `now()`, `today()`, `duration()`, `random()` or `uuid()`: the list is made again each
  time the question is asked and at finalisation, which erases an answer no longer offered; a relevance on
  `begin repeat` that hides an instance: the next ones are never made (`ctosim_essai_suivi.xlsx`,
  `ctosim_essai_suivi2.xlsx`).
- Text audits, with `eventlog;choices` and without any appearance but `p=100`; corrections after finalisation (Android).

## Next

1. Corrected on 2026-12-31: audio audits, calculated questions, `search()` columns, count columns,
   `month-year`, `device-info()`.
2. Also corrected on 2026-12-31: what the doubtful settings showed, the protection of a repeat
   in the report, `version()`, the language of the interview, `coalesce()` with more arguments.
3. The trial form `ctosim_essai_gps.xlsx`, to be filled in.
4. Compare the same answers in SurveyCTO and in ctosim, question by question.
