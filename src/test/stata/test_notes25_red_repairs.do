version 16.0
do "$CTOSIM_TESTDIR/notes25-log.do"
// Repairs alone must also terminate either red section without exportnotes.
n25_case fixerrors 1 0 1 0
n25_case fixunsat  0 1 1 0
