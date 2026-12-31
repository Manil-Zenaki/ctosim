version 16.0
args stage
if "`stage'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_a37_boundaries double
    exit
}
do "$CTOSIM_TESTDIR/never37-cases.do"
// Sandwich each new section between blocking notes and constraints.
never37 near, survey(2) audit(3) adjacent
mata: never37_hidden("near")
// n32_sections builds its own visible copy from the same SMCL log.
erase "near.visible"
mata: n32_sections("near",2)
mata: never37_notice("near",2)
