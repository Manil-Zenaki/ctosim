version 16.0
args stage
if "`stage'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_a37_bc_final double
    exit
}
do "$CTOSIM_TESTDIR/never37-cases.do"
// One real back-check problem still triggers the same final message.
never37 base, audit(0) bcproblem
never37 risk, audit(8) bcproblem results
mata: never37_final("risk")
