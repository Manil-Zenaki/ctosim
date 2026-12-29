version 16.0
// Materialize a stand-alone, caller-relative import, with literal masks.
// Keep the executable template in the file passed to dofile().
args order layout
local source "$CTOSIM_TESTDIR/fixtures/dates28_import.do"
if "`layout'" == "long" {
    filefilter "`source'" "long input.do", from("_WIDE.csv") to(".csv") replace
    local source "long input.do"
}
if "`order'" == "DMY" {
    copy "`source'" "survey import.do", replace
}
else {
    filefilter "`source'" "survey import.do", from("DMY") to("`order'") replace
}
