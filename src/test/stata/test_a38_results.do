version 16.0
args mode
if "`mode'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_a38_results double
    exit
}
do "$CTOSIM_TESTDIR/conditions38-cases.do"

// Counts are per entry, independent of the number of details or older notices.
a38_run totals, survey(12 9 3 7) audit(1 4 11 6) mixed results
