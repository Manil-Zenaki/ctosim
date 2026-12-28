version 16.0
do "$CTOSIM_TESTDIR/bc26-results.do"
do "$CTOSIM_TESTDIR/bc26-log.do"
local f "$CTOSIM_TESTDIR/fixtures"

// A generated comparison would call this command. Detect even a captured call.
global BC26_CALLED 0
program define ipabcstats
    global BC26_CALLED 1
    error 9
end

log using "with script.smcl", smcl name(withipa)
ctosim using "`f'/survey26.xml", n(11) seed(27) id(survey_id) ///
    config("`f'/bc26_half.json") backcheck("`f'/revisit26.xml") saving("with script")
log close withipa
assert $BC26_CALLED == 0
confirm file "with script/backcheck/ipabcstats.do"
confirm new file "with script/backcheck/ipabcstats.xlsx"
mata: bc26_summary("with script.smcl", "6", "12", 1)
mata: bc26_color("with script/run-report.txt", "with script.smcl", 0)

log using "without.smcl", smcl name(noipa)
ctosim using "`f'/survey26.xml", n(1) seed(27) clear ///
    config("`f'/bc26_equal.json") backcheck("`f'/revisit26.xml") saving(without)
log close noipa
mata: bc26_summary("without.smcl", "1", "0", 0)
