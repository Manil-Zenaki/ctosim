version 16.0
args stage
if "`stage'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_notes32_template double
    exit
}
do "$CTOSIM_TESTDIR/notes32-cases.do"
do "$CTOSIM_TESTDIR/notes32-log.do"

// The tail log starts inside the template, after it replaces r().
n32_run imported 2 - "0 0 0 0 0" "" display template
assert imported_by_a6_template == 1
mata: n32_final("imported", 2, (0,0,0,0))
