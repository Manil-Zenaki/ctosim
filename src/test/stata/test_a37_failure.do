version 16.0
args stage
if "`stage'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_a37_failure double
    exit
}
do "$CTOSIM_TESTDIR/never37-cases.do"
// The final message still precedes the template's error 459.
never37 base, failure adjacent audit(0)
never37 risk, survey(7) audit(6) failure adjacent
mata: never37_final("risk")
