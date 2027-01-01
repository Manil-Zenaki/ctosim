version 16.0
args mode
if "`mode'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_a38_backcheck double
    exit
}
do "$CTOSIM_TESTDIR/conditions38-cases.do"

// No survey sections and no ordinary problems on either form.
a38_run auditonly, audit(3 4 5 6) notices results
mata: a38_hidden("auditonly")
mata: a38_no_final("auditonly")
