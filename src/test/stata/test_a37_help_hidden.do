version 16.0
do "$CTOSIM_TESTDIR/never37-help.do"

mata:
e31_hits = a36_near("begin +repeat",430)
e31_require(rel37,"relevance on the begin repeat row")
e31_require(hide37,"a hidden or skipped instance")
e31_require("\b(?:after|follow\w*|later|next|subsequent|remaining|rest|first|before|middle|further|earlier)\b",
            "hiding an instance before others")
e31_require("(?:never|no longer|not|cannot|won't|no more|none).{0,45}(?:ask|show|reach|display|appear|creat|made|present|see)|" +
            "(?:stop|end)s? (?:at|with|on|as soon)|(?:skip|los[et]|miss)\w* (?:all )?(?:the )?(?:rest|remaining|next|later|following)",
            "later instances are never asked")
end
