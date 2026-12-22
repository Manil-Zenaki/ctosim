version 16.0
do "$CTOSIM_TESTDIR/notes25-data.do"
local f "$CTOSIM_TESTDIR/fixtures"
foreach mode in defaults disabled {
    local cfg
    if "`mode'" == "disabled" local cfg `"config("`f'/notes25_off.json")"'
    ctosim using "`f'/notes25.xml", n(3) seed(17) saving(`mode') `cfg' clear
    local report "`r(report)'"
    if _N != 3 error 9
    n25_no_notes
    if "`mode'" == "disabled" {
        assert score == 2
        save baseline.dta
    }
    ct_absent "`report'" "Notes:"
    foreach file in Alerts_WIDE Alerts Alerts-visit {
        ct_absent "`mode'/`file'.csv" "__shown"
        ct_absent "`mode'/`file'.csv" "__final"
    }
}

// Turning on recording must not perturb the underlying submissions.
ctosim using "`f'/notes25.xml", n(3) seed(17) config("`f'/notes25_on.json") saving(enabled) clear
n25_wide
drop *__shown* *__final*
cf _all using baseline.dta
