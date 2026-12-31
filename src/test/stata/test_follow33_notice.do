version 16.0
args stage
if "`stage'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_follow33_notice double
    exit
}
do "$CTOSIM_TESTDIR/follow33-cases.do"
do "$CTOSIM_TESTDIR/follow33-log.do"

// The literal phrase also applies to a single entry. Exercise paths with spaces.
f33_run "one risk" q -
mata: f33_notice("one risk", 1)
f33_run "repeat only" r -
mata: f33_notice("repeat only", 1)
f33_run "mixed risks" qrqrqrqrqrqr qrq mixed
mata: f33_notice("mixed risks", 12)
