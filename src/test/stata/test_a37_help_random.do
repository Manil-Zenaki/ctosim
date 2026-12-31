version 16.0
do "$CTOSIM_TESTDIR/never37-help.do"

mata:
// An updated explanation elsewhere cannot excuse the old exclusion.
old37 = a36_near("\brandom *\( *\)",220)
negative37 = "(?:not|never|cannot|won't|no|without|is not being|skip\w*) (?:be |being |re[- ]?)?(?:check|test|verif|validat|evaluat)\w*|unchecked"
for (i37 = 1; i37 <= cols(old37); i37++) {
    s37 = old37[i37]
    if (!ustrregexm(s37,"filter")) continue
    if (ustrregexm(s37, "random *\( *\)[^.!?]{0,100}" + "(?:" + negative37 + ")|" +
                   "(?:" + negative37 + ")[^.!?]{0,100}random *\( *\)")) {
        errprintf("Obsolete claim about random() filters: %s\n",s37)
        _error(9)
    }
}
end
