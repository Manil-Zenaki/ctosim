version 16.0
do "$CTOSIM_TESTDIR/follow33-help.do" result
mata:
e31_require("\b(?:number|counts?|how many|total|places?|entries|answers?|questions?|fields?|repeats?)\b", "what r(notfollowing) counts")
e31_require("\b(?:correct\w*|chang\w*|edit\w*|updat\w*|recalculat\w*|at risk|stale)\b", "correction risks for r(notfollowing)")
end
