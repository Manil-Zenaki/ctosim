version 16.0
do "$CTOSIM_TESTDIR/dates28-log.do"
local f "$CTOSIM_TESTDIR/fixtures"
copy "`f'/dates28_user.do" "custom.do"
log using "custom.smcl", name(d28) smcl replace
ctosim using "`f'/dates28.xml", n(2) seed(191) saving("custom") ///
    dofile("custom.do") clear
log close d28
if _N != 2 error 9
mata: d28_notice("custom.smcl","")
confirm string variable birthday submissiondate
assert custom_day == date(birthday,"DMY",2025)
assert custom_time == clock(submissiondate,"DMYhms",2025)
assert custom_minute == clock(example,"DMYhm",2025)
assert value == string(clock(example,"DMYhm",2025),"%25.0g")
assert fileread("custom.do") == fileread("`f'/dates28_user.do")

log using "plain.smcl", name(d28) smcl replace
ctosim using "`f'/dates28.xml", n(2) seed(191) saving("plain") clear
log close d28
if _N != 2 error 9
mata: d28_notice("plain.smcl","")
confirm string variable birthday submissiondate
