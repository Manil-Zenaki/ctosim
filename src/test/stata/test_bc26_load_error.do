version 16.0
do "$CTOSIM_TESTDIR/helpers.do"
global CT_TEST_WORK "`c(pwd)'"
ct_memory
copy "$CTOSIM_TESTDIR/fixtures/revisit26.xml" "no catalog.xml"
// The path itself is valid. Spec 10 assigns a loading failure exit 1.
capture noisily ctosim using "$CTOSIM_TESTDIR/fixtures/survey26.xml", ///
    n(1) seed(37) clear backcheck("no catalog.xml") saving(incomplete)
local rc = _rc
assert `rc' == 498
ct_memory_unchanged
