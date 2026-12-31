version 16.0
args mode
if "`mode'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_a3436_blank double
    exit
}
do "$CTOSIM_TESTDIR/notices36-log.do"

notices36 one, blank(1) space
mata: notice36_lines("one with spaces",1,0)
notices36 many, blank(12) bcblank(2) bcunknown(3)
mata: notice36_lines("many",12,0)
