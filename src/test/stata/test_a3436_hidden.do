version 16.0
args mode
if "`mode'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_a3436_hidden double
    exit
}
do "$CTOSIM_TESTDIR/notices36-log.do"

// Include the last sections before Files and the ones between red sections.
notices36 last, blank(2) unknown(1)
notices36 middle, mixed blank(4) unknown(5) bcblank(2) bcunknown(6)
mata: notice36_hidden("last")
mata: notice36_hidden("middle")
