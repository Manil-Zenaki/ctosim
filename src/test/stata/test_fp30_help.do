version 16.0
// r24_sections reads visible SMCL by heading and discards comments.
// r24_near allows the explanation on either side of the term.
do "$CTOSIM_TESTDIR/repairs24-help.do"
findfile ctosim.sthlp
local file "`r(fn)'"

mata:
void fp30_help(string scalar path)
{
    string rowvector sections, claims
    string scalar s, empty, lost, actor, missingdata, report
    real scalar i, results
    real matrix found

    sections = r24_sections(path)
    results = 0
    claims = ("empty choice list and blocking when required", "blank for the unanswered question",
              "an answer given by the enumerator can disappear", "missing answer in the data",
              "report identifies row, expression, values and correction")
    found = J(max((1,cols(sections))),cols(claims),0)
    empty = "(?:(?:no|without (?:any |a )?|not (?:a |one |any )?|zero|empty) *(?:available |possible |valid )?(?:choices?|options?|items?)|" +
            "(?:choice|option) list.{0,24}empty|nothing to (?:choose|select|pick))"
    lost = "(?:(?:answers?|responses?|selections?).{0,65}(?:eras|disappear|vanish|remov|clear|drop|los[est]|delet|wip)|" +
           "(?:eras|disappear|remov|clear|drop|los[est]|delet|wip).{0,50}(?:answers?|responses?|selections?))"
    actor = "enumerator|interviewer|data collector|fieldworker"
    missingdata = "blank|missing|empty (?:cell|field|value|answer)|no (?:answer|value)|nothing (?:is )?(?:saved|stored|recorded)"
    report = "run-report\.txt|\breport\b"

    for (i = 1; i <= cols(sections); i++) {
        s = ustrlower(sections[i])
        // A mention in an example or in the form-errors discussion alone is insufficient.
        if (strpos(s,"r(formerrors)") & strpos(s,"r(unsatisfied)")) {
            if (r24_near(s, "r\(emptychoices\)", 145, empty) &
                r24_near(s, "r\(lostanswers\)", 145, lost) &
                r24_near(s, "r\(bcformproblems\)", 160, ("back[ -]?check", "problem|issue|error|sum|total"))) results = 1
        }
        if (!ustrregexm(s, "\bform[ -]errors?\b")) continue
        found[i,1] = r24_near(s, empty, 270, (actor, "requir|mandatory|compulsory",
            "block|stuck|stop|prevent|unable|cannot|can't|can not|won't let|cannot proceed"))
        found[i,2] = r24_near(s, empty, 225, missingdata)
        found[i,3] = r24_near(s, lost, 270, (actor,
            "giv|gave|enter|chose|choos|pick|select|answer|record|accept|fill"))
        found[i,4] = r24_near(s, lost, 225, ("data|export|file|csv|submi|stored|recorded|saved",
            missingdata + "|incomplete|partial|fewer|part of|no longer|absent"))
        found[i,5] = r24_near(s, report, 360, ("\brows?\b|line numbers?",
            "expression|formula|choice[ _-]?filter|condition", "\bvalues?\b|inputs?",
            "correct|fix|chang|adjust|advice|remed|revise|what to (?:edit|check|do|look)"))
    }
    if (!results) {
        errprintf("Expected all three results and their meanings among stored results\n")
        _error(9)
    }
    if (!any(rowsum(found) :== cols(claims))) {
        for (i = 1; i <= cols(claims); i++) {
            if (!any(found[.,i])) errprintf("Missing in form error help: %s\n", claims[i])
        }
        errprintf("Expected both explanations with the form errors\n")
        _error(9)
    }
}
fp30_help(st_local("file"))
end
