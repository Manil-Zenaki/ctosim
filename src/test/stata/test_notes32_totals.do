version 16.0
args stage
if "`stage'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_notes32_totals double
    exit
}
do "$CTOSIM_TESTDIR/notes32-cases.do"

// Different totals for the two forms. Exclude the repairs on both sides.
// Back-check problems = 1 error + 2 empty + 3 erased + 4 unsatisfied + 6 notes.
n32_run totals 5 6 "2 3 1 4 2" "1 2 3 4 7" 16
