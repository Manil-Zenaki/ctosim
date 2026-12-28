version 16.0
do "$CTOSIM_TESTDIR/bc26-results.do"
local f "$CTOSIM_TESTDIR/fixtures"
local before = c(pwd)
copy "`f'/bc26_import.do" "my import.do"
ctosim using "`f'/survey26.xml", n(7) seed(903) id(survey_id) ///
    backcheck("`f'/revisit26.xml") config("`f'/bc26_half.json") dofile("my import.do")
bc26_results "ctosim-out/survey26" 4 8 1
assert c(pwd) == "`before'"
if _N != 7 error 9
unab loaded : _all
assert "`loaded'" == "survey_id imported_cost"
assert !missing(imported_cost)
isid survey_id
