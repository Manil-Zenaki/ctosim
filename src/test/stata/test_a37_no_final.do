version 16.0
args stage
if "`stage'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_a37_no_final double
    exit
}
do "$CTOSIM_TESTDIR/never37-cases.do"
never37 alone, survey(3)
mata: never37_quiet("alone")
never37 both, survey(6) audit(4)
mata: never37_quiet("both")
