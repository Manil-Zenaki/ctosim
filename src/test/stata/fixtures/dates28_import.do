version 16.0
clear
local csvfile "Date survey_WIDE.csv"
local date_fields1 "birthday"
local datetime_fields1 "submissiondate appointment"
insheet using "`csvfile'", names clear
foreach v in birthday submissiondate appointment {
    clonevar raw_`v' = `v'
}
if "$D28_ROWS" == "yes" {
    run "$CTOSIM_TESTDIR/fixtures/dates28_rows.do"
    local datetime_fields2 "meeting_*"
    local date_fields10 "day_*"
}

// User expressions before the template, including one on a listed field.
gen double before_user = date(birthday,"DMY",2025)
gen double before_time = clock(appointment,"DMYhms",2025)

* format date and date/time fields
forvalues i = 1/100 {
    if "`datetime_fields`i''" ~= "" {
        foreach dtvarlist in `datetime_fields`i'' {
            cap unab dtvarlist : `dtvarlist'
            if _rc==0 {
                foreach dtvar in `dtvarlist' {
                    tempvar tempdtvar
                    rename `dtvar' `tempdtvar'
                    gen double `dtvar'=.
                    cap replace `dtvar'=clock(`tempdtvar',"DMYhms",2025)
                    * automatically try without seconds, just in case
                    cap replace `dtvar'=clock(`tempdtvar',"DMYhm",2025) if `dtvar'==. & `tempdtvar'~=""
                    format %tc `dtvar'
                    drop `tempdtvar'
                }
            }
        }
    }
    if "`date_fields`i''" ~= "" {
        foreach dtvarlist in `date_fields`i'' {
            cap unab dtvarlist : `dtvarlist'
            if _rc==0 {
                foreach dtvar in `dtvarlist' {
                    tempvar tempdtvar
                    rename `dtvar' `tempdtvar'
                    gen double `dtvar'=.
                    cap replace `dtvar'=date(`tempdtvar',"DMY",2025)
                    format %td `dtvar'
                    drop `tempdtvar'
                }
            }
        }
    }
}

// Preserve what subsequent do-file statements actually saw.
clonevar imported_day = birthday
clonevar imported_time = submissiondate
gen double after_user = .
cap replace after_user=date(raw_birthday,"DMY",2025)
gen double after_time = .
cap replace after_time=clock(raw_submissiondate,"DMYhms",2025)
gen double other_order = clock(raw_submissiondate,"YMDhms",2025)

* OPTIONAL: LOCALLY-APPLIED STATA CORRECTIONS
if "$D28_CORRECT" == "yes" {
    gen str20 fieldname = cond(_n<=2,"appointment","birthday")
    gen str48 value = "Dec 29, 2026 11:13:34 AM"
    replace value = "29 Dec 2026 11:13" in 2
    replace value = "Dec 29, 2026" in 3
    replace value = "29 Dec 2026" in 4
    clonevar original = value
    forvalues i = 1/100 {
        if "`datetime_fields`i''" ~= "" {
            foreach dtvar in `datetime_fields`i'' {
                gen origvalue=value
                replace value=string(clock(value,"DMYhms",2025),"%25.0g") if strmatch(fieldname,"`dtvar'")
                replace value=string(clock(origvalue,"DMYhm",2025),"%25.0g") if strmatch(fieldname,"`dtvar'") & value=="." & origvalue~="."
                drop origvalue
            }
        }
        if "`date_fields`i''" ~= "" {
            foreach dtvar in `date_fields`i'' {
                replace value=string(clock(value,"DMY",2025),"%25.0g") if strmatch(fieldname,"`dtvar'")
            }
        }
    }
    // A user's subsequent edits to converted variables must also survive.
    replace birthday = . in 1
    replace submissiondate = 123456789 in 2
}

display "hidden import output"
if "$D28_ERROR" == "yes" {
    keep in 1
    exit 459
}
// Separate output before and after loading without relying on run echoing.
if "$D28_LOG" != "" {
    log close d28
    log using "$D28_LOG", name(d28) smcl replace
}
