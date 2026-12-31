# Spec 04 — SimulationConfig

## Purpose

Read and validate the optional JSON file that tells the simulator how to
fill a form: how many submissions, which seed, when fieldwork happens,
how often optional questions are skipped, how many instances to create in
repeats whose count the enumerator controls, and per-field overrides
(a fixed value, a range, choice weights, a list of texts).

This module only reads and validates the configuration. It knows nothing
about any form: whether the fields it names exist is checked later, by the
walker (spec 06). How the generator uses each setting is described below
for context; testing that use belongs to specs 05 and 06.

Language: Java. Package `ctosim`.

## Public API

```java
public final class SimulationConfig {
    public static SimulationConfig defaults();
    public static SimulationConfig parse(String json, String sourceName) throws ConfigException;
    public static SimulationConfig load(java.nio.file.Path path) throws ConfigException;

    public long seed();
    public int submissions();
    public java.time.LocalDateTime start();
    public int fieldworkDays();
    public double missingRate();
    public double specialRate();
    public java.util.List<String> specialValues();
    public int repeatMin();
    public int repeatMax();
    public NumericRange integerRange();
    public NumericRange decimalRange();
    public java.util.Optional<FieldOverride> field(String name);
    public java.util.SortedSet<String> overriddenFields();

    public SimulationConfig withSeed(long seed);
    public SimulationConfig withSubmissions(int submissions);
}

public sealed interface FieldRange permits NumericRange, DateRange { }
public record NumericRange(double min, double max) implements FieldRange { }
public record DateRange(java.time.LocalDate min, java.time.LocalDate max) implements FieldRange { }

public final class FieldOverride {
    public java.util.Optional<String> value();
    public java.util.Optional<FieldRange> range();
    public java.util.Map<String, Double> weights();
    public java.util.List<String> texts();
    public java.util.OptionalDouble missingRate();
}

public class ConfigException extends Exception {
    public ConfigException(String message);
    public ConfigException(String message, Throwable cause);
}
```

## File format

A UTF-8 JSON object (a leading byte-order mark is accepted). Every key is
optional; an empty object `{}` gives the defaults. Example:

```json
{
  "seed": 42,
  "submissions": 300,
  "start": "2026-03-02T08:00:00",
  "fieldworkDays": 21,
  "missingRate": 0.05,
  "specialRate": 0.02,
  "specialValues": ["-99", "-98", "98", "99"],
  "repeats": {"min": 1, "max": 6},
  "integerRange": {"min": 0, "max": 50},
  "decimalRange": {"min": 0, "max": 10000},
  "fields": {
    "consent": {"value": "1"},
    "age": {"min": 15, "max": 64},
    "dob": {"min": "1950-01-01", "max": "2008-12-31"},
    "region": {"weights": {"1": 5, "2": 3, "3": 2}},
    "village_name": {"texts": ["Adama", "Bishoftu", "Mojo"]},
    "phone": {"missingRate": 0.5}
  }
}
```

### Top-level keys

| Key | Type | Default | Constraint | Meaning (used by specs 05–06) |
|---|---|---|---|---|
| `seed` | integer | `1` | any value representable as a Java `long` | Seed of all randomness. |
| `submissions` | integer | `100` | 1 to 1 000 000 | Number of submissions to simulate. |
| `start` | string, ISO local date-time (`YYYY-MM-DDTHH:MM` or `YYYY-MM-DDTHH:MM:SS`) | `2026-01-05T08:00:00` | | Start of simulated fieldwork; the simulated clock never uses the real date. |
| `fieldworkDays` | integer | `30` | 1 to 3 650 | Length of fieldwork; submissions are spread over these days. |
| `missingRate` | number | `0.05` | 0 to 1 | Probability that a relevant, non-required question is left blank. |
| `specialRate` | number | `0.02` | 0 to 1 | Probability of answering a select question with one of its special-value choices, when it has any. |
| `specialValues` | array of strings | see below | each a non-empty string; no duplicates | Choice values treated as "don't know / refused" codes. |
| `repeats` | object `{"min": integer, "max": integer}` | `{"min": 1, "max": 3}` | 0 ≤ min ≤ max ≤ 1 000; both keys required | Instance count for repeats without a `repeat_count`. |
| `integerRange` | object `{"min": number, "max": number}` | `{"min": 0, "max": 100}` | min ≤ max; both keys required | Default bounds for integer questions. |
| `decimalRange` | object `{"min": number, "max": number}` | `{"min": 0, "max": 1000}` | min ≤ max; both keys required | Default bounds for decimal questions. |
| `fields` | object mapping a field name to an override | `{}` | see below | Per-field overrides. |

Default `specialValues`: `["-99", "-98", "-97", "-96", "-88", "-77",
"-999", "-888", "-777", "97", "98", "99", "999"]`, in this order.

An integer key holds a JSON number with no fractional part (`42` and
`42.0` are accepted; `42.5` is not). A number key accepts any JSON number.

### Field overrides

The key is the field's `name` (as in the XLSForm). It must be a non-empty
string; leading or trailing white space is not allowed. The value is an
object with at least one of these keys:

| Key | Type | Meaning |
|---|---|---|
| `value` | string or number | Always answer this value. A number is kept as written for whole numbers (`1` → `"1"`, `1.0` → `"1"`), otherwise as Java's shortest decimal form of the double (`2.5` → `"2.5"`). |
| `min`, `max` | both numbers, or both ISO dates `YYYY-MM-DD` | Bounds for numeric or date answers. Both keys are required together; `min ≤ max`. |
| `weights` | object mapping a choice value (string) to a number ≥ 0 | Relative weights of the listed choices; at least one entry, and at least one weight > 0. |
| `texts` | array of strings | Answers to draw from for text questions; at least one entry. |
| `missingRate` | number, 0 to 1 | Replaces the global `missingRate` for this field. |

`value` cannot be combined with `min`/`max`, `weights` or `texts`.
`missingRate` can be combined with anything.

In `FieldOverride`: `value()` is empty when not set; `range()` holds a
`NumericRange` or a `DateRange`; `weights()` keeps the order in which the
choices appear in the file (empty map when not set); `texts()` keeps the
file order (empty list when not set); `missingRate()` is empty when not
set.

### Strictness

- Unknown keys, at any level, are errors (this catches typos such as
  `"submisions"`).
- A key given twice in the same object is an error.
- A JSON `null` is an error wherever a value is expected.
- A value of the wrong JSON type is an error (`"seed": "42"` is an error).
- Anything other than one JSON object (an array, a number, trailing
  content after the object) is an error.

## Accessors and copies

- `defaults()` returns the defaults listed above, with no field overrides.
- Every list, map and set returned is unmodifiable.
- `field(name)` returns the override for `name` (exact, case-sensitive
  match), or empty. `overriddenFields()` lists the names with an override,
  in natural string order.
- `withSeed` and `withSubmissions` return a new configuration that differs
  only in that setting; the receiver is unchanged. `withSubmissions`
  applies the same constraint as the file (1 to 1 000 000) and throws
  `IllegalArgumentException` otherwise.
- A `SimulationConfig` is immutable.

## Errors

`parse` and `load` throw `ConfigException` — never another exception type,
except `NullPointerException` for `null` arguments — when the input cannot
be read, is not valid JSON, or breaks any rule above. The message:

- names the source (`sourceName` for `parse`; the path for `load`);
- for a rule broken by a value, names that value's location as a dotted
  path from the root (`submissions`, `repeats.max`, `fields.age.min`,
  `fields.region.weights.2`), and says what is wrong;
- for invalid JSON, includes the line number where parsing failed.

When the failure comes from an underlying exception (I/O, JSON syntax), it
is kept as the cause.

## Clarifications (answers to `04-simulation-config.questions.md`)

All twelve assumptions were reviewed one by one and are confirmed. In
particular: integer keys are checked on the exact JSON number, before any
floating-point rounding, so every `long` seed is exact (6); `parse` accepts
a leading U+FEFF like `load` accepts a UTF-8 byte-order mark (3);
`withSeed` and `withSubmissions` return a distinct object even when the
value does not change (11).

## Amendment 1: time zone and enumerators

Two top-level keys are added; everything else is unchanged.

| Key | Type | Default | Constraint | Meaning (used by spec 07) |
|---|---|---|---|---|
| `timeZone` | string | `"UTC"` | a time-zone ID that `java.time.ZoneId.of` accepts: a region (`"Africa/Addis_Ababa"`), `"UTC"`, `"Z"`, or an offset (`"+03:00"`) | Time zone of the simulated devices: stored date-times carry its offset. |
| `enumerators` | integer | `5` | 1 to 10 000 | Number of simulated enumerators; each has its own username and device id. |

Accessors added to `SimulationConfig`:

```java
public java.time.ZoneId timeZone();   // ZoneId.of(text of the file), ZoneId.of("UTC") by default
public int enumerators();
```

- `defaults()` has `timeZone()` equal to `ZoneId.of("UTC")` and
  `enumerators()` 5.
- A `timeZone` that `ZoneId.of` rejects, or that is not a string, is an
  error located at `timeZone`. An `enumerators` value outside 1 to 10 000,
  or not an integer, is an error located at `enumerators`. The rules of
  "Strictness" and "Errors" apply to both keys.
- `withSeed` and `withSubmissions` keep both settings.

Clarification (Amendment 1): assumptions 13–17 of the questions file are
reviewed one by one and confirmed. In particular, `timeZone` is compared
as `ZoneId.of` gives it (`UTC` and `Z` are different IDs) (13); the
configuration does not resolve `start` in the zone (14); `enumerators`
may exceed `submissions` (15). A rejected zone's exception may keep the
`DateTimeException` as its cause, but need not (16).

## Amendment 2: speed violations

One top-level key is added; everything else is unchanged.

| Key | Type | Default | Constraint | Meaning (used by spec 07) |
|---|---|---|---|---|
| `speedViolationRate` | number | `0.1` | 0 to 1 | Probability that the enumerator tries to leave a field that has a minimum time too early, recording a speed violation. |

Accessor added to `SimulationConfig`:

```java
public double speedViolationRate();   // 0.1 by default
```

The rules of "Strictness" and "Errors" apply (an error is located at
`speedViolationRate`); `withSeed` and `withSubmissions` keep the setting.

Clarification (Amendment 2): assumptions 18–21 of the questions file are
reviewed one by one and confirmed (the rates are independent; only the
top level gains the key; the usual diagnostics apply).

## Amendment 3: realistic data

Answers drawn uniformly and independently of each other are valid but
unlike real data: ages, incomes and school levels are unrelated, every
point lies near latitude 0, and names read `resp_name 417`. This
amendment adds the settings that make simulated data realistic:
distributions, rules that depend on earlier answers, household
profiles, a survey area and pools of plausible texts. How they are used
is in spec 05 (Amendment 3) and spec 07 (Amendment 7). Everything not
mentioned here is unchanged.

### New public types and accessors

```java
public record Distribution(String kind, double mean, double sd) { }   // kind: "normal" or "lognormal"
public record Area(double minLatitude, double maxLatitude,
                   double minLongitude, double maxLongitude) { }
public record OverrideRule(String condition, FieldOverride override) { }

// added to FieldOverride:
public java.util.Optional<Distribution> distribution();
public java.util.Optional<String> expression();          // key "expr"
public java.util.Optional<Area> area();
public java.util.List<OverrideRule> rules();               // key "when"; empty when not set

// added to SimulationConfig:
public java.util.Map<String, Double> profiles();           // file order; empty when not set
public java.util.Optional<Area> area();
public java.util.Map<String, java.util.List<String>> textPools();   // file order; empty when not set
```

### New top-level keys

| Key | Type | Default | Constraint | Meaning |
|---|---|---|---|---|
| `profiles` | object mapping a profile name to a number ≥ 0 | none | at least one entry, at least one weight > 0; names non-empty, without leading or trailing white space | One profile is drawn per submission, in proportion to its weight; rules and expressions can test it with `profile()`. |
| `area` | object, see "Area" | none | | Where geopoints, geotraces and geoshapes are drawn. |
| `textPools` | object mapping a pool name to an array of strings | none | names among `firstName`, `lastName`, `place`, `comment`; each array non-empty, entries non-empty | Replaces the generator's built-in pool of that name. |

### New field-override keys

| Key | Type | Meaning |
|---|---|---|
| `distribution` | object with exactly one key, `normal` or `lognormal`, whose value is `{"mean": number, "sd": number}` | Numbers are drawn from this distribution instead of uniformly. `sd` ≥ 0; for `lognormal`, `mean` > 0 (`mean` and `sd` are those of the variable itself, not of its logarithm). |
| `expr` | string | An XPath expression, written as in the form (`${field}` references allowed), whose value is the answer. |
| `area` | object, see "Area" | Replaces the top-level `area` for this field. |
| `when` | array of rule objects | Conditional settings, see "Rules". |

`expr` cannot be combined with `value`, `min`/`max`, `weights`, `texts`
or `distribution`. `distribution` can be combined with `min`/`max`
(numbers only) and `missingRate`, not with `value`, `weights` or
`texts`. An override may now consist of `when` alone.

### Area

`{"minLatitude": number, "maxLatitude": number, "minLongitude": number,
"maxLongitude": number}`, all four keys required, with −90 ≤
`minLatitude` ≤ `maxLatitude` ≤ 90 and −180 ≤ `minLongitude` ≤
`maxLongitude` ≤ 180.

### Rules

Each element of `when` is an object with a key `if` (a non-empty string,
an XPath expression) and at least one of the field-override keys
`value`, `expr`, `min`/`max`, `weights`, `texts`, `distribution`,
`area`, `missingRate`, combined under the same restrictions as in an
override. `when` is not allowed inside a rule. In `OverrideRule`,
`condition()` is the `if` string and `override()` the rule's settings
(with empty `rules()`).

### Expressions

The strings of `if` and `expr` are XPath expressions in which
`${name}` stands for a field of the form and `profile()` for the
submission's profile. The configuration checks that each one parses
(after replacing every `${name}` by a path); one that does not parse is
an error located at its key (`fields.age.when[1].if`). Whether the
fields exist is not checked here.

The rules of "Strictness" and "Errors" apply to every new key; an error
is located at its path (`profiles.rural`, `area.minLatitude`,
`fields.income.distribution.lognormal.mean`, `textPools.place[2]`).
`withSeed` and `withSubmissions` keep every setting.

Clarification (Amendment 3): assumptions 22–28 of the questions file are
reviewed one by one and confirmed. In particular, an absent setting stays
absent in the accessors (a field's area is not filled from the top-level
area) (23); expressions that parse are kept exactly as written (24); the
new keys are reserved only where the schema allows them, not as field or
profile names (28).

## Amendment 4: survey id

One top-level key is added for the fieldwork plan (spec 13); everything
else is unchanged.

| Key | Type | Default | Constraint | Meaning (used by spec 13) |
|---|---|---|---|---|
| `id` | string | none | non-empty, without leading or trailing white space | Name of the question holding the survey id (household, respondent): each submission gets its own value. |

Accessor added to `SimulationConfig`:

```java
public java.util.Optional<String> id();   // empty when not set
```

- `defaults()` has an empty `id()`.
- An `id` that is not a string, is empty or has leading or trailing white
  space is an error of the configuration (`ConfigException`, as for the
  other keys). A name that the form does not hold is not an error here:
  the plan warns about it (spec 13).

Clarification (Amendment 4): assumptions 29–33 of the questions file are
reviewed one by one and confirmed: the name is kept exactly as decoded,
with no other grammar or length limit (29); space, tab, CR, LF and form
feed count as white space at either edge, and are rejected, not trimmed
(30); only the top-level key is new, and it does not interact with field
overrides in the configuration itself (31); the existing diagnostics and
input rules apply (32); copies keep `id()`, and uniqueness of the
generated ids belongs to spec 13 (33).

## Amendment 5: interviews per day

One top-level key is added for the fieldwork plan (spec 13, Amendment
1); everything else is unchanged.

| Key | Type | Default | Constraint | Meaning (used by spec 13) |
|---|---|---|---|---|
| `interviewsPerDay` | integer | `4` | 1 to 1 000 | Most interviews an enumerator does in a day. |

Accessor added to `SimulationConfig`:

```java
public int interviewsPerDay();   // 4 by default
```

- `defaults()` has `interviewsPerDay()` 4.
- A value that is not an integer or is outside 1 to 1 000 is an error of
  the configuration (`ConfigException`), as for `enumerators`.
- The meaning of `fieldworkDays` in the table of top-level keys becomes:
  the expected length of fieldwork; the plan warns when the interviews
  take longer (spec 13).

Clarification (Amendment 5): assumptions 34–37 of the questions file are
reviewed one by one and confirmed: the key follows the integer rules of
`enumerators` (34); the configuration imposes no capacity check, which
belongs to the plan (35); only the top-level key is new (36); the
existing diagnostics, input rules and copies apply (37).

## Amendment 6: injected problems

One top-level key is added for injected problems (spec 14); everything
else is unchanged.

| Key | Type | Default | Constraint | Meaning (used by spec 14) |
|---|---|---|---|---|
| `problems` | object, see below | none | | Inject problems into the fieldwork and list them in an answer key. Without the key, no problem is injected. |

The object's keys are all optional; each is a number from 0 to 1, the
share of submissions that carry that problem:

| Key | Default | Problem (spec 14) |
|---|---|---|
| `resent` | `0.01` | the same submission sent twice |
| `reinterview` | `0.01` | a household interviewed again |
| `shortDuration` | `0.02` | an interview far too short |
| `longDuration` | `0.02` | an interview far too long |
| `offHours` | `0.02` | an interview outside working hours |
| `overlap` | `0.02` | two interviews of one enumerator at once |
| `travel` | `0.02` | an impossible trip between two interviews |

`"problems": {}` therefore asks for every problem at its default rate;
`"problems": {"travel": 0}` for every problem but travel.

Public type and accessors added:

```java
public record ProblemRates(double resent, double reinterview,
                           double shortDuration, double longDuration,
                           double offHours, double overlap, double travel) {
    public static ProblemRates defaults();   // the defaults of the table
}

// added to SimulationConfig:
public java.util.Optional<ProblemRates> problems();          // empty when the key is absent
public SimulationConfig withProblems(ProblemRates problems);  // null: no problems
```

- `defaults()` has an empty `problems()`.
- A rate that is not a number or is outside 0 to 1, an unknown key inside
  `problems`, or a `problems` value that is not an object is an error of
  the configuration (`ConfigException`), located at its path
  (`problems.travel`). The rules of "Strictness" and "Errors" apply.
- `withProblems` returns a new configuration that differs only in that
  setting, as `withSeed` does; `withSeed`, `withSubmissions` and
  `withProblems` keep every other setting.
- `ProblemRates`' constructor throws `IllegalArgumentException` when a
  rate is not between 0 and 1 (NaN included).

Clarification (Amendment 6): assumptions 38–41 of the questions file are
reviewed one by one and confirmed: each rate is checked on its own, with
no sum or feasibility rule, which belong to spec 14, and an all-zero
object is a present setting (38); rates follow the number rules of the
earlier rates, and the constructor rejects NaN and infinities (39); only
the top-level key and its seven members are new (40); the usual
diagnostics, input rules and copies apply, and `withProblems(null)`
clears the setting while a JSON `null` is an error (41).

## Amendment 7: faulty enumerators and outliers

Two keys are added to the `problems` object (Amendment 6); everything
else is unchanged.

| Key | Type | Default | Meaning (spec 14, Amendment 1) |
|---|---|---|---|
| `outliers` | number, 0 to 1 | `0.02` | share of submissions with one outlier |
| `faults` | array of distinct strings among `tooFast`, `skipModules`, `dontKnow` | all three | the faults carried by faulty enumerators; `[]` for none |

`ProblemRates` gets two components; the constructor with the seven
rates of Amendment 6 remains, and gives `outliers` 0 and no faults (the
fieldwork problems only):

```java
public record ProblemRates(double resent, double reinterview,
                           double shortDuration, double longDuration,
                           double offHours, double overlap, double travel,
                           double outliers, java.util.List<String> faults) {
    public ProblemRates(double resent, double reinterview, double shortDuration, double longDuration,
                        double offHours, double overlap, double travel);   // outliers 0, faults []
    public static ProblemRates defaults();   // the defaults of both tables
}
```

- `defaults()`, and `"problems": {}` in a file, have `outliers` 0.02 and
  the three faults, in the order `tooFast`, `skipModules`, `dontKnow`.
- `faults()` is unmodifiable and keeps the file's order. A fault named
  twice, an unknown name, a value that is not an array of strings, or an
  `outliers` rate outside 0 to 1 is an error of the configuration, at its
  path (`problems.faults[1]`, `problems.outliers`); the constructor throws
  `IllegalArgumentException` for the same cases, and
  `NullPointerException` for a null list or element.

Clarification (Amendment 7): assumptions 42–45 of the questions file are
reviewed one by one and confirmed: a configuration without `problems`
still has none, and the seven-rate constructor gives no outliers and no
faults while `defaults()` gives both (42); fault names are exact, and an
invalid or repeated entry is reported at its zero-based index, the second
occurrence for a repeat (43); the constructor copies the list, and
`faults()` cannot be changed (44); the number, schema, independence and
copy rules of Amendment 6 apply to both new keys (45).

## Amendment 8: consent questions, and the fault `fakeRefusal`

One top-level key is added (used by spec 07 Amendment 11 and spec 14
Amendment 2), and `faults` accepts one more name; everything else is
unchanged.

| Key | Type | Default | Meaning |
|---|---|---|---|
| `consent` | object, see below | none | The form's consent questions and the consent rate. Without it, consent is not simulated apart from other questions. |

The `consent` object:

| Key | Type | Default | Constraint |
|---|---|---|---|
| `fields` | array of strings | required | at least one; distinct; each non-empty, without white space at its ends; in the order the form asks them |
| `rate` | number | `0.9` | 0 to 1: share of respondents who consent |
| `yes` | string | `"1"` | non-empty: the consenting choice value |
| `no` | string | `"0"` | non-empty, different from `yes`: the refusing choice value |

Public type and accessor added:

```java
public record Consent(java.util.List<String> fields, double rate, String yes, String no) { }

// added to SimulationConfig:
public java.util.Optional<Consent> consent();   // empty when the key is absent
```

- `fields()` is unmodifiable and keeps the file's order. The record's
  constructor throws `IllegalArgumentException` for a value the file may
  not hold, and `NullPointerException` for a null component or element.
- `faults` (Amendment 7) accepts `fakeRefusal` too, and its default is
  the four faults, in the order `tooFast`, `skipModules`, `dontKnow`,
  `fakeRefusal`; so is `ProblemRates.defaults().faults()`.
- The rules of "Strictness" and "Errors" apply, with errors at their
  paths (`consent.fields[1]`, `consent.rate`); copies keep `consent()`.

Clarification (Amendment 8): assumptions 46–50 of the questions file are
reviewed one by one and confirmed: names and codes are exact strings,
field names follow the name rule of `id` while choice codes need only be
non-empty and distinct, also from the other code's default (46); errors
follow the conventions of Amendment 7, a missing member or a collision
being reported at `consent` or below (47); `consent` and `fakeRefusal`
need nothing else in the configuration (48); the number, immutability
and copy rules of the earlier amendments apply (49); only the default
fault list gains `fakeRefusal`, and the earlier tests of the three-fault
default are superseded and go through a dispute (50).

## Amendment 9: a form left open

One key is added to the `problems` object (Amendment 6); everything else
is unchanged.

| Key | Default | Problem (spec 14, Amendment 3) |
|---|---|---|
| `leftOpen` | `0.02` | a form left open while the enumerator does another interview |

`ProblemRates` gets a component after `travel`; the constructors of
Amendments 6 and 7 remain and give `leftOpen` 0:

```java
public record ProblemRates(double resent, double reinterview,
                           double shortDuration, double longDuration,
                           double offHours, double overlap, double travel, double leftOpen,
                           double outliers, java.util.List<String> faults) {
    public ProblemRates(double resent, double reinterview, double shortDuration, double longDuration,
                        double offHours, double overlap, double travel,
                        double outliers, java.util.List<String> faults);   // leftOpen 0
    public ProblemRates(double resent, double reinterview, double shortDuration, double longDuration,
                        double offHours, double overlap, double travel);   // leftOpen 0, outliers 0, faults []
}
```

- `defaults()`, and a `problems` object without the key, have `leftOpen`
  0.02.
- The rules of Amendment 6 for a rate apply to `leftOpen` (an error at
  `problems.leftOpen`; the constructor rejects a value outside 0 to 1).

Clarification (Amendment 9): assumptions 51–54 of the questions file are
reviewed one by one and confirmed: a configuration without `problems`
still has none (51); `leftOpen` is independent of the other settings (52);
the number and diagnostic conventions of the earlier rates apply (53);
the immutability and copy rules survive the extra component (54).

## Amendment 10: located villages

One top-level key is added (used by spec 13 Amendment 4 and spec 14
Amendment 4); everything else is unchanged.

| Key | Type | Default | Meaning |
|---|---|---|---|
| `villages` | object, see below | none | The columns of the preloaded village list that hold the villages' coordinates. Without it, no village is located. |

The `villages` object:

| Key | Type | Default | Constraint |
|---|---|---|---|
| `latitude` | string | required | non-empty, without white space at its ends: the name of the column holding latitudes |
| `longitude` | string | required | non-empty, without white space at its ends, different from `latitude`: the name of the column holding longitudes |

Public type and accessor added:

```java
public record Villages(String latitude, String longitude) { }

// added to SimulationConfig:
public java.util.Optional<Villages> villages();   // empty when the key is absent
```

- Column names are exact strings: they are compared with the CSV header
  as written, case included.
- The record's constructor throws `IllegalArgumentException` for a value
  the file may not hold, and `NullPointerException` for a null
  component.
- The rules of "Strictness" and "Errors" apply, with errors at their
  paths (`villages`, `villages.latitude`); copies keep `villages()`.

Clarification (Amendment 10): assumptions 55–58 of the questions file are
reviewed one by one and confirmed: the names are exact strings, checked
only for being non-empty, without white space at their ends (as for `id`
and `consent`, non-ASCII white space not prescribed) and distinct (55);
errors follow the conventions of Amendments 7 and 8, a missing member or
equal names being reported at `villages` or below (56); `villages` needs
nothing else in the configuration and implies nothing else (57); every
copy keeps `villages()` (58).

## Amendment 11: the team's "don't know" codes

One top-level key is added (used by spec 14 Amendment 5); everything else
is unchanged.

| Key | Type | Default | Meaning |
|---|---|---|---|
| `dontKnowCodes` | array of strings | none | The values the form's team uses for "don't know" and "refused" answers. Without it, the fault `dontKnow` is not injected. |

Each code is a non-empty string; the codes are distinct, and there is at
least one. They are exact strings: the simulator does not interpret them,
and `specialValues` is independent of them.

Public accessor added:

```java
// added to SimulationConfig:
public java.util.List<String> dontKnowCodes();   // empty when the key is absent
```

- `dontKnowCodes()` is unmodifiable and keeps the file's order.
- The rules of "Strictness" and "Errors" apply, with errors at their
  paths (`dontKnowCodes`, `dontKnowCodes[1]`); copies keep
  `dontKnowCodes()`.

Clarification (Amendment 11): assumptions 59–62 of the questions file are
reviewed one by one and confirmed: codes are exact strings checked only
for being non-empty and distinct, as the consent codes are, with no
trimming or numeric reading (59); errors follow the conventions of
Amendments 7 and 8, an element at its zero-based index, a repeat at its
second occurrence, an empty or ill-typed list at `dontKnowCodes` (60);
the key needs and implies nothing else in the configuration, and is
independent of `specialValues` (61); every copy keeps `dontKnowCodes()`
and the list cannot be changed (62).

## Amendment 12: refused answers apart from "don't know"

Teams code "don't know" and "refused to answer" with distinct values, and
`ipacheckenumdb` counts them apart. `dontKnowCodes` (Amendment 11) holds
the team's "don't know" codes only; one top-level key is added for the
refused ones, and `faults` (Amendment 7) accepts one more name.
Everything else is unchanged.

| Key | Type | Default | Meaning |
|---|---|---|---|
| `refuseCodes` | array of strings | none | The values the form's team uses for "refused to answer". Without it, the fault `refuse` is not injected. |

The rules of `dontKnowCodes` apply to `refuseCodes` (non-empty, distinct,
exact strings, at least one; errors at `refuseCodes`, `refuseCodes[1]`).
A code may not be in both lists: such a code is an error of the
configuration, located at its position in `refuseCodes`.

Public accessor added:

```java
// added to SimulationConfig:
public java.util.List<String> refuseCodes();   // empty when the key is absent
```

- `refuseCodes()` is unmodifiable and keeps the file's order; copies keep
  it.
- `faults` accepts `refuse`, and its default is the five faults, in the
  order `tooFast`, `skipModules`, `dontKnow`, `fakeRefusal`, `refuse`; so
  is `ProblemRates.defaults().faults()`.
- The earlier tests of the four-fault default are superseded and go
  through a dispute.

Clarification (Amendment 12): assumptions 63–67 of the questions file are
reviewed one by one and confirmed: the exact-string rules of Amendment 11
apply, overlap being checked on decoded strings (63); an overlap is
reported at its zero-based position in `refuseCodes` whatever the order of
the keys, a repeat at its second occurrence, with no precedence prescribed
among several errors (64); only the two code lists may not overlap, and
neither list nor the fault `refuse` needs or changes another setting (65);
the list-taking constructors accept `refuse` in the order given, and only
the default fault list gains it, the earlier default tests going through a
dispute (66); every copy keeps `refuseCodes()`, and the lists cannot be
changed (67).

## Amendment 13: the team's "other" codes

Most select questions offer an "Other" choice followed by an "other,
specify" text question. Teams code "Other" with values of their own (96,
9996, 777, -666...), which the simulator cannot recognise. Two top-level
keys are added (used by spec 05 Amendment 4 and spec 14 Amendment 8), and
`faults` (Amendment 7) accepts one more name. Everything else is
unchanged.

| Key | Type | Default | Range | Meaning |
|---|---|---|---|---|
| `otherCodes` | array of strings | none | | The choice values the form's team uses for "Other". Without it, no choice is treated as "Other" and the fault `other` is not injected. |
| `otherRate` | number | `0.03` | 0 to 1 | Probability that an ordinary answer to a select question offering an "Other" choice includes one. |

The rules of `dontKnowCodes` (Amendment 11) apply to `otherCodes`
(non-empty, distinct, exact strings, at least one; errors at
`otherCodes`, `otherCodes[1]`). A code may not be in `otherCodes` and in
`dontKnowCodes` or `refuseCodes`: such a code is an error of the
configuration, located at its position in `otherCodes`. `otherCodes` is
independent of `specialValues`. `otherRate` follows the rules of the
other rates (`missingRate`, `specialRate`) and may be given without
`otherCodes`.

Public accessors added:

```java
// added to SimulationConfig:
public java.util.List<String> otherCodes();   // empty when the key is absent
public double otherRate();
```

- `otherCodes()` is unmodifiable and keeps the file's order; copies keep
  both values.
- `faults` accepts `other`, and its default is the six faults, in the
  order `tooFast`, `skipModules`, `dontKnow`, `fakeRefusal`, `refuse`,
  `other`; so is `ProblemRates.defaults().faults()`.
- The earlier tests of the five-fault default are superseded and go
  through a dispute.

Clarification (Amendment 13): assumptions 68–73 of the questions file are
reviewed one by one and confirmed: the exact-string rules of Amendment 11
apply to `otherCodes`, a whitespace-only code included, and an empty list
is an error unlike an absent key (68); an overlap with either list is
reported at its zero-based position in `otherCodes` whatever the order of
the keys, a repeat at its second occurrence, and no setting relaxes these
checks (69); `otherRate` follows the rules of the other rates (70); the
two keys imply nothing else, may overlap `specialValues`, and `other` is a
fault name, not a rate key (71); the list-taking constructors accept
`other` in the order given, only the default fault list gains it, and the
earlier five-fault default tests go through a dispute (72); the earlier
diagnostic conventions apply to both keys (73).

## Amendment 14: a form update during fieldwork

Teams update their form during fieldwork, and an enumerator who does not
update the tablet goes on with the old version, which IPA's
`ipacheckversions` finds. One top-level key is added (used by spec 14
Amendment 9), and `faults` (Amendment 7) accepts one more name.
Everything else is unchanged.

| Key | Type | Default | Meaning |
|---|---|---|---|
| `formUpdate` | object | none | The day a new version of the form is deployed. Without it, every submission has the form's version and the fault `outdatedVersion` is not injected. |

`formUpdate` has two keys:

- `date` (required): a date written `YYYY-MM-DD`, the first day on which
  the new version is used;
- `previousVersion` (optional): a non-empty string, the version used
  before that day.

Other keys are errors, as for the other objects of the configuration.

Public type and accessor added:

```java
public record FormUpdate(java.time.LocalDate date, String previousVersion) { }  // previousVersion null when absent

// added to SimulationConfig:
public java.util.Optional<FormUpdate> formUpdate();   // empty when the key is absent
```

- The rules of "Strictness" and "Errors" apply, with errors at their
  paths (`formUpdate`, `formUpdate.date`, `formUpdate.previousVersion`);
  copies keep `formUpdate()`.
- `faults` accepts `outdatedVersion`, and its default is the seven
  faults, in the order `tooFast`, `skipModules`, `dontKnow`,
  `fakeRefusal`, `refuse`, `other`, `outdatedVersion`; so is
  `ProblemRates.defaults().faults()`.
- The earlier tests of the six-fault default are superseded and go
  through a dispute.

Clarification (Amendment 14): assumptions 74–79 of the questions file are
reviewed one by one and confirmed: `previousVersion` is any non-empty
string, kept exactly as decoded, an explicit `null` being an error (74);
`date` is a real calendar date written `YYYY-MM-DD`, with no relation
required to `start` or `fieldworkDays`, and `timeZone` does not shift it
(75); the `FormUpdate` record itself enforces nothing, validation being
the parser's (76); `formUpdate` and the fault `outdatedVersion` may each
appear without the other in the configuration, which implies nothing
else (77); the list-taking constructors accept `outdatedVersion` in the
order given, only the default fault list gains it, copies keep
`formUpdate()`, and the earlier six-fault default tests go through a
dispute (78); the earlier diagnostic conventions apply (79). The Maven
blocker recorded under "build verification" belongs to the test author's
sandbox: the suite compiles and runs in the project's build.

## Amendment 15: visit outcomes and revisits

Enumerators do not find every household at the first visit: the
household is absent, has moved, or the respondent is not available. Teams'
forms ask it at the start (a question such as "Is the household
available?"), and the form then stops; the household is visited again
another day, up to a number of visits after which it is left
unreached. One top-level key is added (used by spec 13 Amendment 5 and
spec 14 Amendment 10); everything else is unchanged.

| Key | Type | Default | Meaning |
|---|---|---|---|
| `visits` | object, see below | none | The form's availability question and the rates of failed visits. Without it, every household is found at the first visit. |

The `visits` object:

| Key | Type | Default | Constraint |
|---|---|---|---|
| `field` | string | required | the name of the question that records whether the household (or respondent) is available; the name rule of `id` |
| `available` | string | `"1"` | non-empty: the choice value meaning available |
| `number` | string | none | the name of the question that records the visit number (1 for the first visit, 2 for the second, ...); the name rule of `id`; different from `field` |
| `revisitRate` | number | `0.1` | 0 to 1: share of households found only after one or more failed visits |
| `unreachedRate` | number | `0.025` | 0 to 1: share of households never found; `revisitRate` plus `unreachedRate` is at most 1 |
| `maxVisits` | integer | `3` | 2 to 10: most visits made to one household |

Public type and accessor added:

```java
public record VisitPlan(String field, String available, String number,
        double revisitRate, double unreachedRate, int maxVisits) { }   // number null when absent

// added to SimulationConfig:
public java.util.Optional<VisitPlan> visits();   // empty when the key is absent
```

- The rules of "Strictness" and "Errors" apply, with errors at their
  paths (`visits`, `visits.field`, `visits.revisitRate`, ...); a sum of
  the two rates above 1 is an error at `visits`. Other keys are errors.
- The record itself enforces nothing; validation is the parser's.
- Copies keep `visits()`.

## Amendment 16: final reasons of a failed visit

Some reasons of a failed visit end the household's visits: a household
that has moved, or whose respondent has died, is not found the next
time. One key is added to the `visits` object (Amendment 15, used by
spec 13 Amendment 6); everything else is unchanged.

| Key | Type | Default | Constraint |
|---|---|---|---|
| `final` | array of strings | `[]` | distinct; each non-empty; none equal to `available`: the values of the availability question after which the household is not visited again |

Public type changed:

```java
public record VisitPlan(String field, String available, String number,
        double revisitRate, double unreachedRate, int maxVisits,
        java.util.List<String> finalValues) {

    public VisitPlan(String field, String available, String number,
            double revisitRate, double unreachedRate, int maxVisits);   // no final values
}
```

- `finalValues()` keeps the file's order; the parser gives an
  unmodifiable list. The record itself enforces nothing.
- The rules of "Strictness" and "Errors" apply, with errors at their
  paths (`visits.final`, `visits.final[1]`).

Clarification (Amendment 15): assumptions 80–85 of the questions file are
reviewed one by one and confirmed: `field` and `number` follow the name
rule of `id` and are compared exactly, `available` need only be a
non-empty string, kept exactly, and an explicit `null` is an error for
every member (80); rates follow the earlier number rules with inclusive
ends, an omitted rate keeps its default even when the sum then exceeds 1,
and `maxVisits` follows the exact integer rule, numbers out of range such
as `1e400` being errors (81); `visits` needs nothing else in the
configuration and changes no other setting (82); the record validates and
normalises nothing (83); every copy keeps `visits()` (84); the earlier
diagnostic conventions apply, a sum above 1 being reported at `visits`
(85).

Clarification (Amendment 16): assumptions 86–89 of the questions file are
reviewed one by one and confirmed: final values are exact strings, compared
after JSON decoding, with no trimming or conversion, and an omitted or
empty list gives an empty list (86); a wrong container is reported at
`visits.final`, a bad element, a repeat or a value equal to `available`
at its own zero-based index (87); the seven-argument constructor checks
nothing, the six-argument one gives an empty list, and the parser's list
is unmodifiable (88); `final` changes no other key or default, is not
checked against the form, and every copy keeps the plan (89).

## Amendment 17: answers corrected after the interview

An enumerator can reopen a finalised form that is still on the device and
change an answer. The user names the questions that are changed this way.
One top-level key is added (used by spec 13, Amendment 8); everything else
is unchanged.

| Key | Type | Default | Meaning |
|---|---|---|---|
| `corrections` | array of objects, see below | `[]` | The questions whose answer is corrected after the interview. |

Each element:

| Key | Type | Default | Constraint |
|---|---|---|---|
| `field` | string | required | the question's name; the name rule of `id`; not named by an earlier element |
| `value` | string | none | non-empty: the answer after the correction; without it, another answer is drawn |
| `rate` | number | `0.05` | 0 to 1: the probability that an interview's answer to this question is corrected |

Public type and accessor added:

```java
public record Correction(String field, String value, double rate) { }   // value null when absent

// added to SimulationConfig:
public java.util.List<Correction> corrections();   // file order, unmodifiable; empty when the key is absent
```

- The rules of "Strictness" and "Errors" apply, with errors at their
  paths (`corrections`, `corrections[0]`, `corrections[1].field`, ...); a
  repeated `field` is an error at the later element's `field`. Other keys
  are errors.
- The record itself enforces nothing; validation is the parser's, and the
  names and values are not checked against the form here.
- Copies keep `corrections()`.

Clarification (Amendment 17): assumptions 90–93 of the questions file are
reviewed one by one and confirmed: names follow the rule of `id` and are
compared exactly, a `value` is any non-empty string, kept as written (90);
elements are independent, a rate of 0 keeps its element, and a field may
also be named by another setting (91); an absent `field` is reported at its
element (92); the record checks nothing, the lists are unmodifiable and
every copy keeps them (93).

## Amendment 18: corrections of one repeat instance, or under a condition

The effect of a correction (Amendment 17) often depends on the repeat
instance corrected and on the interview's other answers. Two optional keys
are added to each element of `corrections`; everything else is unchanged.

| Key | Type | Default | Constraint |
|---|---|---|---|
| `instance` | integer, or array of integers | none | each at least 1; an array is not empty: the position of the instance corrected (1 is the first), or the positions in nested repeats, from the outermost repeat to the innermost |
| `if` | string | none | non-blank: the condition, written as the `if` of a field's `when` rules (Amendment 3) |

```json
"corrections": [
  {"field": "job_code", "instance": 2, "value": "1", "rate": 1},
  {"field": "n_jobs", "value": "2", "rate": 1, "if": "${main_job} = '3'"},
  {"field": "crop", "instance": [1, 3]}
]
```

The public type becomes:

```java
public record Correction(String field, String value, double rate,
                         java.util.List<Integer> instance,   // empty when absent; [2] for the integer 2
                         String condition) {                  // the key "if"; null when absent
    public Correction(String field, String value, double rate);   // instance empty, condition null
}
```

- The integer rules of `submissions` (what counts as an integer) apply to
  each position, up to `Integer.MAX_VALUE`. Errors are at
  `corrections[0].instance`, `corrections[0].instance[1]` or
  `corrections[0].if`.
- The condition follows "Expressions" of Amendment 3: one that does not
  parse is an error at `corrections[0].if`; whether its fields exist is not
  checked here.
- The parsed `instance()` is unmodifiable; `condition()` is kept as
  written. The record itself still enforces nothing.
- A `field` is still named by one element at most.

Clarification (Amendment 18): assumptions 94–96 of the questions file are
reviewed one by one: `repeats` does not limit a position, since a form's
counts can exceed it (94, confirmed); the record keeps what it is given,
null included, and only the parser and the three-argument constructor give
an empty list (95, confirmed); blank is Java's `isBlank()`, Unicode white
space included (96, confirmed).

## Amendment 19: repairing blocked questions

An enumerator whom a consistency check blocks goes back and changes an
earlier answer. One top-level key lets the walk do the same (used by spec
07, Amendment 14); everything else is unchanged.

| Key | Type | Default | Meaning |
|---|---|---|---|
| `repairs` | array of objects, see below | `[]` | What to do when no answer meets a question's constraint. |

Each element:

| Key | Type | Default | Constraint |
|---|---|---|---|
| `blocker` | string | required | the name of the blocked question, with the name rule of `id`, or `*` for every question that no other element names; not named by an earlier element |
| `fix` | array of strings | none | the questions to change, in order of preference: at least one, each with the name rule of `id`, without duplicates, none equal to `blocker`; not allowed with the blocker `*` |

```json
"repairs": [{"blocker": "check_total", "fix": ["n_total"]}, {"blocker": "*"}]
```

Public type and accessor added:

```java
public record RepairRule(String blocker, java.util.List<String> fix) { }   // fix empty when absent

// added to SimulationConfig:
public java.util.List<RepairRule> repairs();   // file order, unmodifiable, as each parsed fix(); empty when the key is absent
```

- The rules of "Strictness" and "Errors" apply, with errors at their paths
  (`repairs`, `repairs[0]` when `blocker` is absent, `repairs[1].blocker`,
  `repairs[0].fix`, `repairs[0].fix[2]`, ...); a repeated name is an error
  at the later one, and a `fix` that is not allowed is an error at
  `repairs[0].fix`. Other keys are errors.
- The record itself enforces nothing; the names are not checked against the
  form here. Copies keep `repairs()`.

Clarification (Amendment 19): questions 97–101 were reviewed one by one.
Names are compared exactly after JSON decoding (97). Uniqueness holds within
each `fix`; several rules can share a name, and the blocker of one rule can be
in the `fix` of another (98). `*` has a special meaning as a `blocker` only
(99). The record stores what it is given (100). A repeated JSON key is
invalid JSON, as for the other keys of the configuration: the error names the
source and the line where parsing failed ("Errors"), not the path (101).

## Amendment 20: exporting the display of notes

One top-level key asks for a trace of the notes shown (used by spec 07,
Amendment 15, and by spec 10, Amendment 7); everything else is unchanged.

| Key | Type | Default | Meaning |
|---|---|---|---|
| `exportNotes` | boolean | `false` | Whether the display of notes is recorded and exported. |

```java
// added to SimulationConfig:
public boolean exportNotes();
public SimulationConfig withExportNotes(boolean exportNotes);   // a copy; the original is unchanged
```

The rules of "Strictness" and "Errors" apply (a value that is not a JSON
boolean is an error at `exportNotes`). Every other copy keeps the setting, and
this copy keeps every other setting.

Clarification (Amendment 20): questions 102 and 103 were reviewed one by one.
`withExportNotes` always returns another object (102). An unknown key is named
by its path; a repeated key is invalid JSON, reported with its line, as in the
clarification of question 101 (103).

## Amendment 21: back-checks

One top-level key describes the back-check of the survey (used by spec 15);
everything else is unchanged.

| Key | Type | Default | Meaning |
|---|---|---|---|
| `backcheck` | object, see below | absent | How the back-check is simulated. |

Every key of the object is optional:

| Key | Type | Default | Constraint and meaning |
|---|---|---|---|
| `share` | number | `0.15` | above 0, at most 1: share of the interviews checked |
| `minDays`, `maxDays` | integer | `1`, `7` | 0 to 365, `minDays` ≤ `maxDays`: days between the interview and its back-check |
| `backcheckers` | integer | `2` | 1 to 10 000: number of back-checkers |
| `type1`, `type2`, `type3` | array of strings | `[]` | the questions of each type; a question is in one of them at most, once |
| `rates` | object with the keys `type1`, `type2`, `type3`, each optional | `0.05`, `0.10`, `0.20` | 0 to 1: probability that the back-check's answer differs |
| `match` | object of strings | `{}` | back-check question → main form's question, when their names differ |
| `same` | array of strings | `[]` | questions whose answer never differs, without duplicates |
| `own` | array of strings | `[]` | questions of the back-check that have nothing to do with the interview's, without duplicates |
| `backchecker` | string | none | the question that holds the back-checker's name or number |

Names (array items, keys and values of `match`, `backchecker`) follow the
name rule of `id`. All are names of the back-check form, except the values of
`match`. A question named in `own` or `backchecker` is named in no other of
these keys (`match` keys included).

```json
"backcheck": {"share": 0.1, "type1": ["hh_head_sex"], "type2": ["a11"], "match": {"a11": "s3q1_plots"},
              "own": ["interview_date"], "backchecker": "bc_name"}
```

Public type and accessor added:

```java
public record BackCheckPlan(double share, int minDays, int maxDays, int backcheckers,
        java.util.List<String> type1, java.util.List<String> type2, java.util.List<String> type3,
        double rate1, double rate2, double rate3, java.util.Map<String, String> match,
        java.util.List<String> same, java.util.List<String> own,
        java.util.Optional<String> backchecker) {
    public static BackCheckPlan defaults();
    public double rate(int type);   // rate1, rate2 or rate3; IllegalArgumentException for another type
}

// added to SimulationConfig:
public java.util.Optional<BackCheckPlan> backCheck();   // empty when the key is absent
```

- `"backcheck": {}` gives a plan equal to `defaults()`. The lists and the map
  keep the file's order and are unmodifiable.
- The rules of "Strictness" and "Errors" apply, with errors at their paths
  (`backcheck.share`, `backcheck.type2[1]`, `backcheck.rates.type1`,
  `backcheck.match.a11`, ...). `minDays` above `maxDays` is an error at
  `backcheck.minDays`, or at `backcheck.maxDays` when only that key is given.
  A name repeated or in two keys that exclude each other is an error at the
  later one, in the order of the table above.
- The record itself enforces nothing; the names are not checked against the
  forms here. Copies keep `backCheck()`.

Clarification (Amendment 21): questions 104–106 were reviewed one by one and
confirmed: a classified question can also be in `same` and be a key of
`match` (104); the exclusions concern names of the back-check form only, and
several questions can correspond to the same main question (105); the path of
an invalid key of `match` starts with `backcheck.match` (106).

## Amendment 22: the question that holds the enumerator

Some forms have no `username` field: the enumerator is chosen in a list, as
any other answer. One top-level key names that question; everything else is
unchanged.

| Key | Type | Default | Meaning |
|---|---|---|---|
| `enumeratorQuestion` | string | none | The question of the form that holds the enumerator's name or number (spec 07, Amendment 16). |

```json
"enumeratorQuestion": "id02"
```

Its value follows the name rule of `id`, and the rules of "Strictness" and
"Errors" apply at the path `enumeratorQuestion`. The same name in `id` and in
`enumeratorQuestion` is an error at `enumeratorQuestion`.

```java
// added to SimulationConfig:
public java.util.Optional<String> enumeratorQuestion();   // empty when the key is absent
```

Copies (`withSeed` and the others) keep it. The name is not checked against
the form here.

Clarification (Amendment 22): questions 107–109 were reviewed one by one and
confirmed: names are the same when they are equal as decoded strings (107);
whitespace is that of `id` (108); no wording of the messages is fixed (109).

## Amendment 23: the language of the interview

One top-level key names the language in which the form is filled in (used by spec 07,
Amendment 27); everything else is unchanged.

| Key | Type | Default | Meaning |
|---|---|---|---|
| `language` | string | none | A language of the form, as in its columns `label:French`. Without it, the form's default language. |

Its value follows the name rule of `id`, except that it may contain spaces inside, and the
rules of "Strictness" and "Errors" apply at the path `language`.

```java
// added to SimulationConfig:
public java.util.Optional<String> language();            // empty when the key is absent
public SimulationConfig withLanguage(String language);   // a copy; the original is unchanged
```

`withLanguage` applies the same rule to its argument (`IllegalArgumentException`,
`NullPointerException` for null). Every other copy keeps the setting, and this copy keeps
every other setting. The name is not checked against the form here.

Clarification (Amendment 23): questions 110-112 were reviewed one by one and confirmed:
`withLanguage` always gives a new object (110); spaces inside the name are kept as they
are (111); the name can also be that of a question (112).
