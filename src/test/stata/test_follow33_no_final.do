version 16.0
args stage
if "`stage'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_follow33_no_final double
    exit
}
do "$CTOSIM_TESTDIR/follow33-cases.do"
do "$CTOSIM_TESTDIR/follow33-log.do"

// Neither form's risks, separately or together, trigger a final problem message.
f33_run base 0 0
f33_run main qr 0
f33_run back 0 rq
f33_run both qr rq
foreach dir in main back both {
    mata: fp30_final("`dir'", (0,0,0,0,0))
    mata: f33_same_final("`dir'")
}
f33_run solo qr -
mata: fp30_final("solo", (0,0,0,0))
