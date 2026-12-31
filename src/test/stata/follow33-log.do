version 16.0
do "$CTOSIM_TESTDIR/notes32-log.do"

mata:
// Re-read the SMCL with error spans suppressed, including style changes
// partway through a line. A red count or path alone is also a failure.
string matrix f33_plain(string scalar dir)
{
    real scalar fh, dest
    string scalar s

    fh = fopen(dir + ".smcl", "r")
    dest = fopen(dir + ".plain", "w")
    while (rows(s = fget(fh))) {
        fput(dest, ustrregexra(s, "\{(?:err|error)\}", "{com}"))
    }
    fclose(fh)
    fclose(dest)
    return(n25_output(dir + ".plain"))
}

void f33_notice(string scalar dir, real scalar count)
{
    string matrix out, plain
    string scalar path, line, text, phrase
    real scalar i, seen

    out = n25_output(dir + ".smcl")
    path = ustrlower(st_global("CT_TEST_WORK") + "/" + dir + "/run-report.txt")
    phrase = "do not follow a correction"
    seen = 0
    for (i = 1; i <= rows(out); i++) {
        line = out[i,1]
        if (!strpos(ustrlower(line), phrase)) continue
        seen++
        if (!count) n25_fail("Unexpected correction notice", line)
        if (seen > 1) n25_fail("Repeated correction notice", line)
        if (strpos(line,"ctosim: ") != 1 | !strpos(line,phrase)) n25_fail("Wrong prefix or phrase", line)
        text = ustrlower(subinstr(line, char(92), "/"))
        if (!strpos(text,path)) n25_fail("Missing absolute report path on notice line", line)
        // A number embedded in a test directory or the report path is not a count.
        text = subinstr(text,path,"")
        if (!ustrregexm(text, "\b" + strofreal(count) + "\b")) n25_fail("Wrong survey count", line)
        plain = f33_plain(dir)
        if (out[i,2] == "1" | !any(plain[.,1] :== line)) n25_fail("Error style in notice", line)
    }
    if (seen != (count > 0)) n25_fail("Expected exactly one notice per survey section", dir)
}

void f33_hidden(string matrix out)
{
    string scalar line, detail
    real scalar i

    // The read-only protection alone names no field.
    detail = "survey33_|audit33_|protection, read only: yes|protection, relevance of the repeat:|" +
             "filled in once from other answers|its extra instances stay when the count goes down"
    for (i = 1; i <= rows(out); i++) {
        line = out[i,1]
        if (strpos(line,"ANSWERS THAT DO NOT FOLLOW A CORRECTION:") |
            ustrregexm(ustrlower(line),detail)) n25_fail("Exposed correction section", line)
    }
}

// Compare the complete red suffix of otherwise identical runs. Use equal
// length output directories to preserve any wrapping of the report path.
string scalar f33_tail(string scalar dir)
{
    string matrix out
    string scalar s
    real scalar i

    out = n25_output(dir + ".smcl")
    s = ""
    for (i = rows(out); i >= 1; i--) {
        if (ustrregexm(out[i,1],"^r\(459\);?$")) continue
        if (out[i,2] != "1") break
        s = out[i,1] + " " + s
    }
    s = subinstr(s,char(92),"/")
    return(subinstr(s, "/" + dir + "/", "/output/"))
}

void f33_same_final(string scalar dir)
{
    string scalar before, after
    before = f33_tail("base")
    after = f33_tail(dir)
    if (before != after) n25_fail("Correction risks changed the final red message", after)
}
end
