version 16.0
args stage
if "`stage'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_a37_hidden double
    exit
}
do "$CTOSIM_TESTDIR/never37-cases.do"
// Neither form's heading, rows, expressions, protections nor advice belong in Results.
never37 both, survey(4) audit(2) mixed
mata: never37_hidden("both")
mata: f33_hidden(n25_output("both.visible"))
