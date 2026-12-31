version 16.0
args stage
if "`stage'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_a37_template double
    exit
}
do "$CTOSIM_TESTDIR/never37-cases.do"
// The template overwrites r() and switches the log on just before it returns.
never37 base, template adjacent audit(0)
never37 risk, survey(7) audit(6) template adjacent results
mata: never37_final("risk")
