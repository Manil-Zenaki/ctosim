# Spec 06 — Simulated sessions

## Purpose

Make a filled form reproducible. In an ordinary session (spec 01), the
engine reads the real clock (`today()`, `now()`, the `start` and `end`
timestamps) and real randomness (`random()`, `uuid()`, the `instanceID`).
Two simulations with the same seed would then differ, and every
submission would be dated on the day the simulation ran. A **simulated
session** takes its time from a simulated clock and its randomness from a
seed.

Language: Java. Package `ctosim`.

## Public API

```java
public final class SimulatedClock {
    public SimulatedClock(java.time.LocalDateTime start);
    public java.time.LocalDateTime now();
    public void advance(java.time.Duration amount);
}

// added to LoadedForm (spec 01):
public org.javarosa.form.api.FormEntryController newSimulatedSession(SimulatedClock clock, long seed);
```

## SimulatedClock

- `now()` is `start` until the clock is advanced; `advance(d)` moves it
  forward by `d`. Durations are kept to the nanosecond.
- `advance` with a negative duration throws `IllegalArgumentException` and
  leaves the clock unchanged; a zero duration is allowed.
- `new SimulatedClock(null)` and `advance(null)` throw
  `NullPointerException`.
- The clock only moves when `advance` is called; it never reads the real
  time.

## Simulated sessions

`newSimulatedSession(clock, seed)` returns a session like
`newEntryController()` (spec 01: positioned at the beginning, own
initialised instance, SurveyCTO functions available), with these
differences. They apply to the form's own expressions (`bind` attributes
and `setvalue` values) and to its metadata preloads.

### Time

Conversions between the clock's local date-time and the engine's date
values use the JVM's default time zone, so the engine shows the clock's
local date and time.

| In the form | In a simulated session |
|---|---|
| `today()` | the clock's current date (at the time of evaluation) |
| `now()` | the clock's current date-time |
| `duration()` | number: whole seconds elapsed on the clock since the session was opened (rounded down) |
| `start` timestamp preload (`jr:preload="timestamp" jr:preloadParams="start"`) | the clock's date-time when the session is opened |
| `end` timestamp preload | the clock's date-time when the instance is post-processed (`FormDef.postProcessInstance()`); unset before |

Values are read from the clock when the engine evaluates them: if the
clock is advanced and an expression using `now()` is then recalculated,
it sees the new time.

### Randomness

| In the form | In a simulated session |
|---|---|
| `random()` | a number in [0, 1) drawn from the session's random sequence |
| `uuid()` | a random identifier drawn from the session's random sequence, formatted as a version-4 UUID: 36 lowercase characters `xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx`, with `y` one of `8`, `9`, `a`, `b` |
| `uid` preload (`instanceID`) | `uuid:` followed by an identifier formatted as for `uuid()`, drawn from the session's random sequence |

The session's random sequence is determined by `seed` alone.

### Reproducibility

Two simulated sessions of the same loaded form (or of two loads of the
same form) opened with clocks at the same start and the same seed, and
then driven identically (same answers, same clock advances, same
navigation, in the same order), have identical instances: every node has
the same value, including `start`, `end`, `instanceID`, and every field
computed with `today()`, `now()`, `duration()`, `random()` and `uuid()`.

With different seeds, the values computed with `random()` and `uuid()`
and the `instanceID` differ (with overwhelming probability).

`once(random())` keeps its native meaning: the value is drawn the first
time and kept afterwards.

### What does not change

- Ordinary sessions (`newEntryController()`) keep the native behaviour
  described in spec 01 for these functions and preloads.
- Sessions do not share state: answers, clocks and random sequences of one
  session never affect another session, simulated or not.
- `stubbedFunctions()` is unchanged (`today`, `now`, `random`, `uuid` are
  native functions; `duration` remains listed when the form uses it,
  because ordinary sessions still stub it).

## Errors

`newSimulatedSession(null, seed)` throws `NullPointerException`.

## Clarifications (answers to `06-simulated-sessions.questions.md`)

All thirteen assumptions were reviewed one by one and are confirmed. In
particular: `duration()` is local clock arithmetic, unaffected by daylight
saving changes (3); `xforms-value-changed` setvalue actions in the body
are part of the form's expressions (5); opening simulated sessions never
reseeds the randomness of ordinary sessions (12).

## Amendment 1: comparing `now()` with dates

`now()` returns the clock's date-time as the engine's date value, as
stated above. When the engine converts a date value to a number — which it
does for `<`, `>`, `<=`, `>=` and arithmetic — JavaRosa 6.0.0's
`XPathFuncExpr.toNumeric` uses `DateUtils.daysSinceEpoch`, the **whole**
number of days since 1970-01-01. The time of day is dropped. So, on
2040-02-28 at 23:59:58, `now() > date('2040-02-28')` is `false` and
`now() < date('2040-02-29')` is `true`, in a simulated session exactly as
in an ordinary one with the real clock. This is the engine's native
semantics and this module keeps it. To compare times of day, forms use
`decimal-date-time(now())` or `format-date-time(now(), ...)`, which keep
the time.

## Amendment 2: device properties

A simulated session can be given the values of the device properties that
metadata fields read, so that each simulated submission can come from a
given enumerator and device.

```java
// added to LoadedForm:
public org.javarosa.form.api.FormEntryController newSimulatedSession(
        SimulatedClock clock, long seed, java.util.Map<String, String> properties);
```

- A field preloaded with `jr:preload="property"` and parameter `p` gets
  the value `properties.get(p)` when the instance is created; when the map
  has no key `p`, the field has no value. This holds for every parameter,
  including `deviceid`, `subscriberid`, `simserial`, `phonenumber` and
  `username`.
- `username()` returns `properties.get("username")`, or `""` when the
  map has no such key.
- The map is copied when the session is opened: changing it afterwards
  does not affect the session.
- `newSimulatedSession(clock, seed)` behaves as
  `newSimulatedSession(clock, seed, Map.of("username", "simulated"))`.
- Properties of one session never affect another session, simulated or
  ordinary; ordinary sessions keep the values of spec 01.
- A null `properties`, or a map with a null key or value, throws
  `NullPointerException`. Everything else in this spec (clock,
  randomness, reproducibility) applies unchanged to sessions opened with
  properties.

Clarification (Amendment 2): assumptions 14–21 of the questions file are
reviewed one by one and confirmed. In particular, property names and
values are used exactly as given (14); an explicitly empty value may be
stored as no value or as an empty string, and `username()` then returns
`""` (15); an explicit empty map gives no username (20).

## Amendment 3: dates stored by calculations

Spec 03, Amendment 4 (from the third real export and SurveyCTO's
documentation: "calling now() by itself will store only the date") makes
every `calculate` whose result is a date or date-time store the date
only, `YYYY-MM-DD`. A calculation `now()` therefore stores the clock's
current **date**, in every session, simulated or ordinary; the rule
"`now()` is the clock's current date-time" still holds for the function's
value inside an expression, and the time stays observable through
`format-date-time(now(), ...)` or `decimal-date-time(now())`. Tests that
read the time of day, or a timestamp, from a field calculated as
`now()` are superseded by that amendment.

## Amendment 4: the order of calculations

When an answer changes, every field computed from it is computed again. A
field is always computed after the fields its expression uses. Between fields
that do not use one another the engine had no fixed order: it could change from
one run of the program to the next, and with it the data of forms where that
order matters (a field that reads a question's choices with `jr:choice-name`,
when the choice filter uses another computed field).

In every session, simulated or ordinary, such fields are now computed in the
order of the form, that of their elements in the primary instance. The same
holds for the other expressions that depend on an answer (relevance, read-only
and required conditions), whose place is that of the first element they apply
to; the order between several expressions of one element is fixed but not
prescribed.

"Reproducibility" therefore also holds between two runs of the program, on the
same or on different computers.

Clarification (Amendment 4): questions 22-25 were reviewed one by one.
Confirmed: a choice filter does not make a `jr:choice-name` field depend on the
fields of the filter (22); equal conditions of several elements may share one
computation, at the place of the first (23); the order between expressions of
one element is fixed for a form (25). Question 24 is not confirmed: a draw
depends on the seed, on the expression that takes it, on its node and on how
many it took there before, so draws do not show the order of calculations.

## Amendment 5: choices in random order

A select question with `randomize=true` and no seed in its parameters
(`randomize(...)` with one argument in the XForm) had its choices put in an
order drawn by the engine itself, which the session's seed did not control: two
identical simulations could give different answers to it.

In a simulated session this order is now one of the session's random values: it
is still random, and differs between questions and between seeds, but
"Reproducibility" holds for it, also between two runs of the program (Amendment
4). A question keeps its order for the whole session, as far as the same choices
are offered, and all instances of a repeated question share one. The choices offered are the same as
before, each once; a choice filter still applies. The other random values of the
session do not change.

A question whose parameters give a seed keeps the engine's order for that seed.
Ordinary sessions do not change.

Clarification (Amendment 5): questions 26-29 were reviewed one by one and
confirmed: only the same set of choices must keep the same order (26); each
entry of the list counts, also when two have the same value (27); collisions
between seeds or questions are possible (28); the other random values are those
of the same form without the random order (29).

## Amendment 6: `uuid(length)`

`uuid()` can have an argument, the number of characters wanted, as in `uuid(8)`:
the engine then gives that many characters, digits and capital letters `A`-`Z`.
"Randomness" only covered `uuid()`, and `uuid(length)` still drew from outside
the session.

In a simulated session, `uuid(length)` has the same form as before (`length`
characters, each a digit or a capital letter `A`-`Z`, an empty text for a length
of 0) and is one of the session's random values: "Reproducibility" and
Amendment 4 hold for it, two calls are independent of each other, and different
seeds give different values. The length may be any expression, a field for
instance. `uuid()` and the other random values do not change, and neither do
ordinary sessions.

Clarification (Amendment 6): questions 30-32 were reviewed one by one and
confirmed; negative and fractional lengths, and a length that refers to a blank
field, are not prescribed (30).

## Amendment 7: the `today` field

A form can have a field of type `today` (`jr:preload="date"
jr:preloadParams="today"` in the XForm), filled with the date when the form is
opened. "Time" did not mention it, and it still had the computer's date.

In a simulated session it has the clock's date when the session is opened, like
`start`, and keeps it when the clock advances, past midnight included. A
calculation on the same field still replaces it, as before. The other values of
the `date` preload, and ordinary sessions, do not change.

Clarification (Amendment 7): question 34 is confirmed: the value is a date, its
time of day is free. Question 33 is not: the engine refuses to open a form whose
`date` preload is `tomorrow` or `today-extra`, before any session exists.

## Amendment 8: a `today` field with a calculation

On a real phone (`samples/essai_terrain/FINDINGS.md`), a field of type `today`
whose calculation is `format-date-time(today(), '%Y-%b-%e')` has the date in the
data, although the engine cannot read `2026-Dec-30` as a date. Here it was
blank.

In a simulated session, when the calculation of a field of type `today`
(Amendment 7) gives a text that is not blank and that the engine cannot read as
a date, the field has the date of Amendment 7: the clock's date when the session
is opened. Any other result replaces the date as before: a date, a text that is
a date, a blank. Fields of type `date`, `calculate` and all others do not
change, and neither do ordinary sessions.

## Amendment 9: `device-info()`

SurveyCTO Collect gives a text such as
`google|Pixel 7|17|SurveyCTO Collect 2.86.0 (55cec09)`
(`samples/essai_fidelite/FINDINGS.md`). This replaces the value `ctosim` of spec
03, in every session, simulated or ordinary:

- `device-info()` is a text of four parts, none of them empty, separated by `|`:
  the brand, the model, the version of Android (a whole number) and
  `SurveyCTO Collect <a>.<b>.<c> (<h>)`, where `a`, `b` and `c` are whole numbers
  and `h` is seven lower-case hexadecimal digits.
- In a simulated session, it depends only on the property `deviceid`: two
  sessions with the same one have the same text, whatever their clock and seed.
  Different devices may have different texts, or the same.
- In an ordinary session, or without that property, it is always the same text.

Clarification (Amendment 9): questions 37 and 38 were reviewed one by one and
confirmed: ordinary sessions and simulated ones without `deviceid` share one text
(37); whole numbers are written with digits alone, and the brand and the model are
free apart from `|` (38).

## Amendment 10: functions in choice filters

A `choice_filter` was left out of the rules of this spec: `today()` gave the real date of
the computer there, so that the same simulation could give other answers on another day.

In a simulated session, the functions called in a choice filter now have the meaning that
they have in the other expressions of the form:

- `today()` and `now()` give the clock's current date and date-time, when the engine
  evaluates the filter;
- `random()` and `uuid()` are random values of the session, so that "Reproducibility" holds
  for the choices offered, also between two runs of the program. The other random values of
  the session are those of the same form without the filter;
- the functions of spec 03 give in a filter what they give in a calculation.

A filter that calls none of these functions keeps offering the same choices, in the same
order. Ordinary sessions keep the real clock and the engine's randomness. What spec 07 says
of a filter that uses `random()` does not change.

The engine evaluates a filter the first time that the choices of the question are asked for in
a session, and again when an answer that the filter refers to has changed. In between it keeps
the list, and this amendment does not change that: the passing of time alone, a visit to the same
question or a change of relevance alone gives the same choices.

Clarification (Amendment 10): the questions were reviewed one by one. 39, 41, 42 and 43 are
confirmed. 40 is confirmed for the draws of one evaluation (one for each candidate) and
**rejected** for the rest: asking again, with nothing changed that the filter refers to, gives
the same list, not a new draw.
