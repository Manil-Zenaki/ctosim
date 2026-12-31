version 16.0
// Only replace the disposable simulator in the isolated child.
local jar : environment CTOSIM_JAR
if subinstr("`jar'", char(92), "/", .) != "$CT_TEST_WORK/program files/ctosim.jar" error 9
copy "$CTOSIM_REPO/.codex-runs/stata-support/notices36.jar" "`jar'", replace

do "$CTOSIM_TESTDIR/follow33-log.do"

program define notices36
    syntax name(name=dir) [, Blank(integer 0) Unknown(integer 0) ///
        BCBlank(integer -1) BCUnknown(integer -1) Mixed Constraint ///
        Template Failure Results Space ]
    if "`space'" != "" local dir "`dir' with spaces"
    local f "$CTOSIM_TESTDIR/fixtures"
    local bc = `bcblank' >= 0 | `bcunknown' >= 0
    local opts
    if `bc' local opts backcheck("`f'/revisit26.xml")
    if "`template'`failure'" != "" {
        local suffix = cond("`failure'" != "", "_failure", "")
        local opts `opts' dofile("`f'/form_problems_import`suffix'.do")
    }

    // Counts in sizes.txt are errors, empty choices, lost answers,
    // unsatisfied constraints and repaired blocks, in that order.
    local main "0 0 0 0 0"
    local back "0 0 0 0 0"
    local notes "0 0"
    local follow 0
    local audit 0
    local total 0
    if "`mixed'" != "" {
        local main "1 2 3 4 1"
        local back "2 1 1 2 1"
        local notes "5 2"
        local follow qqq
        local audit qq
        local total 8
    }
    if "`constraint'" != "" {
        local back "0 0 0 1 0"
        local total 1
    }
    tempname h
    file open `h' using "sizes.txt", write text replace
    file write `h' "2 `main' `back'" _n
    file close `h'
    file open `h' using "notes32.txt", write text replace
    file write `h' "`notes'" _n
    file close `h'
    file open `h' using "follow33.txt", write text replace
    file write `h' "`follow'" _n "`audit'" _n
    file close `h'
    file open `h' using "notices36.txt", write text replace
    file write `h' "`blank' `unknown'" _n (max(0,`bcblank')) " " (max(0,`bcunknown')) _n
    file close `h'

    quietly log using "`dir'.smcl", smcl name(a6tail)
    // These two templates enable the log after the import, even on failure.
    if "`template'`failure'" != "" quietly log off a6tail
    capture noisily ctosim using "`f'/survey26.xml", clear n(25) seed(73) saving("`dir'") `opts'
    local rc = _rc
    if "`failure'" != "" {
        if `rc' != 459 error 9
    }
    else {
        if `rc' error `rc'
        if "`results'" != "" {
            local saved : r(scalars)
            local alwaysblank = r(alwaysblank)
            local unknowncolumns = r(unknowncolumns)
            local bcformproblems = r(bcformproblems)
            local notfollowing = r(notfollowing)
            local warnings = r(warnings)
            local names alwaysblank unknowncolumns
            if `bc' local names `names' bcformproblems
            foreach name of local names {
                if !`: list name in saved' {
                    display as error "Missing scalar r(`name')"
                    error 9
                }
            }
            assert `alwaysblank' == `blank'
            assert `unknowncolumns' == `unknown'
            if `bc' assert `bcformproblems' == `total'
            if "`mixed'" != "" assert `notfollowing' == 3
            assert `warnings' == 2
        }
    }
    quietly log close a6tail
end
