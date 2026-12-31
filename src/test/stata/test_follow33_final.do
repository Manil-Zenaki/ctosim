version 16.0
args stage
if "`stage'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_follow33_final double
    exit
}
do "$CTOSIM_TESTDIR/follow33-cases.do"
do "$CTOSIM_TESTDIR/follow33-log.do"

f33_run base 0 0 mixed
f33_run risk qrqrqrqrqrqr qrqrqrq mixed
mata: n32_final("risk", 5, (1,4,2,3,8))
mata: f33_same_final("risk")
