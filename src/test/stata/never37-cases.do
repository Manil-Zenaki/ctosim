version 16.0
// launch.do gives each child a disposable simulator and working directory.
local jar : environment CTOSIM_JAR
if subinstr("`jar'", char(92), "/", .) != "$CT_TEST_WORK/program files/ctosim.jar" error 9
copy "$CTOSIM_REPO/.codex-runs/stata-support/never37.jar" "`jar'", replace
do "$CTOSIM_TESTDIR/follow33-log.do"

program define never37
    syntax name(name=dir) [, SUrvey(integer 0) AUdit(integer -1) Mixed ADjacent ///
        BCProblem Results Template Failure SPace ]
    local f "$CTOSIM_TESTDIR/fixtures"
    local opts
    if "`space'" != "" local dir "`dir' with spaces"
    if `audit' >= 0 local opts backcheck("`f'/revisit26.xml")
    if "`template'`failure'" != "" {
        local suffix = cond("`failure'" != "", "_failure", "")
        local opts `opts' dofile("`f'/form_problems_import`suffix'.do")
    }

    // sizes.txt gives the warning count, then errors, empty choices,
    // erased answers, unsatisfied constraints and repairs for each form.
    local main "0 0 0 0 0"
    local back "0 0 0 0 0"
    local notes "0 0"
    local follow 0
    local second 0
    local survey36 "0 0"
    local audit36 "0 0"
    local total 0
    if "`mixed'`adjacent'" != "" {
        local main "1 2 3 4 1"
        local back "2 1 1 2 1"
        local notes "5 2"
        local total 8
    }
    if "`mixed'" != "" {
        // 'r' puts the first repeat in both sections.
        local follow rqq
        local second rq
        local survey36 "4 5"
        local audit36 "1 2"
    }
    if "`bcproblem'" != "" {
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
    file write `h' "`follow'" _n "`second'" _n
    file close `h'
    file open `h' using "notices36.txt", write text replace
    file write `h' "`survey36'" _n "`audit36'" _n
    file close `h'
    file open `h' using "never37.txt", write text replace
    file write `h' "`survey' `audit'" _n
    file close `h'

    quietly log using "`dir'.smcl", smcl name(a6tail)
    // The import fixtures re-enable the log just before returning or failing.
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
            local key neverasked
            if !`: list key in saved' {
                display as error "Missing scalar r(neverasked)"
                error 9
            }
            foreach name in neverasked bcformproblems warnings notfollowing alwaysblank unknowncolumns {
                local `name' = r(`name')
            }
            assert `neverasked' == `survey'
            if `audit' >= 0 assert `bcformproblems' == `total'
            assert `warnings' == 2
            if "`mixed'" != "" {
                assert `notfollowing' == 3
                assert `alwaysblank' == 4
                assert `unknowncolumns' == 5
            }
        }
    }
    quietly log close a6tail
end

mata:
void never37_notice(string scalar dir, real scalar count)
{
    string matrix out, plain
    string scalar path, s, line
    real scalar i, seen

    out = n25_output(dir + ".smcl")
    plain = f33_plain(dir)
    path = ustrlower(st_global("CT_TEST_WORK") + "/" + dir + "/run-report.txt")
    seen = 0
    for (i = 1; i <= rows(out); i++) {
        line = out[i,1]
        if (!strpos(ustrlower(line), "never asked")) continue
        seen++
        if (!count | seen > 1) n25_fail("Unexpected or repeated notice", line)
        if (strpos(line,"ctosim: ") != 1 | !strpos(line,"never asked")) n25_fail("Wrong notice wording", line)
        if (out[i,2] == "1" | !any(plain[.,1] :== line)) n25_fail("Red text in notice", line)
        s = ustrlower(subinstr(line, char(92), "/"))
        if (!strpos(s,path)) n25_fail("Missing absolute report path", line)
        s = subinstr(s,path,"")
        if (!ustrregexm(s,"\b" + strofreal(count) + "\b")) n25_fail("Wrong survey count", line)
        if (ustrregexm(s,"always blank|unknown column|do not follow a correction")) {
            n25_fail("Shared line with another notice", line)
        }
    }
    if (count & !seen) n25_fail("Missing never asked notice", dir)
}

void never37_hidden(string scalar dir)
{
    string matrix out
    string scalar pattern
    real scalar i

    out = fp30_output(dir)
    pattern = "repeat instances that may never be asked|instances after a hidden one|" +
              "(survey|audit)37_|relevance: index\(\) !=|protection, inside the repeat|" +
              "a group around all its questions|count\(\) also counts hidden instances"
    for (i = 1; i <= rows(out); i++) {
        if (ustrregexm(ustrlower(out[i,1]),pattern)) n25_fail("Exposed report section",out[i,1])
    }
}

void never37_quiet(string scalar dir)
{
    string matrix out
    real scalar i
    out = n25_output(dir + ".smcl")
    for (i = 1; i <= rows(out); i++) {
        if (out[i,2] == "1" & ustrregexm(ustrlower(out[i,1]),"run-report\.txt|form.*(problem|issue|error)|never asked")) {
            n25_fail("Unexpected red message without form problems",out[i,1])
        }
    }
}

void never37_final(string scalar dir)
{
    string scalar before, after
    before = f33_tail("base")
    after = f33_tail(dir)
    if (!strpos(ustrlower(before),"run-report.txt")) n25_fail("Missing baseline final message",before)
    if (ustrregexm(ustrlower(after),"never ?asked")) n25_fail("Repeat count in final message",after)
    if (before != after) n25_fail("Repeat risks changed the final message",after)
}
end
