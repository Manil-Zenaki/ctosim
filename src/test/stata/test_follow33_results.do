version 16.0
args stage
if "`stage'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_follow33_results double
    exit
}
do "$CTOSIM_TESTDIR/follow33-cases.do"

// Entries count once, regardless of their dependencies or the number of rows.
f33_run calculation q - none direct 1
f33_run repeat r - none direct 1
f33_run combined qrqrqrqrqrqr - none direct 12
f33_run cleared 0 - none direct 0
