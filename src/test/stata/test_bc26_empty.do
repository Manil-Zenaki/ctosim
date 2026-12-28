version 16.0
do "$CTOSIM_TESTDIR/bc26-results.do"
do "$CTOSIM_TESTDIR/bc26-log.do"
local f "$CTOSIM_TESTDIR/fixtures"

// An actual refusal leaves no eligible interview, even at share 1.
log using "empty.smcl", smcl name(empty)
ctosim using "`f'/survey26.xml", n(1) seed(57) config("`f'/bc26_none.json") ///
    backcheck("`f'/revisit26.xml") saving(none)
bc26_results none 0 0 0
log close empty
if _N != 1 error 9
assert quantity == 0
bc26_header_only "none/backcheck/differences.csv"
mata: bc26_summary("empty.smcl", "0", "0", 0)
