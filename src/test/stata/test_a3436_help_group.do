version 16.0
do "$CTOSIM_TESTDIR/notices36-help.do"

mata:
e31_hits = a36_near("\bcount *\( *\)",290)
e31_require("\bgroup\b","the group alternative")
e31_require("\brepeat\b","group inside a repeat")
e31_require("extra|surplus|additional|excess|left[ -]?over|unwanted|beyond (?:the )?(?:new )?count", "extra instances")
e31_require("still|continues? to|remains?|keeps? (?:counting|including)|also counts?|counts? (?:them|it|the extra)|includes? (?:them|it|the extra)|does not (?:reduce|change|affect)", "count() still includes them")
end
