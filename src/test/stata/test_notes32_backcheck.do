version 16.0
args stage
if "`stage'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_notes32_backcheck double
    exit
}
do "$CTOSIM_TESTDIR/notes32-cases.do"

// Only the back-check has blocking notes. A clean back-check then contributes zero.
n32_run onlybc 0 12 "0 0 0 0 0" "0 0 0 0 0" 12
n32_run onlymain 3 0 "0 0 0 0 0" "0 0 0 0 0" 0
