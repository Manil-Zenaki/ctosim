version 16.0
do "$CTOSIM_TESTDIR/ta29-results.do"
do "$CTOSIM_TESTDIR/ta29-display.do"
do "$CTOSIM_TESTDIR/fixtures/ta29-form.do" "sample.xlsx" sample "p=50"
local out "ctosim-out/sample"
log using "partial.smcl", smcl name(partial)
ctosim using "sample.xlsx", n(101) seed(9721) textaudits
local k = r(textaudits)
ta29_results "`out'" `k'
log close partial
assert _N == 101
assert inrange(`k', 1, 100)
ta29_files "`out'" `k'
quietly count if logbook == ""
assert r(N) == 101 - `k'
mata: ta29_display("partial.smcl", "ctosim-out/sample", `k')
tempfile first
save "`first'"

// Repeat from the converted form. The same seed must pick the same
// submissions and preserve all the data, including blank audit cells.
ctosim using "`out'/form.xml", n(101) seed(9721) textaudits saving(replay) clear
ta29_results replay `k'
assert _N == 101
ta29_files replay `k'
cf _all using "`first'"
