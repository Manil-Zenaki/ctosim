version 16.0
args mode
if "`mode'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_a3436_template double
    exit
}
do "$CTOSIM_TESTDIR/notices36-log.do"

// The only real problem is in the back-check. The template replaces r().
notices36 base, constraint bcblank(0) template
notices36 both, constraint blank(3) unknown(4) bcblank(5) bcunknown(6) template
mata: notice36_final("both")
notices36 saved, mixed blank(6) unknown(7) bcblank(9) bcunknown(11) template results
