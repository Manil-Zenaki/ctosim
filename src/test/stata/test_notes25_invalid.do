version 16.0
do "$CTOSIM_TESTDIR/notes25-data.do"
global CT_TEST_WORK "`c(pwd)'"
local f "$CTOSIM_TESTDIR/fixtures"
ct_memory
foreach mode in alone withflag {
    local flag = cond("`mode'" == "alone", "", "exportnotes")
    log using "`mode'.log", text name(badconfig)
    capture noisily ctosim using "`f'/notes25.xml", config("`f'/notes25_bad.json") `flag' clear
    local rc = _rc
    log close badconfig
    assert `rc' == 498
    ct_memory_unchanged
    ct_contains "`mode'.log" "exportNotes"
}
