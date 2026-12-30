version 16.0
do "$CTOSIM_TESTDIR/notes32-help.do" report
mata:
e31_require("blocking notes?|required notes?|notes?.{0,55}block|other notes?", "the report outcome concerns blocking notes")
e31_require("\b(?:otherwise|else|without|unless|if not|if no|no repair|not repaired|unrepaired|by default|still|remains?|not enabled)\b", "when repairs are not used")
e31_require("\breport\b.{0,160}" + n32_unfinished + "|" + n32_unfinished + ".{0,160}\breport\b", "the report says the form could not be finalised")
e31_require("\bform\b.{0,85}" + n32_unfinished + "|" + n32_unfinished + ".{0,60}\bform\b", "it is the form that cannot be finalised")
end
