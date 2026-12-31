# Spec 05: disputed tests

## Dispute 1: configurations that are not valid JSON (2026-11-01)

**Tests:** in `AnswerGeneratorOtherChoiceTest`:
`emptyAndLabelSelectsStayBlankEvenWhenRequiredAndFixedToOther` (both
cases), `fixedValuesStillOverrideOtherRateInBothDirections` (both cases).

**Spec:** spec 04, "Errors": a configuration that is not valid JSON is
rejected with a `ConfigException`.

**What the tests do:** they build the configuration
`{"otherCodes":[...],"otherRate":1,"fields":{"answer":{"value":"other_z"}}}}`,
with one closing brace too many (lines 181 and 208: `"}}}"` after the
value, inside a string the helper already closes). Loading it fails with
`invalid JSON at line 1 (Unexpected close marker '}')` before any answer
is drawn, so the behaviour the tests are about is never reached.

**Requested change:** remove the extra closing brace, keeping the
assertions.

## Adjudication (2026-11-07)

**Dispute 1 upheld: correct both JSON fixtures; retain all assertions.**
`AnswerGeneratorTestSupport.config` wraps the supplied members in an outer
JSON object. Each disputed fixture opens only `fields` and `answer` within
those members, so it must close two objects, not three. Spec 04's Errors
section requires invalid JSON to be rejected with `ConfigException`; these
tests must supply valid JSON to reach the behavior specified by spec 05.

- `fixedValuesStillOverrideOtherRateInBothDirections`: removed the extra
  closing brace for both parameterized select kinds. Kept every fixed value
  and both rate cases. Spec 05's Fixed value rule returns the override value
  on every nonblank call, including a value not among the offered choices
  (confirmed assumption 12). Amendment 4 leaves this precedence unchanged.
- `emptyAndLabelSelectsStayBlankEvenWhenRequiredAndFixedToOther`: removed the
  extra closing brace for both parameterized select kinds. Kept both empty
  and label scenarios and their null assertions. Spec 05's Blank answers
  rule and clarification 12 make empty selects blank even when required or
  fixed; Amendment 1 explicitly imposes the same result for label selects.
  Amendment 4 preserves these rules.

**Validation:** Ran `mvnw.cmd -o -q test`, followed by an offline `-e`
diagnostic run. Both stopped in `testCompile`; the diagnostic identifies
`java.nio.file.AccessDeniedException` for the cached
`.tools/m2/com/fasterxml/jackson/core/jackson-databind/2.13.2.1/jackson-databind-2.13.2.1.jar`.
Compilation and runtime results remain unverified. Logs are under
`.codex-runs/answer-generator-dispute/`; the build limitation is also recorded
in the questions file. No production source was read or modified.

## Dispute: `month-year` on `DATETIME` (Amendment 6)

`AnswerGeneratorMonthYearAppearanceTest.monthYearDoesNotNormalizeDatetimeQuestions`
expects the appearance to have no effect on a `DATETIME` question (`2025-03-17T..`).
Amendment 6 gives it one: the day is that of `today`, or the last of a shorter month,
even outside the range. Its clarification says that it replaces the earlier behaviour.

## Adjudication (2026-12-31)

**Upheld the `month-year` dispute.** Amendment 6 supersedes the expectation
in `monthYearDoesNotNormalizeDatetimeQuestions`. The draw supplies the year
and month. The interview supplies the day, capped at the last day of the
drawn month, even when that puts the answer outside the drawing range.

Renamed the test to `monthYearDatetimeUsesInterviewDayOrLastDayOfDrawnMonth`.
With an interview on 2026-04-30 and each range limited to the 17th, the
expected dates are 2025-03-30, 2025-02-28 and 2024-02-29. These cases
distinguish the interview day from both the sampled day and the first day
required for `DATE`, and cover both February lengths. The time format
check is unchanged.

## Dispute: integers beyond nine digits (Amendment 7)

1. `AnswerGeneratorNineDigitRangeTest` does not compile: line 149 calls `override(...)`,
   which is not imported (it is a static method of `AnswerGeneratorTestSupport`).
2. `AnswerGeneratorRealisticDistributionTest.normalMeansHandleNegativeHalfTiesZeroAndIntegersBeyond32Bits`
   expects an `INTEGER` answer of 2147483649 from a distribution without spread, with the range
   -3000000000 to 3000000000. Amendment 7 reduces that range to nine digits, and its
   clarification (50) says that a distribution without spread is a draw: 999999999.

## Adjudication of Amendment 7 (2026-12-31)

1. **Upheld the missing import.** Added the static import of
   `AnswerGeneratorTestSupport.override` in `AnswerGeneratorNineDigitRangeTest`.
   Kept the assertion in `entirelyOutsideRangeWithNoIntegerStillRoundsItsMinimum`.
   Amendment 7 preserves the range [999999999.6, 999999999.8] because it lies
   entirely above L. It contains no integer, so the Numbers rule gives
   `Math.round(min)`, or `1000000000`.

2. **Upheld the correction to the zero-spread draw.** In
   `AnswerGeneratorRealisticDistributionTest`, changed the expected integer
   for a mean of `2147483648.5` to `999999999`. The configured range
   [−3000000000, 3000000000] contains all of L, so Amendment 7 reduces it
   to L. Clarification 50 treats a distribution with zero spread as a draw.
   Under Amendment 3 the mean therefore moves to the upper endpoint before
   rounding. The fixed-value exception does not apply.
