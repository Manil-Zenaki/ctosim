version 16.0
args mode
if "`mode'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_a38_sparse double
    exit
}
do "$CTOSIM_TESTDIR/conditions38-cases.do"

// No filter section. Back-check entries fill just the survey's gaps.
a38_run gaps, survey(3 0 0 11) audit(0 6 7 0) notices results
a38_run middle, survey(0 9 8 0) audit(5 0 0 12) older notices results
