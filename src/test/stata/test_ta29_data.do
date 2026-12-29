version 16.0
do "$CTOSIM_TESTDIR/ta29-results.do"
local f "$CTOSIM_TESTDIR/fixtures"
do "`f'/ta29-form.do" "field visit.xlsx" diary "eventlog; choices; p=100"
mkdir "input attachments"
local opts n(13) seed(818) clear media("input attachments") config("`f'/ta29-config.json")

// Start from the ordinary URL export and preserve all other values,
// including identifiers, timestamps and the simulated answers.
ctosim using "field visit.xlsx", `opts' saving(ordinary)
local warnings = r(warnings)
ta29_results ordinary off
assert _N == 13
assert strpos(logbook, "https://") == 1
assert strpos(logbook, "&file=TA_" + substr(instanceid, 6, .) + ".csv") > 0
unab columns : _all
drop logbook
tempfile ordinary
save "`ordinary'"

// The switch overrides an explicit false. The input media directory is
// unrelated to the directory holding the resulting audit attachments.
ctosim using "field visit.xlsx", `opts' saving("audit output") textaudits
local w = r(warnings)
local n = r(N)
local seed = r(seed)
ta29_results "audit output" 13
assert `n' == 13 & _N == 13
assert `seed' == 818
assert `w' == `warnings'
unab now : _all
assert "`now'" == "`columns'"
ta29_files "audit output" 13
local first = subinstr(logbook[1], char(92), "/", .)
drop logbook
cf _all using "`ordinary'"

// Verify that this is an actual event log with the requested columns.
file open events using "audit output/`first'", read text
file read events header
file close events
assert `"`header'"' == `""Device time","Form time (ms)","Field name","Event","Duration (ms)","Choice values","Choice labels""'
