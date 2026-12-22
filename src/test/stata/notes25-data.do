version 16.0
do "$CTOSIM_TESTDIR/helpers.do"
set varabbrev off

program define n25_no_notes
    foreach v of varlist _all {
        assert !regexm("`v'", "__(shown|final)($|_)")
    }
end

program define n25_main
    if _N != 3 error 9
    assert score == 2
    assert welcome__shown == 1 & welcome__final == 1
    assert never__shown == 0 & never__final == 0
    assert missing(inside__shown) & missing(inside__final)
    // A correction changes relevance in both directions.
    assert low__shown == 1 & low__final == 0
    assert high__shown == 0 & high__final == 1
end

program define n25_wide
    n25_main
    assert second__shown_1 == 0 & second__final_1 == 0
    assert second__shown_2 == 1 & second__final_2 == 1
end

program define n25_files
    args dir
    local columns "score,welcome__shown,welcome__final,low__shown,low__final,high__shown,high__final,never__shown,never__final,inside__shown,inside__final"
    foreach suffix in _WIDE main {
        local file "`dir'/Alerts.csv"
        if "`suffix'" == "_WIDE" local file "`dir'/Alerts_WIDE.csv"
        ct_contains "`file'" "`columns'"
        import delimited using "`file'", clear varnames(1) encoding("utf-8") bindquotes(strict)
        if "`suffix'" == "_WIDE" {
            n25_wide
        }
        else {
            n25_main
            capture confirm variable second__shown_1
            assert _rc == 111
        }
        // Distinguish empty CSV cells from literal missing-value codes.
        import delimited using "`file'", clear varnames(1) stringcols(_all)
        assert inside__shown == "" & inside__final == ""
    }
    local visit "`dir'/Alerts-visit.csv"
    ct_contains "`visit'" "second__shown,second__final,"
    import delimited using "`visit'", clear varnames(1)
    if _N != 6 error 9
    assert second__shown == (mod(_n, 2) == 0)
    assert second__final == second__shown
end
