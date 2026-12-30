version 16.0
args stage
if "`stage'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_notes32_survey double
    exit
}
do "$CTOSIM_TESTDIR/notes32-cases.do"

// Twenty-one affected submissions still represent a single note.
n32_run one 1 - "0 0 0 0 0" "" results
n32_run dozen 12 - "0 0 0 0 0" "" results
// The previous run's nonzero result must not persist.
n32_run reset 0 - "0 0 0 0 0" "" results
n32_run otherproblems 0 - "1 2 3 4 1" "" results
// The importing do-file replaces r() before ctosim publishes its results.
n32_run withtemplate 2 - "0 0 0 0 0" "" results template
