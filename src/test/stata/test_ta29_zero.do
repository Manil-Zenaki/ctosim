version 16.0
do "$CTOSIM_TESTDIR/ta29-results.do"
local form "$CTOSIM_TESTDIR/fixtures/ta29-form.do"
do "`form'" "all.xlsx" everyone "p=100"
do "`form'" "none.xlsx" nobody "p=0"
ctosim using "all.xlsx", n(3) seed(794) textaudits saving(reused)
ta29_results reused 3
ta29_files reused 3

// Old media and a previous positive return must not count as new files.
// An entirely empty column can be numeric under Stata's type guessing.
ctosim using "none.xlsx", n(3) seed(794) textaudits saving(reused) replace clear
ta29_results reused 0
assert _N == 3
confirm variable logbook
assert missing(logbook)
