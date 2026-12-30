
# Dispute: tests that expect the choices of each visit

Amendment 1 gives all the visits of a field the choices of its last display, and
spec 07, Amendment 19 no longer has an optional answer given again after a
correction. Still written for the earlier rules:

- `TextAuditChoicesTest.correctionRefreshesTheFilterButSummaryRetainsTheFirstOffer`:
  `city` is optional, so it is erased at finalisation and not visited again.
- `TextAuditFilteredAnswerTest`: `assertParity` requires that a visit of `pick`
  shows `old`; once `pick` was displayed again, no visit does. This concerns the
  three parameterised tests. Their purpose (the same answers with and without
  audits) still holds.

Requested: bring them in line with the two amendments.

## Decision

1. **TextAuditChoicesTest — keep the visit sequence and fix the choices.**
   The fixture binds `city` with `required="true()"`. Changing `region` to
   south removes both northern answers and leaves an available replacement.
   Spec 07, Amendment 19 therefore requires another answer and visit. Under
   spec 16, Amendment 1, both visits, both event-log rows and the summary
   must show only `b` / `Beta`.

2. **TextAuditFilteredAnswerTest — fix the shared assertion in all three tests.**
   Spec 16, Amendment 1 makes the last display decisive, so a return to
   `pick` can remove `old` from every audit row. A filter change alone does
   not establish a new display. The tests now require a visit and compare
   every visit's ordered values and labels with the last one. The forced
   return also checks that there are multiple visits and that the final
   choices are the two eastern options. Clarification 8 still requires the
   same answers, calculations and interview records with and without audits.
