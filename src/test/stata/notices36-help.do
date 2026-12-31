version 16.0
// Reuse the same-passage assertions. Here we need the literal hyphen in
// indexed-repeat() and the braces around XLSForm references as well.
do "$CTOSIM_TESTDIR/erase31-help.do" search
findfile ctosim.sthlp
local path = r(fn)

mata:
string scalar a36_text(string scalar path)
{
    string scalar line, s, old, capture1, capture2
    real scalar fh

    s = ""
    fh = fopen(path,"r")
    while (rows(line = fget(fh))) s = s + " " + line
    fclose(fh)
    capture1 = char(36) + "1"
    capture2 = char(36) + "2"
    s = ustrregexra(s,"\{\*.*?\}"," ")
    s = subinstr(s,"{c -(}","LEFTBRACE")
    s = subinstr(s,"{c )-}","RIGHTBRACE")
    s = subinstr(s,"{c $}",char(36))
    s = ustrregexra(s,"(\x24)\{(\w+)\}",capture1 + "LEFTBRACE" + capture2 + "RIGHTBRACE")
    old = ""
    while (old != s) {
        old = s
        s = ustrregexra(s,"\{(?:cmd|bf|it|opt|help) +([^{}:]+)\}",capture1)
        s = ustrregexra(s,"\{[a-zA-Z][^{}:]*:([^{}]*)\}",capture1)
        s = ustrregexra(s,"\{[^{}]*\}"," ")
    }
    s = subinstr(subinstr(s,"LEFTBRACE","{"),"RIGHTBRACE","}")
    s = ustrregexra(ustrlower(s),"[\x{2018}\x{2019}]","'")
    s = ustrregexra(s,"\b(is|are|was|were|do|does|did|has|have)n't\b",capture1 + " not")
    s = subinstr(s,"can't","cannot")
    return(ustrregexra(s,"[\p{Z}\s]+"," "))
}

// Search local explanations without relying on a title or paragraph order.
string rowvector a36_near(string scalar anchor, real scalar radius)
{
    external string scalar a36_help
    string scalar rest, hit
    string rowvector passages
    real scalar base, pos, start

    rest = a36_help
    base = 0
    passages = J(1,0,"")
    while (ustrregexm(rest,anchor)) {
        hit = ustrregexs(0)
        pos = base + ustrpos(rest,hit)
        start = max((1,pos-radius))
        passages = (passages,usubstr(a36_help,start,pos-start+ustrlen(hit)+radius))
        base = pos + ustrlen(hit) - 1
        rest = usubstr(a36_help,base+1,.)
    }
    return(passages)
}

a36_help = a36_text(st_local("path"))
end
