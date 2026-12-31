version 16.0
args mode
if "`mode'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_a3436_unknown double
    exit
}
do "$CTOSIM_TESTDIR/notices36-log.do"

notices36 one, unknown(1) space
mata: notice36_lines("one with spaces",0,1)
notices36 many, unknown(13) bcblank(4) bcunknown(3)
mata: notice36_lines("many",0,13)
