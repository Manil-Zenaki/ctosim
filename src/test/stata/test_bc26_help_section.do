version 16.0
do "$CTOSIM_TESTDIR/repairs24-help.do"
findfile ctosim.sthlp
local path "`r(fn)'"

mata:
// Recognize labelled rates or a parallel list in type order. Keep each
// rate with its type, so swapping 5% and 20% is not enough to pass.
real scalar bc26_rates(string scalar s)
{
    string rowvector t, p
    string scalar gap, sep
    real scalar i
    t = ("\btype\s*1\b", "\btype\s*2\b", "\btype\s*3\b")
    p = ("(?<![\d.])(?:5(?:\.0+)?\s*(?:%|percent)|0?\.050*\b)",
         "(?<![\d.])(?:10(?:\.0+)?\s*(?:%|percent)|0?\.10*\b)",
         "(?<![\d.])(?:20(?:\.0+)?\s*(?:%|percent)|0?\.20*\b)")
    sep = "[ ,/and&]+"
    if (ustrregexm(s, "\btypes?\s*1" + sep + "(?:type\s*)?2" + sep + "(?:type\s*)?3\b.{0,120}" +
        p[1] + sep + p[2] + sep + p[3])) return(1)
    gap = "(?:(?!\btype\s*[123]\b|\d+\s*%).){0,100}"
    for (i = 1; i <= 3; i++) {
        if (!ustrregexm(s, t[i] + gap + p[i]) &
            !ustrregexm(s, p[i] + "\s*(?:for|:|=|-|\()\s*" + t[i])) return(0)
    }
    return(1)
}

real rowvector bc26_claims(string scalar section)
{
    string scalar s, form, question, check, identity, config, differ, independent, need
    real rowvector ok
    s = ustrlower(section)
    form = "\bforms?\b|xlsform|\.xlsx|\.xml"
    question = "question|field|variable|item|column"
    check = "back[ -]?check|reinterview"
    identity = "\bid\s*\("
    config = "config|json|key|setting|object|parameter|\x22backcheck\x22\s*:"
    differ = "differ|disagree|mismatch|discrepan|chang|unequal|don.t match|not match"
    independent = "own|separate|second|another|different|distinct|independent|new form|two forms"
    need = "need|requir|install|depend|must|only|provide|give|supply|specif|with |without|set "
    ok = J(1, 15, 0)
    ok[1] = r24_near(s, check, 130, (form, independent))
    ok[2] = r24_near(s, "\bmatch\b", 225, ("name", question, "same|identical|by name|shar|link|common|correspond|match by"))
    ok[3] = bc26_rates(s) & ustrregexm(s, "default|unless|normally|usual|standard|base rate|starts? (at|with)|without (a |any )?config")
    ok[4] = r24_near(s, "unclass|not (explicitly )?(class|list|assign|typ|put|specif)|untyped|no type|unassign|otherwise|all other|by default|left out|not in", 175,
        ("type\s*3", "report", "list|name|show|appear|flag|report|mention|print|record"))
    ok[5] = r24_near(s, "\bbackcheck\b", 430,
        (config, "share|fraction|proportion|percent|how many interview|sample", "day", "back[ -]?checkers\b|number of (checkers|auditors)"))
    ok[6] = r24_near(s, "\bbackcheck\b", 550, (config, "type", "rate|probabil|chance"))
    ok[7] = r24_near(s, "\bsame\b", 105,
        ("exact|identical|cop(y|ied|ies)|never|always|unchanged|without change|no (difference|change)|fixed|must (agree|match)|stay|keep|cannot|do not|don.t|unchanging"))
    ok[8] = r24_near(s, "\bown\b", 135, (question, "only|independent|separate|itself|specific|unrelated|not |nothing to do|own (question|field)|belong|just for|not shared|unshared"))
    ok[9] = r24_near(s, "\bbackchecker\b", 130,
        ("who|name|number|identif|holds?|records?|person|own|checker.s|interviewer|username"))
    ok[10] = ustrregexm(s, "\x22backcheck\x22\s*:\s*\{\s*\x22(share|mindays|maxdays|backcheckers|type[123]|rates|same|own|backchecker|match)\x22\s*:\s*(\d|\.|\[|\{|\x22)")
    ok[11] = r24_near(s, "\bproblems\b", 225,
        ("fals|fake|wrong|inject|invent|made.up|fabricat|tamper|alter|outlier|distort|manipulat|cheat|lie\b|untrue|bad answer|corrupt",
         "find|found|detect|expos|reveal|catch|caught|uncover|spot|correct|show|flag|discover|disagree|differ|true answer|bring.*light|identif"))
    ok[12] = r24_near(s, "differences\.csv", 205,
        ("answer|value|cell|question|variable|field|response|row|line|record",
         "differ(?!ences\.csv)|disagree|mismatch|discrepan|unequal|don.t match|not match|comparison|reason|why"))
    ok[13] = r24_near(s, "ipabcstats\.do", 215, ("\bipa\b", "\bipabcstats\b(?!\.do)", need))
    ok[14] = r24_near(s, "ipabcstats\.do", 230, (identity, need))
    ok[15] = ustrregexm(s, "back[ -]?check")
    return(ok)
}

void bc26_help(string scalar path)
{
    real matrix found
    string rowvector sections, claims
    real scalar i
    sections = r24_sections(path)
    claims = ("separate form", "names and match", "types and default rates",
        "unclassified type 3 in the report", "share, days and back-checkers",
        "configurable types and rates", "same", "own", "backchecker",
        "backcheck configuration example", "discovery of injected problems",
        "differences.csv contents", "IPA ipabcstats requirement", "survey id() requirement",
        "back-checks")
    found = J(cols(sections), cols(claims), 0)
    for (i = 1; i <= cols(sections); i++) {
        found[i,.] = bc26_claims(sections[i])
        if (all(found[i,.])) return
    }
    for (i = 1; i <= cols(claims); i++) {
        if (!any(found[.,i])) errprintf("Missing explanation of %s\n", claims[i])
    }
    errprintf("Expected the back-check explanations together in one help section\n")
    _error(9)
}
bc26_help(st_local("path"))
end
