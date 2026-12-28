# Spec 15 — Back-checks

## Purpose

In a back-check, another person visits again some of the households
interviewed and asks a few of the same questions, with a form of its own.
Comparing the two sets of answers (IPA's `ipabcstats`) shows which
enumerators and which questions are unreliable. This module simulates the
back-check of a simulated survey: which interviews are checked, by whom and
when, and what the back-check form answers, close to the interview's answers
but not identical, with a list of every difference.

Settings come from `config.backCheck()` (spec 04, Amendment 21); when it is
empty, `BackCheckPlan.defaults()` applies. The command line (spec 10,
Amendment 8) and the Stata command (spec 11, Amendment 26) use this module.

Language: Java. Package `ctosim`.

## Public API

```java
public final class BackCheck {
    public BackCheck(LoadedForm main, LoadedForm backCheck, SimulationConfig config);
    public java.util.List<String> configWarnings();
    public java.util.List<SharedQuestion> sharedQuestions();
    public Result run(java.util.List<Submission> interviews, java.util.List<Visit> visits,
                      java.util.List<InjectedProblem> problems);

    public record SharedQuestion(String question, String mainQuestion, int type, boolean classified, boolean exact) { }

    public record Result(java.util.List<Submission> submissions,   // the back-checks, numbered from 1
                         java.util.List<Visit> visits,             // one for each back-check
                         java.util.List<Integer> interviews,       // the number of the interview each one checks
                         java.util.List<Difference> differences,
                         java.util.List<String> warnings) { }

    public record Difference(int backCheck, String key, String interviewKey, String id, String enumerator,
                             String backchecker, String variable, String mainVariable, int type,
                             String value, String backCheckValue, String reason) { }

    public static String csv(java.util.List<Difference> differences);
}
```

`main` and `backCheck` are the two forms, `interviews`, `visits` and
`problems` what `Fieldwork.walkAll()`, `visits()` and `problems()` gave for
`main` and the same `config` (without problems, an empty list). Null
arguments throw `NullPointerException`; `interviews` and `visits` of
different sizes throw `IllegalArgumentException`. Lists returned are
unmodifiable. `run` can be called again and gives equal results for equal
arguments; all draws come from `config.seed()`.

Below, `plan` is the `BackCheckPlan`, and "interview" means a submission of
the main form.

## Which interviews are checked

An interview is **eligible** when:

- its visit found the household (`Visit.found()`);
- its respondent consents (spec 07, Amendment 11). A refusal made up by a
  faulty enumerator (`fakeRefusal`, spec 14, Amendment 2) stays eligible: the
  back-check finds out;
- when `config.id()` names a question: its survey id is not blank, and no
  interview with a lower number has the same id.

For each enumerator (`Visit.enumerator()`) with `m` eligible interviews,
`m` above 0, the number checked is `plan.share()` times `m`, rounded half up,
and at least 1. They are drawn uniformly among its eligible interviews.
The back-checks are numbered from 1 in the order of the interviews' numbers.

## Who and when

- Back-check `j` is made by back-checker `((j − 1) mod B) + 1`, where `B` is
  `plan.backcheckers()`; this is the `enumerator()` of its visit. Its username
  is `backchecker` followed by that number, written with as many digits as `B`
  and at least two (`backchecker01`). Each back-checker has its own device id,
  written as an enumerator's (spec 07, Amendment 2).
- Its **due day** is the calendar day on which the interview ended plus a
  whole number of days drawn uniformly from `plan.minDays()` to
  `plan.maxDays()`.
- It starts on its due day, or later when its back-checker has too much to do.
  It never starts before the due day. Starts are within working hours (spec
  13, "When"), and two back-checks of a same back-checker never overlap: at
  least ten minutes separate them.
- The visit's place is the interview's (`latitude()`, `longitude()`), its
  `id()` the interview's survey id (null when there is none), its `attempt()`
  1 and its `found()` true.

## Shared questions

A question of the back-check form is **shared** when the main form has the
question it corresponds to: the one `plan.match()` gives for its name, or
else the one of the same name. When several questions of the main form have
that name, it is the one at the same path (without the root and repeat
indices), or else the first in form order. The two must be of the same kind
(spec 05), and of one of the kinds text, integer, decimal, select one, select
multiple, date, time and date-time. Read-only questions and questions
computed when they are reached are not shared.

Not shared either: the questions named by `plan.own()` and the question named
by `plan.backchecker()`.

`sharedQuestions()` lists them in the back-check form's order, by name:

- `type` is 1, 2 or 3 for a question named in `plan.type1()`, `plan.type2()`
  or `plan.type3()` (names of the back-check form), and `classified` is then
  true; any other shared question has type 3 and `classified` false;
- `exact` is true for the question that corresponds to the survey id
  (`config.id()`), for those named in `plan.same()`, and for a select whose
  choices, in the back-check form, are loaded by `search()` (places and
  households): their answers are taken from the interview without difference.

### Cells

A shared question inside repeats has one answer for each instance. Its
instance corresponds to the main question's instance with the same positions,
from the outermost repeat: when the main question is in more repeats, the
missing positions are 1; when it is in fewer, the extra positions are ignored.
A **cell** is an instance of a shared question with the corresponding
instance of the main form.

## Answers of a back-check

The back-check form is filled as spec 07 describes, with the settings of
`config` (its overrides apply to the questions of the back-check form that
have these names), except:

- **No injected problem and no correction** (spec 13, Amendment 8) applies.
- **Consent and availability.** The consent questions of the back-check form
  are answered with consent; the availability question (spec 13, Amendment 5)
  as for a household found at its first visit.
- **The back-checker's question**, `plan.backchecker()`, has one value for
  each back-checker, the same in all its back-checks: for a select, a choice
  without special value, different from one back-checker to another as long
  as there are enough choices; for a question of another kind, the
  back-checker's number.
- **Repeats** whose number of instances the enumerator decides have as many
  instances as the main form's repeat of the same name, at the same positions,
  when it has one.
- **Shared questions**, when the interview's cell has an answer:
  1. For an exact question, that answer.
  2. When the answer was written by a problem, another answer: a record of
     `problems` for that interview with `problem` equal to `outlier`,
     `skipModules`, `dontKnow`, `refuse` or `other`, whose `field` is the main
     question's name and whose `value` is the cell's answer.
  3. Otherwise, with the probability `plan.rate(type)`, another answer; else,
     the interview's answer.
- Any other question, and a shared question that was not answered in the
  interview, is answered as usual.

**Another answer** is one that differs from the interview's, that the
back-check form accepts, and that is no special value, "don't know" or
"refused" code of the configuration. For an integer or a decimal whose
interview's answer is none of these codes either, and in rule 3 only, it is
close to the interview's: at most 25 % away from it, or at most 1 away when
that is more, and not negative when the interview's is not, whenever the form
accepts such a value. When no other answer is found, the interview's is given.

When the back-check form does not accept the interview's answer, the question
is answered as usual.

## Differences

`differences()` lists every cell whose two answers differ in the finished
forms, exact questions included, for the questions relevant in at least one of
the two. Numbers are compared as numbers, the choices of a select multiple as a
set, other answers as text; an answer that is absent, because the question was
left blank or was not relevant, is `""`. They are ordered by back-check, then
in the back-check form's order of questions, then by instance.

| Component | Content |
|---|---|
| `backCheck` | number of the back-check |
| `key`, `interviewKey` | the `instanceID` of the back-check and of the interview |
| `id` | the interview's survey id, `""` without one |
| `enumerator` | username of the interview's enumerator (spec 07, Amendment 1) |
| `backchecker` | username of the back-checker |
| `variable` | the question's column in the wide export of the back-check: its name, followed by `_` and the position of each instance around it |
| `mainVariable` | likewise, in the wide export of the main form |
| `type` | 1, 2 or 3 |
| `value`, `backCheckValue` | the two answers, as the instances hold them |
| `reason` | see below |

`reason` is the first that applies:

1. `blank`: one of the two answers is absent;
2. the name of the problem (`outlier`, `skipModules`, ...) that wrote the
   interview's answer;
3. `rate`: the difference was drawn with the question's rate;
4. `unplanned`: anything else, for example an answer the back-check form refused.

`csv(differences)` gives them as CSV text with the rules of spec 08 ("CSV
text"): the header
`KEY,main_KEY,id,enumerator,backchecker,variable,main_variable,type,value,backcheck_value,reason`,
then one row for each, in order. An empty list gives the header alone.

## Warnings

`configWarnings()` has one warning for each name of the `backcheck` settings
that cannot be used, naming it and its key:

- a name of `type1`, `type2`, `type3`, `same`, `own` or `backchecker`, or a
  key of `match`, that is no question of the back-check form;
- a value of `match` that is no question of the main form;
- a name of `type1`, `type2`, `type3` or `same`, or a key of `match`, that is
  a question of the back-check form but is not shared.

Then, when `config.id()` names a question of the main form and no shared
question corresponds to it, one warning that names the survey id. The
overrides of `config` give no warning here.

`Result.warnings()` has the warnings of the back-checks' walks, in order, then
one warning when a back-check started more than `plan.maxDays()` days after
its interview's day, giving the number of such back-checks.

## Clarifications

Questions 1–7 were reviewed one by one and confirmed:

- the survey id is the answer of the finished interview, whatever the visit
  says; without an answer it is blank (1);
- a visit that did not find the household counts among the "interviews with a
  lower number": a household found at a later visit only is not checked, as
  the comparison keeps the first interview of each id (2);
- the rules on consent and availability (the question on the visit's number
  included) win over the rules on shared questions (3);
- each setting with an unusable name gives its own warning; a `match` whose
  main question does not exist gives one for the value and one for the key (4);
- another answer is found when the question's ordinary generation can give it,
  or when it is one of the choices; the search is not exhaustive beyond (5);
- equal results have equal public values (6);
- `run` relies only on its arguments, not on where they come from (7).

A ranking question (spec 05) is compared in order: the same choices ranked
differently are different answers. "As a set" is for the other questions
where several choices can be ticked.

Question 8: a question is compared in order when it is a ranking in the
back-check form, whatever it is in the main form.
