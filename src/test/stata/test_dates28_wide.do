version 16.0
global D28_ROWS yes
do "$CTOSIM_TESTDIR/dates28-template.do" DMY wide
ctosim using "$CTOSIM_TESTDIR/fixtures/dates28.xml", n(10) seed(883) ///
    saving("wide results") dofile("survey import.do") clear
if _N != 10 error 9

// Both orders are legal in the first row, and disagree.
assert day_1 == mdy(4,3,2020) in 1
assert meeting_1 == dhms(mdy(4,3,2020),14,5,6) in 1
assert day_1 == mdy(2,29,2024) in 2
assert meeting_1 == dhms(mdy(2,29,2024),23,58,0) in 2
// Seconds must survive the minute retry and the storage must be exact.
assert day_1 == mdy(12,29,2026) in 3
assert meeting_1 == dhms(mdy(12,29,2026),11,13,34) in 3
assert day_1 == mdy(2,29,2024) in 4
assert meeting_1 == dhms(mdy(2,29,2024),23,7,0) in 4
assert day_1 == . & meeting_1 == . in 5/6
assert day_1 == 0 & meeting_1 == 0 in 9
do "$CTOSIM_TESTDIR/dates28-values.do" DMY
