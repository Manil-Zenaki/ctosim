version 16.0
args mode
if "`mode'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_fp30_final double
    exit
}
do "$CTOSIM_TESTDIR/fp30-cases.do"
do "$CTOSIM_TESTDIR/fp30-log.do"

// Each new result alone triggers the final alert, even with no warnings.
fp30_run optional "0 1 0 0 0" - display 0
mata: fp30_final("optional", (0,0,1,0))
fp30_run atrisk "0 0 2 0 0" - display 0
mata: fp30_final("atrisk", (0,0,0,2))
fp30_run revisit "0 0 0 0 0" "2 0 0 3 2" display 0
mata: fp30_final("revisit", (0,0,0,0,5))

// The last message gives all applicable counts and the survey report path.
fp30_run "both forms" "1 2 3 4 1" "2 4 5 1 3" display 2
mata: fp30_final("both forms", (1,4,2,3,12))

// No false alarm for repairs, with or without backcheck().
fp30_run repaired "0 0 0 0 2" - display 2
mata: fp30_final("repaired", (0,0,0,0))
fp30_run fixed "0 0 0 0 1" "0 0 0 0 2" display 0
mata: fp30_final("fixed", (0,0,0,0,0))
