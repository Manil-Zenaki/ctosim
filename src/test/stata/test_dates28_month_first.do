version 16.0
do "$CTOSIM_TESTDIR/dates28-log.do"
do "$CTOSIM_TESTDIR/dates28-template.do" MDY long
global D28_ROWS yes
log using "month.smcl", name(d28) smcl replace
ctosim using "$CTOSIM_TESTDIR/fixtures/dates28.xml", n(10) seed(231) ///
    dofile("survey import.do") saving("aligned") clear
log close d28
if _N != 10 error 9
mata: d28_notice("month.smcl","")
// No day-first retry in an already month-first template. The YMD user
// expression also cannot create a notice or acquire an MDY fallback.
assert day_1 == mdy(3,4,2020) in 1
assert other_order == clock(raw_submissiondate,"YMDhms",2025)
do "$CTOSIM_TESTDIR/dates28-values.do" MDY
