version 16.0
do "$CTOSIM_TESTDIR/repairs24-help.do"
findfile ctosim.sthlp
local path "`r(fn)'"
mata:
bc26_text = invtokens(r24_sections(st_local("path")))
if (!ustrregexm(bc26_text, "\bbackcheck\s*\([^)]*\)")) {
    errprintf("Missing backcheck() option in ctosim.sthlp\n")
    _error(9)
}
bc26_names = ("backchecks", "bcdifferences", "bcwide", "differences", "bcdofile")
for (i = 1; i <= cols(bc26_names); i++) {
    if (!strpos(bc26_text, "r(" + bc26_names[i] + ")")) {
        errprintf("Missing stored result r(%s)\n", bc26_names[i])
        _error(9)
    }
}
end
