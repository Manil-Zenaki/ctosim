version 16.0
do "$CTOSIM_TESTDIR/repairs24-help.do"
findfile ctosim.sthlp
local help "`r(fn)'"

mata:
// Each row is evaluated on just one visible help section. Use local
// context for each claim so unrelated examples cannot supply the answer.
real rowvector ta29_claims(string scalar text)
{
    real rowvector ok
    string scalar s, question, visit, time, back, screen, sum

    s = ustrlower(text)
    question = "question|field|item"
    visit = "visit|return|pass|stop|appear"
    time = "time|duration|seconds?|spen[dt]"
    back = "back\b|revisit|return|retrace"
    screen = "screen|page|field[ -]list"
    sum = "\bsum(?:s|med|ming)?\b|\badd|total|combin|accumul"
    ok = J(1, 13, 0)
    ok[1] = r24_near(s, "\btext[ -]audit\b", 130, ("form|survey", "field|type|row", "need|require|must|has|have|contain|include|add|put|insert|with|only|present"))
    ok[2] = r24_near(s, "appearance", 380, ("eventlog", "\bchoices\b", "\bp\s*=\s*(#|[0-9]|%|[a-z])"))
    ok[3] = r24_near(s, "interview|simulat|walk", 250, (visit+"|event|follow|track|reflect", "paus|break|interrupt|reopen", "correct|edit|repair|chang"))
    ok[4] = r24_near(s, back, 180, ("enumerator|interviewer|collector", "earlier|prior|previous|preced|already|back to|revisit", question+"|"+screen))
    ok[5] = r24_near(s, "gobackrate", 160, ("default|normally|usual|unless|standard|by default|preset", "(?<![0-9])0?\.05\b|\b5\s*(%|percent)"))
    ok[6] = r24_near(s, "(?<![0-9.])0(?:\.0+)?\b(?!\.\d)|\bzero\b", 95, ("never|no\b|none|disabl|stop|off|prevent|without|won't|doesn't|don't|eliminat", "gobackrate|"+back))
    ok[7] = ustrregexm(text, "\bgoBackRate\b\x22?\s*[:=]\s*(0(?:\.[0-9]+)?|1(?:\.0+)?)(?![0-9.])")
    ok[8] = r24_near(s, "event[ -]?log", 260, (question, "rows?|lines?|entr(y|ies)|records?", "several|multiple|more than once|more than one|again|repeat|each|per visit|every|twice|many|as often"))
    ok[9] = r24_near(s, visit, 140, (time, sum, question+"|all (of )?(its |the )?visits"))
    ok[10] = r24_near(s, screen, 175, (question, "each|every|all|both|per question|per field", "whole|entire|full|same|complete|not split|not divided", time))
    ok[11] = r24_near(s, screen, 260, (sum+"|count", "over(count|stat|estimat)|double|twice|several|multiple|more than once|many times|once (per|for each)|repeated|[0-9]+ times|too (much|high|long)|inflat|multipl"))
    ok[12] = r24_near(s, "\b(data|answer|value|variable|column|export|submission|result)s?\b", 150,
        ("unchanged|identical|same|unaffected|unaltered|no (other )?(change|difference)|nothing else|only .*chang|(?:not|n't|never|without|no other).{0,45}(chang|affect|alter|differ|impact)"))
    ok[13] = r24_near(s, "gobackrate", 220, (back, "rate|chance|probabil|often|config|key|setting"))
    return(ok)
}

void ta29_guide(string rowvector sections)
{
    real scalar i
    real matrix found
    string rowvector claims

    claims = ("required text audit field", "appearance options", "interview pauses and corrections",
        "enumerator revisits", "default goBackRate", "zero disables going back",
        "goBackRate example", "multiple event log lines", "time summed across visits",
        "full screen time per question", "double counting screen time", "other data unchanged",
        "goBackRate controls going back")
    found = J(cols(sections), cols(claims), 0)
    for (i = 1; i <= cols(sections); i++) {
        found[i,.] = ta29_claims(sections[i])
        if (all(found[i,.])) return
    }
    for (i = 1; i <= cols(claims); i++) {
        if (!any(found[.,i])) errprintf("Missing explanation of %s\n", claims[i])
    }
    errprintf("Expected the explanations in one text audit section\n")
    _error(9)
}

ta29_guide(r24_sections(st_local("help")))
end
