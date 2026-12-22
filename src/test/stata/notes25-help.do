version 16.0
// Reuse the SMCL section reader and proximity matcher. No repair claims
// are required here.
do "$CTOSIM_TESTDIR/repairs24-help.do"
findfile ctosim.sthlp
local path "`r(fn)'"

mata:
n25_sections = r24_sections(st_local("path"))

// Reject an explicitly reversed definition even if the correct words
// appear nearby in the other variable's description.
real scalar n25_swapped(string scalar text, string scalar name, string scalar wrong, string scalar right)
{
    string scalar s, clause

    s = text
    while (ustrregexm(s, name + "\b([^.;]*?)(?=__shown|__final|[.;]|$)")) {
        clause = ustrregexs(1)
        if (ustrregexm(clause, wrong) & !ustrregexm(clause, right)) return(1)
        s = usubstr(s, ustrpos(s, name) + ustrlen(name), .)
    }
    return(0)
}

real rowvector n25_explains(string scalar text)
{
    string scalar s, display, interview, finalstate, correction, skip, off, conditional
    real rowvector ok

    s = ustrlower(text)
    display = "(show|display|appear|see[n]?\b|saw|visib|present|pop(ped)? up)"
    interview = "interview|first (pass|fill)|initial (pass|fill)|during (the )?(visit|walk)"
    finalstate = "(sent|send|submi|finali[sz]|end of|last (state|version)|final (form|version|state|data)|as filed)"
    correction = "(correct|edit|reopen|chang|revis)"
    skip = "(never|not|didn.?t|wasn.?t|unreach|skip|bypass|doesn.?t|isn.?t|no |without)"
    off = "(irrelevant|not relevant|non-?relevant|skip|inactiv|relevance|condition|doesn.?t apply|not applicable|hidden|not entered)"
    conditional = "(when|if|condit|should|supposed|expect|meant|intended|right (time|case))"

    ok = J(1, 10, 0)
    ok[1] = r24_near(s, "__shown\b", 125, (display, interview))
    ok[2] = r24_near(s, "__final\b", 175, (display, finalstate, correction))
    if (n25_swapped(s, "__shown", "as sent|as submitted|after (a |any )?correction", interview)) ok[1] = 0
    if (n25_swapped(s, "__final", "during the interview|first pass", finalstate+"|"+correction)) ok[2] = 0
    ok[3] = r24_near(s, "\b1\b", 65, (display+"|yes|true|relevant"))
    ok[4] = r24_near(s, "\b0\b", 70, (skip+"|\bno\b|false|otherwise|irrelevant|hidden", display+"|\bno\b|false|otherwise|relevant|hidden"))
    if (ustrregexm(s, "\b1\s*(=|:|means|if|for)\s*(not |never |no\b|false\b|hidden)")) ok[3] = 0
    if (ustrregexm(s, "\b0\s*(=|:|means|if|for)\s*(shown|displayed|yes\b|true\b|visible)")) ok[4] = 0
    ok[5] = r24_near(s, "missing|blank|empty|\s\.\s", 200,
            ("group", "repeat", skip, "reach|visit|encounter|got to|skip|pass(ed)? over|came to|come to", off))
    ok[6] = r24_near(s, "alert|warning|message|reminder", 210,
            ("check|test|verify|mak(e|ing) sure|confirm|audit|validat|see (if|whether)|ensure", display, conditional,
             "only|exactly|nowhere else|no other|not (when|otherwise|elsewhere)|shouldn.?t|should not|too often|wrong (time|case)|false positive|and not|if and only if"))
    ok[7] = r24_near(s, "report", 255,
            ("each|every|per note|by note|note by note", "interview|submission|respondent|form[s ]",
             "count|number|how many|tall(y|ies)|total|frequenc", display, "never|zero|\b0\b|none|no (interview|submission)"))
    ok[8] = r24_near(text, "\bexportNotes\b", 175,
            ("(?i)config|json|key|setting", "(?i)true|same|equiv|also|instead|alternat|enable|turn|switch|\bor\b|like|as well"))
    ok[9] = r24_near(s, "surveycto", 155,
            ("export|download|data|csv", "column|variable|field|indicator|flag|__shown",
             "\bno\b|not\b|n.t\b|never|absent|without|omit|lack|only|unlike|doesn|don'|won'"))
    ok[10] = ustrregexm(s, "\bnotes?\b")
    return(ok)
}

void n25_help()
{
    external string rowvector n25_sections
    real scalar i
    real matrix found
    string rowvector claims

    claims = ("__shown during the interview", "__final as sent after corrections",
        "meaning of 1", "meaning of 0", "missing when an enclosing group or repeat is skipped",
        "checking alerts in both directions", "report counts per note including never shown",
        "equivalent exportNotes configuration", "absence from SurveyCTO exports", "notes")
    found = J(cols(n25_sections), cols(claims), 0)
    for (i = 1; i <= cols(n25_sections); i++) {
        found[i,.] = n25_explains(n25_sections[i])
        if (all(found[i,.])) return
    }
    for (i = 1; i <= cols(claims); i++) {
        if (!any(found[.,i])) errprintf("Missing explanation of %s\n", claims[i])
    }
    errprintf("Expected one section explaining note exports\n")
    _error(9)
}
end
