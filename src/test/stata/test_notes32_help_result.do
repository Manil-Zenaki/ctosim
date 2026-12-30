version 16.0
do "$CTOSIM_TESTDIR/notes32-help.do" result
mata:
e31_require("\br\(blockingnotes\)", "r(blockingnotes) alongside the other form results")
e31_require("blocking notes?|notes?.{0,55}(?:block|prevent|stop|cannot be finali[sz]ed)", "meaning of r(blockingnotes)")
e31_require("\b(?:numbers?|counts?|how many|total|no\.|n of)\b|#", "r(blockingnotes) is a count")
end
