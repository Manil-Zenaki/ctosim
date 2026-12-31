version 16.0
args stage
if "`stage'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_a37_backcheck double
    exit
}
do "$CTOSIM_TESTDIR/never37-cases.do"
// The only section belongs to the back-check.
never37 audit, audit(11) results
mata: never37_notice("audit",0)
mata: never37_hidden("audit")
mata: never37_quiet("audit")
