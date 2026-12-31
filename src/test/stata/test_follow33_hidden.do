version 16.0
args stage
if "`stage'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_follow33_hidden double
    exit
}
do "$CTOSIM_TESTDIR/follow33-cases.do"
do "$CTOSIM_TESTDIR/follow33-log.do"

f33_run alone qr -
mata: f33_hidden(fp30_output("alone"))
f33_run other 0 rq
mata: f33_hidden(fp30_output("other"))
mata: f33_notice("other", 0)
