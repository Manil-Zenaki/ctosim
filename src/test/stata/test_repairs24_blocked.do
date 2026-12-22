version 16.0
do "$CTOSIM_TESTDIR/repairs24-help.do"

mata: r24_require("blocked", "No answer satisfies the constraint, blocking the enumerator")
mata: r24_require("check", "An impossible check such as 1=0")
