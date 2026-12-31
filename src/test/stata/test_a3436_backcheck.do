version 16.0
args mode
if "`mode'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_a3436_backcheck double
    exit
}
do "$CTOSIM_TESTDIR/notices36-cases.do"

notices36 audit, bcblank(4) bcunknown(5) results
notices36 separate, blank(2) unknown(3) bcblank(6) bcunknown(7) results
notices36 opposite, blank(1) bcunknown(2) constraint results
notices36 reverse, unknown(1) bcblank(2) results
