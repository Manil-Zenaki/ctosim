# Spec 05 — AnswerGenerator

## Purpose

Propose an answer to one question. The walker (spec 07) describes the
question, asks for an answer, gives it to the form engine, and asks again
when the engine rejects it (constraint violation). The generator knows
nothing about the form engine: questions are described with plain Java
values, and answers are returned as text in the XForm value format.

Language: Java. Package `ctosim`. No dependency on JavaRosa types.

## Public API

```java
public enum QuestionKind {
    TEXT, INTEGER, DECIMAL, DATE, TIME, DATETIME,
    SELECT_ONE, SELECT_MULTIPLE,
    GEOPOINT, GEOTRACE, GEOSHAPE,
    BARCODE, IMAGE, AUDIO, VIDEO, FILE,
    ACKNOWLEDGE
}

public record Question(String name, QuestionKind kind, java.util.List<String> choices,
                       String appearance, boolean required) {
    // canonical constructor: name, kind, choices, appearance not null; choices copied, unmodifiable
}

public final class AnswerGenerator {
    public AnswerGenerator(SimulationConfig config);
    public String generate(Question question, java.time.LocalDate today,
                           java.util.random.RandomGenerator random);
}
```

`generate` returns the answer text, or `null` for "leave the question
blank". `choices` lists the values of the choices currently offered by a
select question, in display order (after any choice filter); it is empty
for other kinds. `appearance` is the question's appearance attribute (`""`
when none). `today` is the simulated date of the interview.

## Behaviour

### General rules

- **Determinism.** The result depends only on the configuration, the
  arguments and the state of `random`: two generators built from the same
  configuration, given equal arguments and random generators in the same
  state, return the same answer. The generator never uses another source
  of randomness, the clock or the default locale.
- **Fresh draws.** Calling `generate` again with the same random
  generator draws new values (this is how the walker retries after a
  constraint violation); except when a fixed value applies (below), a
  second call can return a different answer.
- **Field override.** `config.field(question.name())` gives the override
  for this question, if any (spec 04). Parts of an override that do not
  apply to the question's kind are ignored (for example `texts` on an
  integer question, or a `DateRange` on a decimal question).

### Blank answers

The **missing rate** is the override's `missingRate` when set, otherwise
the configuration's `missingRate`.

- A **required** question is never left blank by this rule.
- A question that is not required is left blank (`null`) with probability
  equal to the missing rate. With rate 0 it is never blank; with rate 1 it
  is always blank.
- A select question with no choices is always blank, whatever the rate
  (there is nothing to choose).

The blank rule applies first; the rules below apply to answers that are
not blank.

### Fixed value

When the override has a `value`, the answer is that value, for every kind
and on every call (blank rule still applies first).

### Select one

Let **special choices** be the choices whose value is in the
configuration's `specialValues`, and **ordinary choices** the others.

- If there is at least one special choice: with probability `specialRate`
  the answer is a special choice, drawn uniformly among the special
  choices.
- Otherwise, the answer is an ordinary choice. Without `weights` in the
  override, it is drawn uniformly among the ordinary choices. With
  `weights`, each ordinary choice is drawn with probability proportional
  to its weight, a choice missing from `weights` having weight 0; weights
  of values that are not among the choices are ignored. If the weights of
  all ordinary choices are 0, the draw is uniform among ordinary choices.
- If there are no ordinary choices, the answer is drawn uniformly among the
  special choices.

### Select multiple

- With probability `specialRate`, when there is at least one special
  choice: the answer is a single special choice, drawn uniformly.
- Otherwise the answer is a non-empty set of distinct ordinary choices.
  Its size k is drawn uniformly between 1 and min(3, number of ordinary
  choices). The k choices are drawn without replacement, uniformly or,
  with `weights`, with probability proportional to the weight among the
  choices not yet drawn (a choice with weight 0 is drawn only when every
  remaining choice has weight 0).
- If there are no ordinary choices, the answer is one special choice.
- The answer lists the selected values separated by one space, in the
  order of `choices`.

### Numbers

The **range** is the override's `NumericRange` when set, otherwise
`integerRange` (for `INTEGER`) or `decimalRange` (for `DECIMAL`) from the
configuration.

- `INTEGER`: an integer drawn uniformly among the integers in the range
  (from ⌈min⌉ to ⌊max⌋, inclusive), written without a decimal point
  (`-3`, `0`, `42`). When the range contains no integer (for example
  [0.2, 0.8]), the answer is `Math.round(min)`.
- `DECIMAL`: a number drawn uniformly in [min, max], rounded to two
  decimal places (half-up), written with a `.` and no exponent, without
  trailing zeros and without a trailing `.` (`12.5`, `3`, `-0.25`); a
  value that rounds to zero is written `0`. When min = max the answer is
  that value, formatted the same way.

### Text

- With `texts` in the override: one of the texts, drawn uniformly.
- Otherwise, when `appearance` contains the word `numbers` or
  `numbers_phone` (appearance words are separated by spaces): a string of
  exactly 8 decimal digits, each drawn uniformly (leading zeros allowed).
- Otherwise: the question name, one space, and an integer drawn uniformly
  between 1 and 9999 (`village_name 417`).

### Dates and times

The **date range** is the override's `DateRange` when set, otherwise the
365 days ending on `today`: [`today` − 364 days, `today`].

- `DATE`: a date drawn uniformly in the date range, written `YYYY-MM-DD`.
- `TIME`: a time drawn uniformly at whole minutes between 06:00 and 20:00
  inclusive, written `HH:MM:00`.
- `DATETIME`: a date as for `DATE` and a time as for `TIME`, written
  `YYYY-MM-DDTHH:MM:00` (no time zone).

### Locations

A point is written `latitude longitude altitude accuracy`, separated by
single spaces, with latitude and longitude having exactly six decimal
places, altitude `0` and accuracy `5`.

- `GEOPOINT`: one point with latitude and longitude each drawn uniformly
  in [−1, 1]. (A configurable area is a later addition.)
- `GEOTRACE`: four points; the first is drawn as for `GEOPOINT`, each
  following point is the previous one shifted by an amount drawn uniformly
  in [−0.001, 0.001] in latitude and in longitude. Points are separated by
  `; ` (semicolon and space).
- `GEOSHAPE`: like `GEOTRACE` with four drawn points, followed by a copy
  of the first point (five points, closed shape).

### Other kinds

- `BARCODE`: a string of exactly 10 decimal digits.
- `IMAGE`, `AUDIO`, `VIDEO`, `FILE`: a file name made of the question
  name, `_`, an integer drawn uniformly between 1 and 999999, and the
  extension `.jpg`, `.m4a`, `.mp4` or `.bin` respectively
  (`photo_hh_52113.jpg`).
- `ACKNOWLEDGE`: `OK`.

## Errors

- `new AnswerGenerator(null)` throws `NullPointerException`.
- `generate` throws `NullPointerException` when `question`, `today` or
  `random` is `null`.
- `Question`'s constructor throws `NullPointerException` when `name`,
  `kind`, `choices` or `appearance` is `null`, or when `choices` contains
  `null`. Its `choices()` is an unmodifiable copy (later changes to the
  list passed in do not affect it).

## Clarifications (answers to `05-answer-generator.questions.md`)

All fifteen assumptions were reviewed one by one and are confirmed. In
particular: decimal half-up rounding applies to the number's ordinary
decimal value (`2.345` → `2.35`) (6); integers are not limited to the
32-bit range (5); a select question with no choices is blank even when
required or fixed, since the blank rule comes first (12).

## Amendment 1: appearances seen in the third real export

From the export of the third coverage form (`samples/coverage3/`). Each
rule applies when `appearance` contains the word (appearance words are
separated by spaces). Everything not mentioned here is unchanged; the
blank rule still applies first, and a fixed `value` still takes
precedence over the first two rules.

- **`numbers_decimal` (`TEXT`).** Without `texts` in the override, the
  answer is a decimal number drawn and written as for `DECIMAL` (range:
  the override's `NumericRange` when set, otherwise `decimalRange`).
- **`month-year` (`DATE`).** The answer is the first day of the month of
  the date drawn as for `DATE` (`2025-03-01`). SurveyCTO Collect stores
  the first of the month for such a question.
- **`label` (`SELECT_ONE`, `SELECT_MULTIPLE`).** The question is the
  header row of a table: it only shows the choice labels and cannot be
  answered. The answer is always blank (`null`), even when the question
  is required or the override has a `value`.

Clarification (Amendment 1): assumptions 16–21 of the questions file are
reviewed one by one and confirmed. In particular, appearance words are
whole space-separated words, so `list-nolabel` is not `label` (17); a
`month-year` answer is the first day of the drawn date's month even when
that day is before the range's minimum, and months are drawn in
proportion to their days in the range (18); no particular sequence of
random draws is required (19); a `label` select is blank even when it is
required or has a fixed value (20).

## Amendment 2: values to search when drawing fails

The walker (spec 07, Amendment 6) needs, for a question whose drawn
answers and candidates all break its constraint, a finite list of
answers to try systematically. The generator provides it.

```java
// added to AnswerGenerator:
public java.util.List<java.util.List<String>> searchValues(Question question, java.time.LocalDate today);
```

The result is a list of **levels**, tried in order: first the answers
the generator would expect, then any answer of the question's kind.
Values are written as `generate` writes answers of that kind; each
level is unmodifiable, has no duplicates, and keeps the order below.
The result depends only on the configuration and the arguments (no
randomness). The question's fixed value, missing rate and texts
override do not apply. A kind not listed gives no level.

The **drawing ranges** are the numeric ranges, or date ranges, that
`generate` would draw from with the question's hints (spec 09): with
alternatives, one per satisfiable alternative, in order; otherwise one.
"At most 10 001 values" means: all of them when there are at most
10 001, otherwise 10 001 values spread evenly from the first to the last
(both included), rounded to the kind's precision, duplicates dropped.

| Kind | Level 1 | Level 2 |
|---|---|---|
| `INTEGER` | for each drawing range, its integers (at most 10 001 values) | every integer from −10 000 to 10 000 |
| `DECIMAL` | for each drawing range, its integers and its two ends (at most 10 001 values) | every integer from −10 000 to 10 000, then every multiple of 0.01 from −100 to 100 |
| `DATE` | for each drawing range, its dates (at most 10 001 values) | every date from `today` − 36 524 days to `today` + 3 652 days |
| `DATETIME` | the dates of level 1 of `DATE`, at `12:00:00` | the dates of level 2 of `DATE`, at `12:00:00` |
| `TIME` | every whole minute from `00:00:00` to `23:59:00` | every whole second of the day |
| `SELECT_ONE` | every offered choice | — |
| `SELECT_MULTIPLE` | every non-empty combination of the offered choices with at most 4 choices, by size then in the order of the choices (at most 20 000 combinations) | — |
| `TEXT`, `BARCODE` | the hint candidates (spec 09), then, with a prefix, the prefix followed by 1 to 12 zeros | every integer from −10 000 to 10 000, then for n from 1 to 100 the strings of n `a`, of n `0` and of n `1` |

## Amendment 3: realistic data

Uses the settings of spec 04, Amendment 3. Everything not mentioned here
is unchanged.

### API addition

```java
// added to AnswerGenerator:
public String generate(Question question, java.time.LocalDate today,
                       java.util.random.RandomGenerator random, FieldOverride override);
```

It generates as `generate(question, today, random)` does, but with
`override` as the question's override instead of
`config.field(question.name())` (`null` for no override). The walker
passes the override that holds once its rules are applied (spec 07,
Amendment 7); `generate(question, today, random)` is
`generate(question, today, random, config.field(question.name()).orElse(null))`.
The override's `rules()` and `expression()` are ignored here.

### Distributions (`INTEGER`, `DECIMAL`, and `TEXT` with `numbers_decimal`)

When the override has a `distribution`, a number is drawn from it
instead of uniformly: `normal` with the given mean and standard
deviation; `lognormal` as `exp(N(μ, σ))` with
`σ² = ln(1 + sd²/mean²)` and `μ = ln(mean) − σ²/2` (so the variable has
the given mean and standard deviation). The number is then kept within
the range the uniform draw would have used (the override's `min`/`max`
or the configuration's range, narrowed by the constraint's hints, spec
09): a draw outside it is drawn again, up to 100 times, after which it
is moved to the nearest end of the range. It is written as before
(`INTEGER` rounded half-up to an integer; `DECIMAL` to two decimals).
`sd` = 0 gives the mean (moved into the range).

### Area (`GEOPOINT`, `GEOTRACE`, `GEOSHAPE`)

The first point's latitude and longitude are drawn uniformly within the
override's `area`, otherwise the configuration's `area`, otherwise
[−1, 1] as before. Later points of a trace or shape move from it as
before and are not limited to the area.

### Plausible texts (`TEXT`)

After the `texts` override, the pattern, prefix and length hints (which
keep precedence), and before the `numbers` appearance rule, a text
question whose **name** suggests what it holds gets a plausible answer.
The name is split into words at `_`, `-`, digits and lower-to-upper case
changes, and compared in lower case; the first matching line applies:

| Words (any of) | Answer |
|---|---|
| `phone`, `tel`, `telephone`, `mobile`, `cell` | `0` followed by 9 random digits |
| `email`, `mail` | `<first>.<last><n>@example.org` in lower case, with first and last names from the pools reduced to ASCII letters (accents removed, other characters dropped), `n` from 1 to 99 |
| `village`, `town`, `city`, `locality`, `district`, `commune`, `place`, `location` | a `place` from the pool, when `textPools` has one; otherwise this line does not apply |
| `name`, `nom`, `prenom`, `firstname`, `surname`, `lastname`, `fullname` | `<first> <last>` from the `firstName` and `lastName` pools (only `<first>` for `firstname` and `prenom`, only `<last>` for `surname` and `lastname`) |
| `comment`, `comments`, `remark`, `remarks`, `note`, `notes`, `specify`, `other`, `why`, `reason`, `describe`, `description`, `explain` | a `comment` from the pool |

Pools are drawn from uniformly. The built-in `firstName`, `lastName` and
`comment` pools hold at least 40 entries each, mixing several regions
and languages (their exact content is not specified); `textPools`
replaces a pool. There is no built-in `place` pool. A name matching no
line keeps the rules of spec 05.

Clarification (Amendments 2 and 3): the assumptions of the questions
file for these amendments are reviewed one by one and confirmed. In
particular, repeated values are removed within each level (Amendment 2);
a distribution replaces the uniform draw entirely, with the range kept;
only the first point of a trace or shape is held within the area; plausible
texts come after the hints and before the `numbers` rule (Amendment 3).

## Amendment 4: "Other" chosen rarely

Drawing every choice with the same probability makes honest enumerators
choose "Other" as often as any other choice (a fifth of the answers to a
question with five choices), which hides an enumerator who abuses it.
Uses the settings of spec 04, Amendment 13. Everything not mentioned
here is unchanged.

Let **other choices** be the choices whose value is in the
configuration's `otherCodes`. An other choice is neither a special
choice nor an ordinary choice, even when its value is also in
`specialValues`; when the field's override has `weights` that name it,
it is an ordinary choice of that question instead.

- **Select one.** When the answer would be an ordinary choice and the
  question offers at least one other choice: with probability
  `otherRate` the answer is an other choice, drawn uniformly among them;
  otherwise it is an ordinary choice, drawn as before. When there are no
  ordinary choices, the answer is drawn uniformly among the other
  choices, or, when there are none, among the special choices.
- **Select multiple.** When the answer would be a set of ordinary
  choices and the question offers at least one other choice: with
  probability `otherRate` one other choice, drawn uniformly, is added to
  the set. When there are no ordinary choices, the answer is one other
  choice, or, when there are none, one special choice.

With `otherCodes` empty, answers are drawn as before.

Clarification (Amendment 4): assumptions 38–41 of the questions file are
reviewed one by one and confirmed. When a question has no ordinary choice
but both other and special choices, the special draw (probability
`specialRate`) still comes first, and the other fallback applies when it
is not taken; the tests need not prescribe it (38). Any weight that names
an other choice, zero included, makes it an ordinary choice of that
question, even when its value is in `specialValues` (39). The other choice
is added after the ordinary set is drawn, so a set may hold four choices,
written in the order of `choices` (40). An empty `otherCodes` is obtained
by omitting the key; blank and fixed answers keep their precedence (41).

## Amendment 5: rankings

SurveyCTO has no ranking question type. Its field plug-in *Ranking
choices* (https://github.com/surveycto/ranking-choices) shows the choices
of a `select_multiple` question in a list that the enumerator reorders.
The answer holds **every** choice offered, separated by one space, from
the first rank to the last: `3 2 4 1`.

A `SELECT_MULTIPLE` question is a **ranking** when its `appearance` holds
the word `custom-rankingchoices`: at the start of the appearance or after
white space, and followed by the end of the appearance, white space or
`(`. The plug-in's parameters, when any, are between those parentheses:
`randomized custom-rankingchoices(allowdef=1, numbers=0)`. Everything not
mentioned here is unchanged, and other questions are unchanged.

### `generate`

- The answer of a ranking that is not blank is a permutation of the offered
  choices: each value once (a value offered twice counts once), separated
  by one space. Special choices and other choices are ranked like the rest;
  `specialRate`, `otherRate` and the constraint's hints do not apply.
- Without `weights` in the override, every order is equally likely. With
  `weights`, the ranks are drawn one after the other from the first: each
  goes to one of the choices not yet ranked, with probability proportional
  to its weight, so that heavier choices tend to come first. A choice
  missing from `weights` has weight 0; when every remaining choice has
  weight 0, the draw is uniform among them.
- The blank rule applies as for any question, with one exception: when the
  plug-in's parameter `allowdef` is `1` (written `1`, `'1'` or `"1"`, white
  space around the name, `=` and value being ignored), the plug-in gives an
  answer as soon as the question is shown, so the missing rate does not
  apply and the ranking is never blank. Any other value of `allowdef`,
  expressions included, has no effect.
- A ranking without choices, or with the appearance word `label`, stays
  blank. A fixed `value` is still given as it is written.

### `searchValues`

The first and only level of a ranking lists its permutations, written as
above, in lexicographic order of the choices' positions (the order of the
choices comes first, their reverse last), at most 20 000 of them.

Clarification (Amendment 5): assumptions 44–46 of the questions file are
reviewed one by one: a value offered twice stands at its first position
(44, confirmed); the 20 000 orders kept are the first ones (45, confirmed);
`searchValues` for a ranking without choices, or with `label`, is not
prescribed, since such a question is never answered (46, confirmed).

## Amendment 6: `month-year` on a date and time

On a phone, a `datetime` question with the appearance `month-year` lets the
enumerator choose a month and a year; the day stored is that of the interview
(`samples/essai_fidelite/FINDINGS.md`).

The answer of a `DATETIME` question whose appearance contains the word
`month-year` has the month and the year of a date drawn as for `DATETIME`, and
the day of the month of `today`, or the last day of that month when it is
shorter: with `today` on the 30th, `2026-03-30`, `2026-02-28`. The time is drawn
as before. The day obtained may be outside the range of dates, as for `DATE`
(Amendment 1). The blank rule and a fixed `value` come first, as there. `DATE`
questions keep the first day of the month.

Clarification (Amendment 6): question 47 was reviewed and confirmed: the amendment
covers both forms of `generate`; the dates that `searchValues` lists are not
prescribed for these questions. The amendment replaces the earlier behaviour of
`month-year` on `DATETIME` questions, which it left without effect.

## Amendment 7: integers have nine digits at most

In an `integer` question, SurveyCTO does not let the enumerator type a tenth digit
(`samples/essai_fidelite/FINDINGS.md`). For an `INTEGER` question, let **L** be the
integers from −999,999,999 to 999,999,999:

- the interval H that hints allow (spec 09), that of each alternative included, is
  first reduced to its part in L. When nothing remains, it is empty: spec 09 then
  ignores the hints, and an alternative is not satisfiable;
- the range R is reduced to its part in L as well, unless nothing would remain: a range
  that the configuration places entirely outside L is kept as it is;
- the interval obtained when H has a single bound is reduced to its part in L.

`searchValues` follows the same drawing ranges. Other kinds, `DECIMAL` and `TEXT`
included, a fixed `value` and the other answers given by the configuration do not
change.

Clarification (Amendment 7): questions 48-50 were reviewed one by one and confirmed. A
bound alone gives an interval as wide as the reduced R, on the side that spec 09 says,
then reduced to L; with a hint, a range kept outside L is only met by what H has left in
L (48). Whether an alternative is a single value is decided after the reduction (49). A
distribution without spread is a draw, not a fixed value (50).
