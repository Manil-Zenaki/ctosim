version 16.0
args mode
if "`mode'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_a38_single double
    exit
}
do "$CTOSIM_TESTDIR/conditions38-cases.do"

// Each title can stand alone, even at the very end of the survey section.
a38_run missing, survey(1 0 0 0) notices results
a38_run repeated, survey(0 1 0 0) notices results
a38_run later, survey(0 0 1 0) notices results
a38_run multiple, survey(0 0 0 1) notices results
