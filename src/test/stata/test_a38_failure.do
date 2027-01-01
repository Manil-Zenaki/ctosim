version 16.0
args mode
if "`mode'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_a38_failure double
    exit
}
do "$CTOSIM_TESTDIR/conditions38-cases.do"

// A failing template still ends with the same red summary and error 459.
a38_run base, audit(0 0 0 0) mixed failure
a38_run more, survey(9 11 7 6) audit(5 4 3 2) mixed failure
mata: a38_same_final("more")
