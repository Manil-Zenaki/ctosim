version 16.0
do "$CTOSIM_TESTDIR/notes25-log.do"
local f "$CTOSIM_TESTDIR/fixtures"
log using "counts.smcl", smcl name(notes)
ctosim using "`f'/notes25.xml", config("`f'/notes25_on.json") n(3) seed(17) clear
local report "`r(report)'"
log close notes

// Even when there are no problems, the report includes all notes and
// Results must not echo any of the section.
mata: n25_boundaries(st_local("report"), "counts.smcl", (0,0,0,1))
tempname fh
file open `fh' using "`report'", read text
file read `fh' line
while !r(eof) & "`line'" != "Notes: 6" {
    file read `fh' line
}
assert "`line'" == "Notes: 6"
local rows 3 4 5 6 8 11
local i 0
foreach note in welcome low high never inside second {
    local ++i
    local row : word `i' of `rows'
    file read `fh' line
    assert strtrim("`line'") == "`note', row `row'"
    foreach stage in interview final {
        local label = cond("`stage'" == "final", "final form", "interview")
        local yes = inlist("`note'", "welcome", "second") | ///
            ("`stage'" == "interview" & "`note'" == "low") | ///
            ("`stage'" == "final" & "`note'" == "high")
        local count = 3 * `yes'
        local instances = cond("`note'" == "second", " (3 of 6 repeat instances)", "")
        local ids = cond(`yes', ": 1, 2, 3", "")
        file read `fh' line
        assert strtrim("`line'") == "`label': shown in `count' of 3 submissions`instances'`ids'"
    }
}
file read `fh' line
assert "`line'" == "Files:"
file close `fh'
