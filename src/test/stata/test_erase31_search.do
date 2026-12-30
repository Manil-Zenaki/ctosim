version 16.0
do "$CTOSIM_TESTDIR/erase31-help.do" search

mata:
e31_require("\b(?<!not )(?<!never )(?:keeps?|kept|stay\w*|remain\w*|retain\w*|preserv\w*|unchanged|survives?)\b" +
            "|(?:not|never) (?:be )?(?:erase|clear|remove|delete|lose|lost)",
            "With search(), the answer is kept.")
e31_require("(?<!not )(?<!never )(?:inconsisten|mismatch|contradict)" +
            "|(?:wrong|another|different|other) (?:region|district)|(?:do|does) not match",
            "Keeping the search() answer can leave inconsistent data.")
e31_back = ("\b(?:(?:come|came|go|went|step|navigate|move)\w* back|return\w*|revisit\w*" +
            "|(?:visit|open|reach|ask|see)\w* [^.?!]{0,45}again)\b")
e31_require("\b(?:enumerator|interviewer|user)\b[^.?!]{0,55}" + e31_back +
            "|" + e31_back + "[^.?!]{0,60}(?:question|field|enumerator|interviewer)",
            "The enumerator comes back to the search() question.")
e31_only = "\b(?:(?<!not )only|except (?:if|when)|(?:kept|stays?|remains?) (?:unless|until))\b"
e31_require(e31_only + "[^.?!]{0,100}" + e31_back + "|" +
            e31_back + "[^.?!]{0,70}only then",
            "Returning to the question is the condition for losing the answer.")
e31_require(e31_loss + "[^.?!]{0,150}" + e31_back + "|" +
            e31_back + "[^.?!]{0,150}" + e31_loss,
            "On that return the search() answer is erased.")
end
