version 16.0
do "$CTOSIM_TESTDIR/ta29-results.do"
do "$CTOSIM_TESTDIR/ta29-display.do"
local f "$CTOSIM_TESTDIR/fixtures"
do "`f'/ta29-form.do" "main.xlsx" main "p=100"
do "`f'/ta29-form.do" "return visit.xlsx" followup "eventlog"

// Distinct counts catch taking the last report line or summing both.
log using "both.smcl", smcl name(both)
ctosim using "main.xlsx", n(12) seed(931) saving("two forms") textaudits ///
    backcheck("return visit.xlsx") config("`f'/ta29-config.json")
local checked = r(backchecks)
local bcwide "`r(bcwide)'"
ta29_results "two forms" 12
log close both
assert _N == 12
ta29_files "two forms" 12
mata: ta29_display("both.smcl", "two forms", 12)

assert `checked' == 6
import delimited using "`bcwide'", varnames(1) clear
assert _N == 6
ta29_files "two forms/backcheck" 6
