version 16.0
args stage
if "`stage'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_a37_counts double
    exit
}
do "$CTOSIM_TESTDIR/never37-cases.do"
// Count entries, even when a repeat also has a correction risk.
never37 single, survey(1) results
never37 many, survey(12) audit(7) mixed results
