version 16.0
args mode
if "`mode'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_a38_no_final double
    exit
}
do "$CTOSIM_TESTDIR/conditions38-cases.do"

// Information alone must not trigger a form-problems message.
a38_run surveyonly, survey(2 3 4 5)
mata: a38_no_final("surveyonly")
a38_run both, survey(1 1 1 1) audit(4 5 6 7) older
mata: a38_no_final("both")
