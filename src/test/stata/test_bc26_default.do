version 16.0
do "$CTOSIM_TESTDIR/bc26-results.do"
local f "$CTOSIM_TESTDIR/fixtures"

// No configuration. A singleton must be checked even at the default share.
ctosim using "`f'/survey26.xml", n(1) seed(140) id(survey_id) saving(survey)
save "survey.dta"

local dir "followup/backcheck"
foreach pass in first second {
    ctosim using "`f'/survey26.xml", n(1) seed(140) id(survey_id) clear replace ///
        backcheck("`f'/revisit26.xml") saving(followup)
    local k = r(backchecks)
    local d = r(bcdifferences)
    local ipa "`r(bcdofile)'"
    assert `k' == 1
    // Without "same", the skipped baseline counts. Quantity may
    // also differ. The id is exact and the other fields are unshared.
    assert inrange(`d', 1, 2)
    bc26_path "`ipa'" "`dir'/ipabcstats.do"
    if _N != 1 error 9
    cf _all using "survey.dta"
    preserve
    import delimited using "`dir'/differences.csv", clear varnames(1)
    if _N != `d' error 9
    restore
    foreach file in "Return visit_WIDE.csv" "differences.csv" "ipabcstats.do" {
        confirm file "`dir'/`file'"
        if "`pass'" == "first" {
            copy "`dir'/`file'" "`file'"
        }
        else {
            assert fileread("`dir'/`file'") == fileread("`file'")
        }
    }
}
