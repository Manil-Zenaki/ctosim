version 16.0
do "$CTOSIM_TESTDIR/bc26-results.do"
local f "$CTOSIM_TESTDIR/fixtures"

// The same Stata session sees all five results, then only four, then none.
ctosim using "`f'/survey26.xml", id(survey_id) n(1) seed(28) ///
    backcheck("`f'/revisit26.xml") config("`f'/bc26_equal.json") saving(first)
bc26_results first 1 0 1
bc26_header_only "first/backcheck/differences.csv"

ctosim using "`f'/survey26.xml", n(1) seed(28) clear ///
    backcheck("`f'/revisit26.xml") config("`f'/bc26_equal.json") saving(second)
bc26_results second 1 0 0
bc26_header_only "second/backcheck/differences.csv"

foreach options in config plain {
    local extra ""
    if "`options'" == "config" local extra `"config("`f'/bc26_equal.json")"'
    ctosim using "`f'/survey26.xml", n(1) seed(28) clear id(survey_id) saving(`options') `extra'
    bc26_results
    if _N != 1 error 9
    confirm variable cost
    assert !fileexists("`options'/backcheck/differences.csv")
}
