version 16.0
do "$CTOSIM_TESTDIR/dates28-log.do"
local f "$CTOSIM_TESTDIR/fixtures"
copy "`f'/dates28_day_only.do" "days.do"
log using "days.smcl", name(d28) smcl replace
ctosim using "`f'/dates28.xml", n(1) seed(911) saving("days") ///
    dofile("days.do") clear
log close d28
if _N != 1 error 9
// Only the date loop determines the notice. The other date-time
// columns stay strings, even though one is used by a user expression.
mata: d28_notice("days.smcl","ymd")
confirm string variable submissiondate appointment
assert custom == clock(submissiondate,"DMYhms",2025)
assert birthday == date(text_day,"MDY",2025) & birthday != .
