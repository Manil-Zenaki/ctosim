version 16.0
do "$CTOSIM_TESTDIR/follow33-help.do" calculation
mata:
e31_require("\b(?:questions?|fields?|answers?|responses?|values?)\b", "the question filled by a calculation")
e31_require("\b(?:calculat\w*|comput\w*|formula\w*)\b", "a calculation supplying the answer")
e31_require("\b(?:(?:not|never|without|unless|no|isn't) (?:\w+ ){0,5}read *only|read *only (?:is |= |: )?(?:no|false|off|blank|empty)|editable|writable|(?:can|may|could) (?:still )?(?:be )?(?:chang|edit|modif|overwrit)\w*)\b", "the calculated question can be edited")
e31_require("\bread *only\b.{0,350}\bread *only\b|\b(?<!not )(?<!without )(?<!no )(?<!never )read *only\b(?! (?:is |= |: )?(?:no|false|off|blank|empty)\b)", "read only as the protection")
end
