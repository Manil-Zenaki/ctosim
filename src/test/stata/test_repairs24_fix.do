version 16.0
do "$CTOSIM_TESTDIR/repairs24-help.do"

mata: r24_require("fix", "fix specifies which questions to change")
mata: r24_require("preference", "The list gives the order of preference")
mata: r24_require("inference", "Omitting fix uses both the blocked question's constraint and its relevance")
