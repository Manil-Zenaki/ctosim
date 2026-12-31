version 16.0
do "$CTOSIM_TESTDIR/notices36-help.do"

mata:
passages = a36_near("\bindex *\( *\)|\bbegin repeat\b|\brepeat count\b",480)
stale = "(?:(?:not|never|yet to be) (?:\w+ ){0,4}(?:tried|tested|verified|confirmed|checked)|untested|untried|unverified)"
for (i = 1; i <= cols(passages); i++) {
    if (ustrregexm(passages[i],stale)) {
        errprintf("Obsolete caveat about the repeat protection: %s\n",passages[i])
        _error(9)
    }
}
end
