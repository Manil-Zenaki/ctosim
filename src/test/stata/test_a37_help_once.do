version 16.0
do "$CTOSIM_TESTDIR/never37-help.do"

mata:
e31_hits = a36_near("\bonce *\( *\)",400)
e31_require(func37,"a changing function near once()")
e31_require("\bcalculate\b","a calculate field to hold the value")
e31_require("\b(?:keep|stor|sav|put|hold|captur|freez|fix|set|wrap|record|preserv|mov|draw|evaluat|comput|calculat|generat|assign|tak|plac)\w*\b",
            "keep the value with once()")
e31_require("(?:use|refer|read|point|rely|base|put|pass|call)\w*.{0,70}" + field37 + ".{0,50}filter|" +
            "filter\w*.{0,55}(?:use|refer|read|point|rely|base|depend|on|by|with|from)\w*.{0,65}" + field37 + "|" +
            field37 + ".{0,40}(?:used|referenced|read) (?:in|by|from) .{0,15}filter",
            "use the saved field in the filter")
end
