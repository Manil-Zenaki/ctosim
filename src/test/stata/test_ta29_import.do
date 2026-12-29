version 16.0
do "$CTOSIM_TESTDIR/ta29-results.do"
local f "$CTOSIM_TESTDIR/fixtures"
do "`f'/ta29-form.do" "diary.xlsx" diary
ctosim using "diary.xlsx", n(5) seed(402) saving("import output") ///
    dofile("`f'/ta29-import.do") textaudits

// The template keeps just two submissions and renames the audit column.
// The results still describe the whole survey.
ta29_results "import output" 5
assert _N == 2
confirm new variable logbook
assert imported_audit == "media" + char(92) + "TA_" + substr(instanceid, 6, .) + ".csv"
assert fileexists("import output/" + subinstr(imported_audit, char(92), "/", .))
local files : dir "import output/media" files "*.csv"
local total : word count `files'
assert `total' == 5
