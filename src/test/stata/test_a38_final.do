version 16.0
args mode
if "`mode'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_a38_final double
    exit
}
do "$CTOSIM_TESTDIR/conditions38-cases.do"

// Same survey and back-check problems, different informational sections.
a38_run base, audit(0 0 0 0) mixed
a38_run more, survey(11 9 12 7) audit(6 4 3 5) mixed
mata: a38_same_final("more")
