version 16.0
do "$CTOSIM_TESTDIR/notes25-data.do"
local f "$CTOSIM_TESTDIR/fixtures"

// Standalone switch, no config, one submission.
ctosim using "`f'/notes25.xml", exportnotes n(1) seed(17) saving("one interview") clear
if _N != 1 error 9
assert welcome__shown == 1 & welcome__final == 1
assert never__shown == 0 & never__final == 0
assert missing(inside__shown) & missing(inside__final)
ct_contains "one interview/Alerts_WIDE.csv" "welcome__shown,welcome__final"
ct_contains "one interview/Alerts.csv" "welcome__shown,welcome__final"

// The flag enables recording even when the file explicitly says false.
ctosim using "`f'/notes25.xml", n(3) seed(17) config("`f'/notes25_off.json") ///
    exportnotes saving("flag run") clear
n25_wide
n25_files "flag run"
