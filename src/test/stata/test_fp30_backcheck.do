version 16.0
args mode
if "`mode'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_fp30_backcheck double
    exit
}
do "$CTOSIM_TESTDIR/fp30-cases.do"

// Require the result even if every title is absent or only repairs exist.
fp30_run clean "0 0 0 0 0" "0 0 0 0 0" 0 0
fp30_run repairs "0 2 1 0 0" "0 0 0 0 3" 0 2

// Each of the four titles contributes independently, including older problems.
fp30_run blocking "0 0 0 0 0" "2 0 0 0 0" 2 0
fp30_run nochoices "0 0 0 0 0" "0 3 0 0 0" 3 0
fp30_run erased "0 0 0 0 0" "0 0 4 0 0" 4 0
fp30_run unmet "0 0 0 0 0" "0 0 0 1 0" 1 0

// Survey and back-check have different values in every section.
fp30_run both "1 2 3 4 1" "2 4 5 1 3" 12 2
fp30_run offagain "0 1 2 0 0" - absent 0
