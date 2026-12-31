version 16.0
args stage
if "`stage'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_a37_absent double
    exit
}
do "$CTOSIM_TESTDIR/never37-cases.do"
// A new run without the section must reset the previous result.
never37 first, survey(6)
never37 none, results
mata: never37_notice("none",0)
never37 both, audit(0) mixed results
mata: never37_notice("both",0)
