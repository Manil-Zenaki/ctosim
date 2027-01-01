version 16.0
args mode
if "`mode'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_a38_bc_final double
    exit
}
do "$CTOSIM_TESTDIR/conditions38-cases.do"

// A real back-check problem is the only reason for the red message.
a38_run base, audit(0 0 0 0) bcproblem
a38_run more, audit(7 8 9 10) bcproblem
mata: a38_same_final("more")
a38_run main, survey(2 3 4 5) audit(0 0 0 0) bcproblem
mata: a38_same_final("main")
