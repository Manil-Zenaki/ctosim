version 16.0
args topic
findfile ctosim.sthlp
local helpfile = r(fn)

mata:
// Read the help on the ado-path. Keep the displayed labels of links and
// formatting, but discard comments, link targets and layout directives.
string rowvector e31_sections(string scalar path)
{
    real scalar fh
    string scalar s, line, old, label

    fh = fopen(path, "r")
    s = ""
    while (rows(line = fget(fh))) s = s + " " + line
    fclose(fh)

    label = char(36) + "1"
    old = ""
    while (old != s) {
        old = s
        s = ustrregexra(s, "\{\*[^{}]*\}", " ")
        s = ustrregexra(s, "\{(?:title|dlgtab):([^{}]*)\}", char(10) + label + " ")
        s = ustrregexra(s, "\{(?:cmd|bf|it|opt|help) +([^{}:]+)\}", label)
        s = ustrregexra(s, "\{[a-zA-Z][^{}:]*:([^{}]*)\}", label)
        s = ustrregexra(s, "\{[a-zA-Z][^{}]*\}", " ")
    }
    s = ustrlower(s)
    s = ustrregexra(s, "[\x{2018}\x{2019}]", "'")
    s = ustrregexra(s, "[-_\x{2010}-\x{2014}]", " ")
    s = ustrregexra(s, "[\p{Z}\t ]+", " ")
    s = ustrregexra(s, "\b(is|are|was|were|do|does|did)n't\b", label + " not")
    s = subinstr(subinstr(s, "can't", "cannot"), "won't", "will not")
    return(tokens(s, char(10)))
}

// Limit each match to the local explanation. In particular, the erasure
// at finalisation and the loss on return must not corroborate one another.
string rowvector e31_passages(string scalar path, string scalar topic)
{
    string rowvector sections, names, anchors, parts, hits
    string scalar heading, s, anchor, other, rest, hit
    real scalar i, j, k, pos, start

    sections = e31_sections(path)
    names = ("choice", "search", "prefill", "order", "random")
    anchors = ("\bchoice ?filters?\b", "\bsearch *\( *\)",
               "\bpre ?(?:fill|populat|load)ed\b",
               "\b(?:order|sequence|ordering)\b", "\brandom *\( *\)")
    k = selectindex(names :== topic)[1]
    anchor = anchors[k]
    // A "choice filter that uses random()" is itself the subject here.
    if (topic == "random") anchors[1] = "\bchoice ?(?=filters?\b)"
    other = invtokens(select(anchors, names :!= topic), "|")
    heading = "answers? (?:erased by the form|(?:that )?the form (?:may )?erases?)"
    hits = J(1, 0, "")
    for (i = 1; i <= cols(sections); i++) {
        s = sections[i]
        if (!ustrregexm(s, heading + "|form errors|form problems|problems with the form")) continue
        // The name of the report section is not itself an explanation.
        s = ustrregexra(s, "answers erased by the form", " ")
        s = ustrregexra(s, "(?:without|does not use) search *\( *\)", " ")
        parts = tokens(ustrregexra(s, other, char(10)), char(10))
        for (j = 1; j <= cols(parts); j++) {
            rest = parts[j]
            while (ustrregexm(rest, anchor)) {
                hit = ustrregexs(0)
                pos = ustrpos(rest, hit)
                start = max((1, pos - 220))
                hits = (hits, usubstr(rest, start, pos - start + 400))
                rest = usubstr(rest, pos + ustrlen(hit), .)
            }
        }
    }
    return(hits)
}

// Narrow the candidates after each assertion so that all the claims
// must be true of a single passage, even if a term occurs many times.
void e31_require(string scalar pattern, string scalar reason)
{
    external string rowvector e31_hits
    string rowvector keep
    real scalar i

    keep = J(1, 0, "")
    for (i = 1; i <= cols(e31_hits); i++) {
        if (ustrregexm(e31_hits[i], pattern)) keep = (keep, e31_hits[i])
    }
    if (!cols(keep)) {
        errprintf("Missing from ctosim.sthlp: %s\n", reason)
        _error(9)
    }
    e31_hits = keep
}

e31_hits = e31_passages(st_local("helpfile"), st_local("topic"))
e31_unavailable = ("(?:no longer|not|never|stops? being) (?:\w+ ){0,2}" +
                   "(?:offer|available|among|in the (?:list|choices)|shown|appear|include)" +
                   "|unavailable|filtered out|outside the (?:list|choices)")
e31_loss = ("\b(?<!not )(?<!never )(?<!not be )(?<!no )" +
            "(?:eras\w*|remov\w*|clear\w*|delet\w*|drop\w*|los(?:e[sd]?|t)|disappear\w*)\b")
end
