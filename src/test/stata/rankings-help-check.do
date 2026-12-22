version 16.0
args area
findfile ctosim.sthlp
local helpfile = r(fn)

mata:
// Unwrap SMCL from the inside out so that even formatted text inside
// {* ...} is invisible. Preserve title boundaries across source lines.
string scalar ranking_text(string scalar path)
{
    real scalar fh
    string scalar s, line, capture1

    fh = fopen(path, "r")
    s = ""
    while (rows(line = fget(fh))) s = s + " " + line
    fclose(fh)

    capture1 = char(36) + "1"
    while (ustrregexm(s, "\{[^{}]*\}")) {
        s = ustrregexra(s, "\{\*[^{}]*\}", " ")
        s = ustrregexra(s, "\{(?:cmd|opt|help|it|bf) +([^{}:]+)\}", capture1)
        s = ustrregexra(s, "\{[^{}:]*\}", " ")
        s = ustrregexra(s, "\{title:([^{}]*)\}", char(10) + capture1 + " ")
        s = ustrregexra(s, "\{(?!\*)[^{}:]*:([^{}]*)\}", capture1)
    }
    s = ustrregexra(s, "[\p{Z}\t]+", " ")
    s = ustrregexra(s, "[\x{2010}\x{2011}]", "-")
    return(ustrregexra(s, "[\x{2018}\x{2019}]", "'"))
}

real scalar ranking_plugin(string scalar s)
{
    return(ustrregexm(s, "\bselect_multiple\b.{0,180}\bcustom-rankingchoices\b" +
                        "|\bcustom-rankingchoices\b.{0,180}\bselect_multiple\b") &
           ustrregexm(s, "(?i)\bsurveycto\b") &
           ustrregexm(s, "(?i)\branking[ -]choices\b") &
           ustrregexm(s, "(?i)\bplug[ -]?in\b"))
}

real scalar ranking_answer(string scalar s)
{
    string scalar allchoices, rankorder
    allchoices = "\b(?:all(?: of)?(?: its| the| their| the question's)?" +
        "|each|every(?: single)?|(?:full|complete|entire) (?:list|set|ranking) of)" +
        " (?:available |possible |answer )?(?:choices?|options?|items?|alternatives?)\b"
    rankorder = "\b(?:rank(?:ing)? order|order of (?:their |the )?ranks?" +
        "|(?:ordered|sorted|arranged|listed|in order) (?:by|of|according to) (?:their |the )?ranks?" +
        "|in (?:the )?order (?:in which )?(?:they (?:are|were) |as )?ranked" +
        "|from (?:first to last|highest to lowest rank)|first (?:choice|rank) first)\b"

    if (ustrregexm(s, "\b(?:not|never) (?:all|every|in rank order|ordered by rank)\b")) return(0)
    if (ustrregexm(s, "\b(?:not|never) (?:return|include|list|rank)s? " + allchoices)) return(0)
    return(ustrregexm(s, allchoices + ".{0,100}" + rankorder) |
           ustrregexm(s, rankorder + ".{0,100}" + allchoices))
}

real scalar ranking_default(string scalar s)
{
    string scalar unset, orders, equal, uniform
    unset = "\b(?:default|unweighted|otherwise|without (?:any )?(?:further |other |extra |additional )?" +
        "(?:settings?|configuration|options?|weights?)|no (?:other |extra |further )?(?:weights?|settings?)" +
        "|unless [^.]{0,40}weights?|(?:don't|do not) (?:set|specify|supply|provide) weights?" +
        "|weights? (?:are |is )?(?:absent|omitted|unset|not (?:set|given|specified|provided)))\b"
    orders = "\b(?:all |each |every )?(?:possible )?(?:orders?|orderings?|permutations?|rankings?)\b"
    equal = "\b(?:equally (?:likely|probable|often)|equiprobable|(?:same|equal) " +
        "(?:chance|probabilit(?:y|ies)|likelihood|frequency))\b"
    uniform = "(?:" + orders + " (?:of (?:the )?choices )?(?:is |are |has |have |occur |occurs |with )?(?:the )?" + equal +
        "|" + equal + " (?:of |for |to |as )?(?:choosing |any )?" + orders +
        "|" + orders + " [^.!?]{0,35}\buniform(?:ly)?\b" +
        "|\buniform(?:ly)? [^.!?]{0,35}" + orders + ")"

    if (ustrregexm(s, "\b(?:not|never) (?:equally|uniform(?:ly)?|the same)\b")) return(0)
    return(ustrregexm(s, unset + ".{0,100}" + uniform) |
           ustrregexm(s, uniform + ".{0,100}" + unset))
}

real scalar ranking_weights(string scalar s)
{
    string scalar larger, tendency, first
    larger = "\b(?:(?:larger|bigger|greater|higher|more|large|high)[ -]weights?" +
        "|(?:more )?heavily weighted|heavier|weights? (?:is |are )?(?:larger|higher|greater))\b"
    tendency = "\b(?:tends?|more (?:likely|often|frequently)|likelier|preferentially" +
        "|(?:greater|higher|better|increased) (?:chance|probability|odds|likelihood)" +
        "|(?:increases?|raises?|boosts?) (?:the |its |their )?(?:chance|probability|odds|likelihood)" +
        "|favou?rs?|bias(?:es)?|usually|typically)\b"
    first = "\b(?:first|1st|earlier|ahead|top|(?:rank|ranked|appear|come) higher)\b"

    if (ustrregexm(s, larger + "[^.!?]{0,45}\b(?:never|less likely to|cannot|do not tend to)" +
        " [^.!?]{0,25}" + first)) return(0)
    // Allow "more likely to rank first" and "come first more often",
    // including sentences starting with "First place is more likely ...".
    return(ustrregexm(s, larger + "[^.!?]{0,65}" + tendency + "[^.!?]{0,60}" + first) |
           ustrregexm(s, tendency + "[^.!?]{0,55}" + larger + "[^.!?]{0,55}" + first) |
           ustrregexm(s, larger + "[^.!?]{0,65}" + first + "[^.!?]{0,40}" + tendency) |
           ustrregexm(s, first + "[^.!?]{0,40}" + tendency + "[^.!?]{0,65}" + larger) |
           ustrregexm(s, tendency + "[^.!?]{0,60}" + first + "[^.!?]{0,65}" + larger))
}

real scalar ranking_documented(string scalar path, string scalar area)
{
    string rowvector sections, words
    string scalar passage, prose
    real scalar i, j, lo, hi, plugin, answer, uniform, weighted

    sections = tokens(ranking_text(path), char(10))
    for (i = 1; i <= cols(sections); i++) {
        if (!strpos(sections[i], "custom-rankingchoices")) continue
        words = tokens(sections[i])
        for (j = 1; j <= cols(words); j++) {
            if (!ustrregexm(words[j], "\bcustom-rankingchoices\b")) continue
            lo = max((1, j - 90))
            hi = min((cols(words), j + 90))
            passage = invtokens(words[lo..hi])
            prose = ustrlower(passage)
            plugin = ranking_plugin(passage)
            answer = ranking_answer(prose)
            uniform = ranking_default(prose)
            weighted = ustrregexm(passage, "\bweights\b") & ranking_weights(prose)
            if (area == "plugin" & plugin) return(1)
            if (area == "answer" & answer) return(1)
            if (area == "default" & uniform) return(1)
            if (area == "weights" & weighted) return(1)
            if (area == "together" & plugin & answer & uniform & weighted) return(1)
        }
    }
    return(0)
}

st_local("found", strofreal(ranking_documented(st_local("helpfile"), st_local("area"))))
end

if !`found' {
    display as error "ctosim.sthlp lacks the ranking explanation (`area') near custom-rankingchoices"
    error 9
}
