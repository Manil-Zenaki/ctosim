version 16.0
args mode
if "`mode'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_bc26_xlsx real_configured_python
    exit
}
do "$CTOSIM_TESTDIR/bc26-results.do"
local f "$CTOSIM_TESTDIR/fixtures"
copy "`f'/form.xlsx" "second form.xlsx"

// Conversion is needed even though the main form is already XML.
// quantity is shared, but this workbook has no username or shared id.
ctosim using "`f'/survey26.xml", backcheck("second form.xlsx") id(survey_id) ///
    config("`f'/bc26_equal.json") n(3) seed(918) saving(mixed)
bc26_results mixed 3 0 0 "Stata survey"
if _N != 3 error 9
confirm variable cost survey_id
confirm file "mixed/backcheck/form.xml"
confirm file "mixed/backcheck/form.fields.json"

// The option also works when both forms require conversion.
ctosim using "`f'/form.xlsx", backcheck("second form.xlsx") clear ///
    config("`f'/bc26_equal.json") n(2) seed(919) saving(both)
bc26_results both 2 0 0 "Stata survey"
if _N != 2 error 9
confirm variable answer quantity
confirm file "both/form.xml"
confirm file "both/backcheck/form.xml"
