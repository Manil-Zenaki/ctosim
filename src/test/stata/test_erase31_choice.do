version 16.0
do "$CTOSIM_TESTDIR/erase31-help.do" choice

mata:
e31_require(e31_unavailable, "A choice filter no longer offers the answer.")
e31_final = ("\b(?<!before )(?<!after )(?<!not )(?:finali[sz]\w*|(?:finish|complet|submit)\w* (?:the )?form" +
             "|form is (?:finished|completed|submitted))")
e31_require(e31_loss + "[^.?!]{0,120}" + e31_final + "|" +
            e31_final + "[^.?!]{0,120}" + e31_loss,
            "The form erases the unavailable choice at finalisation.")
e31_required = "\b(?<!not )(?:required|mandatory|compulsory)\b"
e31_require(e31_required,
            "The follow-up applies to a required question.")
e31_again = ("\b(?<!not )(?<!never )(?<!not be )" +
             "(?:(?:ask|answer|visit|prompt)\w* (?:(?!not |never )[^.?!]){0,65}(?:again|once more|anew)" +
             "|re ?(?:ask|answer|visit|prompt)\w*|repeat\w* the question)\b")
e31_require(e31_required + "[^.?!]{0,100}" + e31_again +
            "|" + e31_again + "[^.?!]{0,100}" + e31_required,
            "A required question left unanswered is asked again.")
end
