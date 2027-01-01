version 16.0
do "$CTOSIM_TESTDIR/notices36-help.do"

// The missing value is in the condition. Either the test or the list can change.
mata:
e31_hits = a36_near("\brelevan\w*|\bconditions?\b",280)
e31_require("never (?:\w+ ){0,4}(?:display|show|ask|appear|true|seen|visible|reach)|cannot (?:be )?(?:shown|displayed|true|asked)|always (?:hidden|false|skipped)|will not (?:appear|show|be asked|be displayed)", "question cannot appear")
e31_require("missing|absent|no such|no (?:matching )?choice|not (?:a |an |among|in|on|one of|exist|have|offer|contain|match|appear|listed|available)|unavailable|non[- ]?existent|unknown|outside|does not|without (?:a )?match", "value missing from the list")
e31_require("(?:correct|fix|chang|edit|repair|replac|use|adjust|updat|amend)\w*.{0,60}\b(?:value|code|relevance|condition|expression|number)\b", "correct the value in the relevance")
e31_require("(?:add|insert|includ|supply|creat|put)\w* .{0,55}\b(?:choic\w*|option\w*|list|value|row|it|code)\b", "add the choice")
end
