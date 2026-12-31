version 16.0
args mode
if "`mode'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_a3436_absent double
    exit
}
do "$CTOSIM_TESTDIR/notices36-log.do"

// Back-check entries alone must not cause a notice or a red ending.
notices36 none
notices36 audit, bcblank(3) bcunknown(4)
foreach dir in none audit {
    mata: notice36_lines("`dir'",0,0)
    mata: notice36_hidden("`dir'")
    mata: notice36_no_red("`dir'")
}
