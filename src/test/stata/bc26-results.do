version 16.0
set more off
set linesize 255
set varabbrev off

program define bc26_path
    args actual expected
    confirm file "`actual'"
    local actual = subinstr("`actual'", char(92), "/", .)
    local expected = subinstr("`expected'", char(92), "/", .)
    local root = subinstr(c(pwd), char(92), "/", .)
    if substr("`actual'", 1, 2) == "./" local actual = substr("`actual'", 3, .)
    assert inlist("`actual'", "`expected'", "`root'/`expected'")
end

// Snapshot r() before any other command can replace it. Check membership
// as well as values, including zero counts and omitted paths.
program define bc26_results
    args dir k d script title
    local numbers : r(scalars)
    local paths : r(macros)
    local all "`numbers' `paths'"
    if "`dir'" == "" {
        foreach name in backchecks bcdifferences bcwide differences bcdofile {
            if `: list name in all' error 9
        }
        exit
    }
    local checked = r(backchecks)
    local changed = r(bcdifferences)
    local wide "`r(bcwide)'"
    local diff "`r(differences)'"
    local ipa "`r(bcdofile)'"
    foreach name in backchecks bcdifferences {
        if !`: list name in numbers' error 9
    }
    foreach name in bcwide differences {
        if !`: list name in paths' error 9
    }
    assert `checked' == `k'
    assert `changed' == `d'
    if "`title'" == "" local title "Return visit"
    local folder "`dir'/backcheck"
    bc26_path "`wide'" "`folder'/`title'_WIDE.csv"
    bc26_path "`diff'" "`folder'/differences.csv"
    local name bcdofile
    if `script' {
        if !`: list name in paths' error 9
        bc26_path "`ipa'" "`folder'/ipabcstats.do"
    }
    else {
        if `: list name in all' error 9
        confirm new file "`folder'/ipabcstats.do"
    }
end

program define bc26_header_only
    args path
    confirm file "`path'"
    assert fileread("`path'") == "KEY,main_KEY,id,enumerator,backchecker,variable,main_variable,type,value,backcheck_value,reason"
end
