version 16.0
global D28_ROWS yes
foreach order in YMD YDM DYM MYD {
    do "$CTOSIM_TESTDIR/dates28-template.do" `order' wide
    ctosim using "$CTOSIM_TESTDIR/fixtures/dates28.xml", n(10) seed(73) ///
        saving("data `order'") dofile("survey import.do") clear
    if _N != 10 error 9
    do "$CTOSIM_TESTDIR/dates28-values.do" `order'
    if "`order'" == "YMD" {
        assert day_1 == mdy(10,27,2021) in 7
        assert meeting_1 == dhms(mdy(10,27,2021),17,33,51) in 7
    }
}
