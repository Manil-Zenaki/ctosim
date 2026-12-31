# Disputes — spec 06 (simulated sessions)

## Dispute 1: `now()` compared with `date()` in boolean binds

**Tests:** `SimulatedSessionExpressionTest.simulatedFunctionsAreAvailableInEveryBooleanBindAttribute`,
the four cases with condition
`now() > date('2040-02-28') and now() < date('2040-02-29')`
(indices 2, 7, 12, 17: relevant, required, readonly, constraint).

**Expectation in the tests:** the condition is true when the clock reads
2040-02-28T23:59:58.

**Argument:** no implementation can satisfy it with the engine. Comparison
operators convert date values to numbers with
`XPathFuncExpr.toNumeric`, whose bytecode (JavaRosa 6.0.0) handles a
`java.util.Date` with `DateUtils.daysSinceEpoch(Date)` — an `int`, the
whole number of days. Observed in a simulated session with the clock at
2040-02-28T23:59:58: `now()` holds that date-time, `now() > date('2040-02-28')`
is `false`, `now() < date('2040-02-29')` is `true`,
`number(date('2040-02-29'))` is `25626.0`. The same holds for the native
`now()` in an ordinary session. The spec has been amended ("Amendment 1:
comparing `now()` with dates").

**Requested change:** keep the four cases (one per boolean bind
attribute), but with a condition that is true under the engine's
semantics and still exercises the simulated `now()`, for example
`decimal-date-time(now()) > decimal-date-time('2040-02-28T23:00:00') and now() < date('2040-02-29')`
or `format-date-time(now(), '%Y-%m-%d %H:%M') = '2040-02-28 23:59'`.

## Adjudication

### Dispute 1: upheld; correct the four test cases

The original expectation contradicts spec 06, Amendment 1. At the test
clock's `2040-02-28T23:59:58`, the amendment explicitly says that
`now() > date('2040-02-28')` is false: numeric date comparisons drop the
time of day. The conjunction therefore cannot be expected to be true.
This decision follows the amended spec, without inspecting implementation
code or relying on the dispute's bytecode observations.

Changed the shared `now()` condition in `booleanLocations()` to
`format-date-time(now(), '%Y-%m-%d %H:%M') = '2040-02-28 23:59'`.
Amendment 1 explicitly permits `format-date-time` for preserving time of
day, and the Time section requires the engine to show the clock's local
date and time. This checks both against the supplied simulated clock.
All four cases (relevant, required, readonly, constraint) and their
existing assertions are retained; only the invalid condition is replaced.

### Validation of the adjudication

- `mvnw.cmd -o -q test` could not start Maven: the wrapper attempted a
  distribution download and failed to connect.
- Running the existing `.tools/apache-maven-3.9.16/bin/mvn.cmd -o -q test`
  directly failed during compilation on the cached `hamcrest-all-1.3.jar`.
  Diagnostic retries with `-e` reached `testCompile` but failed with
  `java.nio.file.AccessDeniedException` on the cached
  `apiguardian-api-1.1.2.jar`.
- Test compilation and execution therefore remain unverified in this
  environment. No dependencies were installed or copied, no drives were
  mapped, and no production source was read or modified.

## Dispute 2: `now()` calculations store the date only (Amendment 3)

Spec 06 Amendment 3 (from spec 03 Amendment 4) makes a calculation
`now()` store the date only, `YYYY-MM-DD`, in every session. These tests
read a timestamp (epoch milliseconds or a time of day) from the field
`now_value`, calculated as `now()`, and now see midnight of that day:

1. `SimulatedSessionDeviceReplayTest.customPropertiesPreserveClockFunctionsAndMetadataLifecycle`
2. `SimulatedSessionIsolationTest.advancingOneClockDoesNotChangeAnotherSessionsTimeOrDuration`
3. `SimulatedSessionIsolationTest.manyRetainedSessionsKeepTheirOwnInstancesAndClockOrigins`
4. `SimulatedSessionIsolationTest.ordinarySessionsOpenedBeforeAndAfterSimulationKeepNativeTimeAndDuration`
5. `SimulatedSessionTimeTest.calculationsReadTheClockBeforeAnyNavigation`
6. `SimulatedSessionTimeTest.durationUsesClockArithmeticAcrossDaylightSavingTransitions`
7. `SimulatedSessionTimeTest.functionsActionsAndPreloadsUseTheJvmDefaultZone`
8. `SimulatedSessionTimeTest.recalculationAfterMidnightReadsTheNewDateAndTime`
9. `SimulatedSessionTimeTest.repeatedRecalculationWithoutAnAdvanceDoesNotUseRealTime`

Requested: keep what each test checks about the clock, but observe the
time through an expression that keeps it, as Amendment 3 says: calculate
`now_value` as `format-date-time(now(), '%Y-%m-%d %H:%M:%S')` or
`decimal-date-time(now())`, or assert the date-only value where the test
only needs the date. Assertions on `start`/`end` preloads, `setvalue`
actions and `duration()` are not concerned.

## Adjudication (2026-10-11)

### Dispute 1: retain the existing correction

Amendment 1 explicitly makes the original strict date comparison false.
The current `booleanLocations()` already uses
`format-date-time(now(), '%Y-%m-%d %H:%M') = '2040-02-28 23:59'`.
This is permitted by Amendments 1 and 3 and correctly checks the simulated
local time in all four boolean bind attributes. Keep these cases unchanged.

### Dispute 2: upheld for all nine tests; correct the time observation

Amendment 3 explicitly supersedes expectations of a timestamp stored by a
date-valued `calculate`, even with a `dateTime` bind. The function's time
inside an expression remains specified. Change the shared `session.xml`
fixture's `now_value` to a string calculated with
`format-date-time(if(/data/tick >= 0, now(), now()), '%Y-%m-%d %H:%M:%S')`.
The dependency on `tick` remains, so the same answers trigger recalculation.
Use a separate string assertion helper; the existing date/timestamp helper
and all preload, setvalue, and duration assertions retain their meaning.

Decisions for each disputed test:

1. `SimulatedSessionDeviceReplayTest.customPropertiesPreserveClockFunctionsAndMetadataLifecycle`:
   replace both calculated timestamp assertions with exact formatted local
   date-time assertions. Amendment 2 keeps the clock contract in property
   sessions; Amendment 3 changes how this test must observe the time.
2. `SimulatedSessionIsolationTest.advancingOneClockDoesNotChangeAnotherSessionsTimeOrDuration`:
   use formatted times for both sessions. Separate clocks must still expose
   their own current times after interleaved evaluation.
3. `SimulatedSessionIsolationTest.manyRetainedSessionsKeepTheirOwnInstancesAndClockOrigins`:
   use formatted times for each retained session's calculated time. Keep
   assertions on its original start timestamp, elapsed seconds, and answer.
4. `SimulatedSessionIsolationTest.ordinarySessionsOpenedBeforeAndAfterSimulationKeepNativeTimeAndDuration`:
   apply the formatted-time observation to both ordinary and simulated
   sessions, including the opening helper. Amendment 3 covers both kinds of
   session. Ordinary formatted times must match a whole second within the
   real-clock bracket with the existing one-second tolerance. Compare
   formatted instants in the default zone to avoid choosing an arbitrary
   offset during a DST overlap. Preload/action timestamp checks stay intact.
5. `SimulatedSessionTimeTest.calculationsReadTheClockBeforeAnyNavigation`:
   check the formatted opening time. The initialized expression must still
   see the supplied clock before navigation.
6. `SimulatedSessionTimeTest.durationUsesClockArithmeticAcrossDaylightSavingTransitions`:
   check the formatted local time after advancing three hours. Keep 10,800
   elapsed seconds, as the spec's confirmed clarification requires local
   clock arithmetic independently of DST offsets.
7. `SimulatedSessionTimeTest.functionsActionsAndPreloadsUseTheJvmDefaultZone`:
   separate formatted calculation assertions from timestamp assertions for
   actions and preloads. Keep every zone case and the subsequent advance;
   the Time section still requires the clock's local date and time.
8. `SimulatedSessionTimeTest.recalculationAfterMidnightReadsTheNewDateAndTime`:
   check the formatted new date and time after the three-second advance,
   preserving coverage of the midnight boundary and live reevaluation.
9. `SimulatedSessionTimeTest.repeatedRecalculationWithoutAnAdvanceDoesNotUseRealTime`:
   check the same formatted time on every recalculation. The clock only
   moves when advanced; Amendment 3 does not weaken this requirement.

### Validation

- `mvnw.cmd -o -q test` reached `testCompile` but failed on the cached
  `.tools/m2/commons-io/commons-io/2.5/commons-io-2.5.jar`.
- A diagnostic retry, `mvnw.cmd -o -q -e test`, confirmed
  `java.nio.file.AccessDeniedException` for that JAR. The log is
  `.codex-runs/06-dispute-2-test.log`. Compilation and test execution remain
  unverified because of this environment blocker.
- `git diff --check` passed. No production source was read or modified,
  no dependencies were installed or copied, and no drives were mapped.

## Dispute 3: draws do not reveal the order of the calculations

**Tests:** the three tests of `SimulatedSessionDrawOrderTest` (five cases).

**Spec:** Amendment 4 fixes the order in which expressions are computed. It
does not say that the values of `random()` are handed out in that order. The
"Randomness" section only says that they come from the session's random
sequence and that this sequence is determined by the seed; the answer to
question 6 already leaves the generator, the order of the draws and their
number open.

**Position:** the tests assume (question 24) that the n-th draw of a session
is the same number whichever field takes it: a number drawn eight times by
`reference` is expected in `zulu`, `visible`, `alpha` and so on. In ctosim a
draw depends on the seed, on the field that takes it and on how many it took
before. That is allowed, and wanted: adding a field with `random()` does not
change the draws of the others, and existing configurations keep their data.
With such draws the tests cannot tell any order, right or wrong. The position
of a calculation can be observed without draws, for example through
`jr:choice-name`, whose result depends on what is computed before it, as
`SimulatedSessionCalculationOrderTest` does.

**Not disputed:** the fixed order itself, for calculations, relevance,
read-only and required conditions, nor its stability between edits, seeds,
loads and processes.

## Adjudication (2026-12-29)

### Disputes 1 and 2 — retain the previous corrections

1. Amendment 1 drops the time of day in numeric date comparisons. The four
   boolean bind cases already compare a formatted local date and time, so
   the expected true condition is valid.
2. Amendment 3 limits date-valued calculations to the date. All nine tests
   now observe the time through the formatted string in `now_value`. Keep
   those assertions and the separate checks of actions, preloads and elapsed
   seconds.

### Dispute 3 — upheld for all three tests (five cases)

Amendment 4 explicitly rejects assumption 24. A draw depends on the
expression, its node and its previous draws as well as the seed. Eight
edits of `reference` therefore cannot predict draws at other nodes. The
two sessions also receive different answers, so the identical-interview
guarantee does not establish the asserted equalities.

Replaced `SimulatedSessionDrawOrderTest` with `SimulatedSessionFilterOrderTest`.
In `order-filters.xml` the two letters of the offered label record the
current values of `zulu` and `alpha`. Under clarification 22 the choice
filter creates no dependency for a `jr:choice-name` reader.

1. **Independent calculations (three seeds).** Drop the comparisons with
   draws 1, 3 and 8. In primary instance order the nested reader runs after
   `zulu` and before `alpha`. It must see `BA` going from `AA` to `BB` and
   `AB` on the reverse edit.
2. **Independent conditions.** Drop the thresholds on draws 2, 4 and 5.
   Check relevance before both updates, read-only between them and required
   after both. Each flag must reflect the label at its element's position.
3. **Conditions on one element.** Neither permutation of draws 6 and 7
   establishes the order. Under clarification 25 each condition on `zulu`
   may read the first letter before or after its own element's calculation.
   Check that each keeps that choice across edits, seeds and loads. When
   both see the same letter, their order relative to each other is
   unobservable here, so the test makes no claim about which ran first.

## Dispute 4: `date` preloads that the engine refuses

**Test:** `SimulatedSessionTodayFieldTest.otherDateParametersKeepTheirOrdinaryBehavior`,
both cases (`tomorrow`, `today-extra`).

**Position:** question 33 assumes that forms with these parameters can open.
They cannot: the engine only knows `today` and parameters that start with
`prevperiod-`, and `FormLoader.load` fails for the others ("the form engine
could not initialise the form": "Range [0, 11) out of bounds for length 8"
for `tomorrow`, "Attempt to set an IAnswerData class to null." for `today-extra`).
It was so before Amendment 7, for ordinary and
simulated sessions alike, since the form is refused before any session is
opened; and "the other values of the `date` preload do not change". The test
fails while it loads the form, before it looks at any session.

**Not disputed:** the other tests of the class, and the principle that the
engine's own handling of the other `date` parameters is kept.

## Adjudication of dispute 4 and review of prior decisions

1. **Keep the four boolean bind cases.** Amendment 1 drops the time of day
   in numeric date comparisons. The corrected `format-date-time(now(), ...)`
   condition preserves the hour and minute needed to check the opening time.
2. **Keep the nine corrected clock tests.** Under Amendment 3 a date-valued
   calculation stores only the date. The shared `now_value` calculation
   returns formatted text, so its time assertions remain valid.
3. **Keep the five filter-order cases.** Amendment 4 rejects assumption 24.
   Draws at one node cannot establish evaluation order at another. The
   choice labels expose the order of independent updates, and the checks
   on one element require consistency without prescribing which runs first.
4. **Uphold dispute 4 for both parameters.** Amendment 7 explicitly rejects
   assumption 33. The engine refuses forms with `tomorrow` or `today-extra`
   before any session exists, so comparing ordinary and simulated values
   was invalid in both cases. The revised test first loads the same fixture
   with `today`, then checks that loading fails for each disputed parameter.
   The amendment specifies neither an exception type nor a message.

## Dispute: `phone-call-log()` in a simulated session (spec 07, Amendment 26)

`SimulatedSessionContractTest.surveyCtoStubsComposeWithSimulatedFunctionsWithoutCallerConfiguration`
expects a blank `phone-call-log()` in a simulated session that was just opened. Spec 07,
Amendment 26, supersedes this: in an interview, the function gives two lines, `Form started||0`
and `Form exited||<s>`, even when no time was spent (`noTimeOnScreenStillProducesBothLinesWithNoTrailingNewline`),
and interviews are held in these sessions. The rest of the test is not concerned.

## Adjudication of the opening phone log and prior disputes

1. **Keep the four boolean bind cases.** Under Amendment 1 numeric date
   comparisons discard the time of day. The corrected formatted comparison
   checks the simulated date and minute in each bind.
2. **Keep the nine clock tests.** The shared `now_value` calculation returns
   formatted text. Amendment 3 preserves the time in that expression while
   limiting date-valued calculations to the date.
3. **Keep the five filter-order cases.** Amendment 4 rules out inferring
   evaluation order from another node's draws. The choice labels expose
   the independent updates in form order, and the same-element checks
   require only a consistent order.
4. **Keep both preload rejection cases.** Amendment 7 explicitly says the
   engine refuses `tomorrow` and `today-extra` before a session opens.
5. **Uphold the objection to requiring a blank opening log.** Spec 07,
   Amendment 26 requires two lines at interview end, even with zero elapsed
   seconds, and leaves the value during the interview unspecified. Opening
   a session does not finish an interview. Neither a blank nor the final
   text is required here. The original test keeps exact expectations for
   all other functions, including zero for `phone-call-duration()`. A
   separate test evaluates `phone-call-log()` with `username()` and compares
   the entire result across identical openings under spec 06's
   reproducibility rule.

# Dispute: when a choice filter is evaluated (Amendment 10)

Five tests expect another list when the choices are asked for again in the same session and
no answer has changed: `todayChangesAtSimulatedMidnightWithoutAnAnswerChange`,
`nowSeesAdvancesBeforeFirstPromptAndOnRevisitingTheSameQuestion`,
`sessionsOfOneFormUseTheirOwnClockAndPropertiesInThePredicate` (`SimulatedChoiceFilterTest`),
`askingAgainDrawsAnotherSubsetButReplaysTheSameSequence` (`SimulatedChoiceFilterRandomTest`) and
`relevanceIsReadAgainWhenTheOfferedChoicesAreRequested` (`SimulatedChoiceFilterFunctionsTest`).

The first text of the amendment ("when the choices are asked for") allowed this reading; it was
too vague, and has been made precise. JavaRosa keeps the list of a question
(`ItemsetBinding.getChoices`) as long as the values of the fields that the filter refers to are
the same, and also when it checks the answer. The amendment is about the meaning of the functions,
not about when the engine evaluates. The values expected at the first request, and across sessions,
are not disputed.

## Adjudication of choice filter evaluation (Amendment 10)

**Uphold all five objections.** Amendment 10 requires evaluation on the
first request and again after a referenced answer changes. Between those
events the question keeps its list. The revised tests preserve the
first-request and cross-session checks.

1. **`today()` at midnight.** Keep both original lists across midnight,
   including the empty one. Changing the referenced `tick` from 1 to 2
   and then 3 keeps `tick > 0` true, so the new choices isolate the date
   read on each reevaluation.
2. **`now()` on a revisit.** The first request sees 23:59:59 after the
   initial advance. Revisiting at midnight keeps those choices. Changing
   `tick` then exposes midnight, and a further edit exposes 00:00:01.
3. **Session clocks and properties.** After two seconds the first session
   keeps both lists. Only its duration filter refers to `tick`, so only
   that list changes on the edit. Its username and date filter keeps its
   choices, and the second session still uses its own clock and username.
4. **Random subsets.** Clarification 40 allows one draw per candidate
   during evaluation. A repeat request with unchanged inputs must return
   the same ordered subset. Check this in both identical sessions for
   `random()`, `uuid()` and `uuid(length)`.
5. **Relevance.** The filter reads `source`, whose answer stays blank.
   Changing `tick` changes only its relevance from the filter's perspective.
   A first request while visible yields `a` and one while hidden yields
   `d`. Each session keeps its own list when visibility reverses.

### Prior decisions retained

1. Amendment 1 permits the formatted time comparison in all four binds.
2. Amendment 3 preserves time in formatted text, as used by the nine
   corrected clock tests.
3. Amendment 4 rejects inferring calculation order from another node's
   draws. The replacement tests observe changes to the filter inputs.
4. Amendment 7 requires rejection of both unsupported preloads at load time.
5. Spec 07, Amendment 26 leaves the opening phone log unspecified. Checking
   reproducibility at opening remains valid under spec 06.
