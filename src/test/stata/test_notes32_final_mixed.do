version 16.0
args stage
if "`stage'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_notes32_final_mixed double
    exit
}
do "$CTOSIM_TESTDIR/notes32-cases.do"
do "$CTOSIM_TESTDIR/notes32-log.do"

// All counts differ. The label order below is errors, constraints,
// empty choices, erased answers, then the aggregate for the back-check.
n32_run combined 12 2 "1 3 4 2 1" "1 1 1 1 3" display
mata: n32_final("combined", 12, (1,2,3,4,6))
n32_run nonotes 0 - "0 0 0 1 0" "" display
mata: n32_final("nonotes", 0, (0,1,0,0))
