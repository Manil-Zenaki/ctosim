version 16.0
do "$CTOSIM_TESTDIR/notices36-help.do"

mata:
e31_hits = a36_near("\bindex *\( *\) *<= *\x24\{persons\}",360)
e31_require("\bbegin[ _]+repeat\b","place index() <= the persons reference on begin repeat")
e31_require("\brelevan(?:ce|t)\b","use the condition as relevance")
e31_require("goes down|decreas|reduc|shrink|lower|fewer|smaller|falls?|drops?|cut[s]? (?:the )?count", "a decreasing repeat count")
e31_require("put|use|add|set|protect|apply|give|write|on (?:the )?(?:row|begin repeat)|relevance of", "recommend the repeat's own relevance")
end
