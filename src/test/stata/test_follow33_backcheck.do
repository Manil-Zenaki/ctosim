version 16.0
args stage
if "`stage'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_follow33_backcheck double
    exit
}
do "$CTOSIM_TESTDIR/follow33-cases.do"

// A back-check risk alone is neither a survey risk nor a form problem.
f33_run only 0 rqr none direct 0 0
f33_run survey rq 0 none direct 2 0
// Two blocking notes and one constraint on the back-check still count.
f33_run back 0 qrrq bc direct 0 3
// 2 errors + 1 empty choice + 1 lost answer + 2 constraints + 2 notes.
f33_run both qrqrrqr qrqr mixed direct 7 8
