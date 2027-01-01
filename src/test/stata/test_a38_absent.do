version 16.0
args mode
if "`mode'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_a38_absent double
    exit
}
do "$CTOSIM_TESTDIR/conditions38-cases.do"

// A fresh clean run and a clean run after all four sections.
a38_run fresh, results notices
a38_run populated, survey(2 3 4 5)
a38_run reset, older results notices
