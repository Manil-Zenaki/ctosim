version 16.0
// launch.do provides a private jar path and fresh working directory per test.
local jar : environment CTOSIM_JAR
if subinstr("`jar'", char(92), "/", .) != "$CT_TEST_WORK/program files/ctosim.jar" error 9
copy "$CTOSIM_REPO/.codex-runs/stata-support/follow33.jar" "`jar'", replace

// q = editable calculation, r = repeat, 0 = section absent, - = no backcheck().
// Leave expectations off for output tests so they run independently of r().
program define f33_run
    args dir survey back problems mode want wantbc
    local f "$CTOSIM_TESTDIR/fixtures"
    local opts
    if "`back'" != "-" local opts backcheck("`f'/revisit26.xml")
    local template = inlist("`mode'", "template", "failure")
    if `template' {
        local suffix = cond("`mode'" == "failure", "_failure", "")
        local opts `opts' dofile("`f'/form_problems_import`suffix'.do")
    }

    // errors, empty choices, lost answers, constraints, repaired blocks
    local main "0 0 0 0 0"
    local bc "0 0 0 0 0"
    local notes "0 0"
    if "`problems'" == "mixed" {
        local main "1 2 3 4 1"
        local bc "2 1 1 2 1"
        local notes "5 2"
    }
    if "`problems'" == "bc" {
        local bc "0 0 0 1 0"
        local notes "0 2"
    }
    tempname h
    file open `h' using "sizes.txt", write text replace
    file write `h' "2 `main' `bc'" _n
    file close `h'
    file open `h' using "notes32.txt", write text replace
    file write `h' "`notes'" _n
    file close `h'
    file open `h' using "follow33.txt", write text replace
    file write `h' "`survey'" _n "`back'" _n
    file close `h'

    quietly log using "`dir'.smcl", smcl name(a6tail)
    // Both import templates turn this log back on after their work.
    if `template' quietly log off a6tail
    capture noisily ctosim using "`f'/survey26.xml", clear n(25) seed(73) saving("`dir'") `opts'
    local rc = _rc
    if "`mode'" == "failure" {
        if `rc' != 459 error 9
    }
    else {
        if `rc' error `rc'
        if "`want'" != "" {
            local scalars : r(scalars)
            local actual = r(notfollowing)
            local actualbc = r(bcformproblems)
            local name notfollowing
            if !`: list name in scalars' {
                display as error "Missing scalar r(notfollowing)"
                error 9
            }
            assert `actual' == `want'
            if "`wantbc'" != "" {
                local name bcformproblems
                if !`: list name in scalars' error 9
                assert `actualbc' == `wantbc'
            }
        }
    }
    quietly log close a6tail
end
