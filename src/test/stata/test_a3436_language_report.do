version 16.0
do "$CTOSIM_TESTDIR/helpers.do"
local f "$CTOSIM_TESTDIR/fixtures"

// Even on a form with no such translation, spec 10 records the requested
// language. The default-language fallback does not erase the setting.
ctosim using "`f'/survey26.xml", n(2) seed(93) config("`f'/language36.json") saving(configured)
ct_contains "`r(report)'" "Language: Español"
ctosim using "`f'/survey26.xml", n(2) seed(93) config("`f'/language36.json") ///
    language("Français du Québec") backcheck("`f'/revisit26.xml") clear saving(overridden)
local report "`r(report)'"
ct_contains "`report'" "Language: Français du Québec"
ct_absent "`report'" "Language: Español"
assert _N == 2
