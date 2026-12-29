version 16.0
do "$CTOSIM_TESTDIR/ta29-results.do"
local f "$CTOSIM_TESTDIR/fixtures"
do "`f'/ta29-form.do" "main.xlsx" main "p=0"
do "`f'/ta29-form.do" "followup.xlsx" followup "p=100"

// The report has a backcheck/media entry and no survey media entry.
ctosim using "main.xlsx", n(8) seed(356) saving(paired) textaudits ///
    backcheck("followup.xlsx") config("`f'/ta29-config.json")
local checked = r(backchecks)
local bcwide "`r(bcwide)'"
ta29_results paired 0
assert _N == 8
assert missing(logbook)
assert `checked' == 4
import delimited using "`bcwide'", varnames(1) clear
assert _N == 4
ta29_files "paired/backcheck" 4
