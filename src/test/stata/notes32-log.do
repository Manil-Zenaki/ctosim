version 16.0
do "$CTOSIM_TESTDIR/fp30-log.do"

mata:
// Compare whole visible lines, including identical details for distinct notes.
// Constrain order within each section only. A CLI summary is not a heading.
void n32_sections(string scalar dir, real scalar expected)
{
    real scalar fh, section, show, hide, i, j, count, first, boundary
    real colvector which, used, last
    real vector hits
    string matrix out
    string colvector lines, hidden
    string scalar s

    out = fp30_output(dir)
    lines = hidden = J(0,1,"")
    which = J(0,1,.)
    section = show = hide = count = 0
    fh = fopen(dir + "/run-report.txt", "r")
    while (rows(s = fget(fh))) {
        if (s == "Files:") break
        if (substr(s,1,1) != " ") {
            show = ustrregexm(s, "^(Back-check form: )?(FORM ERRORS \(|QUESTIONS WITHOUT ANY CHOICE:|ANSWERS ERASED BY THE FORM:|NOTES THAT BLOCK THE FORM:|Unsatisfied constraints:)")
            hide = ustrregexm(s, "^(Back-check form: )?(Repaired blocks:|Notes:)")
            if (show) section++
            if (strpos(s,"NOTES THAT BLOCK THE FORM:")) count++
        }
        if (show) {
            lines = lines \ strtrim(s)
            which = which \ section
        }
        if (hide) hidden = hidden \ strtrim(s)
    }
    fclose(fh)
    if (count != expected) n25_fail("Missing blocking section in report", dir)

    last = J(section,1,0)
    used = J(rows(out),1,0)
    for (i = 1; i <= rows(lines); i++) {
        s = lines[i]
        hits = selectindex(out[.,1] :== s)
        if (length(hits) != sum(lines :== s)) n25_fail("Missing or repeated line", s)
        if (any(out[hits,2] :!= "1")) n25_fail("Expected red throughout", s)
        for (j = 1; j <= length(hits); j++) {
            if (!used[hits[j]] & hits[j] > last[which[i]]) break
        }
        if (j > length(hits)) n25_fail("Out of order", s)
        last[which[i]] = hits[j]
        used[hits[j]] = 1
    }

    first = boundary = 0
    for (i = 1; i <= rows(out); i++) {
        s = ustrlower(out[i,1])
        for (j = 1; j <= rows(hidden); j++) {
            if (out[i,1] == hidden[j]) n25_fail("Leaked ordinary note or repair", out[i,1])
        }
        if (out[i,2] == "1" & ustrregexm(s,"^(files:|problems_wide\.csv|back-check: 7 of|compared:|type [123] )")) {
            n25_fail("Red section ran past its end", s)
        }
        if (i > max(last) & fp30_count(s,2,"warnings?")) boundary = i
        if (!first & strpos(s,"fp30_warning_1")) first = i
    }
    if (!boundary | first <= boundary) n25_fail("Expected problems before warning count and detail",dir)
}

// Restrict the new count to the last red message, never the CLI summary,
// section title or warning text. All older counts may be zero here.
void n32_final(string scalar dir, real scalar notes, real rowvector others, | real scalar failed)
{
    string matrix out
    string scalar s, label, path
    string rowvector labels
    real scalar i

    if (args() == 3) failed = 0
    out = fp30_output(dir)
    s = ""
    for (i = rows(out); i >= 1; i--) {
        if (failed & ustrregexm(out[i,1],"^r\(459\);?$")) {
            if (s != "") n25_fail("Final message after the template error",dir)
            continue
        }
        if (out[i,2] != "1") break
        s = out[i,1] + " " + s
    }
    s = ustrlower(subinstr(s,char(92),"/"))
    label = "blockingnotes|blocking (?:required )?notes?|(?:required )?notes?(?: (?:that |which )?block(?:s|ing)?(?: the form| the enumerator)?)?"
    if (!fp30_count(s,notes,label)) n25_fail("Missing final blocking note count " + strofreal(notes),s)
    path = ustrlower(st_global("CT_TEST_WORK") + "/" + dir + "/run-report.txt")
    if (!strpos(subinstr(s," ",""),subinstr(path," ",""))) n25_fail("Missing absolute report path",s)
    if (!strpos(s,"form") | !ustrregexm(s,"problems?|issues?|errors?")) n25_fail("Missing form problem message",s)
    labels = ("(?:form )?errors?|formerrors", "unsatisfied(?: constraints?)?",
              "emptychoices|(?:questions? )?(?:with(?:out)? |having |offering )?(?:any |empty |no )?(?:choices?|options?)(?: lists?)?|empty lists?",
              "lostanswers|(?:lost|erased|removed|at-risk) answers?|(?:questions? (?:with |whose )?)?answers? (?:that )?(?:the form )?(?:may (?:be )?|can (?:be )?)?(?:eras|los|remov)\w*(?: by the form)?",
              "bcformproblems|back[ -]?check(?:'s)?(?: form)?(?: problems?| issues?| errors?)?|(?:problems?|issues?) (?:of|in|on) (?:the )?back[ -]?check(?: form)?")
    for (i = 1; i <= cols(others); i++) {
        if (!fp30_count(s,others[i],labels[i])) n25_fail("Missing count for " + labels[i],s)
    }
}
end
