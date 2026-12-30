version 16.0
do "$CTOSIM_TESTDIR/notes32-help.do" repairs
mata:
e31_require(n32_other + ".{0,95}" + n32_note + "|" + n32_note + ".{0,115}" + n32_other, "what happens for other notes")
e31_require(n32_change + ".{0,55}" + n32_data + "|" + n32_data + ".{0,55}" + n32_change, "changing the data or answers")
e31_require(n32_only + ".{0,105}" + n32_repair + "|" + n32_repair + ".{0,105}" + n32_only, "only with repairs for blocked questions")
end
