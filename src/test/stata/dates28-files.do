version 16.0
args out
// XML input, no repeats, attachments or optional outputs. The import
// fixture itself writes no files here.
foreach name in "Date survey.csv" "Date survey_WIDE.csv" "run-report.txt" {
    confirm file "`out'/`name'"
}
local files : dir "`out'" files "*"
local dirs : dir "`out'" dirs "*"
local count : word count `files'
if `count' != 3 error 9
if `"`dirs'"' != "" error 9
