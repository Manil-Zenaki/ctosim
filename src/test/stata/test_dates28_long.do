version 16.0
do "$CTOSIM_TESTDIR/dates28-template.do" DMY long
global D28_ROWS yes
ctosim using "$CTOSIM_TESTDIR/fixtures/dates28.xml", n(10) seed(44) ///
    saving("long results") dofile("survey import.do") clear
if _N != 10 error 9
do "$CTOSIM_TESTDIR/dates28-values.do" DMY
// Cross-check the values against the long main CSV independently of
// anything the template did to the original strings.
preserve
insheet using "long results/Date survey.csv", names clear
keep key submissiondate birthday appointment
foreach v in submissiondate birthday appointment {
    rename `v' csv_`v'
}
tempfile longrows
save "`longrows'"
restore
merge 1:1 key using "`longrows'", assert(match) nogen
assert birthday == date(csv_birthday,"MDY",2025)
assert submissiondate == clock(csv_submissiondate,"MDYhms",2025)
assert appointment == clock(csv_appointment,"MDYhms",2025)
