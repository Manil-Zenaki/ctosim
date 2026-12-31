version 16.0
do "$CTOSIM_TESTDIR/never37-help.do"

mata:
e31_hits = a36_near("\bgroups?\b",390)
e31_require(inside37,"a group inside the repeat")
e31_require(rel37 + ".{0,95}" + inside37 + "|" + inside37 + ".{0,110}" + rel37,
            "put the relevance on that inner group")
e31_require(hide37,"the case where the relevance hides an instance")
e31_require("\bcount *\( *\)","the effect on count() of the repeat")
e31_require("(?:count|includ|return|give|total)\w*.{0,90}(?:hid\w*|skipp\w*|invisible|all (?:the )?instances)|" +
            "(?:hid\w*|skipp\w*|invisible).{0,60}(?:counted|included|count\(\))",
            "count() includes hidden instances too")
end
