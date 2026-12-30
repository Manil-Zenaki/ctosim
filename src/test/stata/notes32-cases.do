version 16.0
// launch.do gives this test a private simulator jar and working directory.
local jar : environment CTOSIM_JAR
if subinstr("`jar'", char(92), "/", .) != "$CT_TEST_WORK/program files/ctosim.jar" error 9
copy "$CTOSIM_REPO/.codex-runs/stata-support/notes32.jar" "`jar'", replace

// The five older sizes are errors, empty choices, erased answers, constraints,
// and repairs. A dash means no back-check. Output tests need no r() to pass.
program define n32_run
    args dir survey back maincounts bccounts check mode
    local f "$CTOSIM_TESTDIR/fixtures"
    local opts
    local hasbc = "`back'" != "-"
    if `hasbc' local opts backcheck("`f'/revisit26.xml")
    else local back 0
    if "`mode'" == "export" local opts `opts' exportnotes

    tempname h
    file open `h' using "sizes.txt", write text replace
    file write `h' "2 `maincounts' `bccounts'" _n
    file close `h'
    file open `h' using "notes32.txt", write text replace
    file write `h' "`survey' `back'" _n
    file close `h'

    local template = inlist("`mode'", "template", "failure")
    if `template' {
        local suffix = cond("`mode'" == "failure", "_failure", "")
        local opts `opts' dofile("`f'/form_problems_import`suffix'.do")
        // Both templates enable this log only after the import work.
        quietly log using "`dir'.smcl", smcl name(a6tail)
        quietly log off a6tail
    }
    else quietly log using "`dir'.smcl", smcl name(a6tail)

    capture noisily ctosim using "`f'/survey26.xml", clear n(25) seed(73) saving("`dir'") `opts'
    local rc = _rc
    if "`mode'" == "failure" {
        if `rc' != 459 error 9
    }
    else {
        if `rc' error `rc'
        if "`check'" != "display" {
            local numbers : r(scalars)
            local macros : r(macros)
            local matrices : r(matrices)
            local all "`numbers' `macros' `matrices'"
            local notes = r(blockingnotes)
            local bc = r(bcformproblems)
            local name blockingnotes
            if !`: list name in numbers' {
                display as error "Expected scalar r(blockingnotes)"
                error 9
            }
            local name bcformproblems
            if `hasbc' {
                if !`: list name in numbers' error 9
                assert `bc' == `check'
            }
            else if `: list name in all' error 9
            assert `notes' == `survey'
        }
    }
    quietly log close a6tail
    if !`template' & _N != 25 error 9
end
