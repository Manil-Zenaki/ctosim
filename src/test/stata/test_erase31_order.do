version 16.0
do "$CTOSIM_TESTDIR/erase31-help.do" order

mata:
e31_order = "(?:(?:order|sequence|ordering)[^.?!]{0,75}(?:calculat|comput|evaluat)\w*|(?:calculat|comput|evaluat)\w*[^.?!]{0,75}(?:order|sequence|ordering))"
e31_require(e31_order, "The order is the order of calculations.")
e31_possible = "\b(?:may|might|can|could|sometimes|possibly|depending|depends?|possible|risk|whether)\b"
e31_require(e31_possible + "[^.?!]{0,95}" + e31_loss + "|" +
            e31_loss + "[^.?!]{0,95}" + e31_possible,
            "Some answers may be erased.")
e31_require(e31_order + "[^.?!]{0,140}" + e31_loss + "|" +
            e31_loss + "[^.?!]{0,140}" + e31_order,
            "Whether the answer is erased depends on calculation order.")
end
