version 16.0
do "$CTOSIM_TESTDIR/ta29-results.do"
local form "$CTOSIM_TESTDIR/fixtures/form.xlsx"
ctosim using "`form'", n(4) seed(47) saving(ordinary)
local before = r(warnings)
unab columns : _all
tempfile ordinary
save "`ordinary'"

// Spec 16 adds one warning for requesting audits on a form without
// the field. There must be no fabricated audit column or media result.
ctosim using "`form'", n(4) seed(47) saving(requested) textaudits clear
local after = r(warnings)
ta29_results requested 0
assert _N == 4
assert `after' == `before' + 1
unab now : _all
assert "`now'" == "`columns'"
cf _all using "`ordinary'"
