version 16.0
do "$CTOSIM_TESTDIR/notices36-help.do"

// Keep the actual XLSForm expressions, allowing layout and spacing differences.
mata:
e31_hits = a36_near("selected *\( *\x24\{question\} *, *'8' *\)",300)
e31_require("\x24\{question\} *= *8\b","comparison to replace with selected()")
e31_require("select[ _-]*multiple|multi(?:ple)?[ -]?(?:choice|select|answer|response)|several (?:answers|choices|options)|more than one|another (?:answer|choice|option)|(?:tick|check|select)\w* .{0,20}(?:too|also|as well)", "multiple-answer question")
e31_require("\b(?:single|alone|only|just|sole|exactly|nothing else|no other|another|others?|as well|too)\b", "equality expects the choice alone")
e31_require("\b(?:instead|rather than|replac\w*|use|using|write|prefer|change|switch|correct|try|test for|fix)\b|->|→","recommend selected() in place of equality")
end
