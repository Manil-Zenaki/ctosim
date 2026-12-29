version 16.0
// Add two instances of each kind, without altering the CSV on disk.
// Opposite row orders distinguish per-cell retries from a column-wide retry.
gen str24 day_1 = ""
gen str48 meeting_1 = ""
replace day_1 = "03/04/2020" in 1
replace meeting_1 = "03/04/2020 14:05:06" in 1
replace day_1 = "29 Feb 2024" in 2
replace meeting_1 = "29 Feb 2024 23:58" in 2
replace day_1 = "Dec 29, 2026" in 3
replace meeting_1 = "Dec 29, 2026 11:13:34 AM" in 3
replace day_1 = "Feb 29, 2024" in 4
replace meeting_1 = "Feb 29, 2024 11:07 PM" in 4
// Row 5 is empty. Row 6 cannot be parsed in either order.
replace day_1 = "not a date" in 6
replace meeting_1 = "invalid" in 6
replace day_1 = "2021-10-27" in 7
replace meeting_1 = "2021-10-27 17:33:51" in 7
replace day_1 = "31 Dec 59" in 8
replace meeting_1 = "31 Dec 59 23:59:59" in 8
replace day_1 = "Jan 1, 1960" in 9
replace meeting_1 = "Jan 1, 1960 12:00:00 AM" in 9
replace day_1 = "12/31/59" in 10
replace meeting_1 = "12/31/59 12:01:09 PM" in 10
gen str24 day_2 = day_1[_N+1-_n]
gen str48 meeting_2 = meeting_1[_N+1-_n]
// Give even the less common masks a native reading that MDY cannot supply.
replace day_2 = "2024 29 Feb" in 1
replace meeting_2 = "2024 29 Feb 03:07:11" in 1
replace day_2 = "29 2024 Feb" in 2
replace meeting_2 = "29 2024 Feb 03:07:11" in 2
replace day_2 = "Feb 2024 29" in 3
replace meeting_2 = "Feb 2024 29 03:07:11" in 3
replace day_2 = "11/12/2023" in 4
replace meeting_2 = "11/12/2023 13:40" in 4
foreach v of varlist day_* meeting_* {
    clonevar raw_`v' = `v'
}
