version 16.0
args area expectation
findfile ctosim.sthlp
local helpfile = r(fn)

mata:
// Read the help Stata finds. Keep section boundaries, but allow line wraps,
// formatting within sentences and literal braces in configuration examples.
string scalar c23_visible(string scalar path)
{
    real scalar fh, i, depth, start
    string scalar s, line, ch, group, old

    fh = fopen(path, "r")
    s = ""
    while (rows(line = fget(fh))) s = s + " " + line
    fclose(fh)

    start = strpos(s, "{*")
    while (start) {
        depth = 1
        i = start + 2
        while (depth & i <= strlen(s)) {
            ch = substr(s, i, 1)
            depth = depth + (ch == "{") - (ch == "}")
            i++
        }
        s = substr(s, 1, start - 1) + " " + substr(s, i, .)
        start = strpos(s, "{*")
    }

    group = char(36) + "1"
    s = ustrregexra(s, "[\x{201C}\x{201D}]", char(34))
    s = ustrregexra(s, "[\x{2018}\x{2019}]", "'")
    s = ustrregexra(s, "[\x{2010}-\x{2014}]", "-")
    s = ustrregexra(s, "\{(?:c|char) (?:-\(|123)\}", char(1))
    s = ustrregexra(s, "\{(?:c|char) (?:\)-|125)\}", char(2))
    s = subinstr(s, "{{", "{")
    // Protect field references and JSON objects while unwrapping SMCL.
    s = ustrregexra(s, "(?<=\x24)\{([^{}]*)\}", char(1) + group + char(2))
    old = ""
    while (s != old) {
        old = s
        s = ustrregexra(s, "\{( *\x22[^{}]*)\}", char(1) + group + char(2))
        s = ustrregexra(s, "\{(?:title|dlgtab):([^{}]*)\}", char(10) + group + " ")
        s = ustrregexra(s, "\{(?:cmd|it|bf|opt|help) ([^{}:]+)\}", group)
        s = ustrregexra(s, "\{(?!(?:title|dlgtab):)[a-zA-Z][^{}:]*:([^{}]*)\}", group)
        s = ustrregexra(s, "\{[a-zA-Z][^{}:]*\}", " ")
    }
    s = subinstr(subinstr(s, char(1), "{"), char(2), "}")
    return(ustrregexra(s, "[\p{Z}\t ]+", " "))
}

// Match a single object, allowing braces inside a string such as a field
// reference in an XPath condition. Never pool keys across different entries.
string scalar c23_object()
{
    return("\{(?:[^{}\x22]|\x22(?:[^\x22\x5c]|\x5c.)*\x22)*\}")
}

real scalar c23_example(string scalar s)
{
    string scalar entry, name, pos, indices, value
    name = "\x22 *(?:[^\x22\x5c ]|\x5c.)(?:[^\x22\x5c]|\x5c.)*\x22"
    pos = "[1-9][0-9]*"
    indices = "(?:" + pos + "|\[ *" + pos + "(?: *, *" + pos + ")* *\])"
    value = " *(?=[,}])"
    while (ustrregexm(s, c23_object())) {
        entry = ustrregexs(0)
        if (ustrregexm(entry, "[{,] *\x22field\x22 *: *" + name + value) &
            ustrregexm(entry, "[{,] *\x22instance\x22 *: *" + indices + value) &
            ustrregexm(entry, "[{,] *\x22if\x22 *: *" + name + value)) return(1)
        s = substr(s, strpos(s, entry) + strlen(entry), .)
    }
    return(0)
}

string scalar c23_word(string scalar pattern)
{
    return("\b(?:" + pattern + ")\b")
}

// Allow either order ("1 is the first" or "the first is numbered 1").
real scalar c23_near(string scalar s, string scalar a, string scalar b, real scalar span)
{
    string scalar x, y, gap
    x = c23_word(a)
    y = c23_word(b)
    gap = ".{0," + strofreal(span) + "}?"
    return(ustrregexm(s, x + gap + y + "|" + y + gap + x))
}

real scalar c23_positions(string scalar s, string scalar area)
{
    string scalar nested, positions, outer, selector
    real scalar first
    nested = "nested|nested repeats?|repeats? (?:inside|within|in|of) (?:another |a )?repeats?|multiple levels?"
    positions = "positions?|indices|indexes|numbers?|instances?"
    outer = "outer(?:most)?|outside|top[ -]level"
    if (!c23_near(s, "instance", "repeats?|repeated", 160)) return(0)

    if (area == "instance") {
        selector = "names?|specif(?:y|ies)|identif(?:y|ies)|selects?|chooses?|picks?|targets?|indicates?|determines?|sets?|" +
                   "which|particular|specific|single|one|only|position|give|use|number|index"
        return(c23_near(s, "instance", selector, 70) &
               c23_near(s, "instance", "correct(?:s|ed|ing|ions?)?|chang(?:e|ed|es)|edit(?:s|ed)?", 110))
    }
    if (area == "first") {
        first = ustrregexm(s, "\b(?:1|one)\b(?: (?:is|means|for|denotes|selects|identifies|picks|being|marks|refers to)| *[=:])? *(?:the )?(?:very )?(?:first|1st)\b") |
                ustrregexm(s, "\b(?:first|1st)(?: repeat)?(?: instance| position| repeat)?(?: is| has| numbered| is numbered| has number| comes at| at| =|:)? [(]?(?:1|one)\b") |
                ustrregexm(s, "\b(?:start|count|number|begin)\w* (?:from|at|with) (?:one|1)\b|\b(?:1|one)[ -]based\b")
        return(first & c23_near(s, "instance|position|repeat", "1|one", 85))
    }

    if (!c23_near(s, "instance", nested, 220)) return(0)
    if (area == "nested") {
        return(c23_near(s, nested, "list|array|sequence|vector|series", 95) &
               c23_near(s, "list|array|sequence|vector|series", positions, 55))
    }
    return(c23_near(s, nested, outer, 120) &
           ustrregexm(s, "\b(?:(?:from|starting (?:at|with)|beginning (?:at|with)|first (?:is|comes?)) (?:the )?(?:" + outer + ")\b|" +
                     "(?:" + outer + ")(?: repeat| instance| position| level)?(?: comes| goes| is)?[ ,:-]+(?:first|to[ -](?:the )?inner(?:most)?|inwards?|in))\b"))
}

real scalar c23_conditions(string scalar s, string scalar area)
{
    string scalar cond, limit, syntax, rules, original, each
    cond = "conditions?|expressions?|tests?|criteria|criterion|predicates?"
    if (!c23_near(s, "if", cond, 140)) return(0)
    if (area == "condition") {
        limit = "only|limits?|restricts?|filters?|must|meets?|match(?:es|ing)?|satisf(?:y|ies|ying)|qualif(?:y|ies|ying)|eligible|provided|holds?|true"
        return(c23_near(s, "if", "interviews?|submissions?", 115) &
               c23_near(s, "interviews?|submissions?", limit, 75))
    }
    if (area == "when") {
        rules = "when(?! (?:the |a |an |there |no |it |its |this |that |you |they |an? interview|correcting|asked))"
        syntax = "as|like|same|syntax|format|style|writ(?:e|ten)|language|follows?|uses?|way|notation"
        return(c23_near(s, "if", rules, 200) & c23_near(s, rules, syntax, 55))
    }
    if (area == "before") {
        original = "original|uncorrected|initial|pre[ -]correction|first finali[sz](?:ation|ed)|" +
                   "before (?:any |the |a |all )?(?:answers? (?:is |are )?)?(?:correct\w*|chang\w*|edit\w*)"
        return(c23_near(s, "if|" + cond, original, 170) &
               c23_near(s, "answers?|responses?|values?|data", original, 75))
    }
    each = "(?:each|every|per|each of the) (?:individual |single )?(?:repeat(?:ed)? )?(?:instances?|occurrences?|rows?|iterations?|repeats?)|" +
           "instance[ -]by[ -]instance|instance[ -]wise|separately (?:by|per) instance"
    return(c23_near(s, "if|" + cond, each, 155) &
           c23_near(s, each, "check\w*|evaluat\w*|test\w*|appl\w*|assess\w*|meet\w*|must|separately|true|holds?", 95))
}

real scalar c23_skipped(string scalar s, string scalar area)
{
    string scalar missing, failed, skipped, affected, count, cause, report
    missing = "(?:no|without|missing|absent|nonexistent|non-existent) (?:a |the )?(?:such |matching |requested |specified |named |corresponding |repeat )*instance|" +
              "instance (?:is |was )?(?:missing|absent|unavailable|out of range|not (?:found|present|there|available)|" +
              "(?:does not|doesn't|cannot|can't) (?:exist|match|be found)|has no match)|no match for .{0,25}instance|(?:no|without a) match(?:ing repeat)?"
    failed = "(?:false|unmet|failed|unsatisfied) (?:if )?(?:condition|test)|" +
             "(?:condition|if|test|expression) (?:is |was |evaluates to |returns )?(?:false|unmet|fails?|not (?:met|true|satisfied|fulfilled)|(?:does not|doesn't) (?:hold|match|pass|apply))|" +
             "(?:fails? to|does not|doesn't|cannot) (?:meet|satisfy|pass) (?:the |its )?(?:if )?(?:condition|test)"
    skipped = "no (?:such )?(?:correction|change|edit)s?|no answer (?:is |gets )?(?:corrected|changed)|nothing (?:is |gets )?(?:corrected|changed|edited|changes|happens)|" +
              "(?:correction|change|answer|it|interview) (?:is |gets |will be )?(?:skipped|omitted|ignored|unchanged|remains unchanged|stays unchanged|" +
              "left (?:alone|unchanged|as is)|not (?:made|applied|corrected|changed|edited|performed|done)|(?:doesn't|does not) (?:apply|change|happen|take place))|" +
              "(?:skips?|omits?|ignores?) (?:the |this |that |a )?(?:correction|change|interview|it)|(?:does not|doesn't|cannot) (?:correct|change|edit)"
    if (area == "missing" | area == "false") {
        if (area == "missing") cause = missing
        else cause = failed
        // Both reasons may share one consequence, in either order.
        return(ustrregexm(s, c23_word(cause) + "[^.!?]{0,145}" + c23_word(skipped) +
                        "|" + c23_word(skipped) + "[^.!?]{0,145}" + c23_word(cause)))
    }

    count = "counts?|number|how many|total|tall(?:y|ies)"
    report = "run[ -]report"
    affected = "(?:such|these|those|affected|skipped|unchanged|unmatched|uncorrected|ineligible) (?:interviews?|submissions?)|" +
               "(?:interviews?|submissions?) (?:so |thus |were |are |that were |that are )?(?:skipped|unchanged|affected|missed|left|without|with no|" +
               "where|for which|in which|that (?:did not|failed|had no)|like this|in this case|in either case|not corrected)"
    return(c23_near(s, report, count, 90) &
           c23_near(s, count, affected, 85) &
           c23_near(s, report, affected, 115) &
           c23_near(s, report, missing, 290) &
           c23_near(s, report, failed, 290) &
           c23_near(s, report, skipped, 190))
}

real scalar c23_section(string scalar s, string scalar area)
{
    string scalar prose
    if (!ustrregexm(ustrlower(s), "\b(?:corrections?|correct(?:ing|ed) answers?|answers? corrected)\b")) return(0)
    if (area == "example") return(c23_example(s))

    prose = ustrregexra(s, c23_object(), " ")
    if (area == "instance" | area == "first" | area == "nested" | area == "order") {
        return(c23_positions(ustrlower(prose), area))
    }
    if (area == "condition" | area == "when" | area == "before" | area == "each") {
        // Distinguish the key from a sentence introducing a failure case.
        if (!ustrregexm(prose, "\bif\b")) return(0)
        return(c23_conditions(ustrlower(prose), area))
    }
    return(c23_skipped(ustrlower(prose), area))
}

real scalar c23_documented(string scalar path, string scalar area)
{
    string scalar s
    real scalar boundary
    s = c23_visible(path) + char(10)
    while (strlen(s)) {
        boundary = strpos(s, char(10))
        if (c23_section(substr(s, 1, boundary - 1), area)) return(1)
        s = substr(s, boundary + 1, .)
    }
    return(0)
}

st_local("found", strofreal(c23_documented(st_local("helpfile"), st_local("area"))))
end

if !`found' {
    display as error "Missing from the corrected answers help. `expectation'"
    error 9
}
