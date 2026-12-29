version 16.0
set more off
set varabbrev off

// Call immediately after ctosim. Check presence separately from value,
// since an empty path or a missing scalar is still a stored result.
program define ta29_results
    args out expected
    local scalars : r(scalars)
    local macros : r(macros)
    local matrices : r(matrices)
    local returned "`scalars' `macros' `matrices'"
    local countname textaudits
    local pathname mediadir
    local path "`r(mediadir)'"
    if "`expected'" == "off" {
        if `: list countname in returned' error 9
        if `: list pathname in returned' error 9
        exit
    }
    if !`: list countname in scalars' error 9
    local actual = r(textaudits)
    if `actual' != `expected' error 9
    if `expected' == 0 {
        if `: list pathname in returned' error 9
        exit
    }
    if !`: list pathname in macros' error 9
    local root = subinstr(c(pwd), char(92), "/", .)
    local path = subinstr("`path'", char(92), "/", .)
    local path = ustrregexra("`path'", "/+$", "")
    assert "`path'" == "`root'/`out'/media"
end

// Each nonblank cell has exactly the right relative spelling, names
// its own submission and resolves to a real file. Use fresh outputs here.
program define ta29_files
    args out k
    confirm string variable logbook
    isid instanceid
    assert substr(instanceid, 1, 5) == "uuid:"
    assert logbook == "media" + char(92) + "TA_" + substr(instanceid, 6, .) + ".csv" if !missing(logbook)
    assert fileexists("`out'/" + subinstr(logbook, char(92), "/", .)) if !missing(logbook)
    quietly count if !missing(logbook)
    assert r(N) == `k'
    local files : dir "`out'/media" files "*.csv"
    local total : word count `files'
    assert `total' == `k'
end
