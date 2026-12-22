version 16.0
do "$CTOSIM_TESTDIR/notes25-help.do"
// A camel-case configuration key or the CLI spelling alone is insufficient.
mata:
void n25_help_option(string rowvector sections)
{
    if (!r24_near(invtokens(sections), "\bexportnotes\b", 220,
        ("(?i)note[s ]|__shown|__final|ctosim using|option|display|alert"))) {
        errprintf("Expected the Stata option exportnotes in ctosim.sthlp\n")
        _error(9)
    }
}
n25_help_option(n25_sections)
end
