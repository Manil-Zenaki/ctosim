version 16.0
do "$CTOSIM_TESTDIR/notices36-help.do"

mata:
e31_hits = a36_near("\br\(alwaysblank\)",180)
e31_require("\bblank\b|never (?:shown|displayed)|always empty","what r(alwaysblank) counts")

e31_hits = a36_near("\bbackground\b",230)
e31_require("\bdate\b","date with background appearance")
e31_require("\btime\b","time with background appearance")
e31_require("appearance","background as an appearance")
e31_require("(?:never|not|cannot) (?:\w+ ){0,5}(?:display|show|see|appear\b|appears\b|visible)|invisible|hidden", "the question is not displayed")
end
