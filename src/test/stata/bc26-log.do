version 16.0
// Reuse the Results reader that excludes echoed commands and tracks SMCL styles.
do "$CTOSIM_TESTDIR/notes25-log.do"

mata:
void bc26_summary(string scalar path, string scalar k, string scalar d, real scalar ipa)
{
    string matrix out
    string scalar s, nchecked, ndiff, run, line
    real scalar i, checked, differences, csv, command

    out = n25_output(path)
    nchecked = "\b" + k + "\b"
    ndiff = "\b" + d + "\b"
    run = "(^|\s)(do|run)\s+[^\r\n]*ipabcstats\.do\b"
    checked = differences = csv = command = 0
    for (i = 1; i <= rows(out); i++) {
        line = out[i,1]
        s = ustrlower(subinstr(line, char(92), "/"))
        if (ustrregexm(s, nchecked + "\s+(interviews?|back[ -]?checks?|submissions?)\b") |
            ustrregexm(s, "(interviews? (back[ -]?)?checked|back[ -]?checks?|checked)\s*[:=]?\s*" + nchecked)) checked++
        if (ustrregexm(s, ndiff + "\s+(\w+ ){0,2}differences?\b") |
            ustrregexm(s, "differences?\s*[:=]?\s*" + ndiff)) differences++
        if (strpos(s, "backcheck/differences.csv")) csv++
        if (ustrregexm(s, run)) command++
    }
    if (!checked) n25_fail("Missing checked interview count " + k, path)
    if (!differences) n25_fail("Missing difference count " + d, path)
    if (!csv) n25_fail("Missing path to differences.csv", path)
    if ((command > 0) != ipa) n25_fail("Wrong presence of ipabcstats.do command", path)
}

// The back-check follows problem sections. Catch a red display loop
// that continues into the next section, including its indented details.
void bc26_color(string scalar report, string scalar path, real scalar problem)
{
    real scalar fh, inside, i, redproblem, count
    string scalar s, line
    string matrix out
    string colvector section

    out = n25_output(path)
    fh = fopen(report, "r")
    inside = redproblem = 0
    section = J(0,1,"")
    while (rows(s = fget(fh))) {
        if (s == "Files:") break
        if (strpos(s, "Back-check:") == 1) inside = 1
        if (inside & strtrim(s) != "") section = section \ strtrim(s)
    }
    fclose(fh)
    if (!inside) n25_fail("Missing back-check section", report)
    for (i = 1; i <= rows(out); i++) {
        if (out[i,2] != "1") continue
        line = out[i,1]
        if (strpos(line, "Unsatisfied constraints:")) redproblem = 1
        for (count = 1; count <= rows(section); count++) {
            if (strpos(line, section[count])) n25_fail("Red back-check report text", line)
        }
        if (ustrregexm(ustrlower(line), "back[ -]?checks?:? +[0-9]|interviews? checked|[0-9] differences?\b")) {
            n25_fail("Red back-check summary", line)
        }
    }
    if (problem & !redproblem) n25_fail("Expected red unsatisfied constraints", path)
}
end
