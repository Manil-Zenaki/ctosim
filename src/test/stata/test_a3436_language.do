version 16.0
args mode
if "`mode'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_a3436_language double
    exit
}
do "$CTOSIM_TESTDIR/helpers.do"

ct_fixture
ctosim using "input files/survey.xml", language(French) saving(simple)
ct_argument --language French

// Spaces are part of the value, accents and case survive the process boundary.
ctosim using "input files/survey.xml", language("Français du Québec") saving(quoted) clear
ct_argument --language "Français du Québec"
ctosim using "input files/survey.xlsx", language(Português do Brasil) saving(unquoted) clear
ct_argument --language "Português do Brasil"

ctosim using "input files/survey.xml", saving(defaults) clear
ct_absent "arguments.txt" "--language"
