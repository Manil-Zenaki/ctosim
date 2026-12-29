version 16.0
// Shared SMCL reader ignores command echoes and identifies error lines.
do "$CTOSIM_TESTDIR/notes25-log.do"

mata:
void ta29_display(string scalar path, string scalar dir, real scalar k)
{
    real scalar i, countseen, pathseen
    string matrix lines
    string scalar s, number, noun, link, target

    lines = n25_output(path)
    countseen = pathseen = 0
    number = k == 1 ? "\b(1|one)\b" : "\b" + strofreal(k) + "\b"
    noun = "(?:text[ -]?)?audits?(?: (?:csv )?files?)?|(?:csv )?files?"
    link = "[^0-9]{0,36}"
    target = "(?:^|[^a-z0-9_-])" + dir + "/media/?(?:$|[\s.,'" + char(34) + ")\]])"
    for (i = 1; i <= rows(lines); i++) {
        if (lines[i,2] == "1") continue
        s = ustrlower(subinstr(lines[i,1], char(92), "/"))
        if (ustrregexm(s, target)) pathseen = 1
        if (ustrregexm(s, number + link + "\b(" + noun + ")\b") |
            ustrregexm(s, "\b(" + noun + ")\b" + link + number) |
            (ustrregexm(s, target) & ustrregexm(s, number))) countseen = 1
    }
    if (!countseen) n25_fail("Expected plain text audit count " + strofreal(k), path)
    if (!pathseen) n25_fail("Expected plain survey directory " + dir + "/media", path)
}
end
