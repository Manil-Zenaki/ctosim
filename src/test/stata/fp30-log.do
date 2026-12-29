version 16.0
do "$CTOSIM_TESTDIR/notes25-log.do"

mata:
// Keep raw XLSForm references as visible text when the SMCL reader removes
// formatting tags. Already escaped braces are handled by n25_output itself.
string matrix fp30_output(string scalar dir)
{
    real scalar fh, dest
    string scalar s

    fh = fopen(dir + ".smcl", "r")
    dest = fopen(dir + ".visible", "w")
    while (rows(s = fget(fh))) {
        s = ustrregexra(s, "(?<=\x24)\{(\w+)\}", "{c -(}" + char(36) + "1{c )-}")
        fput(dest, s)
    }
    fclose(fh)
    fclose(dest)
    return(n25_output(dir + ".visible"))
}

real scalar fp30_count(string scalar s, real scalar n, string scalar label)
{
    string scalar number, noun
    number = "\b" + strofreal(n) + "\b"
    noun = "(?:" + label + ")"
    return(ustrregexm(s, number + "\s+" + noun + "|" + noun +
        "\s*(?:\([^)]*\)\s*)?[:=]?\s*" + number))
}

void fp30_sections(string scalar dir, real scalar expected)
{
    real scalar fh, section, hide, show, i, j, last, warning, count
    real colvector which, positions, used
    real vector hits
    string scalar s
    string colvector shown, hidden
    string matrix out

    out = fp30_output(dir)
    shown = hidden = J(0,1,"")
    which = J(0,1,.)
    section = hide = show = 0
    fh = fopen(dir + "/run-report.txt", "r")
    while (rows(s = fget(fh))) {
        if (s == "Files:") break
        if (substr(s,1,1) != " ") {
            hide = strpos(s, "Repaired blocks:") > 0
            show = ustrregexm(s, "^(Back-check form: )?(FORM ERRORS \(|QUESTIONS WITHOUT ANY CHOICE:|ANSWERS ERASED BY THE FORM:|Unsatisfied constraints:)")
            if (show) section++
        }
        if (hide) hidden = hidden \ strtrim(s)
        else if (show) {
            shown = shown \ strtrim(s)
            which = which \ section
        }
    }
    fclose(fh)
    if (section != expected) n25_fail("Unexpected number of problem sections", dir)

    // A shared submissions or expression line must occur once per entry.
    // Order is constrained within each section only (11 Amendment 6).
    positions = J(section,1,0)
    used = J(rows(out),1,0)
    for (i = 1; i <= rows(shown); i++) {
        s = shown[i]
        hits = selectindex(out[.,1] :== s)
        if (length(hits) != sum(shown :== s)) n25_fail("Missing or duplicated problem line", s)
        if (any(out[hits,2] :!= "1")) n25_fail("Expected the whole line in red", s)
        for (j = 1; j <= length(hits); j++) {
            if (!used[hits[j]] & hits[j] > positions[which[i]]) break
        }
        if (j > length(hits)) n25_fail("Problem detail out of order", s)
        used[hits[j]] = 1
        positions[which[i]] = hits[j]
    }
    for (i = 1; i <= rows(hidden); i++) {
        for (j = 1; j <= rows(out); j++) {
            if (strpos(out[j,1], hidden[i])) n25_fail("Exposed repaired block", hidden[i])
        }
    }
    last = max((0 \ positions))
    warning = count = 0
    for (i = 1; i <= rows(out); i++) {
        s = ustrlower(out[i,1])
        if (out[i,2] == "1" & ustrregexm(s, "^(back-check: 7 of|compared: |type [123] |not compared |differences: 0 drawn|files:|problems_wide\.csv)")) {
            n25_fail("Red display ran past problem section", s)
        }
        if (i > last & fp30_count(s, 2, "warnings?")) count = i
        if (strpos(s, "fp30_warning_")) {
            if (!count | count >= i) n25_fail("Expected warning count after problems and before warnings", dir)
            warning++
            if (!strpos(s, "fp30_warning_" + strofreal(warning))) n25_fail("Unexpected warning", s)
        }
    }
    if (warning != 2) n25_fail("Missing warning detail", dir)
}

// Match the final uninterrupted red output, ignoring Stata's own error code.
void fp30_final(string scalar dir, real rowvector counts, | real scalar failed)
{
    string matrix out
    string scalar s, path, last
    string rowvector labels
    real scalar i, endline

    if (args() == 2) failed = 0
    out = fp30_output(dir)
    endline = rows(out)
    if (failed) {
        while (endline > 0) {
            if (!ustrregexm(out[endline,1], "^r\(459\);?$")) break
            endline--
        }
        for (i = 1; i <= endline; i++) {
            if (ustrregexm(out[i,1], "^r\(459\);?$")) n25_fail("Message after failure", dir)
        }
    }
    s = ""
    for (i = endline; i >= 1; i--) {
        if (out[i,2] != "1") break
        s = out[i,1] + " " + s
    }
    s = ustrlower(subinstr(s, char(92), "/"))
    path = ustrlower(st_global("CT_TEST_WORK") + "/" + dir + "/run-report.txt")
    if (!sum(counts)) {
        if (strpos(s, path) | ustrregexm(s, "form.{0,45}(problems?|issues?)")) {
            n25_fail("Unexpected final problem message", s)
        }
        return
    }
    if (!strpos(s, "form") | !ustrregexm(s, "\b(problems?|issues?|errors?)\b")) {
        n25_fail("Missing final red form problem message", dir)
    }
    // A long path may wrap at the Results window's line width.
    if (!strpos(s, path) & !strpos(subinstr(s," ",""), subinstr(path," ",""))) {
        n25_fail("Missing absolute report path in red suffix", s)
    }
    if (!ustrregexm(s, "enumerator") | !ustrregexm(s, "block|prevent|cannot|unable|stop")) {
        n25_fail("Missing explanation of blocking form errors", s)
    }
    labels = ("(?:form )?errors?|formerrors",
              "unsatisfied constraints?|unsatisfied",
              "(?:questions? )?(?:with(?:out)? |offering |having )?(?:no |any |empty )?(?:choices?|options?)(?: lists?)?|emptychoices|empty (?:choice )?lists?",
              "(?:questions? (?:with |whose )?)?(?:answers? (?:that )?(?:the form )?(?:may (?:be )?|can (?:be )?)?" +
              "(?:eras|los|remov)\w*(?: by the form| or (?:may |possibly )?eras\w*)?|(?:lost|erased|removed|at-risk) answers?)|lostanswers",
              "back[ -]?check(?:'s)?(?: form)?(?: problems?| issues?| errors?)?|(?:problems?|issues?) (?:in|on|of) (?:the )?back[ -]?check(?: form)?|bcformproblems")
    for (i = 1; i <= cols(counts); i++) {
        if (!fp30_count(s, counts[i], labels[i])) {
            n25_fail("Missing final count " + strofreal(counts[i]) + " for " + labels[i], s)
        }
    }
    last = ustrlower(subinstr(out[endline,1], char(92), "/"))
    if (!strpos(last, "run-report.txt") & !ustrregexm(last, "form|enumerator|problem|issue|constraint|choice|answer|back[ -]?check")) {
        n25_fail("Unrelated output follows final message", last)
    }
}
end
