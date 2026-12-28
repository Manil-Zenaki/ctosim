version 16.0
// Amendment 27. Reuse the visible SMCL sections and proximity matcher.
do "$CTOSIM_TESTDIR/repairs24-help.do"
findfile ctosim.sthlp
local helpfile = r(fn)

mata:
// Bind a key to its form in either order. Don't cross the other key or
// form to find a match, e.g. in a list with the two settings swapped.
real scalar eq27_role(string scalar s, string scalar key, string scalar role)
{
    string scalar gap
    gap = "(?:(?!\b(?:enumeratorquestion|backchecker|survey|back[ -]?check|or|and)\b)[^;.]){0,85}"
    return(ustrregexm(s, role + gap + key + "|" + key + gap + role))
}

real scalar eq27_missing(string scalar s)
{
    string scalar absent, required, optional
    absent = "\b(?:without|no|lacks?|lacking|missing|absent|omit\w*|neither|instead of|in place of|" +
             "(?:not|\w+n't) (?:have|include|contain|present|available|recorded|collect|on|in))\b"
    required = "\b(?:need\w*|requir\w*|must|has to|have to|set|specif\w*|use[sd]?|supply|give|provide|name|configure|choose)\b"
    optional = "\benumeratorquestion (?:is |remains )?(?:optional|not (?:needed|required|necessary))\b|" +
               "\b(?:not|\w+n't) (?:need|require) (?:to set )?enumeratorquestion\b"
    if (r24_near(s, "\busername\b", 145, optional)) return(0)
    return(r24_near(s, "\busername\b", 260,
        (absent + ".{0,45}\busername\b|\busername\b.{0,45}" + absent,
         required, "\benumeratorquestion\b", "\bbackchecker\b")))
}

// A per-interview draw is not the promised one answer per enumerator.
real scalar eq27_answer(string scalar s)
{
    string scalar person, answer, per, stable, repeated, once, link
    person = "\b(?:enumerator|interviewer|field[ -]?worker)s?\b"
    answer = "\b(?:answers?|responses?|values?|choices?|codes?|numbers?|identifiers?|ids?|names?)\b"
    per = "\b(?:per|(?:for|to) (?:each|every|a given|one|the same)|by) " + person
    stable = "\b(?:constant|stable|fixed|consistent|unchanged|identical|reus\w*|repeat\w*|the same)\b"
    repeated = "\b(?:submissions|interviews|visits|forms|records|rows|rounds|each time|every time|across|throughout)\b"
    once = "\b(?:one|1|a single|a fixed|a constant|the same|a unique|their own) (?:\w+ ){0,3}" + answer
    link = "(?: (?:to|for|on) (?:this|that|the) (?:question|field))? "
    if (ustrregexm(s, once + link + "(?:per|for each) (?:interview|submission|form|visit)\b")) return(0)
    if (ustrregexm(s, "\b(?:not|never) (?:give\w* |assign\w* )?" + once + link + per)) return(0)
    if (ustrregexm(s, once + link + per)) return(1)
    if (ustrregexm(s, "\b(?:each|every|a given) " + person + "[^.;]{0,55}" + once)) return(1)
    if (r24_near(s, "\bonce " + per, 85, answer + "|\bquestion\b")) return(1)
    return(r24_near(s, stable, 100, (person, answer, repeated + "|" + per)))
}

real scalar eq27_example(string scalar section)
{
    string scalar name
    // A configuration fragment suffices. Spec 04 allows arbitrary names
    // except empty strings and whitespace at either end.
    name = "\x22[^\x22\s](?:[^\x22]*[^\x22\s])?\x22"
    return(ustrregexm(section, "\x22enumeratorQuestion\x22\s*:\s*" + name))
}

real rowvector eq27_checks(string scalar section)
{
    string scalar s, main, bc, survey, checkform, question, who
    real rowvector ok

    ok = J(1, 6, 0)
    s = ustrlower(section)
    // Locate the section by its subject and distinctive Amendment 26
    // content, without fixing its heading or the order of its paragraphs.
    if (!ustrregexm(s, "\bback[ -]?checks?\b") |
        !ustrregexm(s, "\b(?:differences\.csv|ipabcstats\.do)\b")) return(ok)
    ok[1] = 1
    // Don't let JSON keys stand in for the explanation of either role.
    s = ustrregexra(s, "\x22\w+\x22\s*:\s*\x22[^\x22]*\x22", " ")
    s = subinstr(s, "backcheck.backchecker", "backcheck backchecker")
    main = "\benumeratorquestion\b"
    bc = "\bbackchecker\b"
    survey = "\b(?:survey|(?:main|original|primary) (?:form|interview|questionnaire))\b"
    checkform = "\b(?:back[ -]?checks?|re[ -]?interview|bc)\b"
    question = "\b(?:questions?|fields?|items?|variables?)\b"
    who = "\b(?:enumerators?|interviewers?|field[ -]?workers?|who (?:did|conducted|carried out))\b"

    ok[2] = eq27_missing(s)
    ok[3] = ustrregexm(section, "\benumeratorQuestion\b") & eq27_role(s, main, survey) &
            r24_near(s, main, 180, (question, who))
    ok[4] = ustrregexm(section, "\bbackchecker\b") & eq27_role(s, bc, checkform)
    ok[5] = eq27_answer(s)
    ok[6] = eq27_example(section)
    return(ok)
}

void eq27_require(string scalar path)
{
    string rowvector sections, claims
    real matrix found
    real scalar i
    claims = ("back-check section", "settings needed when username is absent",
              "enumeratorQuestion names the survey's enumerator question",
              "backchecker names the back-check's question",
              "one answer per enumerator", "enumeratorQuestion example")
    sections = r24_sections(path)
    found = J(max((1, cols(sections))), cols(claims), 0)
    for (i = 1; i <= cols(sections); i++) found[i,.] = eq27_checks(sections[i])
    if (!any(rowsum(found) :== cols(claims))) {
        for (i = 1; i <= cols(claims); i++) {
            if (!any(found[.,i])) errprintf("Missing from back-check help: %s\n", claims[i])
        }
        errprintf("Expected all Amendment 27 explanations and example in one section.\n")
        _error(9)
    }
}

eq27_require(st_local("helpfile"))
end
