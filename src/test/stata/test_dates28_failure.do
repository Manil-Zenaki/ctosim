version 16.0
local caller "`c(pwd)'"
do "$CTOSIM_TESTDIR/dates28-template.do" DMY long
copy "survey import.do" "original.do"
global D28_ERROR yes
capture noisily ctosim using "$CTOSIM_TESTDIR/fixtures/dates28.xml", ///
    n(3) seed(441) saving("failed import") dofile("survey import.do") clear
local rc = _rc
if `rc' != 459 error 9
if "`c(pwd)'" != "`caller'" error 9
if _N != 1 error 9
assert fileread("survey import.do") == fileread("original.do")
assert birthday == date(raw_birthday,"MDY",2025) & birthday != .
assert submissiondate == clock(raw_submissiondate,"MDYhms",2025) & submissiondate != .
do "$CTOSIM_TESTDIR/dates28-files.do" "failed import"
