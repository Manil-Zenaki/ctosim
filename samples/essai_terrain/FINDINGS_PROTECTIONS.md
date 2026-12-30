# What the protections did on a real phone

`ctosim_essai_protections.xlsx` (version 2612300001), filled in on an Android phone
with SurveyCTO Collect on 2026-12-30 as `README_PROTECTIONS.md` says. Four
submissions: passes 1, 2 and 3, and pass 2 a second time without going through the
questions again ("2 bis"). The files stay private. What was on the screen is what the
person who filled the form in reported; the order comes from the text audits.

| Trap | Protection | On the phone |
|---|---|---|
| choice filter | required | sent back to the question at finalisation |
| `search()` | required alone | **not stopped** (`produit_b`, 2 bis) |
| `search()` | required and a `pulldata()` constraint | sent back to the question at finalisation |
| `search()` | blocking note on a calculated comparison | sent back to the note at finalisation |
| pre-filled, not offered | required | sent back to the question |

- **Order in 2 bis**, each time after going straight to the last screen: `ville`,
  `produit`, `n_bloquante`, `ville_pre`. One question at a time, in form order.
- **Message.** For `produit`, the phone says that an answer is required, not the
  constraint message: displaying the question seems to remove the answer first. The
  note is the only protection that explains.
- **Empty list** (pass 4, region Est, not submitted): sent back to `ville`, required,
  with nothing to choose. The form cannot be finalised until the region changes.
- **Going through every screen** (pass 3): the four questions ask for a new answer.
- **`filter` cells all filled in**: `lien` 14 kept in the four submissions.
