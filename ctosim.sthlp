{smcl}
{* *! version 0.1.0}{...}
{title:Title}

{phang}
{bf:ctosim} {hline 2} Simulate submissions of a SurveyCTO form and load them


{title:Syntax}

{p 8 15 2}
{cmd:ctosim} {cmd:using} {it:form}
[{cmd:,} {it:options}]

{pstd}
{it:form} is a SurveyCTO form definition: an XLSForm ({cmd:.xlsx}), or an
XForm already converted ({cmd:.xml}) with its {cmd:.fields.json} file beside it.

{synoptset 22 tabbed}{...}
{synopthdr}
{synoptline}
{synopt:{opt n(#)}}number of submissions, 1 to 1,000,000; default: the configuration's (100){p_end}
{synopt:{opt seed(#)}}seed; default: the configuration's (1){p_end}
{synopt:{opt config(filename)}}simulation configuration (JSON){p_end}
{synopt:{opt saving(dirname)}}output directory; default {cmd:ctosim-out/}{it:form name}{p_end}
{synopt:{opt media(dirname)}}attached files read by {cmd:pulldata()}; default: the form's directory{p_end}
{synopt:{opt server(name)}}server name in attachment URLs; default {cmd:example}{p_end}
{synopt:{opt dofile(filename)}}load the data with this SurveyCTO import do-file{p_end}
{synopt:{opt replace}}allow writing into an output directory that already holds a run{p_end}
{synopt:{opt clear}}allow replacing the data in memory{p_end}
{synopt:{opt fakepreload}}invent the preloaded files the form reads but {opt media()} lacks; see {help ctosim##fakepreload:Fictitious preload}{p_end}
{synopt:{opt id(name)}}the question holding the survey id (household, respondent): each submission gets its own value; see {help ctosim##fieldwork:Fieldwork plan}{p_end}
{synopt:{opt language(name)}}language in which the interviews are held, as in the columns {cmd:label:}{it:name} of the form; default: the form's default language{p_end}
{synopt:{opt problems}}inject fieldwork problems on purpose and list them in an answer key; see {help ctosim##problems:Injected problems}{p_end}
{synopt:{opt exportnotes}}add variables that tell which notes were displayed; see {help ctosim##notes:Display of the notes}{p_end}
{synopt:{opt backcheck(filename)}}also simulate the back-check of the survey with this second form; see {help ctosim##backcheck:Back-checks}{p_end}
{synopt:{opt textaudits}}
write the text audit files (CSV) of the submissions; see {help ctosim##textaudits:Text audits}{p_end}
{synoptline}


{title:Description}

{pstd}
{cmd:ctosim} generates synthetic submissions for a SurveyCTO form. The
submissions follow the form's own logic (relevance, constraints, required
fields, calculations, repeat groups, choice filters) and are written in
SurveyCTO's export layout, so that cleaning and analysis code can be written
and tested before fieldwork. The same form, options and configuration always
give the same data.

{pstd}
The output directory receives the wide CSV export, the long CSV exports (one
file per repeat group), the converted form, and {cmd:run-report.txt}, which
lists every warning of the run. {cmd:ctosim} then loads the data in one of two
ways:

{phang2}
{it:Plain import} (default): the wide CSV is imported with
{cmd:import delimited}, {cmd:varnames(1)}, UTF-8 and strict quotes.
Dates are text and no labels are applied.

{phang2}
{it:SurveyCTO import do-file} ({opt dofile()}): the do-file that SurveyCTO
generates for the form ({it:Export} {hline 1} Stata template) is run in the
output directory, where it finds the CSV under the name it expects. The
simulated data then arrive exactly as the real data will, with converted
dates, labels and text fields.

{marker dates}{...}
{phang2}
{it:Order of the dates.} Most do-files made by SurveyCTO read dates with the day
first ({cmd:DMY}, as in {cmd:clock(..., "DMYhms")}), while its CSV exports, and
those of {cmd:ctosim}, write the month first ({cmd:MDY}: Dec 29, 2026). Stata then
gives missing values without an error, and every date is lost. With
{opt dofile()}, {cmd:ctosim} reads the dates that the template converts in both
orders: the do-file's own order first, then month first for a text that it
cannot read. An empty text, or one that neither order can read, stays missing.
Only the template's conversions are concerned: the {cmd:clock()} and
{cmd:date()} statements that you added and the section on corrections work as
usual. The do-file itself is never changed.

{phang2}
{cmd:ctosim} displays a message when the do-file's order is not {cmd:MDY},
because a real export written with the month first would lose its dates with this
do-file. If your real CSV file writes the month first, replace {cmd:DMY} with
{cmd:MDY} in the do-file ({cmd:DMYhms} with {cmd:MDYhms}, {cmd:DMYhm} with
{cmd:MDYhm}).


{title:Installation}

{pstd}
Install or reinstall with{p_end}
{phang2}{cmd:. net install ctosim, from("https://raw.githubusercontent.com/Manil-Zenaki/ctosim/stata-package/") replace}{p_end}
{pstd}
and update with {cmd:ado update ctosim, update}.


{title:Requirements}

{phang}
{bf:Java 17 or newer}. Stata 18 and later include one. With Stata 16 or 17,
install a free Java 17 (for example Eclipse Temurin, {browse "https://adoptium.net"}),
or set the environment variable {cmd:CTOSIM_JAVA} to its {cmd:java} executable.
{cmd:ctosim} uses, in order: {cmd:CTOSIM_JAVA}; Stata's own Java
({cmd:java query}); {cmd:JAVA_HOME}; {cmd:java} on the system path.

{phang}
{bf:Python 3.10 or newer}, only to convert an XLSForm: the Python set in Stata
({cmd:python query}; see {cmd:python search} and {cmd:python set exec}), or
the one named by {cmd:CTOSIM_PYTHON}. Nothing needs to be installed in it.

{pstd}
The environment variables {cmd:CTOSIM_JAR} and {cmd:CTOSIM_CONVERTER} can point
to another simulator ({cmd:ctosim.jar}) or converter ({cmd:ctosim_converter.jar}).


{title:Configuration}

{pstd}
The optional configuration is a JSON file passed with {opt config()}; every
key is optional. Generated answers always satisfy their question's
constraint when the constraint can be satisfied: ranges with "don't know"
codes, {cmd:if()}, {cmd:not()}, {cmd:selected()} and {cmd:count-selected()}
rules, lengths, {cmd:regex()} and any other expression (the simulator
searches for a value the constraint accepts). Text questions named like
{cmd:resp_name}, {cmd:phone_number}, {cmd:email} or {cmd:other_specify} get
plausible names, phone numbers, e-mail addresses and comments without any
setting.

{pstd}{bf:Top-level keys}{p_end}
{synoptset 22}{...}
{synopt:{cmd:seed}}seed of all randomness (default 1){p_end}
{synopt:{cmd:submissions}}number of submissions (default 100){p_end}
{synopt:{cmd:start}, {cmd:fieldworkDays}}start of fieldwork, which also sets when work starts each day, and its expected length (default 2026-01-05T08:00, 30 days){p_end}
{synopt:{cmd:timeZone}}time zone of stored date-times (default UTC){p_end}
{synopt:{cmd:enumerators}}number of simulated enumerators (default 5){p_end}
{synopt:{cmd:interviewsPerDay}}most interviews an enumerator does in a day (default 4); see {help ctosim##fieldwork:Fieldwork plan}{p_end}
{synopt:{cmd:id}}the question holding the survey id, as option {opt id()}{p_end}
{synopt:{cmd:problems}}rates of injected problems, as option {opt problems}; see {help ctosim##problems:Injected problems}{p_end}
{synopt:{cmd:missingRate}}probability that an optional question is left blank (default 0.05){p_end}
{synopt:{cmd:specialRate}, {cmd:specialValues}}probability of a "don't know / refused" code, and which values are such codes{p_end}
{synopt:{cmd:dontKnowCodes}}the values your team uses for "don't know", used by the fault {bf:dontKnow}; see {help ctosim##problems:Injected problems}{p_end}
{synopt:{cmd:refuseCodes}}the values your team uses for "refused to answer", used by the fault {bf:refuse}{p_end}
{synopt:{cmd:otherCodes}}the values your team uses for "Other", used by the fault {bf:other}{p_end}
{synopt:{cmd:otherRate}}how often honest enumerators choose "Other" when a question offers it (default 0.03){p_end}
{synopt:{cmd:formUpdate}}a new version of the form deployed during fieldwork: its {cmd:date}, and the {cmd:previousVersion} used before it{p_end}
{synopt:{cmd:visits}}visit outcomes and revisits: the availability question and how often households are found late or never; see {help ctosim##visits:Visit outcomes and revisits}{p_end}
{synopt:{cmd:corrections}}answers corrected after the interview: the questions whose answer is changed when the form is reopened; see {help ctosim##corrections:Answers corrected after the interview}{p_end}
{synopt:{cmd:repairs}}repaired blocks: the answers changed when a question blocks the interview; see {help ctosim##repairs:Repaired blocks}{p_end}
{synopt:{cmd:exportNotes}}{cmd:true} to export which notes were displayed, as option {opt exportnotes}; see {help ctosim##notes:Display of the notes}{p_end}
{synopt:{cmd:language}}language of the interviews, as option {opt language()}: it changes the labels given by {cmd:choice-label()} and {cmd:jr:choice-name()}, not the answers{p_end}
{synopt:{cmd:speedViolationRate}}probability of a speed violation on a field with a minimum time (default 0.1){p_end}
{synopt:{cmd:repeats}}number of instances of repeats without a count (default 1 to 3); with a minimum of 0, some stay empty{p_end}
{synopt:{cmd:integerRange}, {cmd:decimalRange}}default bounds of numbers (0-100, 0-1000){p_end}
{synopt:{cmd:profiles}}household profiles; one is drawn per submission, in proportion to its weight{p_end}
{synopt:{cmd:area}}rectangle where GPS points are drawn ({cmd:minLatitude}, {cmd:maxLatitude}, {cmd:minLongitude}, {cmd:maxLongitude}){p_end}
{synopt:{cmd:textPools}}lists replacing the built-in {cmd:firstName}, {cmd:lastName}, {cmd:comment} texts, or adding {cmd:place} names{p_end}
{synopt:{cmd:fields}}settings for individual fields, by field name (below){p_end}

{pstd}{bf:Field settings} (under {cmd:fields}){p_end}
{synopt:{cmd:value}}always this answer{p_end}
{synopt:{cmd:min}, {cmd:max}}bounds of a number or a date{p_end}
{synopt:{cmd:weights}}relative weights of the choices of a select question; for a ranking, see {help ctosim##rankings:Rankings}{p_end}
{synopt:{cmd:texts}}answers to draw from for a text question{p_end}
{synopt:{cmd:missingRate}}this field's own rate of blank answers{p_end}
{synopt:{cmd:distribution}}{cmd:normal} or {cmd:lognormal}, with the {cmd:mean} and {cmd:sd} of the variable{p_end}
{synopt:{cmd:expr}}the answer is the value of an expression, written as in the form ({cmd:${c -(}field{c )-}}, {cmd:pulldata()}, {cmd:profile()}){p_end}
{synopt:{cmd:area}}this field's own area{p_end}
{synopt:{cmd:when}}rules tried in order: the first whose {cmd:if} expression is true replaces the settings it names{p_end}

{pstd}
Expressions ({cmd:if}, {cmd:expr}) are evaluated when the question is reached,
so they can use any earlier answer; {cmd:profile()} is the submission's
profile. Full rules: the project's developer guide and its specifications.


{title:Examples}

{pstd}{bf:Basic examples}{p_end}

{pstd}Simulate 300 submissions of a form and import them as plain data:{p_end}
{phang2}{cmd:. ctosim using "household.xlsx", n(300) seed(42) clear}{p_end}

{pstd}Load them with the import do-file SurveyCTO generates for the form, so
that they arrive exactly as the real data will (dates, labels):{p_end}
{phang2}{cmd:. ctosim using "household.xlsx", n(300) seed(42) dofile("import_household.do") replace clear}{p_end}

{pstd}Choose where the CSV exports and the run report are written:{p_end}
{phang2}{cmd:. ctosim using "household.xlsx", n(100) saving("simulated/round1") replace clear}{p_end}

{pstd}A form whose {it:pulldata()} or {it:search()} reads attached CSV files kept in another folder:{p_end}
{phang2}{cmd:. ctosim using "household.xlsx", n(100) media("attachments") clear}{p_end}

{pstd}Read the stored results and look at the warnings of the run:{p_end}
{phang2}{cmd:. ctosim using "household.xlsx", n(100) clear}{p_end}
{phang2}{cmd:. return list}{p_end}
{phang2}{cmd:. display r(N) " submissions, " r(warnings) " warnings, " r(unsatisfied) " unsatisfied constraints"}{p_end}
{phang2}{cmd:. type "`r(report)'"}{p_end}

{pstd}{bf:Advanced examples}{p_end}

{pstd}Fix the consent, restrict the age, weight the regions and make the
phone number often missing, with a configuration file {it:sim.json}:{p_end}

{asis}
        {
          "seed": 7,
          "fields": {
            "consent": {"value": "1"},
            "age": {"min": 15, "max": 64},
            "region": {"weights": {"1": 5, "2": 3, "3": 2}},
            "phone": {"missingRate": 0.5}
          }
        }
{smcl}
{phang2}{cmd:. ctosim using "household.xlsx", n(500) config("sim.json") clear}{p_end}

{pstd}Realistic data: rural and urban households, ages from a normal
distribution, incomes from a lognormal distribution that depends on the
profile, schooling that depends on the age and the profile, the number of
other members computed from the household size, GPS points in the survey
area and local place names, with {it:realistic.json}:{p_end}

{asis}
        {
          "profiles": {"rural": 3, "urban": 1},
          "area": {"minLatitude": 8.9, "maxLatitude": 9.1,
                   "minLongitude": 38.6, "maxLongitude": 38.9},
          "textPools": {"place": ["Adama", "Bishoftu", "Mojo"]},
          "fields": {
            "age": {"distribution": {"normal": {"mean": 32, "sd": 12}}, "min": 0, "max": 99},
            "income": {"distribution": {"lognormal": {"mean": 3000, "sd": 2000}},
                       "min": 0, "max": 100000,
                       "when": [{"if": "profile() = 'urban'",
                                 "distribution": {"lognormal": {"mean": 9000, "sd": 5000}}}]},
            "school": {"weights": {"0": 1, "1": 2, "2": 3, "3": 3},
                       "when": [{"if": "${age} < 6", "value": "0"},
                                {"if": "profile() = 'rural'",
                                 "weights": {"0": 4, "1": 4, "2": 2}}]},
            "hh_others": {"expr": "${hh_size} - 1"}
          }
        }
{smcl}
{phang2}{cmd:. ctosim using "household.xlsx", n(1000) seed(2026) config("realistic.json") dofile("import_household.do") replace clear}{p_end}
{phang2}{cmd:. tabulate school}{p_end}
{phang2}{cmd:. summarize income, detail}{p_end}

{pstd}Test analysis code on several simulated samples, one per seed:{p_end}
{phang2}{cmd:. forvalues s = 1/5 {c -(}}{p_end}
{phang2}{cmd:.     ctosim using "household.xlsx", n(300) seed(`s') config("realistic.json") saving("sim/seed`s'") replace clear}{p_end}
{phang2}{cmd:.     do "analysis.do"}{p_end}
{phang2}{cmd:. {c )-}}{p_end}

{pstd}Check that the answers respect the form's constraint, here
{it:(. >= 0 and . <= 10) or . = 99 or . = 88}:{p_end}
{phang2}{cmd:. ctosim using "household.xlsx", n(500) clear}{p_end}
{phang2}{cmd:. assert inrange(people_never_respect, 0, 10) | inlist(people_never_respect, 88, 99) if !missing(people_never_respect)}{p_end}


{title:Stored results}

{pstd}
{cmd:ctosim} stores the following in {cmd:r()}:

{synoptset 16 tabbed}{...}
{p2col 5 16 20 2: Scalars}{p_end}
{synopt:{cmd:r(N)}}number of submissions simulated{p_end}
{synopt:{cmd:r(warnings)}}number of warnings in the run report{p_end}
{synopt:{cmd:r(unsatisfied)}}number of questions whose constraint no answer could satisfy (0 when none){p_end}
{synopt:{cmd:r(formerrors)}}number of fields with form errors, which would block an enumerator (0 when none){p_end}
{synopt:{cmd:r(emptychoices)}}number of select questions that had no choice to offer (0 when none){p_end}
{synopt:{cmd:r(lostanswers)}}number of questions whose answers the form erases or may erase (0 when none){p_end}
{synopt:{cmd:r(blockingnotes)}}number of blocking notes: required notes still shown at the end, so that the form cannot be finalised (0 when none){p_end}
{synopt:{cmd:r(notfollowing)}}number of questions and repeats that do not follow a correction (0 when none){p_end}
{synopt:{cmd:r(neverasked)}}number of repeats that may have instances that are never asked (0 when none); see {help ctosim##neverasked:Instances that are never asked}{p_end}
{synopt:{cmd:r(alwaysblank)}}number of places of the form that are always blank (0 when none); see {help ctosim##alwaysblank:What is always blank}{p_end}
{synopt:{cmd:r(unknowncolumns)}}number of choice filters that use an unknown column (0 when none){p_end}
{synopt:{cmd:r(neverdisplayed)}}number of questions that can never be displayed (0 when none); see {help ctosim##conditions:Conditions that do not do what they say}{p_end}
{synopt:{cmd:r(sharedvalues)}}number of choice lists with choices that share a value (0 when none){p_end}
{synopt:{cmd:r(laterquestions)}}number of relevances that depend on a later question (0 when none){p_end}
{synopt:{cmd:r(singlechoice)}}number of conditions that expect a single ticked choice (0 when none){p_end}
{synopt:{cmd:r(problems)}}with injected problems: number of submissions that carry one{p_end}
{synopt:{cmd:r(backchecks)}}with {opt backcheck()}: number of interviews checked{p_end}
{synopt:{cmd:r(bcdifferences)}}with {opt backcheck()}: number of differences in the compared questions{p_end}
{synopt:{cmd:r(bcformproblems)}}with {opt backcheck()}: total number of problems of the back-check's form{p_end}
{synopt:{cmd:r(textaudits)}}with {opt textaudits}: number of text audit files of the survey{p_end}

{p2col 5 16 20 2: Macros}{p_end}
{synopt:{cmd:r(seed)}}seed used{p_end}
{synopt:{cmd:r(form_id)}}form id{p_end}
{synopt:{cmd:r(outdir)}}output directory (absolute path){p_end}
{synopt:{cmd:r(wide)}}wide CSV file (absolute path){p_end}
{synopt:{cmd:r(report)}}{cmd:run-report.txt} (absolute path){p_end}
{synopt:{cmd:r(fakepreload)}}with {opt fakepreload}: the fictitious files, separated by spaces (empty when none was needed){p_end}
{synopt:{cmd:r(answerkey)}}with injected problems: {cmd:answer-key.csv} (absolute path){p_end}
{synopt:{cmd:r(bcwide)}}with {opt backcheck()}: wide CSV of the back-check (absolute path){p_end}
{synopt:{cmd:r(differences)}}with {opt backcheck()}: {cmd:differences.csv} (absolute path){p_end}
{synopt:{cmd:r(bcdofile)}}with {opt backcheck()}: {cmd:ipabcstats.do} (absolute path), when it was written{p_end}
{synopt:{cmd:r(mediadir)}}with {opt textaudits}: directory of the text audit files (absolute path), when there is at least one{p_end}


{marker problemsfound}{...}
{title:Form problems}

{pstd}
{bf:Unsatisfied constraints.} When no answer met a question's constraint,
{cmd:ctosim} leaves the question blank and lists it, in red, under
{bf:Unsatisfied constraints} in the Results window and in the run report: the
question's name, its row in the XLSForm, its constraint, the submissions
concerned and the values of the fields the constraint refers to.
This usually means a constraint that cannot hold given the answers it refers
to (for example {it:. >= ${age} and . <= 60} after an age of 90 was
accepted): check the form. {cmd:r(unsatisfied)} gives the number of such
questions.{p_end}

{pstd}
{bf:Form errors.} Some expressions of a form cannot be evaluated in some
situations, for example a constraint comparing an answer with a field of a
repeat from outside that repeat ({it:. != ${phone}}, where {it:phone} is
repeated): SurveyCTO Collect would stop with an error there and the
enumerator would be blocked. {cmd:ctosim} leaves the question blank and goes
on, so that one run shows every such problem; when the walk cannot get past
a point, the submission is cut short there. The fields concerned are listed,
in red, under {bf:FORM ERRORS} in the Results window and at the top of the
run report: the field's name, its row in the XLSForm, the engine's message
and the submissions concerned. {cmd:r(formerrors)} gives the number of such
fields.{p_end}

{pstd}
{bf:Questions without any choice.} A select question can have no choice to
offer: no row meets its {it:choice_filter}, or {cmd:search()} finds nothing in
the attached file. When the question is required, the enumerator is blocked
there: nothing can be selected and the form does not let them go on. When it is
not required, they can only skip it. In both cases the question without any
choice is blank in the data. {cmd:r(emptychoices)} gives the number of such
questions. With {opt fakepreload}, check first with the real attached files:
the invented ones may be the cause.{p_end}

{pstd}
{bf:Answers erased by the form.} An answer can stop being among the choices of
its question, for example a town after the region was changed. The enumerator
selected an answer, but nobody is told what becomes of it. {cmd:ctosim} does what
SurveyCTO does:{p_end}

{phang2}- With a {it:choice_filter}, an answer that is no longer offered is erased
when the form is finalised. If the question is required, it is then asked again;
otherwise it is blank in the data.{p_end}

{phang2}- With {cmd:search()}, the answer is kept although it is no longer
offered, so the data can be inconsistent (for example a village of another
region). It is erased only if the enumerator comes back to the question.{p_end}

{phang2}- A pre-filled answer (a default or a calculation) that is not offered is
not selected: the question is blank when the enumerator reaches it.{p_end}

{phang2}- Some answers may be erased depending on the order in which the form's
calculations are made, when one of them uses {cmd:jr:choice-name()}.
{cmd:ctosim} keeps these answers and reports the risk. A frequent cause is a blank
cell in a column of the {it:choices} sheet that the filter uses.{p_end}

{phang2}- A filter that uses {cmd:now()}, {cmd:today()}, {cmd:duration()},
{cmd:random()} or {cmd:uuid()} changes by itself: its list is made again each time
the question is asked and when the form is finalised, so the answer can be erased.
Protection: keep the value in a {cmd:calculate} with {cmd:once()}, and use that field
in the filter.{p_end}

{pstd}
The report lists these questions with the submissions concerned.
{cmd:r(lostanswers)} gives the number of such questions.{p_end}

{pstd}
{bf:Notes that block the form.} {cmd:r(blockingnotes)} gives the number of blocking
notes: required notes still shown at the end, so that the form cannot be
finalised. See {help ctosim##blocking:Notes that block the form}.{p_end}

{pstd}
{bf:What to correct.} For each form error, each question without any choice and
each question with erased answers, the run report {cmd:run-report.txt} gives the
row in the XLSForm, the expression at fault (for example the choice filter), the
values with which the problem occurred and what to correct. With
{opt backcheck()}, the problems of the back-check's form are listed in the same
way, after {bf:Back-check form:}; {cmd:r(bcformproblems)} gives their total.{p_end}

{pstd}
{bf:Final message.} When the form has any of these problems, or the
back-check's form has, {cmd:ctosim} ends with a message in red, shown last, after the
data are loaded (and after the do-file of {opt dofile()} has run, or before
its error when it fails): it gives the number of form errors (that would
block an enumerator), of questions without any choice, of questions whose
answers the form erases or may erase, of notes that block the form and of
unsatisfied constraints, and the absolute path of the run report {cmd:run-report.txt}. Fix the form before using it in the
field.{p_end}


{marker blocking}{...}
{title:Notes that block the form}

{pstd}
A required note blocks the enumerator as long as
it is shown: nobody can answer a note. Many forms use this as a check, with a
{it:relevance} that shows the note when earlier answers do not agree. In the
field, the enumerator goes back and corrects an answer.{p_end}

{phang2}- When the note is about an answer kept by {cmd:search()} that is no
longer offered, {cmd:ctosim} goes back to the {cmd:search()} question and answers
it again, as the enumerator would.{p_end}

{phang2}- For the other notes, {cmd:ctosim} changes the data only with the
{cmd:repairs} setting; see {help ctosim##repairs:Repaired blocks}.{p_end}

{phang2}- Otherwise the data stay as they are, and the run report says that the
form could not be finalised, under {bf:NOTES THAT BLOCK THE FORM}: the note, its
row, its relevance and the values that show it. This is not always a mistake of
the form: often the check works, and the simulated answers do not agree.{p_end}


{marker protections}{...}
{title:Protections to copy}

{pstd}
For questions with erased answers or without any choice,
the {cmd:protection} lines say how to program the form so that the problem cannot
happen. They were tried on a phone:{p_end}

{phang2}- {cmd:required: yes}: with a {it:choice_filter}, SurveyCTO sends the
enumerator back to the question instead of losing the answer.{p_end}

{phang2}- {cmd:constraint:} the formula to copy for a question with
{cmd:search()}; being required is not enough there. It compares the answer with
the attached file through {cmd:pulldata()}, which reads the first row that has this
code. {cmd:ctosim} therefore checks the file first: when a code goes with several
values (for example the same village code in two regions), the report names this
code instead of giving a formula. A fictitious file cannot be checked: check the
real one. The phone may say that an answer is required rather than show the
constraint message.{p_end}

{phang2}- {cmd:or a blocking note:} the other way, which can explain the problem to
the enumerator.{p_end}

{phang2}- {cmd:choices sheet:} and {cmd:attached file:} the cell to fill in, or the
rows to add so that there is always something to choose. When a required question
offers nothing, the form cannot be finalised.{p_end}


{marker notfollowing}{...}
{title:Answers that do not follow a correction}

{pstd}
Some forms leave the data wrong, without any message, when the enumerator goes back
to change an earlier answer. {cmd:ctosim} names every such place in the run report,
even when nothing happened in the run. {cmd:r(notfollowing)} gives the number of
these questions and repeats. They are not counted among the problems of the form.{p_end}

{phang2}- A question filled in by a calculation that the enumerator can change is
calculated once. When the answers it comes from are corrected later, it keeps its
old value. Protection: {cmd:read only} set to {cmd:yes}. The question then always
follows, but the enumerator can no longer change it.{p_end}

{phang2}- When the count of a repeat goes down, for example from 3 to 2 persons,
the third person is still displayed and stays in the data, where {cmd:sum()} and
{cmd:join()} count it. Protection: write the relevance {cmd:index() <= ${persons}} on the
{cmd:begin repeat} row itself. The extra instances are then neither displayed, exported
nor counted. A group inside the repeat with this relevance is not enough: {cmd:count()} of
the repeat still counts the extra instances.{p_end}

{phang2}- When each instance of a repeat asks about one of the choices ticked in an
earlier question, found with {cmd:selected-at()}, and one of these choices is
unticked, the next choice takes its place and the answers already given there. The
run report gives the protection.{p_end}


{marker neverasked}{...}
{title:Instances that are never asked}

{pstd}
SurveyCTO makes the instances of a repeat one after the other, and stops at the first
one that a relevance on the {cmd:begin repeat} row hides. The next instances are never
asked, without any message. For example, with {cmd:selected(${products}, index())} on
that row, when only product 3 is ticked, nothing is asked. {cmd:ctosim} names these
repeats in the run report, and {cmd:r(neverasked)} gives their number. They are not
counted among the problems of the form.{p_end}

{phang2}- Protection: put this relevance on a group inside the repeat, around all its
questions. {cmd:count()} of the repeat then counts the hidden instances too.{p_end}

{phang2}- The relevance {cmd:index() <= ${persons}} hides only the last instances: it
is right on the {cmd:begin repeat} row.{p_end}


{marker alwaysblank}{...}
{title:What is always blank}

{pstd}
SurveyCTO accepts some settings that never work, without any message. {cmd:ctosim}
names them in the run report, with the correction. They are not counted among the
problems of the form.{p_end}

{phang2}- A {cmd:date} or {cmd:time} question with the appearance {cmd:background} is never
displayed, so it stays blank. Remove {cmd:background}, or use a {cmd:calculate}.
Counted in {cmd:r(alwaysblank)}.{p_end}

{phang2}- A reference to one instance of a repeat with brackets, such as {cmd:${age}[2]},
gives a blank. Use {cmd:indexed-repeat()} instead. Counted in {cmd:r(alwaysblank)}.{p_end}

{phang2}- A {cmd:choice_filter} on an unknown column, one that does not exist in the
{cmd:choices} sheet, compares with a blank. The column {cmd:value} cannot be used in a
filter either: copy the values into another column of {cmd:choices}, and filter on that
column. Counted in {cmd:r(unknowncolumns)}.{p_end}


{marker conditions}{...}
{title:Conditions that do not do what they say}

{pstd}
SurveyCTO accepts the following without any message. {cmd:ctosim} names each of them in
the run report, with the correction. They are not counted among the problems of the form.{p_end}

{phang2}- A question can never be displayed when its relevance expects a missing choice, such as
{cmd:${crop} = 9} when the list of {cmd:crop} has no choice 9. Correct the value in the
relevance, or add the choice to the list. Counted in {cmd:r(neverdisplayed)}.{p_end}

{phang2}- Two choices of a list share a value: the data cannot tell these answers
apart. Give each choice its own value. Counted in {cmd:r(sharedvalues)}.{p_end}

{phang2}- A relevance depends on a later question: the enumerator passes the question
before the answer that decides it is known. Move the question after the one that
decides. Counted in {cmd:r(laterquestions)}.{p_end}

{phang2}- A relevance compares a {cmd:select_multiple} question with one value.
{cmd:${question} = 8} is true only when choice 8 is the single ticked choice, and false
as soon as another choice is ticked too. Write {cmd:selected(${question}, '8')} instead,
unless this is what you want. Counted in {cmd:r(singlechoice)}.{p_end}


{marker rankings}{...}
{title:Rankings}

{pstd}
A {cmd:select_multiple} question that uses SurveyCTO's {it:Ranking choices}
plug-in (appearance {cmd:custom-rankingchoices}) is answered with all of its
choices, in the order of their ranks: {cmd:3 2 4 1} means that choice 3 is
ranked first. By default, every order is equally likely. With {cmd:weights}
for the question, choices with larger weights tend to rank first.{p_end}


{marker fieldwork}{...}
{title:Fieldwork plan}

{pstd}
{cmd:ctosim} simulates the fieldwork as it happens, so that data-quality
checks such as {cmd:ipacheck} find only the problems you put in the data.
Each enumerator works days of interviews one after the other:{p_end}

{phang2}- an enumerator's interviews never overlap, and at least ten minutes
separate two of them (travel and rest);{p_end}
{phang2}- every interview starts within working hours: from the time of day of
the configuration's {cmd:start} for nine hours (an interview may end later);{p_end}
{phang2}- an enumerator works in one village a day: its interviews that day are
at most 3 km apart, and the GPS answers of an interview are within 30 m of the
household (inside the configuration's {cmd:area}, when it has one);{p_end}
{phang2}- when the survey id is chosen through a cascade of preloaded lists
(district, then village, then household), the village answered is the
enumerator's village of the day too: every interview of that day declares the
same village, and when no household of that village is left to interview, the
enumerator moves to the nearest village that still has some, which delays the
next interview by the time of the trip;{p_end}
{phang2}- an enumerator does at most {cmd:interviewsPerDay} interviews a day (4 by
default, set in the configuration), fewer when the form is long.{p_end}

{pstd}
With {opt id(name)}, or the configuration's {cmd:id}, each submission gets
its own value of that question, so that survey ids are distinct: among the
values its configuration allows, its choices (also those loaded by
{cmd:search()}, with {opt fakepreload} for instance) or its integer range.
When there are fewer possible values than submissions, some ids are used
twice and a warning says so. {it:name} is a single word.{p_end}

{pstd}
The length of fieldwork follows from the number of interviews, of
enumerators and the interviews' duration. When the interviews do not fit in
{cmd:fieldworkDays}, the fieldwork lasts longer and a warning says so.{p_end}


{marker problems}{...}
{title:Injected problems}

{pstd}
To test or teach data-quality checks ({cmd:ipacheck} and your own do-files),
{cmd:ctosim} can put problems into the fieldwork {it:on purpose}, and list
each one in an answer key, so that you can compare what your checks found with
what was put there. With option {opt problems}, or a {cmd:problems} object in
the configuration, these problems are injected; every one of them could happen
with SurveyCTO Collect:{p_end}

{phang2}- {bf:resent}: the same submission sent twice (a copy with another {cmd:KEY}), found by {cmd:ipacheckids} (or {cmd:ipacheckdups} without a survey id);{p_end}
{phang2}- {bf:reinterview}: a household interviewed again, with the same survey id and other answers ({cmd:ipacheckids});{p_end}
{phang2}- {bf:short} and {bf:long}: an interview far too short (15-30% of its normal duration) or too long (3 to 6 times), for {cmd:ipacheckoutliers} on the duration;{p_end}
{phang2}- {bf:offhours}: an interview started in the evening, outside working hours ({cmd:ipachecktimeuse});{p_end}
{phang2}- {bf:overlap}: an enumerator's interview of another household started before the end of its previous one, sharing at least five minutes;{p_end}
{phang2}- {bf:travel}: an impossible trip, an interview too far from the enumerator's previous one for the time between them (when the form has a GPS question, or without GPS through located villages, below);{p_end}
{phang2}- {bf:outlier}: one numeric answer far from the values usually drawn for its question (beyond the fences {cmd:ipacheckoutliers} uses), yet still accepted by the form's constraint at that moment, as Collect would allow, also when the constraint depends on other answers (a second income at most the first, for instance); when a question has no room for such a value, another question gets it, or a later submission.{p_end}
{phang2}- {bf:leftOpen}: a form left open. The enumerator interrupts an interview, does another interview in between, then comes back to finish the interrupted form; when the interruption comes too late in the day, the form stays open overnight and is finished the next morning, after that other interview; when no interview follows, the form is finished the next morning.{p_end}

{pstd}
Some enumerators are also {bf:faulty}, on all their interviews, so that
checks comparing enumerators ({cmd:ipacheckenumdb}) can find them:{p_end}

{phang2}- {bf:tooFast}: the enumerator goes too fast, spending much less time on each question, with more speed violations;{p_end}
{phang2}- {bf:skipModules}: the enumerator answers No to filter questions to skip the modules they open, and declares fewer repeat instances (a smaller household roster) than the respondent would, also in rosters built by an "add another member?" question, where it answers No earlier;{p_end}
{phang2}- {bf:dontKnow}: the enumerator answers "don't know" codes where the form accepts them, which the "don't know" rate of {cmd:ipacheckenumdb} shows. It needs your team's codes (below).{p_end}
{phang2}- {bf:fakeRefusal}: the enumerator declares refusals to avoid interviews: on average about twice the refusals of the other enumerators (about 80% consent when the others get 90%), which the consent rate of {cmd:ipacheckenumdb} shows. It needs the consent questions (below).{p_end}
{phang2}- {bf:refuse}: the enumerator answers "refused to answer" codes where the form accepts them, which the refusal rate of {cmd:ipacheckenumdb} shows. It needs your team's codes (below).{p_end}
{phang2}- {bf:other}: the fault {bf:other} makes the enumerator tick "Other" instead of the right choice, and type that offered choice in the "specify" question, which {cmd:ipacheckspecify} finds by listing the "specify" texts of each enumerator. It needs your team's "Other" codes (below).{p_end}
{phang2}- {bf:outdatedVersion}: the fault {bf:outdatedVersion} makes the enumerator keep using the previous version of the form after the update date, as when a tablet was not updated, which {cmd:ipacheckversions} detects; it needs a form update (below).{p_end}

{pstd}
Each fault gets one enumerator of its own when there are enough: at least
half of the enumerators always stay clean, so that the faulty ones stand
out. With fewer than fourteen enumerators the seven faults are cumulated on the
same enumerators, and a warning says so; one enumerator per fault needs
fourteen enumerators (twice the number of faults), and enough submissions (at
least ten per enumerator) for the checks to tell them apart.{p_end}

{pstd}
{bf:Duration and the time from start to end.} The variable {cmd:duration}
is the time the form was on the screen, as in SurveyCTO, while
{cmd:starttime} is when the form was first opened and {cmd:endtime} when it
was finalised. For a form left open, the time elapsed between {cmd:starttime}
and {cmd:endtime} is far longer than {cmd:duration}: the interruption counts
in the interval, not on the screen. A check that compares {cmd:duration} with
the interval from {cmd:starttime} to {cmd:endtime} finds such forms (the
difference is the interruption), and a check of overlaps finds the other
interview done in between.{p_end}

{pstd}
{bf:Consent.} Consent is simulated per interview only when the consent
questions are named in the configuration: its {cmd:consent} key lists them
in {cmd:fields}, in the order the form asks them ({cmd:ctosim} never
guesses them from their names). A respondent then consents with the consent
rate, {cmd:rate}, 0.9 (90%) by default, and answers yes to every consent
question; a respondent who refuses answers no to the last one. {cmd:yes} and
{cmd:no} give the choice values, 1 and 0 by default. Without the key,
consent questions are answered like any other question.{p_end}

{pstd}
{bf:"Don't know" and "refused" codes.} The fault {bf:dontKnow} uses only the
codes named in the configuration's {cmd:dontKnowCodes} key, the values your team
uses for "don't know" (for example {cmd:["-888"]}), and the fault {bf:refuse}
only those of its {cmd:refuseCodes} key, the values your team uses for "refused
to answer" (for example {cmd:["-999"]}); a code cannot be in both lists, as
{cmd:ipacheckenumdb} counts them apart, with its {cmd:dontknow()} and
{cmd:refuse()} options. {cmd:ctosim} never guesses these codes, since the same
value can mean "Other" in another form. A code replaces an answer only where the
question accepts it: among the offered choices of a select question, or as a
number its constraint accepts. The faults {bf:dontKnow} and {bf:refuse} also
write your team's codes in text questions, as enumerators type "-999" in a text
question when the respondent does not know. Dates and times,
GPS locations, barcodes, media, sliders ({it:range}) and rankings are never
changed. Without its key, a fault is not injected, and a warning says so.{p_end}

{pstd}
Since the codes also appear in text questions, give {cmd:ipacheckenumdb} each
code both as a number and as a string, for example
{cmd:dontknow(-999, "-999") refuse(-888, "-888")}: with the number alone, it
stops on a type mismatch as soon as the data hold a text variable.{p_end}

{pstd}
{bf:"Other" codes.} The configuration's {cmd:otherCodes} key names the values
your team uses for "Other" (for example {cmd:["96"]}); {cmd:ctosim} never
guesses them. Honest enumerators then choose "Other" rarely: {cmd:otherRate},
0.03 (3%) by default, is the probability that an answer to a question offering
"Other" includes it. The fault {bf:other} is injected only when {cmd:otherCodes}
is named; without it, the fault is not injected, and a warning says so. A
faulty enumerator of the fault {bf:other} ticks "Other" on about a quarter of
the questions that have a "specify" question, and types in that "specify"
question the label of the choice it should have ticked, in lower case, without
accents, sometimes with a letter missing. {cmd:ipacheckspecify} lists the
"specify" texts by enumerator, so that they can be recoded: the faulty
enumerator chooses "Other" far more often than the others, and its texts are
choices the list already offered. The answer key gives the right choice.{p_end}

{pstd}
The "specify" text an honest enumerator writes after choosing "Other" is drawn
as for any text question: by default it is a placeholder made of the field's
name and a number, such as {cmd:e_hhh_relig_osp 1276}. To make a recoding
exercise with {cmd:ipacheckspecify} realistic, give that "specify" question
plausible answers with a {cmd:texts} override in the configuration's
{cmd:fields} key, for example
{cmd:"fields": {"e_hhh_relig_osp": {"texts": ["Jehovah's Witness", "Bahai", "no religion"]}}}:
honest "Other" answers then read like real answers outside the list, to be
told apart from the faulty enumerator's choices typed again.{p_end}

{pstd}
{bf:A form update during fieldwork.} The configuration's {cmd:formUpdate} key
simulates a new version of the form deployed during fieldwork: its {cmd:date}
is the date the new version of the form is deployed, written YYYY-MM-DD. Its
{cmd:previousVersion} is the version used before that date; by default, it is
the form's version minus one when the form's version is a number, as the
versions SurveyCTO gives by default are (2601051230 gives 2601051229).
Submissions whose interview started before the update date have the previous
version in {cmd:formdef_version}, and all others the form's version, also
those started on the update date. A resent copy keeps the version of its
original. For example, {cmd:"formUpdate": {"date": "2026-03-10"}} with a form
of version 2601051230.{p_end}

{pstd}
The fault {bf:outdatedVersion} is injected only when {cmd:formUpdate} is named;
without it, or when no previous version is known (a form without a version, or
one that is not a number, without {cmd:previousVersion}), no update is simulated,
the fault is not injected, and a warning says so. {cmd:ipacheckversions} flags
the submissions whose version was not the latest one in use on their day, and
so finds the outdated version kept by the faulty enumerator; the answer key
gives the version it should have used.{p_end}

{pstd}
{bf:Located villages.} When the preloaded village list holds the villages'
coordinates, name its latitude and longitude columns in the configuration's
{cmd:villages} key, {cmd:latitude} and {cmd:longitude} ({cmd:ctosim} never
guesses them from their names). Each interview then takes place at its
village's coordinates (within 1.5 km), and the GPS answers follow. A
{bf:travel} problem is then possible without GPS: an interview declared in a
village too far from the village of the enumerator's previous interview to be
reached in the time between them, as when an interview is made up. To find
it, merge the village list into the data on the village answer, then, for each
enumerator's successive interviews, compare the distance between the two
villages' coordinates with the time between the end of one and the start of
the next. The answer key gives the declared village in {cmd:value} and the
previous interview's village in {cmd:clean_value}.{p_end}

{pstd}
A duplicate is two submissions with the same survey id, whatever their times;
an overlap is two interviews of one enumerator with different ids whose times
overlap. The configuration's {cmd:problems} object sets the share of
submissions carrying each problem: {cmd:resent} and {cmd:reinterview} (0.01 by
default), {cmd:shortDuration}, {cmd:longDuration}, {cmd:offHours},
{cmd:overlap}, {cmd:travel}, {cmd:leftOpen} and {cmd:outliers} (0.02); its {cmd:faults} key
is the list of faults to give enumerators, all five by default
({cmd:"faults": ["dontKnow"]} for one, {cmd:[]} for none);
{cmd:{c -(}{c )-}} asks for every problem at its default rate, {cmd:{c -(}"travel": 0{c )-}} for every problem
but travel. Option {opt problems} uses the configuration's rates when it has
them, the defaults otherwise.{p_end}

{pstd}
The data in memory are loaded as usual: the answer key is a separate file,
{cmd:answer-key.csv} in the output directory, never merged into them.
{cmd:r(answerkey)} returns its path and {cmd:r(problems)} the number of
submissions with a problem. It has one row per problem and field concerned,
with the columns:{p_end}

{synoptset 16}{...}
{synopt:{cmd:KEY}} the submission that carries the problem{p_end}
{synopt:{cmd:enumerator}} its username{p_end}
{synopt:{cmd:family}} {cmd:duplicate}, {cmd:duration}, {cmd:schedule}, {cmd:travel}, {cmd:outlier} or {cmd:enumerator} (faults){p_end}
{synopt:{cmd:problem}} one of the problems above{p_end}
{synopt:{cmd:check}} the check expected to find it ({cmd:custom} for overlaps and trips){p_end}
{synopt:{cmd:field}} the field concerned (survey id, duration, start time, GPS, village){p_end}
{synopt:{cmd:value}} its value in the submission{p_end}
{synopt:{cmd:clean_value}} its value without the problem (the answer an ordinary enumerator would give, or the normal duration){p_end}
{synopt:{cmd:related_KEY}} the other submission involved: the original of a duplicate, the previous interview of an overlap or a trip{p_end}
{synopt:{cmd:kind}} {cmd:deterministic} (an exact check finds it every time) or {cmd:statistical} (an outlier test may miss it, or flag other submissions){p_end}

{phang2}{cmd:. ctosim using "household.xlsx", n(200) id(hhid) problems replace clear}{p_end}
{phang2}{cmd:. preserve}{p_end}
{phang2}{cmd:. import delimited using "`r(outdir)'/answer-key.csv", varnames(1) stringcols(_all) clear}{p_end}
{phang2}{cmd:. bysort key (problem): keep if _n == 1}{p_end}
{phang2}{cmd:. tempfile answers}{p_end}
{phang2}{cmd:. save `answers'}{p_end}
{phang2}{cmd:. restore}{p_end}
{phang2}{cmd:. merge 1:1 key using `answers', keepusing(problem check) nogenerate}{p_end}


{marker visits}{...}
{title:Visit outcomes and revisits}

{pstd}
Not every household is found at the first visit. The {cmd:visits} key of the
configuration file simulates failed visits and revisits; without it, every
visit finds its household.{p_end}

{phang2}- {cmd:field} names the availability question, the question of the form that says whether the household was found; it is required. The simulator never guesses which question holds availability: name it yourself.{p_end}
{phang2}- {cmd:available} is the value of the availability question for a household found; available defaults to "1".{p_end}
{phang2}- {cmd:number} is an optional setting that names the visit number question, answered 1 at the first visit, 2 at the second, and so on.{p_end}
{phang2}- {cmd:revisitRate} is the share of households found only after one or more failed visits; its default is 10%.{p_end}
{phang2}- {cmd:unreachedRate} is the share of households never found; its default is 2.5%.{p_end}
{phang2}- {cmd:maxVisits} is the maximum number of visits made to one household; it defaults to 3.{p_end}
{phang2}- {cmd:final} is an optional list of final values: reasons such as a household that has moved, after which the household is not visited again.{p_end}

{pstd}
A failed visit answers the availability question with another of its values,
drawn among the values the question offers. After a failed visit, the rest of
the form follows the form's own logic, so a form that ends when the household
is not available ends there. With final values, a household found later never
gets a final value: only a household never found can get one, and a household
with a final value is not visited again.{p_end}

{pstd}
A household not found is revisited on a later day. A household is revisited
by the same enumerator, who revisits waiting households first. A household is
revisited with the same survey id. A household is revisited at the same place.
Households still waiting at the end of the simulation, because the planned
interviews ran out, are reported in a warning.{p_end}

{pstd}
A revisit repeats the household's answers given before the availability
question at its first visit, so the household keeps the same identification,
such as its district, from one visit to the next. Dates, times, locations
and media files are excepted: they are not repeated and are answered again
at each visit.{p_end}

{pstd}
For example, {cmd:"visits": {"field": "consent_avail", "available": "1", "number": "visit_no", "final": ["5", "6"]}}
for a question {cmd:consent_avail} whose value 1 means found, and whose values
5 and 6 mean moved and deceased.{p_end}

{pstd}
To check the tracking, IPA's {cmd:ipatracksurvey} counts completed interviews
through its {cmd:outcome()} option: {cmd:outcome()} takes the availability
question and its available value, for example
{cmd:outcome(consent_avail, 1)}.{p_end}

{pstd}
A revisited household's id appears in several submissions, which
{cmd:ipacheckids} flags as duplicate ids. For revisited households,
{cmd:ipacheckids} does not flag their ids if the check keeps only the visits
where the household was found, for example by running it after
{cmd:keep if consent_avail == 1}. They are visits of the same household, not
problems: the answer key does not list revisited households or their repeated
ids.{p_end}

{pstd}
Replacement households are not simulated: a household never found is not
replaced by another one.{p_end}


{marker corrections}{...}
{title:Answers corrected after the interview}

{pstd}
Enumerators sometimes reopen a finalized form that has not been sent and
change an answer. The {cmd:corrections} key of the configuration file is a list
of the questions to correct this way, each with:{p_end}

{phang2}- {cmd:field}, the name of the question whose answer is corrected; it is required.{p_end}
{phang2}- {cmd:value}, the new answer after the correction; it is optional. Without {cmd:value}, another answer is drawn for the correction.{p_end}
{phang2}- {cmd:rate}, the probability that an interview's answer to the question is corrected; {cmd:rate} defaults to 5%.{p_end}
{phang2}- {cmd:instance}, the repeat instance to correct, 1 being the first; it is optional. For nested repeats, give a list of positions, from the outermost repeat to the innermost: {cmd:[1, 3]}.{p_end}
{phang2}- {cmd:if}, a condition that limits the correction to the interviews that meet it; it is optional. It is written as in the {cmd:when} rules and is checked on the answers before the correction. In a repeat, the condition is checked for each instance.{p_end}

{pstd}
For example, {cmd:"corrections": [{"field": "has_land", "value": "0", "rate": 0.1}, {"field": "hh_size"}]}
corrects {cmd:has_land} to 0 in 10% of the interviews, and changes {cmd:hh_size}
to another answer in 5% of them. An answer that already is {cmd:value} is not
corrected.{p_end}

{pstd}
With {cmd:instance} and {cmd:if},
{cmd:"corrections": [{"field": "job_code", "instance": 2, "value": "1", "rate": 1, "if": "${n_jobs} > 2"}]}
corrects {cmd:job_code} to 1 in the second instance of its repeat, in the
interviews where {cmd:n_jobs} is above 2. When there is no matching instance,
or when the condition is false, nothing is corrected; the run report gives the
number of such interviews.{p_end}

{pstd}
You name the questions to correct: no answer is corrected otherwise. The
survey id cannot be corrected, nor can the consent questions, the availability
question and the visit number question. Media files are not corrected either.{p_end}

{pstd}
For a correction, the form is reopened on the same day as the interview, before
it is sent, right after the interview or in the evening. Any enumerator can
reopen a form for a correction.{p_end}

{pstd}
The form's logic follows the corrected answer: questions that are no longer
relevant are emptied, and questions that become relevant are answered. As in
SurveyCTO, lowering the count of a repeat group does not remove the instances
already filled.{p_end}

{pstd}
In a form reopened for a correction, the start time does not change, and the
end time is the last finalization. The duration of a corrected form counts both
sessions, but not the time between the two sessions. The interval from start to
end of a reopened form can therefore contain other interviews.{p_end}

{pstd}
Corrections are not listed in the answer key: they are not problems.{p_end}


{marker repairs}{...}
{title:Repaired blocks}

{pstd}
Some questions block the enumerator because no answer meets their constraint,
such as a check with the constraint {cmd:1=0} that appears when a total and its
parts differ. In the field, the enumerator goes back and changes an earlier
answer. The {cmd:repairs} key of the configuration file makes {cmd:ctosim} do
the same. It is a list of rules, each with:{p_end}

{phang2}- {cmd:blocker}, the name of the blocked question, or {cmd:*} for all the other blocked questions, those that no rule names; it is required.{p_end}
{phang2}- {cmd:fix}, the list of the questions to change, in order of preference; it is optional, and not allowed with {cmd:*}. Without {cmd:fix}, the questions to change are found from the constraint and the relevance of the blocked question.{p_end}

{pstd}
For example, {cmd:"repairs": [{"blocker": "check_total", "fix": ["n_total"]}, {"blocker": "*"}]}
changes {cmd:n_total} when {cmd:check_total} blocks, and finds by itself what
to change when any other question blocks.{p_end}

{pstd}
A required note that is shown blocks the enumerator too: a rule can name it as
{cmd:blocker}, and {cmd:*} includes these notes.{p_end}

{pstd}
After the change, the form is gone through again: questions that are no longer
relevant are emptied, questions that become relevant are answered, and answers
that are no longer valid are given again. The other answers stay.{p_end}

{pstd}
Without {cmd:repairs}, a blocked question is left blank and listed in the run
report as an unsatisfied constraint, which is useful to check that a block does
appear. The same happens when no change removes the block.{p_end}

{pstd}
The run report tells how many interviews were repaired for each blocked
question, and which answers were changed.{p_end}


{marker notes}{...}
{title:Display of the notes}

{pstd}
Notes have no value, so the data do not show whether an alert appeared. With
option {opt exportnotes}, or {cmd:"exportNotes": true} in the configuration file,
the data have two more variables for each note, which serve to check that an
alert appears when it should, and only then:{p_end}

{phang2}- {it:note}{cmd:__shown}: whether the note was displayed during the interview, when the enumerator came to it;{p_end}
{phang2}- {it:note}{cmd:__final}: whether the note is displayed in the form as sent, after a correction if there was one.{p_end}

{pstd}
Each is 1 when the note is displayed and 0 when it is not. Both are missing when
the note was never reached, because a group or a repeat around it is not
relevant. In a repeat, there is one pair of variables for each instance. An
alert that appears during the interview and disappears after the answer is
corrected has 1 in {cmd:__shown} and 0 in {cmd:__final}.{p_end}

{pstd}
The run report also counts, for each note, the interviews where it was
displayed, including the notes that were never displayed. The real exports of
SurveyCTO have no such columns.{p_end}

{phang2}{cmd:. ctosim using "household.xlsx", n(200) exportnotes replace clear}{p_end}


{marker textaudits}{...}
{title:Text audits}

{pstd}
SurveyCTO can attach to each submission a CSV file that tells which questions
were visited, when, and for how long. With option {opt textaudits}, or
{cmd:"textAudits": true} in the configuration file, {cmd:ctosim} writes these
files in the directory {cmd:media} of the output directory. The form needs a field
of type {cmd:text audit}. The appearance of this field decides the content, as in
SurveyCTO:{p_end}

{phang2}- without {cmd:eventlog}: one line per question, with its total time in seconds;{p_end}
{phang2}- {cmd:eventlog}: one line per event (form opened, question visited, form closed, reopened, finalised), in milliseconds;{p_end}
{phang2}- {cmd:choices}: two more columns, the values and labels of the choices in the order displayed;{p_end}
{phang2}- {cmd:p=#}: only # percent of the submissions have an audit.{p_end}

{phang2}{cmd:. ctosim using "household.xlsx", n(200) textaudits replace clear}{p_end}

{pstd}
The visits follow the simulated interview, with its pauses (the form is closed,
then reopened) and its corrections after the interview.{p_end}

{pstd}
Enumerators also go back to earlier questions, then forward again. The
configuration key {cmd:goBackRate} is the probability, at each screen, that they
do. The default is 0.05; with 0, enumerators never go back. For example:{p_end}

{phang2}{cmd:{c -(}"textAudits": true, "goBackRate": 0.1{c )-}}{p_end}

{pstd}
Two things to know before computing the time per question:{p_end}

{phang2}- In an event log, a question that was visited several times has several lines: its time is the sum of its visits.{p_end}
{phang2}- The questions of one screen (field list) each have the duration of the whole screen. Adding them up counts that screen several times.{p_end}

{pstd}
The data are the same with and without this option, except the text audit
variable, which holds the path of the file ({cmd:media\TA_...csv}) instead of a
URL, as when the data are exported with SurveyCTO Desktop. It is empty for a
submission without an audit.{p_end}


{marker backcheck}{...}
{title:Back-checks}

{pstd}
In a back-check, another person visits again some of the households interviewed
and asks a few of the same questions. The back-check form is a separate form of
its own: give it with option {opt backcheck()}, and {cmd:ctosim} simulates both
surveys. The data in memory are the survey's; those of the back-check are in the
directory {cmd:backcheck} of the output directory.{p_end}

{phang2}{cmd:. ctosim using "household.xlsx", n(400) id(hhid) backcheck("backcheck.xlsx") config("config.json") replace clear}{p_end}

{pstd}
Questions of the two forms that have the same name are linked: the back-check
repeats the answer of the interview, except for some differences drawn at
random. When a question has not the same name in the two forms, {cmd:match}
links them: {cmd:"match": {"name in the back-check": "name in the survey"}}.{p_end}

{pstd}
The probability of a difference depends on the type of the question, as IPA
defines them. By default it is 5% for type 1 (facts that should not change),
10% for type 2 (answers that need some skill to collect) and 20% for type 3
(answers that can vary). A question that is not classified is of type 3, and
the run report lists it as such.{p_end}

{pstd}
The key {cmd:backcheck} of the configuration file changes these settings, all
optional: {cmd:share}, the share of each enumerator's interviews that are
checked (0.15; at least one each); {cmd:minDays} and {cmd:maxDays}, the days
between the two visits (1 to 7); {cmd:backcheckers}, the number of back-checkers
(2); {cmd:type1}, {cmd:type2} and {cmd:type3}, the questions of each type;
{cmd:rates}, the rate of differences of each type.{p_end}

{phang2}- {cmd:same}: questions whose answer is always identical in the two forms, such as a village;{p_end}
{phang2}- {cmd:own}: questions that belong only to the back-check, not compared even if the survey has a question of that name;{p_end}
{phang2}- {cmd:backchecker}: the question that holds the back-checker's name or number.{p_end}

{pstd}For example:{p_end}
{phang2}{cmd:"backcheck": {"share": 0.2, "type1": ["hh_size"], "type2": ["income"], "rates": {"type1": 0.03}, "same": ["village"], "own": ["comments"], "backchecker": "bc_name"}}{p_end}

{pstd}
With injected {help ctosim##problems:problems}, an answer falsified by an
enumerator is found out by the back-check, which gives a different answer.
The enumerators at fault then stand out in the comparison.{p_end}

{pstd}
The file {cmd:differences.csv} lists every answer that differs between the
interview and the back-check: the question, the two values, the enumerator, the
back-checker and the reason of the difference.{p_end}

{pstd}
The do-file {cmd:ipabcstats.do} makes the comparison with IPA's command
{cmd:ipabcstats}, which must be installed. It is written only when the survey id
is known, with option {opt id()} or the key {cmd:id} of the configuration file.
Run it from its own directory, {cmd:backcheck}.{p_end}

{pstd}
It takes the enumerator and the back-checker from the {cmd:username} field of
each form. When the survey's form has no {cmd:username} field, set the key
{cmd:enumeratorQuestion} of the configuration file: it names the survey's
question that holds the enumerator. When the back-check's form has none, set
{cmd:backchecker}, in {cmd:backcheck}, to the back-check's question that holds
the back-checker. {cmd:ctosim} then gives this question the same answer in all
the interviews of an enumerator. For example:{p_end}

{phang2}{cmd:"enumeratorQuestion": "id02", "backcheck": {"backchecker": "bc_name"}}{p_end}


{marker fakepreload}{...}
{title:Fictitious preload}

{pstd}
Most forms read preloaded data from attached CSV files ({cmd:pulldata()},
{cmd:search()}). When the real files are not available (they often hold
personal data), every preloaded value is blank, repeats counted from them are
empty and the parts of the form that test them are never simulated. With
{opt fakepreload}, {cmd:ctosim} invents the files that {opt media()} lacks
from the form's own use of them: the files and columns it reads, the keys it
looks up, the choice lists it loads with {cmd:search()} and their filters.
The questions used as keys (a household identifier typed by the enumerator,
for instance) are answered with keys of the invented files, so that the
lookups succeed. The values are invented and only follow the form's use of
the files; they are meant for testing a form or analysis code when the real
preload is not available, never for analysis. Real files present in
{opt media()} are used as they are.

{pstd}
The files are written under {cmd:attachments/} in the output directory, where
they can be read or edited, then reused with {opt media()}. The run report and
the Results window list them on a {bf:Fictitious attachments} line, and
{cmd:r(fakepreload)} returns their names.{p_end}

{phang2}{cmd:. ctosim using "household.xlsx", n(100) fakepreload dofile("import_household.do") replace clear}{p_end}
{phang2}{cmd:. display "`r(fakepreload)'"}{p_end}


{title:Reporting a problem}

{pstd}
Send an e-mail to {browse "mailto:mzenaki@alum.mit.edu?subject=[ctosim] ":mzenaki@alum.mit.edu}
with a subject that starts with {bf:[ctosim]}, for example
{it:[ctosim] error 601 with an XLSForm}. Please include:

{phang2}1. the {cmd:ctosim} command you typed;{p_end}
{phang2}2. the Stata version (type {cmd:about});{p_end}
{phang2}3. the version of ctosim (0.1.0; see the first line of this help file);{p_end}
{phang2}4. the messages {cmd:ctosim} displayed, and {cmd:run-report.txt} from the output directory when there is one;{p_end}
{phang2}5. if possible, the form (or a small form that shows the problem).{p_end}
