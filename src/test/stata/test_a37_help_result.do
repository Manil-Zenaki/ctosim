version 16.0
do "$CTOSIM_TESTDIR/never37-help.do"

mata:
e31_hits = a36_near("\br\(neverasked\)",180)
e31_require("\brepeats?\b|\binstances?\b|never (?:be )?asked","r(neverasked) and what it records")
end
