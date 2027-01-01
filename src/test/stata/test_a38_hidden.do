version 16.0
args mode
if "`mode'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_a38_hidden double
    exit
}
do "$CTOSIM_TESTDIR/conditions38-cases.do"

// No titles, expressions, advice or diagnostic details from either form.
a38_run details, survey(2 1 4 3) audit(1 2 3 4) mixed
mata: a38_hidden("details")
