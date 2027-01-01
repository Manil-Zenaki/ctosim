version 16.0
args mode
if "`mode'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_a38_template double
    exit
}
do "$CTOSIM_TESTDIR/conditions38-cases.do"

// The importer overwrites r() before ctosim saves the survey results.
a38_run base, audit(0 0 0 0) mixed template
a38_run more, survey(7 6 11 9) audit(2 3 4 5) mixed template results
mata: a38_same_final("more")
