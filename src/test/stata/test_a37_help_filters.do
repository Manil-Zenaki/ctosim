version 16.0
do "$CTOSIM_TESTDIR/never37-help.do"

mata:
e31_hits = a36_near(func37,460)
e31_require("\bfilters?\b","a filter that changes by itself")
for (i37 = 1; i37 <= cols(names37); i37++) {
    e31_require("\b" + names37[i37] + " *\( *\)",names37[i37] + "() in the explanation")
}
e31_require("\b(?:list|choices?|options?|offers?|items?)\b","the available choices")
e31_require(rebuild37,"making the list again")
ask37 = "(?:ask|displa|show|present|appear|see|reach|visit|open|come\w* (?:up|back))"
e31_require("(?:each|every|whenever).{0,85}" + ask37 + "|" +
            ask37 + "\w*.{0,45}(?:each|every) time",
            "each time the question is asked")
e31_require("\bfinali[sz]\w*","again at finalisation")
e31_require("\b(?:answers?|responses?|selections?|values?)\b","the previous answer")
e31_require(e31_loss,"the answer can be erased")
end
