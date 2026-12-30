version 16.0
args stage
if "`stage'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_notes32_sections double
    exit
}
do "$CTOSIM_TESTDIR/notes32-cases.do"
do "$CTOSIM_TESTDIR/notes32-log.do"

// Erased answers immediately precede the notes, constraints immediately follow.
// Check repeated lines, abbreviated entries and the separate back-check block.
n32_run adjacent 3 2 "1 1 1 1 1" "1 1 1 1 1" display
mata: n32_sections("adjacent", 2)
n32_run bclast 0 1 "0 0 0 0 0" "0 0 0 0 0" display
mata: n32_sections("bclast", 1)
