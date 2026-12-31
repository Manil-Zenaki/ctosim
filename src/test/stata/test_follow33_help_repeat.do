version 16.0
do "$CTOSIM_TESTDIR/follow33-help.do" repeat
mata:
e31_require("\brepeat\w*\b", "repeat at risk")
e31_require("\b(?:counts?|number|size|instances?|repetitions?|repeats?)\b.{0,75}\b(?:down|decreas\w*|fall\w*|fell|drop\w*|shrink\w*|smaller|lower\w*|reduc\w*|fewer|less|shorter)\b|\b(?:reduc\w*|lower\w*|few\w*|decreas\w*|smaller|less|shorten\w*)\b.{0,75}\b(?:count|number|size|instances?|repetitions?|repeats?)\b", "a decrease in the repeat count")
e31_require("\bgroups?\b.{0,100}\b(?:inside|within|in|around|wrap\w*|enclos\w*)\b.{0,60}\brepeat\w*\b|\b(?:inside|within|in|wrap\w*|enclos\w*)\b.{0,60}\brepeat\w*\b.{0,100}\bgroups?\b|\brepeat\w*'?s? (?:questions?|fields?|contents?)\b.{0,75}\bgroups?\b|\bgroups? (?:around|containing|enclosing) (?:all )?(?:its|the) (?:questions?|fields?)\b", "a group inside the repeat")
e31_require("\b(?:relevan\w*|show\w* (?:only |if |when )|visible|display condition)\b.{0,120}\bindex *\( *\)|\bindex *\( *\).{0,120}\brelevan\w*\b", "group relevance using index()")
end
