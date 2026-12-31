version 16.0
args stage
if "`stage'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_follow33_boundaries double
    exit
}
do "$CTOSIM_TESTDIR/follow33-cases.do"
do "$CTOSIM_TESTDIR/follow33-log.do"

// The new section follows blocking notes and precedes constraints on both forms.
f33_run adjacent qr rqrr mixed
mata: n32_sections("adjacent", 2)
// n32_sections already preserved the field references in this log.
mata: f33_hidden(n25_output("adjacent.visible"))
mata: f33_notice("adjacent", 2)
