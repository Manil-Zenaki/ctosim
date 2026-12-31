version 16.0
args mode
if "`mode'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_a3436_counts double
    exit
}
do "$CTOSIM_TESTDIR/notices36-cases.do"

// A background question and a bracket reference on that same row are
// separate entries. Each filter counts once, despite two bad columns.
notices36 both, blank(2) unknown(11) results
notices36 dateonly, blank(1) results
notices36 filteronly, unknown(1) results
notices36 neither, results
