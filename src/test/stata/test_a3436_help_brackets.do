version 16.0
do "$CTOSIM_TESTDIR/notices36-help.do"

mata:
e31_hits = a36_near("\bindexed-repeat *\(",290)
e31_require("\bbrackets?|\[ *[0-9]+ *\]","bracket notation for one instance")
e31_require("instance|repetition|(?<!indexed-)\brepeat\b|\x24\{\w+\} *\[", "a reference to a repeat instance")
e31_require("blank|empty|missing|no (?:answer|value)|nothing", "a bracket reference gives a blank")
e31_require("instead|replac|use\b|switch|change|correct|write|fix|should|must|need", "recommend indexed-repeat() as the replacement")
end
