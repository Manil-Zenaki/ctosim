version 16.0
local caller "`c(pwd)'"
local form "$CTOSIM_TESTDIR/fixtures/dates28.xml"
local opts n(1) seed(729) saving("one submission") clear
ctosim using "`form'", `opts'
local nw = r(warnings)
local ne = r(formerrors)
local nu = r(unsatisfied)
local out = subinstr("`r(outdir)'",char(92),"/",.)
local wide = subinstr("`r(wide)'",char(92),"/",.)
local report = subinstr("`r(report)'",char(92),"/",.)
copy "`wide'" "unchanged.csv"

do "$CTOSIM_TESTDIR/dates28-template.do" DMY wide
ctosim using "`form'", `opts' replace dofile("survey import.do")
if "`c(pwd)'" != "`caller'" error 9
if _N != 1 error 9
assert r(N) == 1 & r(seed) == 729
assert r(warnings) == `nw' & r(formerrors) == `ne' & r(unsatisfied) == `nu'
assert "`r(form_id)'" == "dates28"
assert subinstr("`r(outdir)'",char(92),"/",.) == "`out'"
assert subinstr("`r(wide)'",char(92),"/",.) == "`wide'"
assert subinstr("`r(report)'",char(92),"/",.) == "`report'"
assert fileread("survey import.do") == fileread("$CTOSIM_TESTDIR/fixtures/dates28_import.do")
assert fileread("`wide'") == fileread("unchanged.csv")
do "$CTOSIM_TESTDIR/dates28-files.do" "one submission"
do "$CTOSIM_TESTDIR/dates28-values.do" DMY
