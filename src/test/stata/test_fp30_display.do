version 16.0
args mode
if "`mode'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_fp30_display double
    exit
}
do "$CTOSIM_TESTDIR/fp30-cases.do"
do "$CTOSIM_TESTDIR/fp30-log.do"

// Both sets of titles and all their detail lines, with repairs on both sides.
fp30_run combined "1 2 3 1 1" "2 3 4 2 2" display 2
mata: fp30_sections("combined", 8)

// No FORM ERRORS anchor. Stop at Files or at the ordinary back-check section.
fp30_run first "0 2 3 0 0" - display 2
mata: fp30_sections("first", 2)
fp30_run adjacent "0 0 2 0 0" "0 2 0 0 0" display 2
mata: fp30_sections("adjacent", 2)

// Back-check alone and no unsatisfied constraints before repaired blocks.
fp30_run checkonly "0 0 0 0 0" "0 1 1 0 1" display 2
mata: fp30_sections("checkonly", 2)

// Examine the entire output, including any non-red text before the warnings.
fp30_run repairs "0 0 0 0 1" "0 0 0 0 2" display 2
mata: fp30_sections("repairs", 0)
