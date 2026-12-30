version 16.0
args stage
if "`stage'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_notes32_boundaries double
    exit
}
do "$CTOSIM_TESTDIR/notes32-cases.do"
do "$CTOSIM_TESTDIR/notes32-log.do"

// The ordinary Notes section includes the same field, plus a nonblocking note.
n32_run exported 1 - "0 0 0 0 0" "" display export
confirm variable alert1__final notice__final
mata: n32_sections("exported", 1)
// Repaired blocks can also immediately follow the last blocking entry.
n32_run repaired 2 - "0 0 0 0 1" "" display
mata: n32_sections("repaired", 1)
