version 16.0
args stage
if "`stage'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_follow33_absent double
    exit
}
do "$CTOSIM_TESTDIR/follow33-cases.do"
do "$CTOSIM_TESTDIR/follow33-log.do"

// An ordinary report still returns a numeric zero and has no notice.
f33_run clean 0 - none direct 0
mata: f33_notice("clean", 0)
f33_run problems 0 0 mixed direct 0 8
mata: f33_notice("problems", 0)
