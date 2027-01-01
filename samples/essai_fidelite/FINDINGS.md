# What the fidelity trial showed

## `ctosim_essai_fidelite.xlsx`

Four submissions of version 2612300001, filled in by the project owner on 2026-12-30:
passes 1 to 3 on an Android phone (SurveyCTO Collect 2.86.0), pass 4 on the web (web
forms 2.86.1). The files stay private. ctosim was run on the same form with the same
answers and the same changes (`corrections`).

### Differed from ctosim

Corrected on 2026-12-31 (`docs/FIDELITY.md`).

| | SurveyCTO | ctosim |
|---|---|---|
| Names of the audio files | see below | `AA_<uuid>_AFTER_0S.m4a` for all |
| Audio audit not recorded (`p=0`, second audit by time, start question never shown, not relevant, web) | blank cell | blank only when not relevant |
| `v_txt_libre`: calculation on a question that is not read only, base changed from 10 to 20 | `base 10`: calculated once, not again (4 of 4 submissions, the 3 with the change included) | `base 20` |
| 0/1 columns of a `select_multiple` with `search()` | one for each value present in the export: `multi_search_201`, `multi_search_203`, not 202, which nobody chose | one for the row of the choices sheet: `multi_search_code`, always 0 |
| `personne_count` after `n_pers` went from 3 to 2 | 2 | 3 |
| `month-year` on a `datetime` answered in March | the 30th, the day of the interview (the 28th once) and the time typed | a day at random |
| `device-info()` on the phone | `google\|Pixel 7\|17\|SurveyCTO Collect 2.86.0 (55cec09)` | `ctosim` |

**Audio files.** All eight audits of the form, on the phone:

| Field | Appearance | File, after `AA_<uuid>` | Length |
|---|---|---|---|
| `aud_temps` | `p=100;s=5;d=15` | `-aud_temps_AFTER_5S.m4a` | 15 s |
| `aud_temps_2` | `p=100;s=30-60;d=5` | none | |
| `aud_a1` | `p=100;s=a1;d=a1` | `-aud_a1_a1.m4a` | 6 to 9 s |
| `aud_a2_a3` | `p=100;s=a2;d=a3` | `-aud_a2_a3_a2.m4a` | 13 to 16 s |
| `aud_sans_p` | `s=a3;d=a3` | `-aud_sans_p_a3.m4a` | 5 to 8 s |
| `aud_p0`, `aud_jamais`, `aud_cache` | `p=0`; never started; not relevant | none | |

So: `-`, the name of the field, `_`, then `AFTER_<s>S` or the name of the start
question. Audits by time exclude each other, those on questions overlap one by time.
**Not settled**: the files of the second and third coverage forms, with a single audit
and `s=0`, were `AA_<uuid>_AFTER_0S.m4a`, without the name of the field. One audit
against several, or two versions of SurveyCTO?

### Same as ctosim

- Read-only questions with a calculation follow the change (`40`, `base 20`); the
  read-only choices and their 0/1 columns too.
- Fewer people in a roster: **the extra instance stays in the data** with its answers
  (`p_age_3` = 33 with `n_pers` = 2), and `sum()` and `join()` count it. Seen on the
  phone, going straight to the end or through every screen.
- Region changed: the `search()` answers stay unless the question is displayed again,
  the filtered ones are erased (now for `select_multiple` too, and on the web).
- Column names of repeats in three and four levels, `format-date()`, `position(..)`.
- Text audits without `eventlog`: one line per question in the order of the first
  visit, totals over all the visits, the removed instance included.
- `lien`, with a blank `filter` cell: 14 kept 4 times of 4, 7 of 7 with the first trial.

### Not simulated

- **An instance removed in the middle.** After the first of three purchases was removed,
  the two others had `index()` and `position(..)` 1 and **3**, not 1 and 2 (phone and web).
- An answer hidden, then shown again, comes back (`cachee` = `abc`, passes 2 and 4).
- Web: seconds in typed times, `device-info()` is the browser's.

## `ctosim_essai_reprise.xlsx`

Three submissions of version 2612300001, the same evening: passes 1 and 2 on the phone,
pass 3 on the web. In pass 1 the base stayed at 10, so that it says nothing about the
calculations.

- **Calculated question, not read only.** With the base changed to 20, the answer left as it was
  stays `base 10`, even when its screen is displayed again (pass 2). `MODIF`, and B and C
  instead of A and C, stay too, with the right 0/1 columns.
- **Roster A, from 3 to 2** (three passes): `roster_a_count` is 2, and the third person stays in
  the data with the age 13, which `join()` includes. Going through every screen on the phone, **the
  third person's question is still displayed**: the log has a visit to `roster_a[3]/a_age`.
- **Roster B, from 3 to 2 and back to 3** (three passes): the third person has kept the age 23.
- **Constraint broken by a later change** (80 with a ceiling of 50): blocked in the three
  passes. When finalising, on the phone and on the web, when the question was not displayed again;
  when leaving the question, on the phone, when it was. ctosim gives such an answer
  again at the end of the form, too.
- **Text audits.** A blocked finalisation has no event of its own: the log shows a visit to the
  question. Jumping with the list of questions leaves gaps of 4 to 20 seconds that belong to
  no field.

## `ctosim_essai_roster.xlsx`

Three submissions of version 2612310001, on 2026-12-31: passes 1 and 2 on the phone, pass 3 on
the web. Three rosters of three people, all lowered to 2, roster B then raised to 3 again. In A and
B the question is in a group with relevance `index() <= ${count}`; the control has no group. The
three passes give the same results.

| | Control, 2 | A, 2 | B, 3 again |
|---|---|---|---|
| Age of the third person in the export | 13 | blank | 33, not typed again |
| `join()`, `sum()`, `max()`, `count()` and `count-if()` of the age | third included | third left out | all three |
| `count()` of the repeat | 3 | **3** | 3 |
| `<repeat>_count` | 2 | 2 | 3 |
| Third question displayed in a second visit of every screen (pass 2) | yes | no | yes |

- **The protection works**, and lowering the count by mistake loses nothing.
- **It does not correct `count()` of the repeat itself**, which still counts the extra instance. A
  calculation outside the group (`a_index_3` = 3) stays in the export, too.
- The hidden question is required and did not prevent the submission: the logs go straight from
  the last screen to `Finalize form`.
- ctosim gives the same results with the same counts and changes: columns, blank cells,
  counts, and names of the fields in the text audit.

## `ctosim_essai_douteux.xlsx`

Two submissions of version 2612300001, on 2026-12-31: one on the phone, one on the web. The
server accepted every setting.

| Setting | Phone | Web | ctosim |
|---|---|---|---|
| `background` on `date`, `time` | not displayed, blank | same | **displayed, random value** |
| Integer of ten digits | the tenth digit cannot be typed, no message | same | **ten digits when a constraint asks for them** |
| `sensor_stream conversation`, `period=#` | `CV_<uuid>_PERIOD_1.csv` | blank | **blank** |
| `phone-call-log()`, no call | `Form started\|\|0`, line break, `Form exited\|\|331` | blank | **blank** |
| `phone-call-duration()`, no call | 0 | blank | 0 |
| `acknowledge` | "OK. Continue", not ticked beforehand; `OK` | error message "trigger fields" not supported, then a text box; left blank | `OK` |
| `or_other` | code `other`, text in `<question>_other` | same | same |
| `${valeur}[2]` in a calculate | accepted, **blank** although the second value exists | same | same |
| `area()` of a single point | 0 | 0 | 0 |

- The columns are the same as ctosim's, in the same order. With a `select_multiple`, two columns
  have the same name: `soutiens_other` is the 0/1 column, then the text typed.
- The stream has one line per second, with the field displayed (`ligne[1]/valeur` in a repeat, blank
  when none is), 0 or 1 in `mean`, `min` and `max`, and stops at 309 seconds for a form of 331.
- `Form exited` is the number of seconds of the form (331,053 ms in the text audit).
- In bold, what ctosim did on that day. It now does as the phone does on these four points.

## `ctosim_essai_roster2.xlsx`

Two submissions on 2026-12-31, one on the phone and one on the web. A single roster lowered from 3 to
2, with the relevance `index() <= ${count}` on the `begin repeat` row itself. Same results on both:

- the third instance is no longer displayed, and is not in the export;
- `count()` of the repeat no longer counts it, unlike with the group inside the repeat;
- its answers come back when the count goes up again.

ctosim gives the same results. This is the protection that the report recommends.

## Two forms filled in on the web and on the phone, 2026-12-31

Two test forms, made to try SurveyCTO's own tools, filled in by the project owner with fictitious
answers. Columns (39 of 39 and 28 of 28), answers and calculations are those that ctosim gives, with
these points to note:

- `version()` is the version of the form, the same text as `formdef_version`. It was blank in ctosim,
  and no longer is.
- `choice-label()` gives the label in the language of the interview, not always the default
  one. ctosim now has the setting `language`.
- A `choice_filter` on the column `value` is accepted by the server, but the column cannot be used:
  `value != ${x}` keeps every choice. `value = ${x}` was not tried. The report names these
  filters.
- In a repeat that asks about each ticked choice with `selected-at(${x}, index() - 1)`, unticking a
  choice moves the next one into its instance, with the answers already given there. ctosim does the
  same, and the report names these repeats. The protection is to be tried with
  `ctosim_essai_suivi.xlsx`.

## One instance for each product, and lists that change with time (`ctosim_essai_suivi.xlsx`)

One pass on the phone, one on the web, 2026-12-31.

- **The protection holds when all the products were ticked first.** After a product is unticked, the
  kilos of the protected roster stay with their product, and come back when it is ticked again, at each
  step on the phone and on the web. In the other roster they move.
- **The export numbers the instances that are left.** With products 1 and 3, the columns `p_..._2` hold
  product 3: `p_index_2` and `p_code_2` are 3, `suivi_p_count` is 3. The code must be read, not the
  column number.
- **Not covered:** a first answer that leaves out an earlier product. In JavaRosa, the instances after
  one that is not relevant are then never made (only product 3 ticked: no question at all). A relevance
  on a group inside the repeat does not have this problem. `ctosim_essai_suivi2.xlsx` tries both.
- **Web, choice filter with `now()` or `random()`:** the list is made again when the question is
  displayed again, no answer having changed. An answer that it no longer holds is not ticked and is
  lost. ctosim keeps the list.
- **At finalisation (web):** `l_heure`, "10" on the last screen, is blank in the export, the minute
  having changed; `l_heure_ref`, still offered, is kept. ctosim erases in the same way. On the phone,
  the last screen had "16" and "17", and both are blank in the export (finalised at minute 8).
- **Text audit:** with `choices`, every visit of a question has the choices of its last display, as in
  spec 16.
- **Phone, `random()`:** the first display had 1 2 6 7 8 11 12; the text audit, after a return to the
  question, has 1 2 5 6 7 8. The filter was therefore evaluated again there too, no answer having
  changed. The return to a question with `now()` was not tried on the phone (`ctosim_essai_suivi2.xlsx`).

## A first product left unticked (`ctosim_essai_suivi2.xlsx`)

One pass on the phone, one on the web, 2026-12-31. Both give the same.

| Ticked | Relevance on the repeat | Relevance on a group inside |
|---|---|---|
| product 3 only | no instance, sum 0 | 33, 3 instances |
| products 1 and 3 | 21 only, 1 instance | 31 33, 3 instances |

- **SurveyCTO does what JavaRosa and ctosim do:** the instances after one that is not relevant are never
  made. A relevance `selected(..., index())` on the repeat loses the answers of the products after a gap;
  on a group inside the repeat it does not, but `count()` and `join()` see all the products.
- **The list of a filter is made again on a return,** on the phone as on the web: `now()` offered minute 0,
  then minute 2 (web: 6, then 9), not ticked; the last screen shows the answer blank. `random()` offered other numbers,
  and the answer, still offered, was kept.
- **At finalisation, a filter with `random()` is evaluated again too** (phone): the last screen had
  "1", and `l_hasard` is blank in the export. The three other finalisations kept the answer, as a draw
  that offers it again would. ctosim does not check these filters and always keeps the answer.
- **Export:** with products 1 and 3, `suivi_p_count` is 3 but only the columns `p_..._1` exist; the group
  version has the three instances, `g_kg_2` blank.

## once() in a choice filter (`ctosim_essai_once.xlsx`)

One pass on the phone, one on the web, 2027-01-01: screenshots, export and text audits agree. The form was
saved and opened again on the phone only.

| Filter | Return a minute later | Last screen | After saving and opening again |
|---|---|---|---|
| `now()` | other minute, not ticked | blank | blank |
| `once(now())` in a `calculate` | kept | kept | kept |
| `once(now())` in a `calculate_here` | kept | kept | kept |
| `random()` | phone: other numbers, still ticked; web: other numbers, not ticked | blank | blank |
| `once(random())` in a `calculate` | kept, same list | kept | kept, same list |

- **The protection that the report advises holds on the phone and on the web:** the values kept by `once()` are the
  same on the last screen at each step.
- **With `random()`, one visit can keep the answer and the next one lose it:** on the phone, the answer was ticked on the
  way back and blank on the last screen, after going forward again.
- **The export:** in both submissions the three protected answers and the three kept values are there, as on
  the last screen, and the two others are blank. Both forms were finalised at another minute than the kept one.
- **Text audit:** every visit has the choices of the last display of its question, also after the form is opened
  again, as in spec 16.
