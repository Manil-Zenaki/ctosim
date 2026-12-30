version 16.0
args stage
if "`stage'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_notes32_final_bc double
    exit
}
do "$CTOSIM_TESTDIR/notes32-cases.do"
do "$CTOSIM_TESTDIR/notes32-log.do"

// Back-check notes alone trigger a summary with zero survey notes.
n32_run other 0 3 "0 0 0 0 0" "0 0 0 0 0" display
mata: n32_final("other", 0, (0,0,0,0,3))
