version 16.0
// Read visible SMCL text only. Reuse the existing section/proximity helpers.
do "$CTOSIM_TESTDIR/repairs24-help.do"
findfile ctosim.sthlp
local path "`r(fn)'"

mata:
void d28_help(string scalar file)
{
    string rowvector sections
    string scalar s, change, risk, read, first, remedy, exporttext
    real scalar i, found, loss, fix, retry, priority, invalid
    real scalar scope, notice, original

    sections = r24_sections(file)
    found = loss = fix = retry = priority = invalid = 0
    scope = notice = original = 0
    change = "(replac|chang|edit|switch|rewrit|substitut|correct|use|set |swap|adjust)"
    risk = "(los[est]|lost|losing|miss|blank|empty|drop|discard|fail|unread|won.t|wouldn.t|cannot|can.t|not (be )?(read|pars|convert|import|load))"
    read = "(read|import|load|convert|recogn|recover|pars|handl|interpret|preserv|keep|kept|fill|retain|accept|tri[ey]|try|fallback|fall[s]? back|rescu|adjust|work)"
    first = "(own|first|original|prefer|priority|already|succeed|fail|cannot|can.t|doesn.t|if |when |otherwise|only|before|fallback|fall[s]? back)"
    remedy = change+"\w*.{0,55}dmy.{0,40}(with|to|for|into|by|->|→).{0,20}mdy"
    remedy = remedy+"|"+change+"\w*.{0,40}mdy.{0,36}(instead|rather|for|in place|not|from|over).{0,20}dmy"
    remedy = remedy+"|from.{0,15}dmy.{0,25}to.{0,15}mdy|dmy.{0,8}(->|→).{0,8}mdy"
    exporttext = "(csv|export|surveycto|download)"
    for (i = 1; i <= cols(sections); i++) {
        s = ustrlower(sections[i])
        if (!r24_near(s,"dofile\s*\(",1600,("dmy","mdy","date",exporttext))) continue
        found = 1
        if (r24_near(s,risk,235,("date",exporttext,"real|actual|without|would|miss|lose|lost"))) loss = 1
        if (r24_near(s,remedy,340,(exporttext,"do[ -]?file|template|\.do\b","month|mdy"))) fix = 1
        if (r24_near(s,"mdy|month.first",330,(read,"ctosim|simulat|automatic|fallback|fall[s]? back|also|again|still|tries"))) retry = 1
        if (r24_near(s,"(order|mask|format|template|do[ -]?file|dmy)",240,(read,first))) priority = 1
        if (r24_near(s,"(missing|blank|empty|remain[s]? \.)",220,("neither|invalid|fail|unread|empty|blank|cannot|can.t|unparse|bad |no (valid|date)|not (a |be )?(valid|read|pars)"))) invalid = 1
        if (r24_near(s,"correct(ion|ing)",390,("clock|date|user|added|custom","only|unchang|untouch|alone|usual|same|except|doesn.t|not |never|affect|as (is|written)|outside"))) scope = 1
        if (r24_near(s,"(messag|warn|notice|tell|say|report|note|inform|alert|point[s]? out|mention|explain|displa|print|show)",330,("dmy|mdy|order|month.first","date"))) notice = 1
        if (r24_near(s,"(do[ -]?file|template|\.do\b)",230,("unchang|untouch|doesn.t|never|not |alone|intact|as is|without (chang|edit|modif)|stays the same","date|order|dmy|mdy"))) original = 1
        if (loss & fix & retry & priority & invalid & scope & notice & original) return
    }
    if (!found) errprintf("dofile() help must explain DMY and MDY dates.\n")
    if (!loss) errprintf("Explain the risk of missing real export dates.\n")
    if (!retry) errprintf("Explain how ctosim reads month-first dates.\n")
    if (!priority) errprintf("Explain when the template order takes precedence.\n")
    if (!invalid) errprintf("Explain missing dates for empty or unreadable text.\n")
    if (!scope) errprintf("Explain that user code and corrections keep their behavior.\n")
    if (!notice) errprintf("Describe the date order notice.\n")
    if (!original) errprintf("Explain that the supplied do-file is preserved.\n")
    if (!fix) errprintf("Explain changing DMY to MDY for a month-first real CSV.\n")
    _error(9)
}
d28_help(st_local("path"))
end
