1. How closely should individual screen boundaries follow the walker's whole-second clock? In TextAuditWalkTest I assume that, without pauses, repairs or minimum-time adjustments, a new screen starts in the second shown by the preceding duration() marker. Notes and excursions share their designated question's budget. I assume the six-second cutoff uses that budget before deducting closing time.

2. How is a field seed written in a converted XForm? In TextAuditChoicesTest.explicitSeedAloneDeterminesOrderAcrossFormsQuestionsAndSubmissions I use an absolute XPath such as /data/seed and treat an integer answer as equivalent to the same numeric literal.

3. What happens to a numeric p outside 0 through 100, or a nonfinite p? TextAuditFilesTest.missingOrUnreadablePercentageAuditsEveryone treats it as unreadable and defaults to all submissions.

4. Is a submission made with Submission.of eligible for a file even though its event list is empty? TextAuditFilesTest assumes eligibility still depends only on sampling and presence of a relevant audit element. It leaves the contents of such a file unspecified.

5. Does the null argument rule cover null elements inside the submissions list? TextAuditFilesTest.nullArgumentsFailExplicitly assumes that files rejects a null element with NullPointerException.

6. Where do media entries go when both forms are audited? TextAuditBackCheckTest follows spec 10's existing order and places the survey media line before the back-check files and the back-check media line immediately before run-report.txt.

7. Does clarification 8 also cover a filter that changes when a later question is answered, before an ordinary go-back? TextAuditFilteredAnswerTest assumes it does and compares the answer and its calculation with the unaudited walk, without prescribing what happens to the old choice.

8. Does a filter reevaluated at finalisation or after a correction count as a display if the enumerator never returns to the field? TextAuditLastDisplayTest assumes only a VISIT counts. The tests aChangedFilterWithoutAnotherVisitDoesNotRewriteTheLastDisplay and reopeningDoesNotReviseChoicesOfAQuestionThatWasNeverRedisplayed keep the choices last shown.

9. When two search() queries return the same codes with different labels, which labels belong to the last display? TextAuditLastDisplayTest assumes the labels come from the matching rows of the last query, even when the codes stay in the same order. The search label, batch and resent-copy tests depend on this.

Answers to 8 and 9: confirmed. Only a visit displays a question (8), and the labels
are those of the rows of the last query (9).
