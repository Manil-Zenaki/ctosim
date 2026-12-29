version 16.0
do "$CTOSIM_TESTDIR/dates28-template.do" DMY wide
global D28_CORRECT yes
ctosim using "$CTOSIM_TESTDIR/fixtures/dates28.xml", n(4) seed(109) ///
    saving("scope") dofile("survey import.do") clear
if _N != 4 error 9
assert imported_day == date(raw_birthday,"MDY",2025) & imported_day != .
assert imported_time == clock(raw_submissiondate,"MDYhms",2025) & imported_time != .
assert birthday == . in 1
assert submissiondate == 123456789 in 2

// Compare only non-template expressions and corrections with a direct run
// of the very same file, using the very same CSV.
local caller "`c(pwd)'"
local untouched before_user before_time after_user after_time other_order fieldname original value
keep key `untouched'
foreach v of local untouched {
    rename `v' actual_`v'
}
tempfile observed
save "`observed'"
cd "scope"
run "`caller'/survey import.do"
cd "`caller'"
merge 1:1 key using "`observed'", assert(match) nogen
foreach v of local untouched {
    assert actual_`v' == `v'
}
