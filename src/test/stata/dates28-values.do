version 16.0
// Compare against Stata's own functions, outside the do-file passed to ctosim.
// The template tries both of its masks before an export reading is needed.
args order
local days birthday
local times submissiondate appointment
if "$D28_ROWS" == "yes" {
    local days `days' day_1 day_2
    local times `times' meeting_1 meeting_2
}
foreach v in `days' `times' {
    confirm numeric variable `v'
    local storage : type `v'
    assert "`storage'" == "double"
    local fmt : format `v'
    tempvar expected
    if strpos(" `days' ", " `v' ") {
        gen double `expected' = date(raw_`v',"`order'",2025)
        replace `expected' = date(raw_`v',"MDY",2025) if missing(`expected')
        format %td `expected'
    }
    else {
        gen double `expected' = clock(raw_`v',"`order'hms",2025)
        replace `expected' = clock(raw_`v',"`order'hm",2025) if missing(`expected')
        replace `expected' = clock(raw_`v',"MDYhms",2025) if missing(`expected')
        replace `expected' = clock(raw_`v',"MDYhm",2025) if missing(`expected')
        format %tc `expected'
    }
    local expectedfmt : format `expected'
    assert "`fmt'" == "`expectedfmt'"
    assert `v' == `expected'
    drop `expected'
}
assert !missing(birthday, submissiondate, appointment)
assert imported_day == birthday
assert imported_time == submissiondate
