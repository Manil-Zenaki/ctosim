version 16.0
args stage
if "`stage'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_notes32_final double
    exit
}
do "$CTOSIM_TESTDIR/notes32-cases.do"
do "$CTOSIM_TESTDIR/notes32-log.do"

// No other problem can trigger this message. All other counts must be shown.
n32_run alone 1 - "0 0 0 0 0" "" display
mata: n32_final("alone", 1, (0,0,0,0))
