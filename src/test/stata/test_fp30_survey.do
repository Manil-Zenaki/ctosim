version 16.0
args mode
if "`mode'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_fp30_survey double
    exit
}
do "$CTOSIM_TESTDIR/fp30-cases.do"

// An optional empty list counts even without the optional detail lines.
fp30_run optional "0 1 0 0 0" - absent 0

// ORDER alone, then ORDER and RETURN without a single actual erasure.
fp30_run risk "0 0 1 0 0" - absent 0
fp30_run returnrisk "0 0 2 0 0" - absent 2

// Distinct title counts, independent of submissions and repeated causes.
fp30_run mixed "1 2 3 4 1" - absent 2
fp30_run many "0 12 0 0 0" - absent 0

// Do not carry counts into a later report lacking both new sections.
fp30_run older "1 0 0 2 0" - absent 0
fp30_run clearcounts "0 0 0 0 0" - absent 0
