version 16.0
args stage
if "`stage'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_a37_single double
    exit
}
do "$CTOSIM_TESTDIR/never37-cases.do"
never37 single, survey(1) space
mata: never37_notice("single with spaces",1)
mata: never37_hidden("single with spaces")
