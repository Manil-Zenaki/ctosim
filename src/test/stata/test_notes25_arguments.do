version 16.0
args stage
if "`stage'" != "child" {
    do "$CTOSIM_TESTDIR/launch.do" test_notes25_arguments double
    exit
}
do "$CTOSIM_TESTDIR/helpers.do"

// The existing recorder writes argv before simulating an error. Stop it
// there because its success path only parses options that take values.
foreach ext in xml xlsx {
    foreach expected in 1 0 {
        ct_scenario 2
        capture erase "$CT_TEST_WORK/arguments.txt"
        local flag = cond(`expected', "exportnotes", "")
        capture noisily ctosim using "input files/survey.`ext'", n(3) seed(38) `flag' clear
        local rc = _rc
        ct_invoked
        assert `rc' == 198
        ct_form_argument "input files/survey.`ext'"
        ct_argument "-n" "3"
        ct_argument "-s" "38"

        tempname fh
        file open `fh' using "$CT_TEST_WORK/arguments.txt", read text
        local seen 0
        file read `fh' arg
        while !r(eof) {
            if "`arg'" == "--export-notes" local ++seen
            file read `fh' arg
        }
        file close `fh'
        assert `seen' == `expected'
    }
}
