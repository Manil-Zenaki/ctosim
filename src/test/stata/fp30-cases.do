version 16.0
// launch.do has set CTOSIM_JAR to a disposable copy in this child's workspace.
local jar : environment CTOSIM_JAR
local target = subinstr("`jar'", char(92), "/", .)
if "`target'" != "$CT_TEST_WORK/program files/ctosim.jar" error 9
copy "$CTOSIM_REPO/.codex-runs/stata-support/fp30.jar" "`jar'", replace

// Capture membership as well as values before another command changes r().
program define fp30_returns
    args errors empty lost unsat repairs total
    local numbers : r(scalars)
    local macros : r(macros)
    local matrices : r(matrices)
    local all "`numbers' `macros' `matrices'"
    foreach name in formerrors emptychoices lostanswers unsatisfied {
        if !`: list name in numbers' {
            display as error "Missing scalar r(`name')"
            error 9
        }
        local `name' = r(`name')
    }
    local name bcformproblems
    if "`total'" == "absent" {
        if `: list name in all' error 9
    }
    else {
        if !`: list name in numbers' error 9
        local bc = r(bcformproblems)
        assert `bc' == `total'
    }
    assert `emptychoices' == `empty'
    assert `lostanswers' == `lost'
    assert `formerrors' == `errors'
    assert `unsatisfied' == `unsat'
end

// Section sizes in report order: form errors, empty choices, lost answers,
// unsatisfied constraints, repaired blocks. A dash omits backcheck().
// Use "display" to test output independently of whether r() is complete.
program define fp30_run
    args dir survey revisit expected warnings template
    local fixtures "$CTOSIM_TESTDIR/fixtures"
    local option
    if "`revisit'" != "-" local option backcheck("`fixtures'/revisit26.xml")
    tempname f
    file open `f' using "sizes.txt", write text replace
    file write `f' "`warnings' `survey' `revisit'" _n
    file close `f'

    if "`template'" == "" {
        quietly log using "`dir'.smcl", name(fp30) smcl
    }
    else {
        // The import templates enable this log only after doing their work.
        local suffix = cond("`template'" == "_failure", "_failure", "")
        local option `option' dofile("`fixtures'/form_problems_import`suffix'.do")
        quietly log using "`dir'.smcl", name(a6tail) smcl
        quietly log off a6tail
    }
    capture noisily ctosim using "`fixtures'/survey26.xml", clear n(25) seed(73) saving("`dir'") `option'
    local rc = _rc
    if "`template'" == "_failure" {
        if `rc' != 459 error 9
    }
    else {
        if `rc' != 0 error `rc'
        if "`expected'" != "display" fp30_returns `survey' `expected'
    }
    if "`template'" == "" {
        quietly log close fp30
        if _N != 25 error 9
    }
    else quietly log close a6tail
end
