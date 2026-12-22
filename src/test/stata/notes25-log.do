version 16.0
set more off
set linesize 255

mata:
// Read the Results output, tracking style changes within and across lines.
// Store the line and whether all its nonblank text was in error style.
string matrix n25_output(string scalar path)
{
    real scalar fh, red
    string scalar s, style, visible, tag, part
    string matrix out

    out = J(0, 2, "")
    style = "{txt}"
    fh = fopen(path, "r")
    while (rows(s = fget(fh))) {
        visible = ""
        red = 1
        while (s != "") {
            tag = ""
            if (ustrregexm(s, "\{[^{}]*\}")) tag = ustrregexs(0)
            if (tag == "") {
                part = s
                s = ""
            }
            else {
                part = substr(s, 1, strpos(s, tag) - 1)
                s = substr(s, strlen(part) + strlen(tag) + 1, .)
                // SMCL renders these characters in the current style.
                if (tag == "{c -(}") part = part + "{"
                if (tag == "{c )-}") part = part + "}"
            }
            if (strtrim(part) != "" & style != "{com}" & style != "{input}") {
                visible = visible + part
                if (style != "{err}" & style != "{error}") red = 0
            }
            if (ustrregexm(tag, "^\{(txt|text|err|error|res|result|com|input|reset)\}$")) style = tag
        }
        if (strtrim(visible) != "") out = out \ (strtrim(visible), strofreal(red))
    }
    fclose(fh)
    return(out)
}

void n25_fail(string scalar reason, string scalar line)
{
    errprintf("%s | %s\n", reason, line)
    _error(9)
}

void n25_boundaries(string scalar report, string scalar logpath, real rowvector expected)
{
    real scalar fh, section, i, j, count
    real rowvector seen, last
    string scalar s
    string matrix out
    string colvector problems, hidden
    real colvector which
    real vector hits

    out = n25_output(logpath)
    seen = (0,0,0,0)
    last = seen
    problems = J(0,1,"")
    hidden = J(0,1,"")
    which = J(0,1,.)
    section = 0
    fh = fopen(report, "r")
    while (rows(s = fget(fh))) {
        if (s == "Files:") break
        if (strpos(s, "FORM ERRORS (") == 1) section = 1
        if (strpos(s, "Unsatisfied constraints:") == 1) section = 2
        if (strpos(s, "Repaired blocks:") == 1) section = 3
        if (strpos(s, "Notes:") == 1) section = 4
        if (!section) continue
        seen[section] = 1
        if (section <= 2) {
            problems = problems \ strtrim(s)
            which = which \ section
        }
        else hidden = hidden \ strtrim(s)
    }
    fclose(fh)
    if (any(seen :!= expected)) n25_fail("Unexpected report sections", report)
    if (expected[3] & !any(hidden :== "repair_check, row 5")) n25_fail("No repair entry", report)
    if (expected[4] & expected[1]+expected[2] > 0 & !any(hidden :== "notice, row 6")) {
        n25_fail("No note entry", report)
    }

    // Match entire lines. A repair may have exactly the same submissions
    // line as one or both problems. Only the problem copies may appear.
    for (i = 1; i <= rows(problems); i++) {
        s = problems[i]
        hits = selectindex(out[.,1] :== s)
        count = sum(problems :== s)
        if (length(hits) != count) n25_fail("Wrong number of problem lines", s)
        if (any(out[hits,2] :!= "1")) n25_fail("Problem line not in red", s)
        section = which[i]
        for (j = 1; j <= length(hits); j++) {
            if (hits[j] > last[section]) break
        }
        if (j > length(hits)) n25_fail("Problem lines out of order", s)
        last[section] = hits[j]
    }
    for (i = 1; i <= rows(hidden); i++) {
        s = hidden[i]
        count = 0
        for (j = 1; j <= rows(out); j++) {
            if (strpos(out[j,1], s)) count++
        }
        if (count != sum(problems :== s)) n25_fail("Leaked repair or note line", s)
    }
}
end

program define n25_case
    args scenario errors unsat repairs notes
    local f "$CTOSIM_TESTDIR/fixtures"
    local flag = cond(`notes', "exportnotes", "")
    local dir "`scenario'`notes'"
    log using "`dir'.smcl", smcl name(sections)
    ctosim using "`f'/sections25.xml", n(2) seed(27) clear saving(`dir') ///
        config("`f'/sections25_`scenario'.json") `flag'
    local report "`r(report)'"
    local e = r(formerrors)
    local u = r(unsatisfied)
    log close sections
    assert `e' == `errors' & `u' == `unsat'
    if _N != 2 error 9
    if `notes' assert notice__shown == 1 & notice__final == 1
    mata: n25_boundaries(st_local("report"), "`dir'.smcl", (`errors', `unsat', `repairs', `notes'))
end
