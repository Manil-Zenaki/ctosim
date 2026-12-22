version 16.0
do "$CTOSIM_TESTDIR/repairs24-help.do"

// Each row is one help section. Scattered mentions cannot substitute
// for a section that contains the whole explanation and its example.
mata: assert(any(rowsum(r24_found) :== cols(r24_found)))
