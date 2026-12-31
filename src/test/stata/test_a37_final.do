version 16.0
args stage
if "`stage'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_a37_final double
    exit
}
do "$CTOSIM_TESTDIR/never37-cases.do"
// Compare the entire red suffix after an ordinary import.
never37 base, audit(0) mixed
never37 risk, survey(12) audit(7) mixed
mata: never37_final("risk")
