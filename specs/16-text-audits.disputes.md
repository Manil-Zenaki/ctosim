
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
