version 16.0
do "$CTOSIM_TESTDIR/notes25-data.do"
ctosim using "input files/survey.xml", n(1) seed(12) exportnotes saving(empty) clear
local wide "`r(wide)'"
local report "`r(report)'"
if _N != 1 error 9
confirm variable answer quantity
n25_no_notes
ct_absent "`wide'" "__shown"
ct_absent "`wide'" "__final"
ct_absent "`report'" "Notes:"
