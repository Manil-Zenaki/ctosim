version 16.0
args mode
if "`mode'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_a3436_no_final double
    exit
}
do "$CTOSIM_TESTDIR/notices36-log.do"

notices36 dateonly, blank(1)
notices36 filteronly, unknown(1)
notices36 both, blank(3) unknown(2) bcblank(4) bcunknown(5)
foreach dir in dateonly filteronly both {
    mata: notice36_no_red("`dir'")
}
