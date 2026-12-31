version 16.0
args stage
if "`stage'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_follow33_failure double
    exit
}
do "$CTOSIM_TESTDIR/follow33-cases.do"
do "$CTOSIM_TESTDIR/follow33-log.do"

// Compare the final message before the import template's error 459 escapes.
f33_run base 0 0 mixed failure
f33_run risk qrrqrqr rrqr mixed failure
mata: n32_final("risk", 5, (1,4,2,3,8), 1)
mata: f33_same_final("risk")
