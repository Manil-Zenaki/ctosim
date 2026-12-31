version 16.0
args mode
if "`mode'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_a3436_boundaries double
    exit
}
do "$CTOSIM_TESTDIR/notices36-log.do"

// Blocking notes, correction risks, both notices, constraints and repairs
// are adjacent in both forms. The warning count and details still follow.
notices36 mixedrun, mixed blank(6) unknown(7) bcblank(8) bcunknown(9)
mata: n32_sections("mixedrun",2)
mata: f33_notice("mixedrun",3)
// Both style checks create their own copy of the non-error spans.
erase "mixedrun.plain"
mata: notice36_lines("mixedrun",6,7)
