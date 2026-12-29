version 16.0
do "$CTOSIM_TESTDIR/repairs24-help.do"
findfile ctosim.sthlp
local help "`r(fn)'"

mata:
// Check the ordinary reference entries separately from the tutorial.
// Look for neighboring options and results, allowing different headings.
void ta29_reference(string rowvector sections)
{
    real scalar i, syntax, option, count, path
    string scalar s, opt, number, directory

    opt = "\btextaudits\b(?!\s*\))"
    number = "r\(textaudits\)"
    directory = "r\(mediadir\)"
    syntax = option = count = path = 0
    for (i = 1; i <= cols(sections); i++) {
        s = ustrlower(sections[i])
        if (ustrregexm(s, "\bctosim\s+using\b") & ustrregexm(s, opt) &
            ustrregexm(s, "\b(seed|saving|config)\b")) syntax = 1
        if (ustrregexm(s, "\b(options?|exportnotes|fakepreload|backcheck)\b") &
            r24_near(s, opt, 160, ("text[ -]audits?", "file|csv|generat|writ|creat|produc|sav|attach"))) option = 1
        if (!ustrregexm(s, "r\((outdir|wide|seed|n|backchecks|warnings|report)\)")) continue
        if (r24_near(s, number, 110, ("\baudits?\b|files?", "number|count|how many|total|#|files? (written|created|generated)"))) count = 1
        if (r24_near(s, directory, 110, ("\baudits?\b|\bmedia\b|files?", "path|directory|folder|location|where"))) path = 1
    }
    if (!syntax) errprintf("Missing textaudits in command syntax\n")
    if (!option) errprintf("Missing textaudits option description\n")
    if (!count) errprintf("Missing audit file count in stored results\n")
    if (!path) errprintf("Missing audit directory in stored results\n")
    if (!(syntax & option & count & path)) _error(9)
}

ta29_reference(r24_sections(st_local("help")))
end
