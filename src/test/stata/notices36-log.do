version 16.0
do "$CTOSIM_TESTDIR/notices36-cases.do"

mata:
// Test each phrase independently. In particular, a filter detail in the
// report also says "always blank" and is never a valid survey notice.
void notice36_lines(string scalar dir, real scalar blanks, real scalar filters)
{
    string matrix out, plain
    string scalar path, line, s
    string rowvector phrases
    real rowvector expected, seen
    real scalar i, j

    out = n25_output(dir + ".smcl")
    plain = f33_plain(dir)
    phrases = ("always blank", "unknown column")
    expected = (blanks, filters)
    seen = (0,0)
    path = ustrlower(st_global("CT_TEST_WORK") + "/" + dir + "/run-report.txt")
    for (i = 1; i <= rows(out); i++) {
        line = out[i,1]
        for (j = 1; j <= 2; j++) {
            if (!strpos(ustrlower(line),phrases[j])) continue
            seen[j] = seen[j] + 1
            if (!expected[j] | seen[j] > 1) n25_fail("Unexpected or duplicate notice",line)
            if (strpos(line,"ctosim: ") != 1 | !strpos(line,phrases[j])) n25_fail("Wrong notice wording",line)
            if (out[i,2] == "1" | !any(plain[.,1] :== line)) n25_fail("Red text in notice",line)
            s = ustrlower(subinstr(line,char(92),"/"))
            if (!strpos(s,path)) n25_fail("Missing absolute report path",line)
            s = subinstr(s,path,"")
            if (strpos(s,phrases[3-j])) n25_fail("Two sections on a single line",line)
            if (!ustrregexm(s,"\b" + strofreal(expected[j]) + "\b")) n25_fail("Wrong entry count",line)
        }
    }
    for (j = 1; j <= 2; j++) {
        if (expected[j] & !seen[j]) n25_fail("Missing survey notice",phrases[j])
    }
}

// Reject even a single leaked heading, question, expression or advice line.
void notice36_hidden(string scalar dir)
{
    string matrix out
    string scalar pattern
    real scalar i

    out = fp30_output(dir)
    pattern = "what always stays blank:|choice filters on an unknown column:|" +
              "survey36_|audit36_|never displayed, so|refers to one instance with brackets|" +
              "appearance: background|remove the background appearance|use indexed.repeat|" +
              "region36|copy the values into a new column"
    for (i = 1; i <= rows(out); i++) {
        if (ustrregexm(ustrlower(out[i,1]),pattern)) n25_fail("Exposed report section",out[i,1])
    }
}

void notice36_no_red(string scalar dir)
{
    string matrix out
    real scalar i
    out = n25_output(dir + ".smcl")
    for (i = 1; i <= rows(out); i++) {
        if (out[i,2] == "1" & ustrregexm(ustrlower(out[i,1]),"run-report\.txt|form.*(problem|issue|error)|always blank|unknown column")) {
            n25_fail("Unexpected red message without form problems",out[i,1])
        }
    }
}

void notice36_final(string scalar dir)
{
    string scalar before, after
    before = f33_tail("base")
    after = f33_tail(dir)
    if (!strpos(ustrlower(before),"run-report.txt")) n25_fail("Missing baseline final message",before)
    if (ustrregexm(ustrlower(after),"always ?blank|unknown ?column")) n25_fail("Notice in final message",after)
    if (before != after) n25_fail("Notices changed the final message",after)
}
end
