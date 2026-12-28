version 16.0
args mode
if "`mode'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_bc26_arguments double
    exit
}
do "$CTOSIM_TESTDIR/helpers.do"
ct_fixture
ct_memory
mkdir "check forms"
copy "$CTOSIM_TESTDIR/fixtures/revisit26.xml" "check forms/second form.XmL"
copy "$CTOSIM_TESTDIR/fixtures/revisit26.fields.json" "check forms/second form.fields.json"
copy "$CTOSIM_TESTDIR/fixtures/form.xlsx" "check forms/second form.XlSx"

// Force a simulator failure after it records argv. No report is needed.
foreach ext in XmL XlSx {
    ct_scenario 1
    capture noisily ctosim using "input files/survey.xml", clear ///
        backcheck("check forms/second form.`ext'") n(7) seed(42) ///
        config("$CTOSIM_TESTDIR/fixtures/bc26_half.json") saving("output files") id(survey_id)
    local rc = _rc
    ct_invoked
    ct_argument "--backcheck" "check forms/second form.`ext'"
    ct_argument "--id" "survey_id"
    ct_argument "-c" "$CTOSIM_TESTDIR/fixtures/bc26_half.json"
    assert `rc' == 498
    ct_memory_unchanged
}

ct_scenario 1
capture noisily ctosim using "input files/survey.xml", clear
local rc = _rc
ct_invoked
assert `rc' == 498
ct_absent "$CT_TEST_WORK/arguments.txt" "--backcheck"
