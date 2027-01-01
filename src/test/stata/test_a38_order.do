version 16.0
args mode
if "`mode'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_a38_order double
    exit
}
do "$CTOSIM_TESTDIR/conditions38-cases.do"

// The unknown-column notice must precede four distinct informational lines.
a38_run sequence, survey(12 9 3 7) audit(1 4 11 6) older space notices
a38_run alone, survey(8 11 12 10) notices
