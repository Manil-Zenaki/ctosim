version 16.0
do "$CTOSIM_TESTDIR/notes32-help.do" required
mata:
e31_require("\b(?:required|mandatory|compulsory)\b.{0,45}\bnotes?\b|\bnotes?\b.{0,65}\b(?:required|mandatory|compulsory)\b", "a required note")
e31_require(n32_note + ".{0,110}" + n32_block + ".{0,60}enumerator|enumerator.{0,85}" + n32_block + ".{0,105}" + n32_note + "|" + n32_note + ".{0,110}enumerator.{0,55}" + n32_block, "how it blocks the enumerator")
end
