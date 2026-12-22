version 16.0
do "$CTOSIM_TESTDIR/notes25-data.do"
local f "$CTOSIM_TESTDIR/fixtures"
ctosim using "`f'/notes25.xml", n(3) seed(17) config("`f'/notes25_on.json") saving(configured) clear
local report "`r(report)'"
assert r(N) == 3 & r(seed) == 17
n25_wide
ct_contains "`report'" "Notes: 6"
n25_files configured

// Both ways of enabling notes together must still make a valid CLI invocation.
ctosim using "`f'/notes25.xml", n(3) seed(17) config("`f'/notes25_on.json") ///
    exportnotes saving(both) dofile("`f'/notes25_import.do") clear
n25_wide
assert changed_alert == 1
