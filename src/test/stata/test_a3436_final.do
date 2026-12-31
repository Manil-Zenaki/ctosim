version 16.0
args mode
if "`mode'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_a3436_final double
    exit
}
do "$CTOSIM_TESTDIR/notices36-log.do"

// Compare each addition separately, with all prior problem types present.
notices36 base, mixed bcblank(0)
notices36 date, mixed blank(6) bcblank(9)
notices36 cols, mixed unknown(7) bcunknown(11)
notices36 both, mixed blank(6) unknown(7) bcblank(9) bcunknown(11)
mata: n32_final("base",5,(1,4,2,3,8))
foreach dir in date cols both {
    mata: notice36_final("`dir'")
}
