version 16.0
local date_fields1 "birthday"
local datetime_fields1 "submissiondate"
insheet using "Date survey_WIDE.csv", names clear
* cap replace `dtvar'=clock(`tempdtvar',"DMYhms",2025)
* cap replace `dtvar'=date(`tempdtvar',"DMY",2025)
gen double custom_day = date(birthday,"DMY",2025)
gen double custom_time = clock(submissiondate,"DMYhms",2025)
gen str40 example = "Dec 29, 2026 11:13 AM"
gen double custom_minute = .
cap replace custom_minute=clock(example,"DMYhm",2025)
* OPTIONAL: LOCALLY-APPLIED STATA CORRECTIONS
gen str40 value = example
foreach dtvar in `datetime_fields1' {
    replace value=string(clock(value,"DMYhm",2025),"%25.0g")
}
