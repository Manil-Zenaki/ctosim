# What the trial form showed on a real phone

Three submissions of `ctosim_essai_terrain.xlsx` (version 2612290001), filled in
on an Android phone with SurveyCTO Collect on 2026-12-30, one per pass of
`README.md`. Passes 2 and 3 change `region` from Sud to Nord on the last screen;
pass 2 then goes to the end without showing `ville` or `produit` again, pass 3
goes through every screen. The files stay private; this is what they hold. The
last column is what ctosim did until then. It now follows the phone (specs 06
Amendment 8, 07 Amendment 19, 16 Amendment 1).

| | Pass 1 | Pass 2 | Pass 3 | ctosim before |
|---|---|---|---|---|
| `today` with `format-date-time(today(), '%Y-%b-%e')` | the date | the date | the date | **blank** |
| `ville` (choice filter), given 21 | 21 | blank | blank | blank |
| `produit` (`search()`), given 201 | 201 | **201** | blank | blank in both cases |
| `ville_pre`, pre-filled with 11, not offered | blank | blank | blank | **another choice, at random** |
| `lien` of member 2, given 14 (blank `filter`) | 14 | 14 | 14 | **erased** |

- **`today` with a calculation.** The form displays the text of the calculation
  (`2026-Dec-30`) and the export has a date (`Dec 30, 2026`), as for a `today`
  field without a calculation. ctosim leaves the column blank.
- **Choice filter.** In pass 2, `ville` was still 21 on the last screen and is
  blank in the data, although its screen was not shown again: the answer goes
  when the form is finalised. JavaRosa's `validate()` does the same, and sends
  the enumerator back to the question when it is required.
- **`search()`.** The answer is not checked at the end: it stays, with a region
  it does not belong to, unless the question is displayed again; then nothing is
  selected and moving on stores a blank.
- **Pre-filled answer that is not offered.** Nothing is selected on the screen
  and a blank is stored. When the choice was offered later (region Nord), it was
  not selected either.
- **Blank `filter` cell.** The answer 14 was kept in the three submissions. In
  JavaRosa it depends on which of `lien_lab` and `liens` is calculated first, an
  order that changes from one loading to the next (kept in 4 loadings of 8).
  ctosim uses the order of the form, where `lien_lab` comes first, and always
  erases it. **Not settled**: whether SurveyCTO never erases it or these three
  were chance (1 in 8 if both orders are equally likely).
- **`join()`** leaves out the members whose question is not relevant (`0 14`), as
  ctosim does.
- **Choices in the text audit.** Every line of a question has the choices of its
  **last** display, the earlier lines included: the first visit of `ville_pre` in
  pass 2 has the towns of Nord while Sud was selected. ctosim writes the choices
  offered at each visit.
