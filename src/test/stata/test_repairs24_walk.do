version 16.0
do "$CTOSIM_TESTDIR/repairs24-help.do"

mata: r24_require("replay", "After changing an answer the simulator goes through the form again")
mata: r24_require("blank", "Without repairs the blocked question is left blank")
mata: r24_require("unsatisfied", "Without repairs it is listed as an unsatisfied constraint")
