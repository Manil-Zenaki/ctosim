version 16.0
do "$CTOSIM_TESTDIR/never37-help.do"

mata:
// The tail-only condition is the exception to moving the relevance.
example37 = "index *\( *\) *<= *\x24\{persons\}"
e31_hits = a36_near(example37,300)
e31_require("begin +repeat.{0,145}" + example37 + "|" + example37 + ".{0,145}begin +repeat",
            "index() <= the persons field stays on begin repeat")
e31_require("\b(?:last|final|trailing|extra|excess|end|tail|surplus|beyond|higher.numbe\w*)\b",
            "this condition hides only the last instances")
e31_require(hide37,"the effect of the tail-only condition")
end
