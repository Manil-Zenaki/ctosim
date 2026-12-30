version 16.0
do "$CTOSIM_TESTDIR/erase31-help.do" random

mata:
e31_require("filters?[^.?!]{0,80}random *\( *\)|random *\( *\)[^.?!]{0,80}filters?",
            "The exception concerns a filter using random().")
e31_skip = ("\b(?:(?:not|never|cannot) (?:be |get )?(?:check|test|verif|validat|evaluat|inspect)\w*" +
            "|unchecked|no (?:such )?checks?|(?<!not )(?:skip|omit|exclude)\w*)\b")
e31_require("random *\( *\)[^.?!]{0,120}" + e31_skip +
            "|" + e31_skip + "[^.?!]{0,120}random *\( *\)",
            "A filter using random() is not checked.")
e31_warn = "\b(?<!no )(?<!not )(?<!without )(?<!without a )(?<!not a )warn(?:s|ed|ings?)?\b"
e31_require(e31_skip + ".{0,100}" + e31_warn + "|" +
            e31_warn + ".{0,100}" + e31_skip,
            "A warning explains the skipped check.")
end
