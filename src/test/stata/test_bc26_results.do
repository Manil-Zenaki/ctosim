version 16.0
do "$CTOSIM_TESTDIR/bc26-results.do"
local f "$CTOSIM_TESTDIR/fixtures"
mkdir "other forms"
copy "`f'/revisit26.xml" "other forms/contrôle 2.xml"
copy "`f'/revisit26.fields.json" "other forms/contrôle 2.fields.json"
copy "`f'/bc26_half.json" "half sample.json"

ctosim using "`f'/survey26.xml", n(10) seed(427) id(survey_id) ///
    backcheck("other forms/contrôle 2.xml") config("half sample.json") saving("check output")
local n = r(N)
local id "`r(form_id)'"
local wide "`r(wide)'"
local report "`r(report)'"
bc26_results "check output" 5 10 1
assert `n' == 10 & "`id'" == "survey26"
bc26_path "`wide'" "check output/Main interview_WIDE.csv"
bc26_path "`report'" "check output/run-report.txt"

// Compare the entire in-memory survey to an independent plain import.
if _N != 10 error 9
confirm variable survey_id cost quantity baseline
isid survey_id
unab loaded : _all
save "loaded.dta"
import delimited using "`wide'", clear varnames(1) encoding("utf-8") bindquotes(strict)
unab exported : _all
assert "`loaded'" == "`exported'"
cf _all using "loaded.dta"

import delimited using "check output/backcheck/Return visit_WIDE.csv", clear varnames(1)
if _N != 5 error 9
confirm variable recount caller
isid survey_id
merge 1:1 survey_id using "loaded.dta", assert(match using) keep(match) nogen
assert recount != cost

// One enumerator, half of ten interviews, two rate-1 questions per check.
// The skipped exact question adds a third CSV row but no compared difference.
import delimited using "check output/backcheck/differences.csv", clear varnames(1)
if _N != 15 error 9
bysort id: assert _N == 3
isid id variable
assert inlist(variable, "quantity", "recount", "baseline")
assert main_variable == "cost" if variable == "recount"
assert reason == "blank" if variable == "baseline"
