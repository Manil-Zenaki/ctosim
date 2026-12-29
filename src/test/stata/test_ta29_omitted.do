version 16.0
do "$CTOSIM_TESTDIR/ta29-results.do"
local f "$CTOSIM_TESTDIR/fixtures"
do "`f'/ta29-form.do" "visit.xlsx" visit
ctosim using "visit.xlsx", n(2) seed(71) saving(withflag) textaudits
ta29_results withflag 2

// The CLI can write files from configuration alone. Stata's two
// optional returns are scoped to the presence of the Stata option.
ctosim using "visit.xlsx", n(2) seed(71) saving(configured) clear ///
    config("`f'/ta29-enabled.json")
ta29_results configured off
ta29_files configured 2

ctosim using "visit.xlsx", n(2) seed(71) saving(ordinary) clear
ta29_results ordinary off
assert strpos(logbook, "https://") == 1
