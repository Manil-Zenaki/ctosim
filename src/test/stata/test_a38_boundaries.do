version 16.0
args mode
if "`mode'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_a38_boundaries double
    exit
}
do "$CTOSIM_TESTDIR/conditions38-cases.do"

// The four sections sit between actual problems. Resume red output at
// unsatisfied constraints and leave the existing warnings intact.
a38_run edges, survey(1 3 2 4) audit(4 2 3 1) adjacent
mata: n32_sections("edges",2)
mata: a38_notices("edges",(0,1,3,2,4))
