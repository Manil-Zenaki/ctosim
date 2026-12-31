version 16.0
do "$CTOSIM_TESTDIR/follow33-help.do" caveat
mata:
e31_require("\bsurvey *cto\b", "SurveyCTO named near the index() protection")
e31_require("\b(?:(?:not|never|yet to|no|haven't|hasn't) (?:\w+ ){0,5}(?:tri(?:ed|al)|try|test\w*|check\w*|verif\w*|validat\w*|confirm\w*)|un(?:tested|tried|verified|validated|confirmed))\b", "index() protection has not yet been tried on SurveyCTO")
end
