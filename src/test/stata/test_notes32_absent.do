version 16.0
args stage
if "`stage'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_notes32_absent double
    exit
}
do "$CTOSIM_TESTDIR/notes32-cases.do"
do "$CTOSIM_TESTDIR/notes32-log.do"

// Ordinary exported notes alone do not contribute to either diagnostic.
n32_run ordinary 0 - "0 0 0 0 0" "" results export
assert notice__shown == (id == 23)
mata: fp30_final("ordinary", (0,0,0,0))
