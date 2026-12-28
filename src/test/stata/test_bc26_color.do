version 16.0
do "$CTOSIM_TESTDIR/bc26-log.do"
local f "$CTOSIM_TESTDIR/fixtures"
log using "problems.smcl", smcl name(problems)
ctosim using "`f'/sections25.xml", n(2) seed(27) saving(problems) ///
    config("`f'/sections25_unsat.json") backcheck("`f'/revisit26.xml")
local unsat = r(unsatisfied)
log close problems
assert `unsat' > 0
mata: bc26_color("problems/run-report.txt", "problems.smcl", 1)
