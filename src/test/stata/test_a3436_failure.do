version 16.0
args mode
if "`mode'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_a3436_failure double
    exit
}
do "$CTOSIM_TESTDIR/notices36-log.do"

// Only output after the failing template is logged. No r() contract here.
notices36 base, mixed bcblank(0) failure
notices36 both, mixed blank(6) unknown(7) bcblank(9) bcunknown(11) failure
mata: notice36_final("both")
