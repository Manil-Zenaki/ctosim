version 16.0
do "$CTOSIM_TESTDIR/notices36-help.do"

mata:
e31_hits = a36_near("\b(?:later|comes? after|follows?|further (?:down|on)|not yet (?:known|answered|asked)|before .{0,45}(?:answered|known))\b",250)
e31_require("\b(?:relevan\w*|conditions?|depends?|decid\w*|determin\w*)\b","relevance decided by a later answer")
e31_require("\b(?:questions?|fields?|answers?|items?)\b","later question")
e31_require("\b(?:mov\w*|put|plac\w*|ask\w*|shift\w*|position\w*|reorder\w*|relocat\w*|bring|send)\b.{0,90}\b(?:after|below|behind|later|following)\b|\b(?:after|below)\b.{0,80}\b(?:mov\w*|put|plac\w*|ask\w*)\b","move the dependent question after the deciding one")
end
