version 16.0
do "$CTOSIM_TESTDIR/dates28-log.do"
global D28_ROWS yes
foreach order in DMY YMD {
    do "$CTOSIM_TESTDIR/dates28-template.do" `order' wide
    global D28_LOG "`c(pwd)'/after.smcl"
    log using "before.smcl", name(d28) smcl replace
    ctosim using "$CTOSIM_TESTDIR/fixtures/dates28.xml", n(10) seed(614) ///
        dofile("survey import.do") saving("notice data") replace clear
    log close d28
    if _N != 10 error 9
    mata: d28_notice("before.smcl","")
    mata: d28_notice("after.smcl",strlower(st_local("order")))
}
