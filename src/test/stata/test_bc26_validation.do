version 16.0
args mode
if "`mode'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_bc26_validation double
    exit
}
do "$CTOSIM_TESTDIR/helpers.do"
ct_fixture
ct_memory

program define bc26_reject
    args bc expected
    ct_scenario 1
    capture noisily ctosim using "input files/survey.xml", backcheck("`bc'") clear
    local rc = _rc
    assert `rc' == `expected'
    ct_not_invoked
    ct_memory_unchanged
end

// The survey's directory contains survey.xml. The caller's does not.
bc26_reject "survey.xml" 601
bc26_reject "input files/no such form.xlsx" 601
foreach ext in xls xml.bak xlsx.csv {
    copy "input files/survey.xml" "wrong suffix.`ext'"
    bc26_reject "wrong suffix.`ext'" 198
}
copy "input files/survey.xml" "no extension"
bc26_reject "no extension" 198
