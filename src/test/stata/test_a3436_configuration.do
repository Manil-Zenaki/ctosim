version 16.0
args mode
if "`mode'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_a3436_configuration double
    exit
}
do "$CTOSIM_TESTDIR/helpers.do"

local f "$CTOSIM_TESTDIR/fixtures"
copy "`f'/language36.json" "my config.json"
ctosim using "`f'/survey26.xml", config("my config.json") language("Français du Québec") saving(both)
ct_argument --language "Français du Québec"
ct_contains "arguments.txt" "my config.json"

// Omitting the option after an override must leave the decision to config.
ctosim using "`f'/survey26.xml", config("my config.json") saving(configured) clear
ct_absent "arguments.txt" "--language"
ct_contains "arguments.txt" "my config.json"
