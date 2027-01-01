version 16.0
do "$CTOSIM_TESTDIR/notices36-help.do"

mata:
names38 = ("neverdisplayed","sharedvalues","laterquestions","singlechoice")
for (i38 = 1; i38 <= cols(names38); i38++) {
    if (!ustrregexm(a36_help,"\br *\( *" + names38[i38] + " *\)")) {
        errprintf("Missing stored result r(%s) in ctosim.sthlp\n",names38[i38])
        _error(9)
    }
}
end
