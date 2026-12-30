version 16.0
args stage
if "`stage'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_notes32_template_error double
    exit
}
do "$CTOSIM_TESTDIR/notes32-cases.do"
do "$CTOSIM_TESTDIR/notes32-log.do"

// Require the last red message even when the template raises error 459.
n32_run failed 1 - "0 0 0 0 0" "" display failure
assert template_partial == 73
mata: n32_final("failed", 1, (0,0,0,0), 1)
