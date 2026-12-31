version 16.0
do "$CTOSIM_TESTDIR/notices36-help.do"

mata:
e31_hits = a36_near("\blanguage *\( *[^() ]+[^()]*\)",240)
e31_require("interview|filled (?:in|out)|labels?|translation|form.{0,40}language|language (?:of|for|in|used|to use)|sets? (?:the )?language|choos|select.{0,25}language", "language() and its purpose")
end
