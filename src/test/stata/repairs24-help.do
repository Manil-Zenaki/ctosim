version 16.0
findfile ctosim.sthlp
local helpfile = r(fn)

mata:
// Keep visible text and section boundaries. Protect literal JSON braces
// while stripping nested SMCL, including formatting inside comments.
string rowvector r24_sections(string scalar path)
{
    real scalar fh
    string scalar s, line, old, group

    fh = fopen(path, "r")
    s = ""
    while (rows(line = fget(fh))) s = s + " " + line
    fclose(fh)

    group = char(36) + "1"
    s = ustrregexra(s, "[\x{201C}\x{201D}]", char(34))
    s = ustrregexra(s, "[\x{2018}\x{2019}]", "'")
    s = ustrregexra(s, "[\x{2010}-\x{2014}]", "-")
    s = ustrregexra(s, "\{(?:c|char) (?:-\(|123)\}", char(1))
    s = ustrregexra(s, "\{(?:c|char) (?:\)-|125)\}", char(2))
    s = subinstr(s, "{{", "{")
    old = ""
    while (s != old) {
        old = s
        s = ustrregexra(s, "\{\*[^{}]*\}", " ")
        s = ustrregexra(s, "\{( *\x22[^{}]*)\}", char(1) + group + char(2))
        s = ustrregexra(s, "\{(?:title|dlgtab):([^{}]*)\}", char(10) + group + " ")
        s = ustrregexra(s, "\{(?:cmd|it|bf|opt|help) +([^{}:]+)\}", group)
        s = ustrregexra(s, "\{[a-zA-Z][^{}:]*:([^{}]*)\}", group)
        s = ustrregexra(s, "\{[a-zA-Z][^{}:]*\}", " ")
    }
    s = subinstr(subinstr(s, char(1), "{"), char(2), "}")
    return(tokens(ustrregexra(s, "[\p{Z}\t ]+", " "), char(10)))
}

// All clues must occur near the SAME mention, in either order. This
// allows reflow and paraphrases without pooling unrelated paragraphs.
real scalar r24_near(string scalar s, string scalar anchor, real scalar radius,
                     string rowvector clues)
{
    real scalar start, pos, width, lo, i
    string scalar rest, match, passage

    start = 1
    rest = s
    while (ustrregexm(rest, anchor)) {
        match = ustrregexs(0)
        pos = start + ustrpos(rest, match) - 1
        width = ustrlen(match)
        lo = max((1, pos - radius))
        passage = usubstr(s, lo, pos + width + radius - lo)
        for (i = 1; i <= cols(clues); i++) {
            if (!ustrregexm(passage, clues[i])) break
        }
        if (i > cols(clues)) return(1)
        start = pos + width
        rest = usubstr(s, start, .)
    }
    return(0)
}

// A repairs array or an individual rule (04 Amendment 19). A named
// blocker may omit fix. A wildcard must omit it. Allow either key order.
real scalar r24_example(string scalar s)
{
    string scalar name, blocker, fix, rule, key
    name = "\x22[^\x22 ](?:[^\x22]*[^\x22 ])?\x22"
    blocker = "\x22blocker\x22 *: *(?!\x22\*\x22)" + name
    fix = "\x22fix\x22 *: *\[ *" + name + "(?: *, *" + name + ")* *\]"
    rule = "\{ *(?:\x22blocker\x22 *: *\x22\*\x22|" +
           blocker + "(?: *, *" + fix + ")?|" + fix + " *, *" + blocker + ") *\}"
    key = "\x22repairs\x22 *:"
    if (!ustrregexm(s, key)) return(ustrregexm(s, rule))
    return(ustrregexm(s, key + " *\[ *" + rule + "(?: *, *" + rule + ")* *\]"))
}

// Give each expectation a name so a failure identifies the missing claim.
r24_claims = ("blocked", "check", "blocker", "wildcard", "fix", "preference",
              "inference", "replay", "blank", "unsatisfied", "count", "changes", "example")

real rowvector r24_check(string scalar section)
{
    external string rowvector r24_claims
    string scalar s, impossible, other, fields, change, omitted, no_rules, report
    string scalar interviews, quantity, repaired, changed, identified, absent
    real scalar blocked, check, blocker, wildcard, fix, preference, inference
    real scalar replay, blank, unsatisfied, count, changes, example

    if (!ustrregexm(section, "\brepairs\b")) return(J(1, cols(r24_claims), 0))
    example = r24_example(section)
    // An example's keys alone cannot explain the rule.
    s = ustrlower(ustrregexra(section, "\{ *\x22[^{}]*\}", " "))
    fields = "\b(?:questions?|fields?|answers?|responses?|items?|values?)\b"
    change = "\b(?:chang|edit|adjust|alter|revis|modif|correct|replac|try|tries|tried|revisit)"
    impossible = "\b(?:no (?:possible |valid |single )?(?:answer|response|value)|nothing|none|" +
                 "impossible|unsatisfiable|cannot|can't|can not|never|always false|no way)\b"
    blocked = r24_near(s, "\bconstraint", 190,
        (impossible, "\benumerator", "\b(?:block|stuck|stop|prevent|halt|trap|cannot proceed|can't proceed)"))
    check = r24_near(s, "\b1 *= *0\b", 120, "\b(?:check|constraint|consistency|validation)\b")

    blocker = r24_near(s, "\bblocker\b", 105,
        ("\b(?:block(?:ed|ing|s)?|stuck|fails?|check|unsatisfiable)\b",
         "\b(?:questions?|fields?|checks?|items?|names?)\b"))
    other = "\b(?:others?|remaining|rest|otherwise|else|fallback|catch[ -]?all|unmatched|" +
            "unlisted|not (?:otherwise |already |explicitly )?(?:named|listed|specified|covered|matched)|no (?:other |specific )?rule)\b"
    wildcard = r24_near(s, "\*", 145, ("\bblocker\b", other))

    fix = r24_near(s, "\bfix\b", 115, (fields, change))
    preference = r24_near(s, "\bfix\b", 140,
        "\b(?:prefer|priorit|in (?:the |that |this |listed |given )?order|ordered|first choice|first to last|left to right)")
    absent = "\b(?:without|no|omit\w*|leave out|missing|absent|skip\w*|drop\w*|in the absence of|" +
             "(?:not|don't) (?:give|set|specify|provide|supply|include))\W+(?:the )?[\x22']?"
    omitted = absent + "fix\b|\bfix\b.{0,24}\b(?:omitted|missing|absent|left out|" +
              "not (?:given|set|specified|provided|listed|present|supplied))"
    inference = r24_near(s, omitted, 185,
        ("\bconstraint.{0,85}\brelevan|\brelevan.{0,85}\bconstraint",
         "\b(?:find|found|look|infer|refer|mention|use|read|draw|from|choos|pick|select|derive|" +
         "detect|search|inspect|take|try|tries|automatic|depend|appear)"))

    replay = r24_near(s, "\b(?:form|survey|questionnaire)\b", 95,
        "\b(?:re-?(?:walk|run|play|evaluat|visit|check|process|trac|start)|again|anew|afresh|another pass|second pass|once more|back through)")
    no_rules = absent + "(?:repairs|repair rules?)\b|" +
               "\brepairs\b.{0,25}\b(?:omitted|absent|missing|left out|empty|not (?:set|given|specified|provided|supplied))"
    blank = r24_near(s, no_rules, 135, ("\b(?:blank|empty|unanswered|missing|cleared)\b", fields))
    unsatisfied = r24_near(s, no_rules, 180,
        ("\bunsatisfied[ _-]*constraints?\b", "\b(?:list|record|report|log|flag|count|mark|enter|appear|show|include|add|note|register|put|goes|under)"))

    report = "\b(?:run[ -]?)?report\b"
    interviews = "\b(?:interviews?|submissions?)\b"
    quantity = "\b(?:how many|numbers?|counts?|totals?|tally|tallies)\b"
    repaired = "\brepair(?:ed|s)?\b"
    count = r24_near(s, report, 175,
        (quantity, interviews + ".{0,50}" + repaired + "|" + repaired + ".{0,40}" + interviews))
    changed = "\b(?:chang|alter|replac|modif|correct)\w*"
    identified = "\b(?:which|what|list|detail|show|name|each|every|identif|before|after|record|path|old|new|specif)"
    changes = r24_near(s, report, 190,
        (identified, fields + ".{0,45}" + changed + "|" + changed + ".{0,40}" + fields))
    return((blocked, check, blocker, wildcard, fix, preference, inference, replay,
            blank, unsatisfied, count, changes, example))
}

real matrix r24_results(string scalar file)
{
    external string rowvector r24_claims
    string rowvector sections
    real matrix results
    real scalar i
    sections = r24_sections(file)
    results = J(max((1, cols(sections))), cols(r24_claims), 0)
    for (i = 1; i <= cols(sections); i++) results[i,.] = r24_check(sections[i])
    return(results)
}

r24_found = r24_results(st_local("helpfile"))

void r24_require(string scalar claim, string scalar reason)
{
    external string rowvector r24_claims
    external real matrix r24_found
    if (!any(r24_found[., selectindex(r24_claims :== claim)])) {
        errprintf("Missing from ctosim.sthlp: %s\n", reason)
        _error(9)
    }
}
end
