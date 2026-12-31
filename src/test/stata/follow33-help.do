version 16.0
args topic
// Reuse the visible SMCL text reader and its same-passage assertions.
do "$CTOSIM_TESTDIR/erase31-help.do" search
findfile ctosim.sthlp
local path = r(fn)

mata:
string rowvector f33_passages(string scalar path, string scalar topic)
{
    string rowvector sections, hits
    string scalar rest, anchor, matched, section
    real scalar i, offset, pos, start, radius

    sections = e31_sections(path)
    hits = J(1,0,"")
    radius = 420
    anchor = "\bindex *\( *\)"
    if (topic == "calculation") anchor = "\bread *only\b"
    if (topic == "result") {
        anchor = "\br\(notfollowing\)"
        radius = 170
    }
    if (topic == "caveat") radius = 240
    for (i = 1; i <= cols(sections); i++) {
        section = rest = sections[i]
        offset = 0
        while (ustrregexm(rest,anchor)) {
            matched = ustrregexs(0)
            pos = offset + ustrpos(rest,matched)
            start = max((1,pos-radius))
            hits = (hits, usubstr(section,start,pos-start+ustrlen(matched)+radius))
            offset = pos + ustrlen(matched) - 1
            rest = usubstr(section,offset+1,.)
        }
    }
    return(hits)
}

e31_hits = f33_passages(st_local("path"),st_local("topic"))
end
