version 16.0
// Reuse SMCL normalization, literal XLSForm references and same-passage checks.
do "$CTOSIM_TESTDIR/notices36-help.do"

mata:
rel37 = "\b(?:relevan|condition)\w*"
hide37 = "\b(?:hid\w*|skip\w*|invisible|not (?:shown|relevant|displayed)|suppress\w*)\b"
inside37 = ("(?:\bgroups?\b.{0,55}(?:inside|within|in|under|nested in) (?:the |each |a |that |this )?repeat|" +
            "(?:inside|within|in) (?:the |each |a |that |this )?repeat.{0,55}\bgroups?\b)")
names37 = ("now","today","duration","random","uuid")
func37 = "\b(?:" + invtokens(names37,"|") + ") *\( *\)"
field37 = "(?:\b(?:fields?|calculat\w*|values?|results?|variables?|it|that|this)\b|\x24\{\w+\})"
rebuild37 = ("\bre[- ]?(?:build|built|generat|creat|mak|made|calculat|comput|evaluat|fresh|draw|run|construct|assembl|form|appl|check|do|done|new)\w*|" +
             "(?:mak\w*|made|build\w*|built|creat\w*|comput\w*|evaluat\w*|appl\w*|draw\w*|run\w*|check\w*|form\w*|work\w*).{0,80}(?:again|anew|afresh|each|every|whenever)|" +
             "\b(?:new|fresh|different) (?:list|choices|options)\b")
end
