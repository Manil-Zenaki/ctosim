version 16.0
do "$CTOSIM_TESTDIR/notes25-log.do"

mata:
void d28_notice(string scalar path, string scalar order)
{
    string matrix out
    string scalar line, s, masks, risk, read, source, recovery
    real scalar i, j, pairs

    out = n25_output(path)
    s = ""
    pairs = 0
    masks = "\b(dmy|mdy|ymd|dym|ydm|myd)(hms?)?\b"
    risk = "(los[est]|lost|losing|miss|blank|empty|drop|discard|fail|won.t|wouldn.t|cannot|can.t|unread|not (be )?(read|import|load|parse|convert))"
    read = "(read|recover|import|load|pars|convert|interpret|process|handl|keep|kept|retain|fill|preserv|recogn|underst|accept|use[sd]?|retry|trie[sd]|fallback|fall[s]? back|adjust|adapt|work|account|compensat)"
    source = "(export|csv|download|surveycto|real|actual)"
    for (i = 1; i <= rows(out); i++) {
        line = ustrlower(out[i,1])
        if (strpos(line,"hidden import output")) n25_fail("Import output escaped run", line)
        s = s + " " + line
        if (order == "") continue
        if (ustrregexm(line,"\b"+order+"\b") & ustrregexm(line,"\bmdy\b") &
            !ustrregexm(line,"replac|change|switch|instead|edit")) pairs++
        if (out[i,2] == "1" & ustrregexm(line, masks+"|date|"+source+"|"+risk+"|ctosim")) {
            n25_fail("Date notice in error style", line)
        }
        // A notice may mention MDY again in the remedy. A repeated
        // explanatory line, on the other hand, indicates multiple notices.
        if (ustrregexm(line,masks) | (strpos(line,"date") & ustrregexm(line,risk))) {
            for (j = 1; j < i; j++) {
                if (out[j,1] == out[i,1]) n25_fail("Repeated date notice",line)
            }
        }
    }
    s = ustrregexra(s,"\s+"," ")
    if (order == "") {
        if (ustrregexm(s,masks+"|\b(day|month)[ -]first\b|date (mask|order)|dates? (would be )?(lost|missing)")) {
            n25_fail("Unexpected or premature date notice",s)
        }
        return
    }
    if (pairs > 1) n25_fail("Repeated date order comparison",s)
    if (!ustrregexm(s,"\b"+order+"\b") | !ustrregexm(s,"\bmdy\b")) n25_fail("Missing date orders",s)
    if (!ustrregexm(s,"(do[ -]?file|template|import script|\.do\b)") |
        !ustrregexm(s,"(simulat|export|csv|ctosim)") | !strpos(s,"date")) {
        n25_fail("Missing template and export explanation",s)
    }
    recovery = "(ctosim|here|still|anyway|nonetheless|nevertheless|anyhow|these|this (run|import)|success|automati|we |both|all the same|simulated (data|dates|values)|despite|regardless)"
    if (!ustrregexm(s,recovery+".{0,100}"+read+"|"+read+".{0,65}"+recovery)) {
        n25_fail("Missing explanation of how the simulated dates were read",s)
    }
    if (!ustrregexm(s,source+".{0,150}"+risk+"|"+risk+".{0,150}"+source) |
        !ustrregexm(s,"real|actual|outside|without|would|will|if |production|live |original|ordinary|directly|normally|on its own")) {
        n25_fail("Missing risk of losing dates with real exports",s)
    }
}
end
