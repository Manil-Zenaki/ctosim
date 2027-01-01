# Spec 07 — FormWalker

## Purpose

Fill one form from beginning to end, as an enumerator would, and return
the resulting submission. The walker drives a simulated session (spec 06)
through the form engine: the engine decides which questions are relevant,
evaluates calculations and constraints and creates counted repeat
instances; the walker asks the generator (spec 05) for each answer,
retries when a constraint rejects it, decides how many instances to add
to repeats the enumerator controls, and moves the simulated clock forward.

Language: Java. Package `ctosim`.

## Public API

```java
public final class FormWalker {
    public FormWalker(LoadedForm form, SimulationConfig config);
    public java.util.List<String> configWarnings();
    public Submission walk(int number);
}

public final class Submission {
    public int number();
    public String instanceXml();
    public java.time.LocalDateTime start();
    public java.time.LocalDateTime end();
    public int answered();
    public java.util.List<String> warnings();
}
```

## Construction

- `new FormWalker(null, config)` and `new FormWalker(form, null)` throw
  `NullPointerException`.
- `configWarnings()` lists, in natural string order of the names, one
  warning for each name in `config.overriddenFields()` that is not the
  name of any element of the form's primary instance (questions, notes,
  calculates, groups, repeats, metadata). Each warning contains that name.
  The list is unmodifiable; it is empty when every override names an
  element.

## Walking one submission

`walk(number)` simulates submission number `number` (1 for the first).
`number` < 1 throws `IllegalArgumentException`.

### Reproducibility

The submission depends only on the form, the configuration and `number`.
Two walkers built from the same form (or two loads of the same form) and
equal configurations return submissions with identical `instanceXml`,
`start`, `end`, `answered` and `warnings` for the same `number`, whatever
other submissions either walker produced before, and in whatever order.
Different numbers give different submissions (in particular different
`instanceID`s, when the form has one).

All randomness used for a submission comes from `config.seed()` and
`number`: the seed of the simulated session, the answers, the clock
advances and the repeat counts.

### Start time

The interview starts at `config.start()` plus `d` days plus `m` minutes,
where `d` is drawn uniformly among the integers 0 to
`config.fieldworkDays() − 1` and `m` uniformly among the integers 0 to
540 (nine hours). The simulated clock starts there; `Submission.start()`
is that time.

### Questions

The walker steps through the form with the engine's navigation, so it only
meets questions that are relevant at that point. For each question:

1. **Read-only** questions (notes, read-only fields) are not answered and
   the clock does not move.
2. **Existing value.** When the question already has a value when it is
   reached (an instance default, or a value set by a calculation or an
   action) and the configuration has no override for its name, the value
   is kept: the question is not answered again and the clock does not
   move.
3. **Unsupported controls.** A question whose control the generator has no
   kind for (`rank`, `osm`, or any data type not listed below) is not
   answered, and a warning naming the question is added; the clock does
   not move.
4. Otherwise the walker builds a `Question` (spec 05):
   - `name`: the question node's name (the last step of its path);
   - `kind`: from the engine's data type and control, as in the table
     below;
   - `choices`: for select questions, the values of the choices the engine
     currently offers (after choice filters), in order; empty otherwise;
   - `appearance`: the question's appearance attribute, `""` when none;
   - `required`: whether the engine currently marks the question as
     required;

   and asks `AnswerGenerator.generate` for an answer, with `today` the
   clock's current date.
5. **Blank.** When the generator returns `null`, the question is left with
   no value.
6. **Answering.** Otherwise the walker gives the answer to the engine
   (conversion below). When the engine rejects it because of a
   constraint, the walker asks the generator again (same question, same
   random sequence, so fresh draws), up to **50 attempts in total**. When
   no attempt is accepted, the question is left with no value and a
   warning is added that names the question and says that its constraint
   could not be satisfied.
7. After a question has been handled under 5 or 6, the clock advances by a
   whole number of seconds drawn uniformly between 5 and 60.

`Submission.answered()` counts the questions for which the engine accepted
an answer from the walker (rule 6), once per question instance; questions
left blank, kept, read-only or unsupported are not counted.

A **required** question that ends without a value (because its constraint
could not be satisfied, or its answer could not be converted) also gets a
warning that names it and says it is required.

| Engine control / data type | `QuestionKind` |
|---|---|
| select one control | `SELECT_ONE` |
| select multiple control | `SELECT_MULTIPLE` |
| trigger control (acknowledge) | `ACKNOWLEDGE` |
| image / audio / video / file capture control | `IMAGE` / `AUDIO` / `VIDEO` / `FILE` |
| data type text | `TEXT` |
| data type integer or long | `INTEGER` |
| data type decimal | `DECIMAL` |
| data type date / time / date-time | `DATE` / `TIME` / `DATETIME` |
| data type geopoint / geotrace / geoshape | `GEOPOINT` / `GEOTRACE` / `GEOSHAPE` |
| data type barcode | `BARCODE` |

Controls are considered before data types (an integer select is a
select). A range control is treated by its data type.

### Converting answers

- Select one: the offered choice whose value equals the answer.
- Select multiple: the offered choices whose values are the
  space-separated items of the answer.
- Other kinds: the engine's own conversion of the answer text for the
  question's data type.

When an answer cannot be converted — a select value that is not among the
offered choices (for example a fixed value from the configuration), or
text the engine cannot read as the question's type — the question is left
with no value and a warning names the question and the value. No retry is
made in that case.

### Repeats

- **Counted repeats** (`jr:count`) are created by the engine; the walker
  answers their questions like any other.
- **Repeats the enumerator controls** (no count): the first time the
  engine offers to add an instance of such a repeat within a given parent
  instance, the walker draws a target count uniformly among the integers
  from `min` to `max`, where `min` and `max` are the repeat's override
  range when the configuration has a `NumericRange` override for the
  repeat's name (bounds rounded inward to integers), otherwise
  `config.repeatMin()` and `config.repeatMax()`. The walker adds an
  instance each time it is offered, until that repeat holds the target
  number of instances in that parent; then it declines and moves on. A
  target of 0 means no instance is added.

### End of the interview

At the end of the form, the walker post-processes the instance (which
sets the `end` timestamp, spec 06) and serialises it with the engine's
submission serialiser (`XFormSerializingVisitor.serializeInstance`).
`Submission.end()` is the clock's time at that moment;
`instanceXml()` is the serialised instance as a UTF-8 string. As the
engine serialises submissions, elements that are not relevant are left
out of the XML.

### Limits

A walk that takes more than 100 000 navigation steps stops with an
`IllegalStateException` whose message names the submission number and the
path of the current question (this catches runaway repeats, for example a
count drawn from a very large integer range).

### Warnings

`Submission.warnings()` lists the submission's warnings in the order they
occurred; it is unmodifiable and may be empty. Every warning starts with
`submission N:` where N is the submission number.

## Acceptance on real forms

With `SimulationConfig.defaults()`, walking submissions 1 to 3 of each
form in `samples/xforms/` completes without exception. In each result,
`instanceXml()` is a well-formed XML document whose root element has the
form's `id`, `start()` is within the fieldwork period, and `end()` is not
before `start()`.

## Clarifications (answers to `07-form-walker.questions.md`)

All thirteen assumptions were reviewed one by one and are confirmed. In
particular: the instance root and repeat templates count as element names,
secondary instances do not (1); any override for a field disables the
"existing value" rule, and a blank or failed answer then clears the old
value (4); read-only comes first, then existing value, then unsupported
control (4); `walk` has no upper bound tied to `config.submissions()` (2).

## Amendment 1: time zone, enumerators, `calculate_here`, final `duration()`

These rules come from comparing simulated submissions with real SurveyCTO
exports. Everything not mentioned here is unchanged.

### Time zone

During `walk`, the JVM's default time zone is `config.timeZone()` (spec
04, Amendment 1), so the date-times stored in the instance (`start`,
`end`, `datetime` and `time` answers, `now()`) carry that zone's offset
(`2026-01-05T08:00:00.000+03:00` with `"+03:00"`). The previous default
time zone is restored when `walk` returns or throws. `Submission.start()`
and `end()` are unchanged: the clock's local date-times. The output of a
walk therefore no longer depends on the machine's time zone. (Walks must
not run concurrently with other code that depends on the default time
zone.)

### Enumerators

Each submission is made by one of `config.enumerators()` simulated
enumerators, numbered from 1:

- The enumerator of submission `number` is drawn uniformly among 1 to
  `config.enumerators()`, from `config.seed()` and `number` alone.
- The session is opened with these device properties (spec 06,
  Amendment 2): `username` is `enumerator` followed by the enumerator's
  number, zero-padded to the number of digits of `config.enumerators()`
  and to at least two digits (`enumerator03`; `enumerator007` when there
  are 120 enumerators); `deviceid` is a string of 15 decimal digits that
  depends only on `config.seed()` and the enumerator's number. Two
  different enumerators of the same configuration have different device
  ids. No other property is set (`subscriberid`, `simserial`,
  `phonenumber` stay empty).

### `calculate_here` fields

A question whose bind has the attribute `calculate-here` in the namespace
`urn:ctosim:xforms` (written by the converter, spec 02 Amendment 2) is
handled before the rules of "Questions" when the walker reaches it (it is
therefore only handled when relevant):

- its expression is evaluated in the context of that question's node,
  as the engine evaluates a `calculate` there (same functions, same
  simulated clock and randomness, `once()` with its usual meaning), and
  the result becomes the question's value; fields that depend on it are
  updated as after any answer;
- it is not counted in `answered()`, and the clock does not move;
- when the expression cannot be evaluated, the question keeps its value
  and a warning names it.

### `duration()` at the end of the interview

At the end of the form, before the instance is post-processed, every field
whose `calculate` expression calls `duration()` is recalculated, at each
of its instances, in document order; fields that depend on it are updated
as after any answer. A field computed by `once(duration())` therefore
keeps its value, while a field computed by `duration()` holds the whole
number of seconds between `Submission.start()` and `Submission.end()`.
`calculate-here` expressions are not re-evaluated at that point.

### Acceptance on the coverage form

With `samples/xforms/ctosim_coverage.xml` (converted with spec 02
Amendment 2) loaded with media directory `samples/coverage/` and
`SimulationConfig.defaults()`, for submissions 1 to 3:

- `duration` equals the whole seconds from `start()` to `end()`;
- in submissions where `time_main` is present, it is a whole number
  between 1 and `duration`;
- `pl_head` and `pl_size` hold the `head_name` and `hh_size` of the row of
  `samples/coverage/hh_preload.csv` whose `hhid` is the submission's
  `hhid`;
- `username` matches `enumerator0[1-5]`, `deviceid` is 15 digits, and
  `starttime` ends with `+00:00` or `Z`.

Clarification (Amendment 1): assumptions 14–20 of the questions file are
reviewed one by one and confirmed. In particular, the `calculate-here`
rule comes before every other question rule, including configured
overrides (17); the attribute is recognised by its namespace URI, not its
prefix (17); `duration()` is recognised as a call in the parsed
expression, not as text (19).

## Amendment 2: minimum times, speed violations, device ids, upload time

From the second real export (`samples/coverage2/`, filled with SurveyCTO
Collect). Everything not mentioned here is unchanged.

### API addition

```java
// added to Submission:
public java.time.LocalDateTime submitted();
```

### Upload time

`submitted()` is the time the server received the submission: `end()`
plus a whole number of minutes drawn uniformly between 1 and 240, from
`config.seed()` and the submission number alone. A submission built with
`Submission.of` (spec 08) has `submitted()` equal to `end()`.

### Device ids

The `deviceid` property of an enumerator (Amendment 1) is now a string
of **16 lowercase hexadecimal characters** (`0-9a-f`), like the Android
id SurveyCTO Collect reports, instead of 15 decimal digits. It still
depends only on `config.seed()` and the enumerator's number, and two
enumerators of the same configuration still have different ids.

### Minimum times

A question whose bind has the attribute `minimum-seconds` in the
namespace `urn:ctosim:xforms` (spec 02, Amendment 3) has a minimum time
`m`, its value read as a number (a value that cannot be read is ignored,
and the question then has no minimum time).

- When the clock advances after such a question (rule 7 of "Questions"),
  it advances by the drawn number of seconds or by `m` rounded up to a
  whole second, whichever is larger.
- **Speed violation.** When `m` > 0, each time the walker handles such a
  question under rule 5 or 6, a speed violation is recorded with
  probability `config.speedViolationRate()` (at most one per handling),
  drawn from `config.seed()` and the submission number. A violation does
  not change the answer or the clock.

### Speed-violation fields

At the end of the form, before the `duration()` recalculation of
Amendment 1, every relevant field whose bind has the attribute
`speed-violations` in the namespace `urn:ctosim:xforms` gets its value:

- `"count"`: the number of violations recorded in the submission, or no
  value when there were none;
- `"list"`: the violated questions, in the order the violations occurred,
  separated by commas (no spaces), or no value when there were none. A
  question is written as its path below the instance root, each step
  except the last followed by its position among same-name siblings in
  brackets: `main[1]/resp_name`, `main[1]/member[2]/member_name`.

Fields that depend on them are updated as after any answer.

Clarification (Amendment 2): assumptions 22–28 of the questions file are
reviewed one by one and confirmed. In particular, every outcome of rules
5 and 6 is one handling, so blank and failed questions can also record a
violation (23); a report field with no violations is cleared (24); paths
give every step but the last its position, including ordinary groups (25).

## Amendment 3: empty counted repeats and `search()` choices

From the export of the third coverage form (`samples/coverage3/`).
Everything not mentioned here is unchanged.

### Counted repeat with a count of 0

When the count of a counted repeat is 0 in a parent instance, that
repeat has **no instance** there: the submission's instance XML has no
element of that repeat in that parent, and none of its questions is met.
(Submission C of the export: `n_people` = 0, `person_count` = 0, no row
in the `person` long file.)

### Choices loaded with `search()`

A select question whose appearance contains a `search(...)` call
(SurveyCTO's "dynamically load choices from pre-loaded data") takes its
choices from a CSV file attached to the form, not from the choice list
alone. In the form's choice list, the **placeholder** is the first
choice whose value is not a number: its value is the name of the CSV
column holding the choice values. The form's other choices are
**static** choices (SurveyCTO requires their values to be numbers). A
question with no placeholder is treated as an ordinary select.

The call has 1, 4 or 6 arguments:
`search(source)`, `search(source, type, columns, text)`,
`search(source, type, columns, text, filterColumn, filterText)`. Each
argument is an XPath expression (a string literal or a field reference),
evaluated in the question's context and converted to a string.

- The file is `<source>.csv` in the form's media directory (spec 03,
  Amendment 3), with `.csv` not added when `source` already ends with
  it; it is read as `pulldata()` reads attached files.
- With one argument every data row is a match. Otherwise `columns` is one
  column name or several separated by commas, and a row matches when the
  value in at least one of those columns, compared with `text` as
  follows, passes: `contains` (holds `text`), `startswith`, `endswith`,
  `matches` (equals `text`). Comparisons are exact and case-sensitive.
- With six arguments, a matching row is kept only when its value in
  `filterColumn` equals `filterText` exactly.
- The **loaded choices** are the values, in the placeholder's column, of
  the kept rows, in file order, without repeats (the first occurrence
  stays) and without empty values. When the file has a column named
  `sortby`, the rows are first ordered by its numeric value (rows whose
  `sortby` is not a number come last, in file order).
- The choices given to the generator (`Question.choices`, spec 05) are
  the form's choices in order, with the placeholder replaced by the
  loaded choices; a choice filter does not apply. Answers are converted
  against these choices; the stored value is the chosen value
  (`V03`), even though the engine's own choice list does not contain
  it.

When the file is missing, has no column named after the placeholder or
after a column the call names, or the call cannot be read (another
number of arguments, or a `type` other than the four above), the loaded
choices are empty and the walk adds a warning naming the question (and
the file, when it is missing); the question then has only its static
choices.

Acceptance: walking `samples/xforms/ctosim_coverage3.xml`, loaded with
media directory `samples/coverage3`, stores in `/data/selects/village`
one of the `village_id` values of `samples/coverage3/villages.csv` whose
`region` equals the stored `/data/selects/region`, never `village_id`.

Clarification (Amendment 3): assumptions 29–36 of the questions file are
reviewed one by one and confirmed. In particular, the CSV file is read
exactly as `pulldata()` reads it, including first-use reading and
caching for the life of the `LoadedForm`, and a source ending with
`.csv` names that file (31); a header-only file, or a search with no
match, is not an error and gives no warning (33); a count of 0 concerns
repeats created from their template (34); only the offered choices and
the conversion of answers change, and a choice filter hides neither the
placeholder nor the static choices (36).

## Amendment 4: dates stored by calculations

Spec 03, Amendment 4 makes every `calculate`, including a
`calculate_here` (Amendment 1), whose result is a date or date-time
store the date only, `YYYY-MM-DD`, in the session's time zone. A field
calculated as `now()` therefore holds the walk's current date, without a
time or an offset; to record the time a point is reached, SurveyCTO's
documentation uses `once(format-date-time(now(), ...))`. Tests that read
a timestamp from such a field are superseded by that amendment; the
other timestamps of Amendment 1 (`start`, `end`, `datetime` and `time`
answers) are unchanged.

## Amendment 5: no answer violates its question's constraint

When a form is filled normally, an answer cannot violate its question's
constraint: SurveyCTO Collect checks the constraint when the enumerator
leaves the question, and checks every question again when the form is
finalised. Until now the walker checked an answer only when it gave it,
so a value could still violate its constraint at the end (a kept default,
or a constraint that refers to a question answered later). Everything
not mentioned here is unchanged.

### The guarantee

In the instance XML of every submission, every **question** that holds a
value satisfies its own constraint, evaluated on the final instance. A
question here is a field the walker meets as a question (rule 4 of
"Questions": not read-only, a control the generator has a kind for),
in every repeat instance where it is relevant. Fields without a control
(`calculate`), read-only fields, `calculate_here` fields and questions
without a constraint are not concerned.

### Kept values

Rule 2 of "Questions" keeps a value the question already has (a default,
or a value set by a calculation or an action) only when that value
satisfies the question's constraint. Otherwise the walker answers the
question as if it had no value (rules 4 to 7).

### Check at the end of the form

After the last question, before the speed-violation fields and the
`duration()` recalculation of Amendments 1 and 2, the walker goes over
the questions in form order and evaluates the constraint of each one
that holds a value:

- a question whose constraint holds is left as it is;
- a question whose constraint does not hold is answered again: the
  generator is asked for answers (fresh draws, `today` the clock's date)
  until the engine accepts one, up to 50 attempts. The clock does not
  move, no speed violation is recorded and `answered()` does not change;
- when no attempt is accepted, the question is cleared and a warning
  names it and says that its constraint does not hold at the end of the
  form (and, when it is required, a second warning says that it is
  required).

Answering or clearing a question can change other values, so the check
is repeated until a pass changes nothing; after 5 passes, every question
whose constraint still does not hold is cleared, with the same warnings,
until none remains.

Acceptance: for each form of `samples/xforms/` (the coverage-3 form with
media directory `samples/coverage3`), in submissions 1 to 20 walked with
the default configuration, every question that holds a value satisfies
its constraint on the final instance.

Clarification (Amendment 5): assumptions 37–44 of the questions file are
reviewed one by one and confirmed. In particular, "form order" is the
order of the form's body, and a repair or a clearing is visible to the
questions checked after it (37); the five passes include the first one
(38); constraints made invalid after the check by post-processing are
not concerned (39); a warning names the field and says that its
constraint does not hold at the end of the form (41).

## Amendment 6: search before leaving a question blank

A synthetic answer that breaks its constraint, or a blank left only
because the walker could not find a valid answer, defeats the purpose of
the simulator: a real enumerator always finds an accepted answer when
one exists. Hints (spec 09) cover the common constraint shapes, but a
constraint can be any expression. So, before leaving a question blank
because no answer was accepted, the walker searches.

When the 50 attempts and the candidates of spec 09 Amendment 2 have all
been rejected (rule 6 of "Questions", and the end-of-form check of
Amendment 5), the walker takes the levels of
`AnswerGenerator.searchValues(question, today)` (spec 05, Amendment 2)
in order. For a `TEXT` or `BARCODE` question, a first level comes before
them: the string literals written in the question's constraint, in order
of appearance, without duplicates (so `contains(., '@')` can be met by
`@`). For each level, it converts each value as answers are
converted and keeps those the question's constraint accepts, evaluated
without changing the instance; values that cannot be converted are
skipped. When a level has accepted values, the walker gives the engine
one of them, drawn uniformly from them with the answers' random
sequence, and stops. Only when no level has an accepted value is the
question left blank with the warning of rule 6 (or of Amendment 5).

The search does not move the clock and does not count as further
attempts. `answered()` counts the question as answered when the search
answers it under rule 6.

Acceptance: for every form of `samples/xforms/` (the coverage-3 form
with media directory `samples/coverage3`), submissions 1 to 50 walked
with the default configuration have no warning that a constraint could
not be satisfied or does not hold at the end of the form; and a form
whose questions have the constraints `. mod 7 = 3` (integer),
`int(. * 4) = . * 4 and . > 1000` (decimal), `contains(., '@')` (text),
`format-date-time(., '%d') = '13'` (date),
`format-date-time(., '%H') = '07'` (time),
`count-selected(.) = 3 and not(selected(., 'a'))` (select_multiple of
six choices) gets a valid answer to each of them in submissions 1 to 20.

## Amendment 7: rules, expressions and profiles

Uses the settings of spec 04, Amendment 3. Everything not mentioned here
is unchanged.

### Profiles

When the configuration has `profiles`, each submission draws one, in
proportion to the weights, from `config.seed()` and the submission
number alone (so it does not change the other draws of the submission).
Within that submission, `profile()` in a rule's condition or an `expr`
is the profile's name; without profiles it is `""`.

### The override of a question

When a question is reached (rule 4 of "Questions"), the walker computes
its **effective override** from `config.field(name)`:

1. the conditions of its `when` rules are evaluated in order, as XPath
   `boolean()`, in the session, with the question node as context and
   each `${x}` replaced by the path of field `x` (as the converter does,
   spec 02); the first rule whose condition is true applies, and its
   settings replace the override's settings of the same keys (`min` and
   `max` together; any other key of the override is kept). When no
   condition is true, the override's own settings apply;
2. when the resulting settings have an `expr`, it is evaluated the same
   way and its string value becomes a fixed `value` (an empty string
   leaves the question blank, like a `null` answer).

The effective override is what `AnswerGenerator.generate(question,
today, random, override)` receives (spec 05, Amendment 3), and what the
other rules of this spec read in place of `config.field(name)` (for
example the fixed value of the blank rule). A field named in the
configuration still counts as overridden for rule 2 (kept values),
whatever its rules give.

A condition or `expr` that cannot be evaluated (an unknown field, an
evaluation error) gives a warning that names the field and the
expression; such a condition counts as false, such an `expr` as absent.
A `${x}` naming no field of the form is reported by `configWarnings()`
as other unknown names are.

### Acceptance

With a configuration whose `profiles` are `{"a": 1, "b": 3}`, a text
question whose override is `{"expr": "profile()"}` holds `a` or `b` in
every submission, both occur among submissions 1 to 100 (about a quarter
`a`), and a second text question with rules `if: "profile() = 'a'"` →
`value: "x"` and otherwise `value: "y"` holds `x` exactly in the
submissions whose first question holds `a`. Walking the same submission
number twice gives the same profile.

Clarification (Amendments 6 and 7): assumptions 45–51 of the questions
file are reviewed one by one and confirmed. In particular, the search
also applies when the configuration fixes a value that breaks the
constraint (45); string literals are those of the parsed constraint
(46); a search outcome is only what the finite levels of spec 05
Amendment 2 contain (49). Codex stopped on its usage limit before
writing questions for Amendment 7; its tests were reviewed and kept.

## Amendment 8: unsatisfied constraints are recorded

A question left blank because no answer met its constraint usually
points to a problem in the form: a constraint that cannot hold given
the answers it refers to (for example `. >= ${age} and . <= 60` after
an age of 90 was accepted). Today the only trace is a warning among
many others. The walker now also records each such case in a
structured form, so that the run can report it clearly (spec 10,
Amendment 1). Everything not mentioned here is unchanged; in
particular the warnings of rule 6 and Amendment 5 stay as they are.

### API addition

```java
public record UnsatisfiedConstraint(
        int submission,                       // the submission number
        String field,                         // the question's name
        String path,                          // the question's path, with repeat indices, as in its warning
        String constraint,                    // the constraint, as described below
        boolean atEndOfForm,                  // true when cleared by the end-of-form check (Amendment 5)
        java.util.Map<String, String> references) { }

public final class Submission {
    public java.util.List<UnsatisfiedConstraint> unsatisfiedConstraints();
}
```

### What is recorded

`Submission.unsatisfiedConstraints()` holds one record each time the
walker leaves a question blank with the warning of rule 6 ("its
constraint could not be satisfied") or clears it with the warning of
Amendment 5 ("its constraint does not hold at the end of the form"),
in the order those warnings occur. It is unmodifiable and may be
empty. A submission built with `Submission.of` (spec 08) has none.
Questions left blank for any other reason (the blank rule, a value that
cannot be converted, an empty choice list) are not recorded.

- `constraint` is the question's constraint as written in the XForm,
  except that every absolute reference to a field of the primary
  instance is written `${name}`, `name` being that field's name, and the
  space that the XLSForm converter puts on each side of such a
  reference (when it is there) is removed. For a form converted from an XLSForm, this gives back the
  constraint as written in the XLSForm in usual cases: the XForm
  constraint `(.>=  /data/age ) and .<= 60` is given as
  `(.>= ${age}) and .<= 60`.
- `references` maps the name of each field of the primary instance that
  the constraint refers to, other than the question itself, to that
  field's value at the moment the question was left blank or cleared:
  the value's text as stored in the instance, the empty string when the
  field has no value, and the texts of all the nodes, separated by one
  space, when the reference designates several nodes. A reference inside
  the question's own repeat designates the node of the same repeat
  instance. Keys follow the order of their first appearance in the
  constraint; the map is unmodifiable and iterates in that order. It is
  empty when the constraint refers to no other field.

Clarification (Amendment 8): assumptions 52–57 of the questions file are
reviewed one by one and confirmed. In particular, a record's path is the
one its warning names, with repeat indices (52); the constraint is the
XForm text with only the stated substitutions, and a path inside a
string literal is not a reference (53, 54); relative references count
like absolute ones, while only absolute ones are rewritten `${name}`
(54); references are read when the question is left blank or cleared,
not on the final instance (55); records match the constraint warnings
one to one, and required-field warnings add none (57).

## Amendment 9: small counts for questions that set a repeat count

A question whose answer sets how many times a repeat is asked (the
number of plots, of household members) was drawn like any integer, from
0 to 100 by default; nested repeats then gave thousands of instances and
wide exports that statistical software cannot import. Real counts are
small. Everything not mentioned here is unchanged.

A **count question** is an `INTEGER` question that the `repeat_count` of
a repeat depends on: the count expression refers to it, or to a field
without a control (`calculate`) whose expression refers to it, directly
or through further such fields.

When the walker asks the generator for an answer to a count question
whose configuration override gives neither `min` nor `max`, it passes an
override that is the configured one (or none) with `min` set to
`config.repeatMin()` and `max` set to `config.repeatMax()` (the range of
`repeats`, spec 04). A configured `min` or `max` for that field, its
constraint, hints and the search of Amendment 6 apply as for any
question.

Clarification (Amendment 9): assumptions 58–64 of the questions file are
reviewed one by one and confirmed. In particular, dependence follows the
references of the count expression and of control-free fields, not the
expressions of a field with a control (58); only questions answered as
`INTEGER` (integer or long inputs and ranges) are count questions, an
integer select is not (59); the effective override after conditional
rules decides whether a range is configured (60); the added range keeps
every other setting of the override (61); it bounds the generated answer
only, not calculations, kept values or the search (62).

## Amendment 10: form errors do not stop the walk

A form can hold an expression that the engine cannot evaluate in some
situations, for example a constraint that compares an answer with a
field of a repeat from outside that repeat (`. != ${phone_in_repeat}`):
with two instances of the repeat, the reference designates two values
and the engine stops with "This field is repeated". An enumerator using
SurveyCTO Collect would be blocked at that question. Until now such an
error stopped the whole run. The walker now records it and goes on, so
that one run shows every problem of the form. Everything not mentioned
here is unchanged.

### API addition

```java
public record FormError(
        int submission,      // the submission number
        String field,        // the name of the field whose expression failed
        String path,         // that field's path, with repeat indices
        String message) { }  // the engine's message, line breaks replaced by spaces

public final class Submission {
    public java.util.List<FormError> formErrors();
}
```

### Behaviour

A **form error** is an error the engine raises while evaluating one of
the form's expressions (a calculation, relevance, constraint, required
or read-only condition, choice filter, repeat count or `setvalue`)
during a walk. Errors of the simulator itself (for example the limit of
"Limits") are not form errors and still stop the walk.

- When a form error occurs while the walker gives an answer, re-checks
  a constraint (Amendment 5) or moves to the next question, the walk does
  not stop: the question being handled is left without a value, one
  `FormError` is recorded, a warning names the field and quotes the
  engine's message, and the walk goes on from the next question.
- The field of the record is the one the engine names as the field whose
  expression failed, when its message names one; otherwise the question
  being handled.
- When the walk cannot get past a point (a form error occurs again at
  the same question after the walker moved on), the submission ends
  there: its remaining questions are left unanswered, the end of the
  interview (End of the interview, Amendments 1, 2 and 5) is done as
  usual, and a warning says that the submission was cut short.
- `Submission.formErrors()` lists the records in the order they occurred;
  it is unmodifiable and may be empty. A submission built with
  `Submission.of` (spec 08) has none.

Clarification (Amendment 10): assumptions 66–73 of the questions file are
reviewed one by one and confirmed. In particular, recovery covers giving
answers, re-checking constraints and moving forward, not loading the form
(66); the field is the one the engine names as failing, else the question
being handled, and the message is the engine's own, each line break
(CRLF counted as one) replaced by a space, nothing else changed (67);
answered counts, the clock and required-field warnings are not
prescribed for a form error (68); a point is a question with its repeat
indices, and records follow the order of occurrence (69); every
occurrence is recorded, including the one that cuts a submission short
(70); an engine error is not an unsatisfied constraint, and errors raised
by functions of the engine (an invalid regular expression) are form
errors too (71); records compare as values and do not change after later
walks (72); a failing repeat count is a calculated field referred to by
`jr:count` (73).

## Amendment 11: consent

When the configuration names the form's consent questions (spec 04,
Amendment 8), the walker draws, for each submission, whether the
respondent consents, instead of drawing each consent question on its
own: with several consent questions in a chain (the respondent's
questions answered, understanding, consent), independent draws would
give far fewer consents than the rate. Without the setting, nothing
changes. The simulator never guesses which questions hold consent.

For each walk, the respondent **consents** with probability
`config.consent().rate()`, drawn from `config.seed()` and the
submission number, apart from the answers' own draws.

- When the respondent consents, every consent question the walker
  answers gets the consenting value (`yes`).
- When the respondent refuses, every consent question gets the
  consenting value except the last field of the list, which gets the
  refusing value (`no`).

These answers replace the question's usual draw, its override and its
missing rate. A consent question that does not offer the value, or
whose engine refuses it, is answered as usual, with a warning naming
the field and the value. A field of the list that the form does not
hold gives a configuration warning naming it (in `configWarnings()`,
after the others).

Clarification (Amendment 11): assumptions 74–80 of the questions file
are reviewed one by one and confirmed, with a decision on the point left
open (74): a consent question the walker reaches is answered by this
rule even when it already holds a default or a value set by an action;
read-only questions and calculations are still not answered. Also
confirmed: the refusing field is the last entry of the list, also when it
is irrelevant or absent, and one decision covers every instance of a
walk (75); any kind of question can be a consent question, with exact
offered values (76); a refused consent value leaves the question to the
usual rules, with its usual diagnostics (77); the consent draw does not
depend on the answers' draws (78); one configuration warning per missing
field, after the others (79); the fallback warning names the field and
the value (80).

## Amendment 12: screen time and pauses

SurveyCTO's `duration()` is the time the form has been open on the
screen, across all the times it was opened, while `starttime` and
`endtime` are the first opening and the finalisation. A form left open
(spec 14, Amendment 3) makes them differ. Everything not mentioned here
is unchanged; without a pause, nothing changes.

- The walker keeps, besides the simulated clock, a **screen time**: the
  sum of the clock's advances after questions (rule 7 of "Questions",
  with the factors and minimum times of the amendments). A walk without a
  pause has a screen time equal to the time from `start()` to the
  clock's current time.
- A **pause**, which only the fieldwork plan asks for, moves the clock
  forward without adding to the screen time: the dates, times and `now()`
  values after it, `end()` and the upload time follow the clock.
- `duration()` returns the whole seconds of screen time, wherever it is
  evaluated (in a calculation recomputed at the end of the interview,
  spec 07 Amendment 1, or in a `calculate_here` field).

Clarification (Amendment 12): assumptions 81–86 of the questions file
are reviewed one by one and confirmed: a pause is observed through the
fieldwork plan's `leftOpen` (81); a direct `walk` never pauses, and
pauses without screen time, several pauses or other lengths are not
prescribed (82); `duration()` is the observable screen counter, and a
pause comes after the handling of its question and before the next one
(83); the advances of rule 7, as adjusted by the earlier amendments, are
the screen time, and nothing else adds to it (84); every evaluation of
`duration()` sees screen time, and dates and times follow the clock (85);
the upload delay is drawn as before and follows the end (86).

## Amendment 13: rankings

A **ranking** is a `select_multiple` question that uses SurveyCTO's plug-in
*Ranking choices*, as defined in spec 05, Amendment 5. Everything not
mentioned here is unchanged.

- **Order kept.** The instance holds a ranking's values in the order of the
  answer, so that `selected-at(${ranking}, 0)` is the value ranked first
  and `choice-label(${ranking}, selected-at(${ranking}, 0))` its label.
- **Offered choices.** A ranking ranks the choices offered when it is
  reached: those its choice filter keeps, or those loaded by `search()`
  (Amendment 3).
- **Constraints.** An answer that breaks the constraint is drawn again,
  then searched, as for any question (Amendment 6). The answer that ends in
  the instance is always a complete ranking, or blank: an incomplete one is
  never tried to satisfy a constraint, except a value that the
  configuration gives (a fixed `value`, a rule or an expression).
- **Injected problems** (spec 14). The faults `dontKnow`, `refuse` and
  `other` never change a ranking: the plug-in cannot leave a choice out.
- **Corrected answers** (spec 13, Amendment 8). For a ranking:
  - two answers are the same when they have the same values in the same
    order;
  - without a `value`, the new answer is another order of the offered
    choices, special values included; a ranking with fewer than two choices
    has no other answer;
  - a `value` is accepted only when it holds each offered choice exactly
    once; otherwise the first answer stays, with the warning of that
    amendment;
  - when another correction changes the choices that a ranking offers, so
    that its answer no longer holds exactly these choices, it is given
    again as in an ordinary interview.
- **Revisits** (spec 13, Amendment 7) repeat a ranking in the same order.

Clarification (Amendment 13): assumptions 87–88 of the questions file are
reviewed one by one: the faults leave a ranking alone because of its
appearance, whatever its answer, an incomplete value given by the
configuration included (87, confirmed); a correction that leaves the
offered choices as they were leaves the order as it was, even when the
weights would now differ (88, confirmed).

## Amendment 14: blocked questions are repaired

A form often holds checks that block the enumerator until an earlier answer
is changed: a question relevant only when a total and its parts differ,
with the constraint `1=0`. The walker leaves such a question blank and goes
on (Amendments 5, 6 and 8), in a state that cannot be reached on the device.
With `config.repairs()` (spec 04, Amendment 19), it goes back and changes an
answer, as an enumerator does. Without a rule for the question, everything
is unchanged.

### When

A question is **blocked** when the walker is about to leave it blank with
the warning of rule 6 ("its constraint could not be satisfied") or to clear
it with the warning of Amendment 5 ("its constraint does not hold at the end
of the form"). The rule that applies is the one that names the question,
otherwise the one with the blocker `*`. With a rule, the walker first tries
to repair; when it succeeds, there is no such warning and no record in
`unsatisfiedConstraints()`.

### Which answers can be changed

- With `fix`: the questions it names, in its order.
- Without `fix`: the questions that the blocked question's constraint and
  its relevance refer to, the relevance of the groups and repeats around it
  included. A field without a control (`calculate`) stands for the questions
  that its calculation refers to, directly or through other such fields.
  Questions referred to directly come first (the constraint's, then the
  relevance's, in order of appearance), then those reached through
  calculations.

A question of the blocked question's own repeat designates its instance
there; one in a repeat that is not around the blocked question designates
each of its instances, in form order, each taken alone.

Only a relevant question that the walker has already passed can be changed.
These never are: calculations, notes, read-only fields and media questions;
the survey id and the upper questions of its cascade; consent questions; the
availability and visit number questions; answers copied from another
interview (spec 13, Amendment 7; spec 14); and, during a reopening (spec 13,
Amendment 8), the question being corrected. Without `fix`, a question whose
effective override gives a fixed `value` or an `expr` is not changed either.

### The new answer

The walker takes the first of these questions for which it finds an answer
that **unblocks**: other than its present answer, not blank, not a special
value (`specialValues`, `dontKnowCodes`, `refuseCodes`), accepted by its own
constraint, and after which the blocked question is no longer relevant, or
accepts an answer. It looks for it first among answers drawn as usual for
the question, then among the values held by the fields that the blocked
question's constraint and relevance refer to (calculations included), then
among the values of the first level of `AnswerGenerator.searchValues`. An
answer of these last two sets that unblocks is thus always found when there
is one. When no question alone unblocks, the walker may change several
together; it is not required to find such a combination.

When it finds nothing, no answer is changed, and the question is left blank
or cleared as before, with its warnings and its record.

### Going through the form again

After the change, the walker goes through the form again up to the blocked
question (at the end of the form: the whole form), as after a correction
(spec 13, Amendment 8, "The rest of the form"): answers no longer relevant
drop out, questions that become relevant are answered, an answer no longer
offered or whose constraint no longer holds is given again, and every other
answer stays. The blocked question, when it is still relevant, is then
answered as usual, and the walk goes on. A question that becomes blocked on
the way is repaired in turn if a rule applies to it. A limit on the repairs
of one submission, of at least 10, keeps contradictory checks from being
repaired for ever; beyond it, blocked questions are left as before.

Every answer changed or given again takes the usual time of a question, on
the clock and on the screen. The walk of a submission remains a function of
the form, the configuration and its number.

### Records

```java
public record Repair(
        int submission,        // the submission number
        String blocker,        // the blocked question's name
        String blockerPath,    // its path, with repeat indices, as in a warning
        String field,          // the question changed
        String path,           // its path, with repeat indices
        String before,         // its answer before, as stored in the instance; "" when blank
        String after) { }      // its answer after

public final class Submission {
    public java.util.List<Repair> repairs();   // in the order they were made, unmodifiable
}
```

One record per answer changed to unblock a question; the answers given again
as a consequence have none. A submission without repair, or built with
`Submission.of`, has an empty list. A repair gives no warning. A record of
an injected problem (spec 14) whose `value` a repair has replaced is left
out of the answer key.

### Configuration warnings

`configWarnings()` holds, after the others and in the order of
`config.repairs()`, one warning that names the field for each `blocker`
other than `*` that names no question of the form, and for each name of a
`fix` that names no question that can be changed: no question of the form, a
read-only or media question, the survey id, a consent question, or the
availability or visit number question. Such a name is ignored; a rule whose
`fix` has no name left repairs nothing.

### Acceptance

A form has the integers `n_total`, `n_wage` and `n_own`, a calculation
`n_sum = ${n_wage} + ${n_own}`, a required text `check_total` with the
constraint `1=0` and the relevance `${n_total} != ${n_sum}`, and a last
question. With the rule `{"blocker": "check_total", "fix": ["n_total"]}`, as
with `{"blocker": "*"}`, every submission from 1 to 50 ends with `n_total`
equal to `n_sum`, no unsatisfied constraint, and `n_wage` and `n_own` as they
are without `repairs`.

Clarification (Amendment 14): questions 89–92 were reviewed one by one. Paths
are written as in a warning, with one-based indices (89). A blocked question
that is no longer relevant after the repair may take no time; the minimum
times of questions apply to every answer changed or given again (90). At least
ten repairs are tried even when the checks alternate; the exact limit is free
(91). Special values are excluded from every set of candidates, the values
held by other fields included: a total whose only possible value is a special
code cannot be repaired by changing that total alone, and the example assumes
that no sum is one of them (92).

## Amendment 15: which notes were shown

A note has no value, so nothing tells whether an alert was displayed. With
`config.exportNotes()` (spec 04, Amendment 20), each submission says it. The
answers, the clock, the warnings and everything else are the same with and
without this setting.

```java
public record NoteDisplay(
        String field,       // the note's name
        String path,        // its path, with repeat indices, as in a warning
        boolean shown,      // displayed at least once during the interview
        boolean atEnd) { }  // relevant in the form as sent

public final class Submission {
    public java.util.List<NoteDisplay> notes();   // unmodifiable, in form order
}
```

- The records concern the notes and the other read-only questions, those that
  rule 1 leaves unanswered. Fields without a control have none.
- `shown` is true when the walker came to the note while it was relevant,
  during the first filling of the form: the walk itself, and the times a repair
  goes through the form again (Amendment 14). What later answers change does
  not matter: a note shown, then made irrelevant by a later answer or by a
  repair, stays shown; a note that becomes relevant only after the walker has
  passed it is not shown.
- `atEnd` is true when the note is relevant at the last finalisation. For a
  form reopened for a correction (spec 13, Amendment 8), it is the state after
  the correction, while `shown` remains that of the interview before it.
- There is one record for each note, and for each instance of the repeats
  around it, that was shown or whose enclosing groups and repeats are all
  relevant at the last finalisation. A note that was never reached because a
  group or repeat around it is not relevant, or because the repeat has no
  instance, thus has no record; one that was not displayed because of its own
  relevance has a record with `shown` false.
- Within a repeat, form order goes instance by instance.
- Without the setting, or for a submission built with `Submission.of`,
  `notes()` is empty. An interview sent twice (spec 14) has the records of the
  original in both submissions.

Clarification (Amendment 15): questions 93–95 were reviewed one by one. Paths
are written as in a warning (93); a `calculate_here` field has no record, even
read-only (94); a condition on read-only is evaluated, and the case where it
changes during the interview is left open (95). Form order is the order of the
form's questions as displayed, not that of the data.

## Amendment 16: one answer per enumerator

With `config.enumeratorQuestion()` (spec 04, Amendment 22), the question of
that name holds who did the interview: its answer depends on the enumerator of
the submission only (Amendment 1, or the visit's in the fieldwork plan, spec
13), and is the same in all the enumerator's submissions. Without it nothing
changes.

- For a select question, the answer is one choice that is neither a special
  value nor a "don't know" or "refused" code of the configuration. Two
  enumerators have different choices as long as there are enough of them for
  `config.enumerators()`. For a question of another kind, it is the
  enumerator's number.
- This answer replaces the question's usual draw, its override and its missing
  rate. The faults and outliers of spec 14 do not change it, and at a revisit
  (spec 13, Amendment 7) it is the answer of the enumerator who does the
  revisit.
- When the form does not accept it, or offers no such choice, the question is
  answered as usual and the submission has a warning that names the field.
- `configWarnings()` also has one warning, naming it, when the form has no
  element of that name.

### The list the enumerator is chosen from

A list of enumerators is often filtered by an earlier answer, such as the team
leader (`choice_filter`: `leader = ${team}`). An enumerator stays in the same
team, so the rule of this amendment also covers those answers:

- each select question that the choices of the enumerator's question depend on,
  through its choice filter, directly or through the filter of another of these
  questions, has one answer for each enumerator, under the same conditions;
- enumerators are spread over the choices of these questions, and two
  enumerators have different answers to the enumerator's question as long as
  each list offers enough choices to give every one of them a place;
- a question of this kind that the survey id also depends on (its cascade in
  spec 13), or that asks for the consent or the availability, keeps its own
  rule; the enumerator's question then depends on the enumerator and on that
  answer.

Clarification (Amendment 16): questions 96–104 were reviewed one by one.
Confirmed: which choice stands for which enumerator is not fixed, only that it
is stable for the same list (96, 102); a code that is only in `otherCodes` may
be chosen, and no fault changes it (97); every instance of the question in a
repeat follows the rule, and its place among other special roles is not
prescribed beyond the part on lists (98); an answer that cannot be converted to
the question's type is not accepted by it (99); at a revisit the enumerator's
answer wins over the first visit's, fallback included (100); no record is made
of an answer that did not change, and an outlier goes to another question
(101); when a filter keeps its own rule, the answer is stable for each
enumerator and answer of that filter (103); the survey id keeps its own answer
when it filters the list (104).

## Amendment 17: answers that the form erases

When the engine reads the choices of a select question again and the answer held
is no longer among them, it removes that answer, or the choices of a
`select_multiple` that are no longer offered. Nobody is told: the enumerator
gave an answer and the data have a blank. The walker now records these answers,
and those that it kept only by luck. The answers themselves do not change, and
neither do the warnings.

### API addition

```java
public record LostAnswer(
        int submission,                    // the submission number
        String field,                      // the question's name
        String path,                       // its path, with repeat indices, as in a warning
        Cause cause,
        String answer,                     // the answer given, as stored in the instance
        List<String> lost,                 // the values of that answer that are not offered, in its order
        String choiceFilter,               // see below
        Map<String, String> references,    // see below
        Map<String, String> choice,        // see below
        List<String> readers) {            // see below
    public enum Cause { ERASED, ORDER, RETURN }
}

public final class Submission {
    public java.util.List<LostAnswer> lostAnswers();
}
```

### What is recorded

Only select questions with a choice filter and without `search()` are
concerned.

- `ERASED`: during the interview, the question lost all or part of an answer
  that had been accepted, without the walker changing or clearing it, whether
  while that answer was being recorded or because of a later one.
- `ORDER`: the answer was kept, but it would be lost if the choices were read
  before the other computed fields: some computed field reads the question's
  choices with `jr:choice-name`, and the answer is not among those offered when
  the question holds it and every computed field still has the value it had just
  before the answer. This does not depend on where these fields are in the form.
- `RETURN`: at the end of the interview, before any correction (spec 13,
  Amendment 8), a relevant question holds an answer that is not among the
  choices it then offers: it would be lost if the enumerator came back to the
  question. Answers that come from a default or a calculation count too. It is
  not looked for in a submission with a repaired block (Amendment 14), whose
  answers were changed on purpose.

A question instance has at most one record for each submission: the first
`ERASED` one; else the first `ORDER` one; else the `RETURN` one. An answer that
was changed or cleared afterwards by the walker keeps its record.

- `choiceFilter` is the filter as written in the XLSForm: the condition on the
  list's items. Fields are written `${name}`, whether the XForm has an absolute
  path or a relative one, with or without `current()/`, and the space that the
  converter puts on each side is removed.
- `references` has the fields that the filter refers to, as in Amendment 8 but
  with the question itself when the filter refers to it. The values are those
  with which the answer is not offered: for `ERASED` and `ORDER`, those from
  just before the answer that caused the loss, except the question's own, which
  is the answer held; for `RETURN`, those of the end of the interview.
- `choice` has, for the first value of `lost`, the columns of the choice list
  that the filter uses, with that choice's value in each, an empty string when
  the cell is blank. It is empty when the list has no such choice.
- `readers` has the names of the computed fields that read the question's
  choices with `jr:choice-name`, in the order of the form.

`lostAnswers()` follows the order of the questions in the form, repeat instances
in their order; it is unmodifiable and may be empty. `Submission.of` gives none.
When an interview is sent twice (spec 14), only the original has records, as for
form errors.

## Amendment 18: questions that offer no choice

A select question may offer no choice at all: a filter that no row meets, or a
`search()` that finds nothing. An enumerator is blocked when the question is
required. The walker leaves it blank, as before, and now records it.

### API addition

```java
public record EmptyChoiceList(
        int submission,
        String field,
        String path,                       // with repeat indices
        boolean required,                  // whether the question is required at that moment
        String choiceFilter,               // as in Amendment 17; empty without a filter
        String search,                     // the call to search() as written in the appearance; empty without one
        Map<String, String> references) {} // the fields that the filter and the search refer to, with their values

public final class Submission {
    public java.util.List<EmptyChoiceList> emptyChoiceLists();
}
```

There is one record each time the interview reaches a select question that is
not read-only and offers no choice, at most one for each question instance and
submission, in the order in which they are met. `references` follows Amendment 8
(the filter's fields first, then the search's), with their values when the
question is reached; fields are written `${name}` in `search` as in the filter.
The list is unmodifiable and may be empty; `Submission.of` gives none, and only
the original of an interview sent twice has records. The warnings do not change.

Clarification (Amendments 17 and 18): questions 105-114 were reviewed one by
one. Confirmed: a computed `jr:choice-name` reads the choices again, while a
change of the filter's fields alone can leave the answer in place (105); the
recorded values are those before the answer that caused the loss, also for the
field that was answered (106); a computed field counts once, for the question
named by its second argument (107); paths are written as in warnings (108,
113); a kept default does not prevent an empty list from being recorded (110);
the question itself is in the `references` of Amendment 17, not in those of
Amendment 18 (111); only the spaces that the converter adds are removed (112);
the first encounter gives the place and the values (114). Not confirmed: a
required question with an empty list has no "required" warning, as before
(109).

A default that the question no longer offers when the interview reaches it is
removed by the engine before the walker answers; no answer was accepted yet, so
there is no record. A filter that the engine cannot evaluate is a form error,
not an empty list.
The repeat group that `indexed-repeat()` names is not a field: `references` leaves
it out.

## Amendment 19: answers that are no longer offered, as on a real phone

A trial on a phone (`samples/essai_terrain/FINDINGS.md`) showed what SurveyCTO
Collect does with an answer that is not among the choices of its question. This
amendment follows it, and replaces what Amendment 17 and spec 13, Amendment 8
("The rest of the form") say otherwise. "Filtered" means: a select question with
a choice filter, without `search()`, whose filter does not use `random()`.
Rankings (Amendment 13) are not concerned and stay as they were.

### Calculations do not erase

An accepted answer is not removed because a computed field reads the choices of
its question with `jr:choice-name`. That field has the label of the choice held,
whether it is offered at that moment or not.

### Finalisation erases

When the form is finalised, the first time and again after corrections, each
relevant filtered question loses the values it holds that are not offered then;
the values of a `select_multiple` that are still offered stay. A question left
without an answer:

- stays blank when it is not required, without a warning;
- is answered again as in an ordinary interview when it is required and the
  enumerator can answer it. With `textAudits`, it is visited again.

This is repeated until every answer held is offered. A required question whose
new answers are erased each time is, after a few times, left blank with the usual
warning on required questions. The guarantee of Amendment 5 holds for the final
instance, and an answer key (spec 14) has no record of a value that was erased.

### `search()` keeps

An answer to a question with `search()` that a correction (spec 13, Amendment 8)
makes unavailable stays as it is, unless it is itself corrected or its constraint
no longer holds. During a repair (Amendment 14) it is given again, as before.

### Pre-filled answers

When the interview reaches a select question, filtered or with `search()`, that
holds values (from a default, a calculation or an action) which it does not
offer, nothing is selected for these values: they are removed. If values remain,
they are kept as before. If none remains, a question that is not required stays
blank, without a warning, and a required one is answered as in an ordinary
interview; an override of the configuration applies in both cases. A pre-filled
answer whose values are all offered is kept as before, also with `search()`.

### Records

```java
public record LostAnswer(
        /* the ten components of Amendment 17, then: */
        String search) {                   // the call to search(), as in Amendment 18; empty without one
    public enum Cause { ERASED, PREFILLED, ORDER, RETURN }
    // the constructor with the ten others remains and gives ""
}
```

- `ERASED`: a filtered question lost values at a finalisation. The values of
  `references` are those of that moment, with the question's own as it was held.
- `PREFILLED`: values were removed from a pre-filled answer, in the interview
  before any correction. `answer` is the pre-filled one; the values of
  `references` are those of the moment when the question is reached.
- `ORDER`: as in Amendment 17.
- `RETURN`: only for questions with `search()`. At the last finalisation, a
  relevant one holds an answer that it does not offer: the data are
  inconsistent, and the answer would be lost if the enumerator came back to the
  question.

A question instance has at most one record for each submission: the first of the
causes above, in this order, that it has, and the first record of that cause. A
submission with a repaired block has no `ERASED` or `RETURN` record. The records
of a submission that was reopened are those of the interview and those of the
second finalisation together. For a question with `search()`, `choiceFilter` is
empty, `references` has the fields that `search()` refers to, and `choice` and
`readers` are empty.

### Filters with `random()`

What a filter that uses `random()` offers cannot be known without another draw.
Its question is not checked: it loses nothing at finalisation and has no record.
`configWarnings()` has, after the others and in form order, one warning for each
such question without `search()`, that names it, names `random()` and says that
its answers are not checked.

Clarification (Amendment 19): a question that offers nothing when the enumerator is
sent back to it at finalisation has no record of Amendment 18: its `ERASED` record
already tells the loss.

## Amendment 20: nothing left to choose at finalisation

A trial on a phone (`samples/essai_terrain/FINDINGS_PROTECTIONS.md`): an
enumerator sent back at finalisation to a required question that offers nothing
cannot finalise the form. This amendment replaces the clarification of
Amendment 19 on this point.

`emptyChoiceLists()` (Amendment 18) also has a record when, at a finalisation, a
question that is required then is left blank because it offers no choice, after
it lost its answer:

- a filtered question whose answer was erased (Amendment 19);
- a question with `search()` whose answer no longer meets its constraint.

`required` is true and `references` has the values of that moment. These records
come after those of the interview, in form order; a question instance still has
at most one record for each submission, the first. What the data hold, the
warnings and `lostAnswers()` do not change. Attempts made during a repair
(Amendment 14) add no record.

Clarification (Amendment 20): questions 120-123 were reviewed one by one.
Confirmed: the constraint warning of Amendment 5 stays, with the one on required
questions when it is required (120); the record of the first finalisation stays
after a reopening (121); whether the list is empty is seen once the answer is gone
(123). Confirmed in part (122): a repair does not prevent a later record at
finalisation, and the answers that a repair **tries** add none. Once a repair is
made, the questions that the enumerator goes through again are reached as in
Amendment 18: one that offers nothing then has its record, because the enumerator is
blocked there.

## Amendment 21: notes that block the form

Many forms have a check written as a required note with a relevance: an enumerator
cannot answer a note, so they are blocked until an earlier answer is changed
(`samples/essai_terrain/FINDINGS_PROTECTIONS.md`). The walker went past them.

A **blocking note** is a read-only question that rule 1 leaves unanswered, that is
relevant and required at that moment and that holds no value. A `calculate_here`
field is never one.

### Answers kept by `search()`

At a finalisation (the first and the one after corrections), the enumerator is on
the blocking note and goes back to the questions at fault. For each blocking note, in
form order, the walker takes the questions with `search()` that the note refers to,
as Amendment 14 says without `fix` (its relevance and those of the groups and repeats
around it, through calculations too, with the same rule on repeat instances), that are
relevant and hold an answer that they do not offer (Amendment 19, `RETURN`). They lose
this answer and are answered again as in an ordinary interview: from what they offer
now, or blank when they may be. A question that is being corrected (spec 13, Amendment
8) and a field that Amendment 14 never changes stay as they are.

- This needs no rule in `config.repairs()`, and gives neither a warning nor a `Repair`.
- What Amendments 5 and 19 guarantee at finalisation holds for the final instance.
- A question answered again has no `RETURN` record. One that is required and offers
  nothing has a record of Amendment 20.
- With `textAudits`, the note is visited, then each question answered again.

### Repairs

A blocking note is also a blocked question of Amendment 14, when the walker reaches it
and at a finalisation, there after the step above. A rule applies to it as to any
other: the one with its name as `blocker`, otherwise `*`. It has no constraint, so the
answers that can be changed come from its relevance; the note is unblocked when it is
no longer relevant or no longer required. Each change has its `Repair`, with the note
as `blocker`. `configWarnings()` has no warning for a `blocker` that names a read-only
question whose `required` is not always false.

Without a rule, or when the repair fails, the walk goes on as before: the same data, no
warning, nothing in `unsatisfiedConstraints()`.

### Records

```java
public record BlockingNote(
        int submission,
        String field,                      // the note's name
        String path,                       // with repeat indices, as in a warning
        String relevance,                  // its own relevance as in the XLSForm (Amendment 17); empty without one
        Map<String, String> references) {} // the fields referred to, with their values

public final class Submission {
    public java.util.List<BlockingNote> blockingNotes();
}
```

There is one record for each blocking note at the last finalisation, in form order: a
phone would not finalise this form. `references` has the fields that its own relevance
refers to, in order of appearance, then those of the groups and repeats around it, from
the nearest to the outermost, with their values at that moment. The list is
unmodifiable and may be empty; `Submission.of` gives none, and only the original of an
interview sent twice has records.

Clarification (Amendment 21): questions 124-126 were reviewed one by one. At the first
finalisation the enumerator has reached the end of the form and is sent back to the
note: this is another visit, even when the note was the last screen. In a reopened form
they are still on the note that the correction made appear, so it is visited once (124).
The protection of Amendment 14 without `fix` includes fixed and expression overrides:
these answers stay and have their `RETURN` record (125). References follow Amendment 8:
first occurrence, a blank as empty text, nothing from inside a quoted text (126).

## Amendment 22: a note is repaired by the answers it is about

With the rule `*`, a note such as `${total} != ${a} + ${b}` inside a group shown when
`${consent} = 1` could be repaired by changing `consent`: the note disappears, and with
it the interview. An enumerator corrects what the note is about.

Without `fix`, when a blocking note (Amendment 21) has a relevance of its own, the
answers that can be changed to repair it come from this relevance only, through
calculations too. The relevances of the groups and repeats around it count only for a
note without a relevance of its own. When no change of these answers unblocks the note,
the repair fails as in Amendment 21, and the note has its record.

Nothing changes for a rule with `fix`, for the questions with `search()` answered again
at a finalisation, for the `references` of a `BlockingNote`, nor for the blocked
questions that are not notes.

Clarification (Amendment 22): questions 127 and 128 were reviewed one by one and
confirmed. A relevance `true()` is a relevance of its own that names nothing to correct,
so nothing is changed (127). An answer that the note's own relevance names can be
changed even when a group around uses it too: it is what the note is about (128).

## Amendment 23: the same for blocked questions that are not notes

A question blocked by its constraint (Amendment 14) could also be repaired by changing
the consent that opens the group around it, which empties the interview: for example a
question with the constraint `. != 0`, without a relevance, in a group shown when
`${consent} = 1`.

Without `fix`, the answers that can be changed to repair such a question come from its
constraint and from its own relevance, through calculations too. The relevances of the
groups and repeats around it count only when neither its constraint nor its own
relevance refers to anything, neither its own answer nor a field: for example `1=0`
without a relevance, in a group that is shown when a total is wrong. When no change of
these answers unblocks the question, the repair fails as in Amendment 14: the question
is left blank or cleared, with its warnings and its record.

This replaces "the relevance of the groups and repeats around it included" of Amendment
14. Nothing changes for a rule with `fix`, including the values tried for the questions
it names, nor for notes (Amendment 22).

Clarification (Amendment 23): questions 129-131 were reviewed one by one and confirmed.
Unlike a note's (127), a constant relevance such as `true()` does not say what a blocked
question is about, so the groups count when its constraint is constant too (129). A
reference counts as written, even when it leads to no answer that can be changed: the
question then stays blocked and in the report (130). An answer that the constraint names
can be changed even when a group uses it too (131).

## Amendment 24: notes that have a constraint

A read-only question shown with a calculated value can have a constraint, such as
`. >= 1 and . <= 50`, and block the form when this value is missing. When a blocking
note has a constraint that refers to its own answer or to a field, the constraint says
what the note is about as its own relevance does: without `fix`, the answers that can be
changed come from both, and the relevances of the groups and repeats around it do not
count, even when the note has no relevance of its own. The rest of Amendments 21 and 22
is unchanged.

Clarification (Amendment 24): questions 132-134 were reviewed one by one and confirmed.
A constant constraint such as `1 = 1` says nothing about the note, so Amendment 22
applies (132). The order is that of Amendment 14 (133). A reference counts even when it
leads to no answer that can be changed, as in Amendment 23, and `required` gives no
answer to change (134).

## Amendment 25: questions with a calculation that can be changed

In SurveyCTO, a question that has a `calculation` and is not read only is
pre-filled once. When the fields of the calculation change later, neither the
answer left as it was nor the one typed over it follows, even when the question
is displayed again (`samples/essai_fidelite/FINDINGS.md`). Such a question is one
that the enumerator can answer, not read only when it is reached, whose bind has
a `calculate`.

- Until the walker reaches it, its value is that of its calculation, as before.
- When the walker reaches it, the rules of "Questions" apply as before: a value
  is kept, unless the configuration has an override for it; without a value, it
  is answered as usual.
- From then on, its calculation changes it no more, whether it was kept,
  answered or left blank: neither in the rest of the interview, nor during
  repairs and corrections, nor at the end of the form, `duration()` included.
  The fields calculated from it use the value it holds.
- Its answer can still be changed by the rules for the answers of other
  questions: a correction, a repair, a constraint that no longer holds, a choice
  no longer offered.
- When it stops being relevant and becomes relevant again, it has the same
  answer.
- Each instance of a repeat is a question of its own.

Read-only questions with a calculation, `calculate` fields and `calculate_here`
fields follow their calculation as before. Sessions opened without the walker are
unchanged.

Clarification (Amendment 25): questions 135-137 were reviewed one by one. What
counts is whether the question is read only when it is reached (135, confirmed; not
observed on SurveyCTO). A question that becomes relevant again keeps its answer
without its override being applied again (136, confirmed; seen on a phone and on the
web for ordinary questions). A calculated answer that was kept can be corrected and
repaired like a typed one (137, confirmed).

## Amendment 26: what a phone does not ask, and does not let type

From a trial form filled in on a phone and on the web
(`samples/essai_fidelite/FINDINGS.md`).

### `background` on a date or a time

A question of type `date` or `time` whose appearance contains the word `background`
is never displayed by SurveyCTO, and stays blank.

- The walker does not ask it. It keeps the value that the form itself gives it (a
  default, a calculation), and is blank without one.
- It is as if the interview did not have this question: no visit in the text audit, no
  time spent, no warning, problem or block, even when it is required.
- What the configuration says of it (an override, a correction) has no effect and
  is not an error.

Other types, `geopoint` and `datetime` included, do not change.

### Integers of ten digits or more

The walker never answers an `INTEGER` question, of its own, with a number of more than
nine digits: neither when it draws, nor when it tries the values of a constraint,
repairs, corrects, or injects an outlier (spec 14). When only such numbers meet the
constraint, the question is one whose constraint cannot be satisfied. Values that the
configuration gives (`value`, an expression, a rule, a range entirely above) are
answered as before.

### `phone-call-log()`

In an interview, `phone-call-log()` is that of a phone on which nobody called. At the
end of the interview, a field that calls it has two lines, separated by one line feed:

    Form started||0
    Form exited||<s>

where `<s>` is `duration()` at that moment, as a whole number. A field calculated from
it is computed from this text. Its value during the interview is not prescribed.
`phone-call-duration()` stays 0.

Clarification (Amendment 26): questions 138-142 were reviewed one by one. The constraint
of a question that is never displayed is never checked (138, confirmed; not observed on
SurveyCTO), and its calculation is never stopped (139, confirmed). The `value` of a
correction is given by the configuration (140, confirmed). An outlier is looked for among
the numbers that can be typed, with the usual fallback when there is none (141,
confirmed). After a reopening, the log keeps its two lines with the total screen time (142,
confirmed as a simplification: SurveyCTO's documentation has other events, for a form left
and resumed, that are not simulated).

## Amendment 27: the version and the language

Both come from forms filled in on a phone.

### `version()`

`version()` gives the version of the form with which the submission is filled in: the text
that the exports have in `formdef_version` for that submission, also when the form is
updated during the fieldwork (spec 04). It is blank when the form has no version.

### The language of the interview

With `language` (spec 04, Amendment 23), every interview is held in that language:
`choice-label()` and `jr:choice-name()` give the labels of that language, in the fields
that use them and in whatever is calculated from these. A label that the form does not
translate is the one that the engine gives for that language, the default one when there is
none.

- The name is compared with the languages of the form without regard to case.
- When the form has no such language, the interviews are held in its default language and
  `configWarnings()` has one warning, that starts with `configuration: language`, and names
  the language asked for and those of the form.
- The answers do not change: the values drawn and stored are the same as in the default
  language, unless the form itself makes them depend on a label.
- Without `language`, nothing changes.

Clarification (Amendment 27): questions 143-146 were reviewed one by one and confirmed: a
form update also applies to `walk` called directly, from the start of the interview (143);
on a tablet that was not updated, `version()` and what depends on it follow the old version,
besides the attribute of the root (144); an absent translation gives the default label for
that choice only (145); for a form without named languages there is still one warning, with
the language asked for (146).

## Amendment 28: filters that change by themselves

Trials on a phone and on the web (`samples/essai_fidelite/FINDINGS.md`) showed that SurveyCTO
makes the list of a choice filter again each time that the question is displayed, and once more
when the form is finalised. An answer that the new list does not hold is lost. This amendment
replaces "Filters with `random()`" of Amendment 19.

A filter **changes by itself** when it calls `now()`, `today()`, `duration()`, `random()` or
`uuid()` directly. This amendment is about select questions with such a filter and without
`search()`; rankings stay as they were. For all other questions nothing changes.

### One list for each time the question is asked

Each time that the interview asks the question, the filter is evaluated again, with the clock
of that moment and, for `random()` and `uuid()`, new draws: the first time, when the enumerator
is sent back to it at finalisation, when a repair asks it again, and when it is corrected (spec
13, Amendment 8). The answer given is one of that list, and the question offers nothing when that
list is empty (Amendments 18 and 20).

A question that the enumerator only goes past, without being asked it again, keeps its answer
until the finalisation.

### Pre-filled answers

"Pre-filled answers" of Amendment 19 also applies to filters with `random()`: the values that the
list of that moment does not hold are removed.

### Finalisation

"Finalisation erases" of Amendment 19 also applies to filters with `random()`. At each attempt to
finalise the form, the list of the question is drawn once, and the values that it does not hold
are lost. There is one attempt, and another one each time that the enumerator has been sent back
to a required question; an answer that is not required can therefore be lost at a later attempt.
An answer held at the end was offered by the last list drawn at finalisation.

### Records and warnings

- `ERASED` and `PREFILLED` records are made for these questions as for the other filtered ones.
  A filter with `random()` has no `ORDER` record.
- The warning of `configWarnings()` on each question whose filter uses `random()` stays, at the
  same place and in the same order. It names the question and `random()`, and now says that its
  answers can be erased when the form is finalised, no longer that they are not checked.

### Text audits

With `choices` (spec 16), the lines of the question have the list from which the enumerator last
answered, or had to answer, whatever visits are made when going back. Such visits still change no
answer, and the submissions are still the same with and without `textAudits`.

Clarification (Amendment 28): questions 147-150 were reviewed one by one. Draws are independent
from one choice and one evaluation to the next (147, confirmed). A required question is asked
again each time that its answer is erased, up to a limit left open, and a list that is empty on
return ends its attempts (148, confirmed). When a finalised form is corrected, the time spent
reopening it and finding the question has already passed when the list is made (149, confirmed).
The wording of the warning is free as long as it names the question and `random()` and says that
answers can be erased at finalisation (150, confirmed). When the enumerator is sent back from the
end of the form to a question, it is another visit in the text audits, even on the last screen.

## Amendment 29: a repeat to which the enumerator adds nothing

From real submissions, on a phone and on the web: when the enumerator answers that there is
nothing to add to a repeat without a count, the submission has **no instance** of this repeat.
Until now a first instance was there from the start, and its questions were asked, even with a
target of 0 ("Repeats" above).

This amendment is about the repeats that the enumerator controls and that have a template
(`jr:template`) in the form, as in all the forms that the converter writes. Without a template,
nothing changes.

- Such a repeat has no instance in a given parent before the enumerator adds one: the engine
  offers the first instance like the following ones, and the walker adds it when the target is at
  least 1.
- With a target of 0, the submission's XML has no element of that repeat in that parent, none of
  its questions is met, and no time passes on them. What the form computes sees no instance: a
  `count()` of it is 0.
- With a target of at least 1, the submission has the target number of instances, as before.
- This applies in each parent separately, for repeats inside repeats too.

The instance that the form's XML holds besides the template is not data: it goes even when it
has default values. The instances that the walker adds have the defaults of the template.

Clarification (Amendment 29): questions 151 and 152 were reviewed one by one. What counts is a
`jr:template` written in the form's XML, not a template that the engine makes by itself (151,
confirmed). Each parent instance has its own draw, independent of the others, as in "Repeats"
(152, confirmed).
