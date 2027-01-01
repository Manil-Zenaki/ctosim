version 16.0
// Only overwrite the disposable jar made by launch.do for this child.
local jar : environment CTOSIM_JAR
if subinstr("`jar'", char(92), "/", .) != "$CT_TEST_WORK/program files/ctosim.jar" error 9
copy "$CTOSIM_REPO/.codex-runs/stata-support/conditions38.jar" "`jar'", replace
do "$CTOSIM_TESTDIR/follow33-log.do"

program define a38_run
    syntax name(name=dir) [, SUrvey(numlist integer min=4 max=4) AUdit(numlist integer min=4 max=4) ///
        Older Mixed ADjacent BCProblem Results Notices Template Failure SPace ]
    if "`survey'" == "" local survey "0 0 0 0"
    if "`space'" != "" local dir "`dir' café 38"
    local f "$CTOSIM_TESTDIR/fixtures"
    local opts
    if "`audit'" != "" local opts backcheck("`f'/revisit26.xml")
    if "`template'`failure'" != "" {
        local suffix = cond("`failure'" == "", "", "_failure")
        local opts `opts' dofile("`f'/form_problems_import`suffix'.do")
    }

    // Keep existing notices independent of actual form problems.
    local main "0 0 0 0 0"
    local back "0 0 0 0 0"
    local notes "0 0"
    local total 0
    local filters 0
    local follow 0
    local blank 0
    local repeats 0
    if "`older'`mixed'" != "" {
        local follow rqq
        local blank 4
        local filters 5
        local repeats 6
    }
    if "`mixed'`adjacent'" != "" {
        // Errors, empty lists, erased answers, constraints, repairs. Plus notes.
        local main "1 2 3 4 1"
        local back "2 1 1 2 1"
        local notes "5 2"
        local total 8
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
    file write `h' "`follow'" _n "0" _n
    file close `h'
    file open `h' using "notices36.txt", write text replace
    file write `h' "`blank' `filters'" _n "0 0" _n
    file close `h'
    file open `h' using "never37.txt", write text replace
    file write `h' "`repeats' 0" _n
    file close `h'
    file open `h' using "conditions38.txt", write text replace
    file write `h' "`survey'" _n "`audit'" _n
    file close `h'

    quietly log using "`dir'.smcl", smcl name(a6tail)
    // Import fixtures resume logging immediately before returning or failing.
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
            local names neverdisplayed sharedvalues laterquestions singlechoice
            local expected "`survey'"
            if "`audit'" != "" {
                local names `names' bcformproblems
                local expected "`expected' `total'"
            }
            if "`older'`mixed'" != "" {
                local names `names' unknowncolumns alwaysblank neverasked notfollowing
                local expected "`expected' 5 4 6 3"
            }
            foreach key of local names {
                if !`: list key in saved' {
                    display as error "Missing scalar r(`key')"
                    error 9
                }
                local got_`key' = r(`key')
            }
        }
    }
    quietly log close a6tail
    if "`results'" != "" {
        foreach key of local names {
            gettoken want expected : expected
            if `got_`key'' != `want' {
                display as error "Expected r(`key') = `want', received `got_`key''"
                error 9
            }
        }
    }
    if "`notices'" != "" {
        mata: a38_notices(st_local("dir"), (`filters', strtoreal(tokens(st_local("survey")))))
    }
end

mata:
void a38_notices(string scalar dir, real rowvector counts)
{
    string matrix out, plain
    string rowvector words
    string scalar line, path, s
    real scalar i, k, last
    real rowvector seen

    out = n25_output(dir + ".smcl")
    plain = f33_plain(dir)
    path = ustrlower(st_global("CT_TEST_WORK") + "/" + dir + "/run-report.txt")
    words = ("unknown column", "never be displayed", "share a value", "later question", "single ticked choice")
    seen = J(1,cols(words),0)
    last = 0
    for (i = 1; i <= rows(out); i++) {
        line = out[i,1]
        s = ustrlower(subinstr(line,char(92),"/"))
        for (k = 1; k <= cols(words); k++) {
            if (!strpos(s,words[k])) continue
            if (!counts[k] | seen[k]) n25_fail("Unexpected or duplicate notice",line)
            if (strpos(line,"ctosim: ") != 1 | !strpos(line,words[k])) n25_fail("Wrong prefix or wording",line)
            if (out[i,2] == "1" | !any(plain[.,1] :== line)) n25_fail("Red text in notice",line)
            if (!strpos(s,path)) n25_fail("Missing absolute report path",line)
            if (!ustrregexm(subinstr(s,path,""),"\b" + strofreal(counts[k]) + "\b")) {
                n25_fail("Expected survey count " + strofreal(counts[k]),line)
            }
            if (k <= last | any(seen :== i)) n25_fail("Not separate notices in report order",line)
            seen[k] = i
            last = k
        }
    }
    for (k = 1; k <= cols(words); k++) {
        if (counts[k] & !seen[k]) n25_fail("Missing notice",words[k])
    }
}

void a38_hidden(string scalar dir)
{
    string matrix out
    string scalar detail
    real scalar i
    out = fp30_output(dir)
    detail = "(survey|audit)38_|^(back-check form: )?(questions that can never be displayed|" +
             "choices that share a value|relevances that depend on a later question|" +
             "conditions that expect a single ticked choice):|" +
             "its relevance is never true|no choice (17|19) in|value 13: café|value 14: lait|" +
             "decided by an answer that is given after it|compares a select_multiple question with one value"
    for (i = 1; i <= rows(out); i++) {
        if (ustrregexm(ustrlower(out[i,1]),detail)) n25_fail("Exposed condition section",out[i,1])
    }
}

// Without form problems even a message before the last line is unwanted.
void a38_no_final(string scalar dir)
{
    string matrix out
    real scalar i
    out = n25_output(dir + ".smcl")
    for (i = 1; i <= rows(out); i++) {
        if (out[i,2] == "1" & ustrregexm(ustrlower(out[i,1]),"run-report\.txt|form.*(problems?|issues?|errors?)")) {
            n25_fail("Unexpected final message for informational sections",out[i,1])
        }
    }
}

void a38_same_final(string scalar dir)
{
    string scalar before, after
    before = f33_tail("base")
    after = f33_tail(dir)
    if (!strpos(ustrlower(before),"run-report.txt")) n25_fail("Missing baseline red message",before)
    if (after != before) n25_fail("Condition sections changed the final red message",after)
}
end
