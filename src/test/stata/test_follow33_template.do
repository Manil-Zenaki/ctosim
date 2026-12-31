version 16.0
args stage
if "`stage'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_follow33_template double
    exit
}
do "$CTOSIM_TESTDIR/follow33-cases.do"
do "$CTOSIM_TESTDIR/follow33-log.do"

// After template work that replaces r(), only the back-check has real problems.
f33_run base 0 0 bc template
f33_run risk qrrq qrrqr bc template 4 3
mata: n32_final("risk", 0, (0,0,0,0,3))
mata: f33_same_final("risk")
