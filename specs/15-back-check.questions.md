1. Which ID counts if the visit has none? I used the main form’s finished ID answer, including a retained default, and treated a missing answer as blank. This affects `idComesFromTheFinishedInterviewEvenWhenNoVisitIdWasAssigned` and `blankIdsAndAllButTheFirstOccurrenceAcrossEnumeratorsAreExcluded`.

2. Can a failed visit reserve an ID? I read “no interview with a lower number” as including failed visits. A later success with that ID is excluded in `lowerNumberWithSameIdBlocksLaterFoundInterviewEvenIfFirstWasNotFound`.

3. Which rules win for shared consent, availability and visit number fields? I applied the consenting, found-at-first-visit rules before ordinary copy and rate rules in `fakeRefusalsRemainEligibleAndEveryFollowUpGivesConsent` and `aSuccessfulLaterAttemptBecomesAnAvailableFirstVisitAtTheOriginalLocation`.

4. Does a missing main target also invalidate an existing match key? I counted two warnings, one for the missing target and one for the unshared key. I also counted a name under two unusable settings once per setting in `existingButUnsharedNamesWarnIncludingBothSidesOfBrokenMatch`.

5. What counts as finding another answer? I assumed the walker finds an ordinary alternative when it is directly available in a short list or the configured range contains only that alternative, even if no nearby number is allowed. This affects the forced changes and fallback cases in `BackCheckAnswersTest` and the binary draws in `BackCheckRatesTest`.

6. How should equal results be compared? I compared the public submission values, including XML and diagnostics, without requiring object identity or a particular implementation of Submission.equals. This affects both replay and default-plan tests in `BackCheckContractTest`.

7. Can the tests supply controlled inputs directly? I used public FormWalker visits and individual InjectedProblem records to isolate the documented matching conditions, assuming the module does not require Fieldwork provenance or revalidate how a problem arose. This affects the controlled visit, problem and repeat cases in the selection, schedule, answers and cells tests.

8. Which comparison applies when only one of two corresponding select multiples uses the ranking plug-in? I left this case open. All comparisons in `BackCheckRankingTest` use the same ranking status on both forms.
