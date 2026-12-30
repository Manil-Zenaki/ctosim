version 16.0
do "$CTOSIM_TESTDIR/notes32-help.do" search
mata:
e31_require(n32_note + ".{0,155}" + n32_search + "|" + n32_search + ".{0,155}" + n32_note, "the search() question the note concerns")
e31_require(n32_return + ".{0,125}" + n32_search + "|" + n32_search + ".{0,135}" + n32_return, "ctosim goes back to that question")
e31_require("\b(?:questions?|fields?|selects?|choices?)\b.{0,65}" + n32_search + "|" + n32_search + ".{0,65}\b(?:questions?|fields?|selects?|choices?)\b", "return to the question using search()")
end
