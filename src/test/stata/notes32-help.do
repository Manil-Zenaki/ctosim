version 16.0
args topic
// Reuse the SMCL reader and passage assertions, with new anchors for notes.
do "$CTOSIM_TESTDIR/erase31-help.do" search
findfile ctosim.sthlp
local path = r(fn)

mata:
string rowvector n32_passages(string scalar path, string scalar topic)
{
    string rowvector sections, hits
    string scalar s, anchor, match, rest
    real scalar i, pos, start, radius, offset

    sections = e31_sections(path)
    hits = J(1,0,"")
    anchor = "\bnotes?\b"
    radius = 430
    if (topic == "result") {
        anchor = "\br\(blockingnotes\)"
        radius = 140
    }
    for (i = 1; i <= cols(sections); i++) {
        s = sections[i]
        if (topic == "result" & !ustrregexm(s,"\br\((?:emptychoices|lostanswers|unsatisfied|formerrors|bcformproblems)\)")) continue
        offset = 0
        rest = s
        while (ustrregexm(rest, anchor)) {
            match = ustrregexs(0)
            pos = offset + ustrpos(rest, match)
            start = max((1, pos - radius))
            hits = (hits, usubstr(s, start, pos - start + radius + ustrlen(match)))
            offset = pos + ustrlen(match) - 1
            rest = usubstr(s, offset + 1, .)
        }
    }
    return(hits)
}

e31_hits = n32_passages(st_local("path"), st_local("topic"))
n32_note = "\bnotes?\b"
n32_block = "\b(?:block\w*|prevent\w*|stop\w*|cannot (?:go|proceed|continue|move|advance|pass|finish|finali[sz]e|submit)|unable to|stuck)\b"
n32_search = "\bsearch *\( *\)"
n32_return = "\b(?<!not )(?<!never )(?:go(?:es|ing)? back|went back|return\w*|revisit\w*|come[s]? back|backtrack\w*|take[s]? .{0,30}back)\b"
n32_change = "\b(?:chang\w*|edit\w*|alter\w*|modif\w*|adjust\w*|rewrit\w*|touch\w*|replac\w*|correct\w*|repair\w*)\b"
n32_data = "\b(?:data|answers?|responses?|values?)\b"
n32_repair = "\b(?:repairs|repair\w* (?:of |for )?(?:the )?block(?:ed questions?|s?))\b"
n32_only = "\b(?:only|unless|without|requires?|necessary|needed|no .{0,30}by default|by default.{0,30}(?:no|unchanged))\b"
n32_other = "\b(?:other|otherwise|remaining|else|all (?:the )?rest|not (?:about|related)|outside|apart from|except)\b"
n32_unfinished = "\b(?:cannot|could not|can not|would not|will not|not|never|impossible|unable|fail\w*|prevent\w*|blocks?|blocked)\b.{0,65}\b(?:finali[sz]\w*|submit\w*|submission|finish\w*|complet\w*)\b"
end
