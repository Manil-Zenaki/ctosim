version 16.0
local date_fields1 "birthday"
insheet using "Date survey.csv", names clear
clonevar text_day = birthday
gen double custom = clock(submissiondate,"DMYhms",2025)
* format date and date/time fields
forvalues i = 1/100 {
    if "`date_fields`i''" ~= "" {
        foreach dtvarlist in `date_fields`i'' {
            cap unab dtvarlist : `dtvarlist'
            if _rc==0 {
                foreach dtvar in `dtvarlist' {
                    tempvar tempdtvar
                    rename `dtvar' `tempdtvar'
                    gen double `dtvar'=.
                    cap replace `dtvar'=date(`tempdtvar',"YMD",2025)
                    format %td `dtvar'
                    drop `tempdtvar'
                }
            }
        }
    }
}
