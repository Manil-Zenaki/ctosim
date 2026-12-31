version 16.0
args stage
if "`stage'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_a37_notice double
    exit
}
do "$CTOSIM_TESTDIR/never37-cases.do"
// Neighboring notices and the back-check have distinct counts.
never37 many, survey(12) audit(7) mixed
mata: never37_notice("many",12)
// f33_notice builds its own copy with error spans suppressed.
erase "many.plain"
mata: f33_notice("many",3)
