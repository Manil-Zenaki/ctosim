version 16.0
args mode
if "`mode'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_fp30_import double
    exit
}
do "$CTOSIM_TESTDIR/fp30-cases.do"
do "$CTOSIM_TESTDIR/fp30-log.do"

// A successful do-file replaces the data and r(). Counts must survive it.
fp30_run loaded "0 2 3 0 0" "0 1 3 0 1" 4 2 success
assert _N == 2 & imported_by_a6_template == 1
mata: fp30_final("loaded", (0,0,2,3,4))

// No r() contract on failure. The new problem must still be shown before 459.
fp30_run failed "0 0 0 0 0" "0 0 1 0 0" display 0 _failure
assert template_partial == 73
mata: fp30_final("failed", (0,0,0,0,1), 1)
