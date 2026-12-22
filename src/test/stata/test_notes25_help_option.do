version 16.0
do "$CTOSIM_TESTDIR/notes25-help.do"
// A camel-case configuration key or the CLI spelling alone is insufficient.
mata:
if (!r24_near(invtokens(n25_sections), "\bexportnotes\b", 220,
    ("(?i)note[s ]|__shown|__final|ctosim using|option|display|alert"))) {
    errprintf("Expected the Stata option exportnotes in ctosim.sthlp\n")
    _error(9)
}
end
