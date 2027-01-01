version 16.0
do "$CTOSIM_TESTDIR/notices36-help.do"

mata:
e31_hits = a36_near("\b(?:shar\w*|same|duplicat\w*|reus\w*|repeat\w*|identical|twice)\b.{0,45}\b(?:value|code)s?\b|\b(?:value|code)s?\b.{0,50}(?:shar|duplicat|reus|repeat|twice|more than once|same)",220)
e31_require("\b(?:choices?|options?|labels?|answers?|rows?)\b","choices sharing a value")
e31_require("\b(?:unique|distinct|different|separate|own) (?:values?|codes?)\b|" +
    "\b(?:one (?:value|code) per (?:choice|option)|(?:values?|codes?) (?:must |should |to )?(?:be )?(?:unique|different|distinct))\b|" +
    "\b(?:make|keep|give|assign)\b.{0,50}\b(?:values?|codes?) (?:unique|different|distinct)\b","give each choice its own value")
end
