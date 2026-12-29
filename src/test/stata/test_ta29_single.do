version 16.0
do "$CTOSIM_TESTDIR/ta29-results.do"
do "$CTOSIM_TESTDIR/ta29-display.do"
do "$CTOSIM_TESTDIR/fixtures/ta29-form.do" "one.xlsx" single
log using "single.smcl", smcl name(single)
ctosim using "one.xlsx", n(1) seed(501) textaudits saving("solo output")
ta29_results "solo output" 1
log close single
assert _N == 1
ta29_files "solo output" 1
mata: ta29_display("single.smcl", "solo output", 1)

// An empty appearance produces a per-field summary, not an event log.
local first = subinstr(logbook[1], char(92), "/", .)
file open summary using "solo output/`first'", read text
file read summary header
file close summary
assert `"`header'"' == `""Field name","Total duration (seconds)","First appeared (seconds into survey)""'
