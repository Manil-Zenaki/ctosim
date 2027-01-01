*! version 0.1.0  ctosim: simulate submissions of a SurveyCTO form. See specs/11-stata-command.md.
program define ctosim, rclass
    version 16
    * syntax treats n() and seed() like absent options; an empty value is an error here
    if ustrregexm(`"`0'"', "(^|[ ,])(n|seed)\(\s*\)") {
        display as error "n() and seed() need a value"
        exit 198
    }
    * likewise id(): an empty survey id question is an error (spec 11, Amendment 7)
    local idgiven = ustrregexm(`"`0'"', "(^|[ ,])id\(")
    syntax using/ [, N(string) SEED(string) CONFIG(string) SAVING(string) MEDIA(string) ///
        SERVER(string) DOFILE(string) REPLACE CLEAR FAKEPRELOAD ID(string) PROBLEMS EXPORTNOTES ///
        BACKCHECK(string) TEXTAUDITS LANGUAGE(string)]
    if `idgiven' {
        local idword `id'
        if !ustrregexm(`"`idword'"', "^\S+$") {
            display as error "id() must name one question: a single word"
            exit 198
        }
    }

    local form `"`using'"'

    * ---- checks, before running anything ----
    if c(changed) & "`clear'" == "" {
        error 4
    }
    capture confirm file `"`form'"'
    if _rc {
        display as error `"file `form' not found"'
        exit 601
    }
    local lower = lower(`"`form'"')
    local xlsx = substr("`lower'", -5, .) == ".xlsx"
    if !`xlsx' & substr("`lower'", -4, .) != ".xml" {
        display as error `"`form' is neither a SurveyCTO XLSForm (.xlsx) nor an XForm (.xml)"'
        exit 198
    }
    * the back-check's form (spec 11, Amendment 26)
    local bcxlsx 0
    if `"`backcheck'"' != "" {
        capture confirm file `"`backcheck'"'
        if _rc {
            display as error `"backcheck(): file `backcheck' not found"'
            exit 601
        }
        local lower = lower(`"`backcheck'"')
        local bcxlsx = substr(`"`lower'"', -5, .) == ".xlsx"
        if !`bcxlsx' & substr(`"`lower'"', -4, .) != ".xml" {
            display as error `"backcheck(): `backcheck' is neither a SurveyCTO XLSForm (.xlsx) nor an XForm (.xml)"'
            exit 198
        }
    }
    foreach f in config dofile {
        if `"``f''"' != "" {
            capture confirm file `"``f''"'
            if _rc {
                display as error `"`f'(): file ``f'' not found"'
                exit 601
            }
        }
    }
    if "`n'" != "" {
        if !ustrregexm("`n'", "^[0-9]+$") {
            display as error "n() must be an integer from 1 to 1000000"
            exit 198
        }
        if real("`n'") < 1 | real("`n'") > 1000000 {
            display as error "n() must be an integer from 1 to 1000000"
            exit 198
        }
    }
    if "`seed'" != "" & !ustrregexm("`seed'", "^-?[0-9]+$") {
        display as error "seed() must be an integer"
        exit 198
    }

    * output directory, as an absolute path
    if `"`saving'"' == "" {
        mata: st_local("base", pathrmsuffix(pathbasename(st_local("form"))))
        local saving `"ctosim-out/`base'"'
    }
    _ctosim_abspath `"`saving'"'
    local outdir `"`r(path)'"'
    capture confirm file `"`outdir'/run-report.txt"'
    if !_rc & "`replace'" == "" {
        display as error `"`outdir' already holds a run; use option replace"'
        exit 602
    }

    * ---- programs ----
    local jar : env CTOSIM_JAR
    if `"`jar'"' == "" {
        capture findfile ctosim.jar
        if !_rc local jar `"`r(fn)'"'
    }
    if `"`jar'"' == "" {
        display as error "the simulator ctosim.jar was not found; reinstall the package with net install ctosim"
        exit 601
    }
    capture confirm file `"`jar'"'
    if _rc {
        display as error `"the simulator `jar' was not found (CTOSIM_JAR)"'
        exit 601
    }
    * the helper that runs Java programs for Stata (javacall), installed with the command
    capture findfile ctosim_bridge.jar
    if _rc {
        display as error "the helper ctosim_bridge.jar was not found; reinstall the package with net install ctosim"
        exit 601
    }
    local bridge `"`r(fn)'"'

    * a Java 17 or newer (spec 11, Amendment 1)
    tempfile javafound
    javacall ctosim.stata.StataBridge findJava, jars(ctosim_bridge.jar) args(`"`javafound'"')
    tempname fh
    file open `fh' using `"`javafound'"', read text
    file read `fh' java
    if `"`java'"' == "" {
        file read `fh' line
        while r(eof) == 0 {
            display as error `"`macval(line)'"'
            file read `fh' line
        }
        file close `fh'
        exit 601
    }
    file close `fh'
    local converter ""
    local python ""
    if `xlsx' | `bcxlsx' {
        local converter : env CTOSIM_CONVERTER
        * net install copies the archive as ctosim_converter.jar (it skips .zip files)
        foreach name in ctosim_converter.zip ctosim_converter.jar {
            if `"`converter'"' == "" {
                capture findfile `name'
                if !_rc local converter `"`r(fn)'"'
            }
        }
        capture confirm file `"`converter'"'
        if `"`converter'"' == "" | _rc {
            display as error "the converter ctosim_converter.zip was not found; reinstall the package with net install ctosim"
            exit 601
        }
        capture quietly python query
        if !_rc local python `"`r(execpath)'"'
        if `"`python'"' != "" {
            capture confirm file `"`python'"'
            if _rc {
                display as error `"the Python set for Stata (`python') does not exist; converting an XLSForm needs one:"'
                display as error `"  run {cmd:python search} to find one, then {cmd:python set exec} {it:path}, permanently"'
                exit 601
            }
        }
        if `"`python'"' == "" local python : env CTOSIM_PYTHON
        if `"`python'"' == "" {
            display as error "no Python is set for Stata; converting an XLSForm needs one:"
            display as error `"  run {cmd:python search} to find one, then {cmd:python set exec} {it:path}, permanently"'
            exit 601
        }
    }

    * ---- run the simulator ----
    _ctosim_abspath `"`form'"'
    local args `""`r(path)'" -o "`outdir'""'
    if "`n'" != "" local args `"`args' -n `n'"'
    if "`seed'" != "" local args `"`args' -s `seed'"'
    if `"`config'"' != "" {
        _ctosim_abspath `"`config'"'
        local args `"`args' -c "`r(path)'""'
    }
    if `"`media'"' != "" {
        _ctosim_abspath `"`media'"'
        local args `"`args' -m "`r(path)'""'
    }
    if `"`server'"' != "" local args `"`args' --server "`server'""'
    if `"`python'"' != "" local args `"`args' --python "`python'""'
    if "`fakepreload'" != "" local args `"`args' --fake-attachments"'
    if `idgiven' local args `"`args' --id "`idword'""'
    if `"`language'"' != "" local args `"`args' --language "`language'""'
    if "`problems'" != "" local args `"`args' --problems"'
    if "`exportnotes'" != "" local args `"`args' --export-notes"'
    if "`textaudits'" != "" local args `"`args' --text-audits"'
    if `"`backcheck'"' != "" {
        _ctosim_abspath `"`backcheck'"'
        local args `"`args' --backcheck "`r(path)'""'
    }

    tempfile out err status
    if `"`converter'"' == "" local converter "-"
    javacall ctosim.stata.StataBridge run, jars(ctosim_bridge.jar) ///
        args(`"`java'"' `"`jar'"' `"`converter'"' `"`out'"' `"`err'"' `"`status'"' `args')

    local code 1
    capture confirm file `"`status'"'
    if !_rc {
        file open `fh' using `"`status'"', read text
        file read `fh' line
        file close `fh'
        local code = real(strtrim(`"`macval(line)'"'))
    }
    _ctosim_show `"`out'"' text
    _ctosim_show `"`err'"' error
    if `code' == 2 exit 198
    if `code' != 0 exit 498

    * ---- the run report ----
    local report `"`outdir'/run-report.txt"'
    local warnings 0
    local unsatisfied 0
    local formerrors 0
    local emptychoices 0
    local lostanswers 0
    local blockingnotes 0
    local notfollowing 0
    local neverasked 0
    local alwaysblank 0
    local unknowncolumns 0
    local neverdisplayed 0
    local sharedvalues 0
    local laterquestions 0
    local singlechoice 0
    local bcproblems 0
    local fakefiles ""
    local injected ""
    local wide ""
    local bcchecked ""
    local bcdifferences ""
    local bcwide ""
    local bcdofile ""
    local audits 0
    file open `fh' using `"`report'"', read text
    file read `fh' line
    local section ""
    while r(eof) == 0 {
        if ustrregexm(`"`macval(line)'"', "^Form: .* \(([^,]+), version [^)]*\)$") local form_id = ustrregexs(1)
        else if ustrregexm(`"`macval(line)'"', "^Seed: (.+)$") local runseed = ustrregexs(1)
        else if ustrregexm(`"`macval(line)'"', "^Submissions: ([0-9]+)$") local runN = ustrregexs(1)
        else if `"`macval(line)'"' == "Files:" local section files
        else if ustrregexm(`"`macval(line)'"', "^Problems: ([0-9]+) injected, listed in answer-key\.csv$") {
            local injected = ustrregexs(1)
        }
        else if ustrregexm(`"`macval(line)'"', "^Back-check: ([0-9]+) of [0-9]+ interviews checked, ") {
            local bcchecked = ustrregexs(1)
            local section backcheck
        }
        else if ustrregexm(`"`macval(line)'"', "^Fictitious attachments: (.+)$") {
            local fakefiles = subinstr(ustrregexs(1), ", ", " ", .)
            mata: _ctosim_line("txt", st_local("line"))
        }
        else if ustrregexm(`"`macval(line)'"', "^FORM ERRORS \(an enumerator would be blocked\): ([0-9]+)$") {
            local formerrors = ustrregexs(1)
            local section formerrors
            mata: _ctosim_line("err", st_local("line"))
        }
        else if ustrregexm(`"`macval(line)'"', "^Unsatisfied constraints: ([0-9]+)$") {
            local unsatisfied = ustrregexs(1)
            local section unsatisfied
            mata: _ctosim_line("err", st_local("line"))
        }
        else if ustrregexm(`"`macval(line)'"', "^QUESTIONS WITHOUT ANY CHOICE: ([0-9]+)$") {
            local emptychoices = ustrregexs(1)
            local section emptychoices
            mata: _ctosim_line("err", st_local("line"))
        }
        else if ustrregexm(`"`macval(line)'"', "^ANSWERS ERASED BY THE FORM: ([0-9]+)$") {
            local lostanswers = ustrregexs(1)
            local section lostanswers
            mata: _ctosim_line("err", st_local("line"))
        }
        else if ustrregexm(`"`macval(line)'"', "^NOTES THAT BLOCK THE FORM: ([0-9]+)$") {
            local blockingnotes = ustrregexs(1)
            local section blockingnotes
            mata: _ctosim_line("err", st_local("line"))
        }
        else if ustrregexm(`"`macval(line)'"', "^ANSWERS THAT DO NOT FOLLOW A CORRECTION: ([0-9]+)$") {
            * at risk, not a problem of the run: a single line below (spec 11, Amendment 33)
            local notfollowing = ustrregexs(1)
            local section ""
        }
        else if ustrregexm(`"`macval(line)'"', "^REPEAT INSTANCES THAT MAY NEVER BE ASKED: ([0-9]+)$") {
            local neverasked = ustrregexs(1) // likewise (spec 11, Amendment 37)
            local section ""
        }
        else if ustrregexm(`"`macval(line)'"', "^WHAT ALWAYS STAYS BLANK: ([0-9]+)$") {
            local alwaysblank = ustrregexs(1) // likewise (spec 11, Amendment 35)
            local section ""
        }
        else if ustrregexm(`"`macval(line)'"', "^CHOICE FILTERS ON AN UNKNOWN COLUMN: ([0-9]+)$") {
            local unknowncolumns = ustrregexs(1) // likewise (spec 11, Amendment 36)
            local section ""
        }
        else if ustrregexm(`"`macval(line)'"', "^QUESTIONS THAT CAN NEVER BE DISPLAYED: ([0-9]+)$") {
            local neverdisplayed = ustrregexs(1) // likewise (spec 11, Amendment 38)
            local section ""
        }
        else if ustrregexm(`"`macval(line)'"', "^CHOICES THAT SHARE A VALUE: ([0-9]+)$") {
            local sharedvalues = ustrregexs(1) // likewise (spec 11, Amendment 38)
            local section ""
        }
        else if ustrregexm(`"`macval(line)'"', "^RELEVANCES THAT DEPEND ON A LATER QUESTION: ([0-9]+)$") {
            local laterquestions = ustrregexs(1) // likewise (spec 11, Amendment 38)
            local section ""
        }
        else if ustrregexm(`"`macval(line)'"', "^CONDITIONS THAT EXPECT A SINGLE TICKED CHOICE: ([0-9]+)$") {
            local singlechoice = ustrregexs(1) // likewise (spec 11, Amendment 38)
            local section ""
        }
        else if ustrregexm(`"`macval(line)'"', "^Back-check form: (.+): ([0-9]+)$") {
            * the same sections for the back-check's form (spec 11, Amendment 30)
            local section ""
            if !inlist(ustrregexs(1), "Repaired blocks", "ANSWERS THAT DO NOT FOLLOW A CORRECTION", ///
                "REPEAT INSTANCES THAT MAY NEVER BE ASKED", "WHAT ALWAYS STAYS BLANK", "CHOICE FILTERS ON AN UNKNOWN COLUMN", ///
                "QUESTIONS THAT CAN NEVER BE DISPLAYED", ///
                "CHOICES THAT SHARE A VALUE", ///
                "RELEVANCES THAT DEPEND ON A LATER QUESTION", ///
                "CONDITIONS THAT EXPECT A SINGLE TICKED CHOICE") {
                local bcproblems = `bcproblems' + real(ustrregexs(2))
                local section bcproblems
                mata: _ctosim_line("err", st_local("line"))
            }
        }
        else if ustrregexm(`"`macval(line)'"', "^Warnings: ([0-9]+)$") {
            local warnings = ustrregexs(1)
            local section warnings
            display as text "ctosim: " as result "`warnings'" as text " warnings"
        }
        else if substr(`"`macval(line)'"', 1, 2) == "  " {
            if "`section'" == "files" & `"`wide'"' == "" local wide = substr(`"`macval(line)'"', 3, .)
            if "`section'" == "files" & ustrregexm(`"`macval(line)'"', "^  media/TA_\*\.csv \(([0-9]+) files\)$") {
                local audits = ustrregexs(1)
            }
            if "`section'" == "files" & ustrregexm(`"`macval(line)'"', "^  (backcheck/.+)$") {
                local bcfile = ustrregexs(1)
                if `"`bcwide'"' == "" local bcwide `"`bcfile'"'
                if `"`bcfile'"' == "backcheck/ipabcstats.do" local bcdofile `"`bcfile'"'
            }
            if "`section'" == "backcheck" & ///
                ustrregexm(`"`macval(line)'"', "^  compared: [0-9]+ questions, ([0-9]+) differences$") {
                local bcdifferences = ustrregexs(1)
            }
            if "`section'" == "warnings" mata: _ctosim_line("txt", st_local("line"))
            if inlist("`section'", "unsatisfied", "formerrors", "emptychoices", "lostanswers", "blockingnotes", "bcproblems") mata: _ctosim_line("err", st_local("line"))
        }
        else local section "" // another section, which is not displayed (spec 11, Amendment 25)
        file read `fh' line
    }
    file close `fh'

    * ---- injected problems (spec 11, Amendment 8) ----
    local answerkey `"`outdir'/answer-key.csv"'
    if "`injected'" != "" {
        display as text "ctosim: " as result "`injected'" as text ///
            " submissions with an injected problem; answer key: " as result `"`answerkey'"'
    }

    * ---- what does not follow a correction (spec 11, Amendment 33) ----
    if `notfollowing' > 0 {
        display as text "ctosim: " as result "`notfollowing'" as text ///
            " places of the form do not follow a correction; protections in " as result `"`report'"'
    }

    * ---- what is never asked (spec 11, Amendment 37) ----
    if `neverasked' > 0 {
        display as text "ctosim: " as result "`neverasked'" as text ///
            " repeats may have instances that are never asked; protections in " as result `"`report'"'
    }

    * ---- what is always blank (spec 11, Amendments 35 and 36) ----
    if `alwaysblank' > 0 {
        display as text "ctosim: " as result "`alwaysblank'" as text ///
            " places of the form are always blank; corrections in " as result `"`report'"'
    }
    if `unknowncolumns' > 0 {
        display as text "ctosim: " as result "`unknowncolumns'" as text ///
            " choice filters use an unknown column; corrections in " as result `"`report'"'
    }

    * ---- conditions that do not do what they say (spec 11, Amendment 38) ----
    if `neverdisplayed' > 0 {
        display as text "ctosim: " as result "`neverdisplayed'" as text ///
            " questions can never be displayed; corrections in " as result `"`report'"'
    }
    if `sharedvalues' > 0 {
        display as text "ctosim: " as result "`sharedvalues'" as text ///
            " choice lists have choices that share a value; corrections in " as result `"`report'"'
    }
    if `laterquestions' > 0 {
        display as text "ctosim: " as result "`laterquestions'" as text ///
            " relevances depend on a later question; corrections in " as result `"`report'"'
    }
    if `singlechoice' > 0 {
        display as text "ctosim: " as result "`singlechoice'" as text ///
            " conditions expect a single ticked choice; corrections in " as result `"`report'"'
    }

    * ---- text audits (spec 11, Amendment 29) ----
    if "`textaudits'" != "" & `audits' > 0 {
        display as text "ctosim: " as result "`audits'" as text " text audit files in " as result `"`outdir'/media"'
    }

    * ---- back-checks (spec 11, Amendment 26) ----
    if "`bcchecked'" != "" {
        display as text "ctosim: " as result "`bcchecked'" as text " interviews checked by the back-check, " ///
            as result "`bcdifferences'" as text " differences; list: " as result `"`outdir'/backcheck/differences.csv"'
        if `"`bcdofile'"' != "" {
            display as text "ctosim: to compare them with IPA's ipabcstats, type"
            display as result `"    cd "`outdir'/backcheck""'
            display as result `"    do ipabcstats.do"'
        }
    }

    local found `formerrors' `emptychoices' `lostanswers' `blockingnotes' `unsatisfied'
    if "`bcchecked'" != "" local found `found' `bcproblems'

    * ---- load the data ----
    local widepath `"`outdir'/`wide'"'
    if `"`dofile'"' == "" {
        quietly import delimited using `"`widepath'"', varnames(1) encoding("utf-8") bindquotes(strict) clear
    }
    else {
        _ctosim_abspath `"`dofile'"'
        local dopath `"`r(path)'"'
        * its dates are read in either order, by a temporary copy of it (spec 11, Amendment 28)
        tempfile either
        mata: st_local("order", _ctosim_dates(st_local("dopath"), st_local("either")))
        if "`order'" != "" local dopath `"`either'"'
        local here `"`c(pwd)'"'
        quietly cd `"`outdir'"'
        capture noisily run `"`dopath'"'
        local rc = _rc
        quietly cd `"`here'"'
        if `rc' {
            _ctosim_problems `"`report'"' `found'
            exit `rc'
        }
        if "`order'" != "" {
            display as text "ctosim: this do-file reads dates in the order `order', but the simulated export writes them in the order MDY"
            display as text "  (Dec 29, 2026), as SurveyCTO does; ctosim read them all the same. With a real export written this way,"
            display as text "  the do-file would lose its dates without an error: see {help ctosim##dates:the help on dates}"
        }
    }
    _ctosim_problems `"`report'"' `found'

    return scalar N = real("`runN'")
    return scalar warnings = real("`warnings'")
    return scalar unsatisfied = real("`unsatisfied'")
    return scalar formerrors = real("`formerrors'")
    return scalar emptychoices = real("`emptychoices'")
    return scalar lostanswers = real("`lostanswers'")
    return scalar blockingnotes = real("`blockingnotes'")
    return scalar notfollowing = real("`notfollowing'")
    return scalar neverasked = real("`neverasked'")
    return scalar alwaysblank = real("`alwaysblank'")
    return scalar unknowncolumns = real("`unknowncolumns'")
    return scalar neverdisplayed = real("`neverdisplayed'")
    return scalar sharedvalues = real("`sharedvalues'")
    return scalar laterquestions = real("`laterquestions'")
    return scalar singlechoice = real("`singlechoice'")
    return local fakepreload `"`fakefiles'"'
    return scalar seed = real("`runseed'")
    return local form_id `"`form_id'"'
    return local outdir `"`outdir'"'
    return local wide `"`widepath'"'
    return local report `"`report'"'
    if "`injected'" != "" {
        return scalar problems = real("`injected'")
        return local answerkey `"`answerkey'"'
    }
    if "`textaudits'" != "" {
        return scalar textaudits = `audits'
        if `audits' > 0 return local mediadir `"`outdir'/media"'
    }
    if "`bcchecked'" != "" {
        return scalar backchecks = real("`bcchecked'")
        return scalar bcdifferences = real("`bcdifferences'")
        return scalar bcformproblems = `bcproblems'
        return local bcwide `"`outdir'/`bcwide'"'
        return local differences `"`outdir'/backcheck/differences.csv"'
        if `"`bcdofile'"' != "" return local bcdofile `"`outdir'/`bcdofile'"'
    }
end

* The final message, in red, when the form has problems (spec 11, Amendments 6, 30 and 32).
program define _ctosim_problems
    args report formerrors emptychoices lostanswers blockingnotes unsatisfied backcheck
    if `formerrors' + `emptychoices' + `lostanswers' + `blockingnotes' + `unsatisfied' + 0`backcheck' == 0 exit
    local line `"ctosim: this form has problems: `formerrors' form errors (that would block an enumerator), `emptychoices' questions without any choice, `lostanswers' questions whose answers the form erases or may erase, `blockingnotes' notes that block the form, and `unsatisfied' unsatisfied constraints"'
    if "`backcheck'" != "" local line `"`line'; back-check form: `backcheck' problems"'
    local line `"`line'; see `report'"'
    mata: _ctosim_line("err", st_local("line"))
end

* An absolute path for a path relative to the current working directory.
program define _ctosim_abspath, rclass
    args path
    local p = subinstr(`"`path'"', "\", "/", .)
    if !(substr(`"`p'"', 1, 1) == "/" | ustrregexm(`"`p'"', "^[A-Za-z]:")) {
        local p `"`c(pwd)'/`p'"'
        local p = subinstr(`"`p'"', "\", "/", .)
    }
    return local path `"`p'"'
end

* Shows a text file line by line, as text or as an error message.
program define _ctosim_show
    args file style
    capture confirm file `"`file'"'
    if _rc exit
    tempname fh
    file open `fh' using `"`file'"', read text
    file read `fh' line
    while r(eof) == 0 {
        if "`style'" == "error" mata: _ctosim_line("err", st_local("line"))
        else mata: _ctosim_line("txt", st_local("line"))
        file read `fh' line
    }
    file close `fh'
end

* Shows one line exactly as written, in the given style (txt, err): display would expand the
* macro references in it, even through macval() inside a loop, and read its braces as SMCL.
version 16
mata:
void _ctosim_line(string scalar style, string scalar text)
{
    text = subinstr(text, "{", char(1))
    text = subinstr(text, "}", "{c )-}")
    text = subinstr(text, char(1), "{c -(}")
    printf("{" + style + "}%s\n", text)
}

/* Copies a SurveyCTO import do-file, adding to its conversions of dates a last reading that has the
   month first. Returns the order of its conversions, or "" when they need nothing: no copy is made. */
string scalar _ctosim_dates(string scalar source, string scalar target)
{
    string colvector lines, copy
    string scalar order, found, call, dtvar, text0, year, seconds, indent, text
    real scalar i, fh

    lines = cat(source)
    copy = J(0, 1, "")
    order = found = ""
    dtvar = char(96) + "dtvar" + char(39) // the template's macros, not expanded here
    text0 = char(96) + "tempdtvar" + char(39)
    call = "^\s*(cap(t|tu|tur|ture)?\s+)?replace\s+" + dtvar + "\s*=\s*(clock|date)\(\s*" + text0 + "\s*,\s*" +
        char(34) + "([DMY][DMY][DMY])(hms?)?" + char(34) + "\s*(,\s*[0-9]+\s*)?\)"
    for (i = 1; i <= rows(lines); i++) {
        if (ustrregexm(lines[i], call)) {
            found = ustrregexs(4)
            text = ustrregexs(3)
            year = ustrregexs(6)
        }
        else if (found != "" & ustrregexm(lines[i], "^(\s*)drop\s+" + text0)) {
            if (found != "MDY") {
                indent = ustrregexs(1)
                if (order == "") order = found
                for (seconds = "hms"; seconds != ""; seconds = (seconds == "hms" & text == "clock" ? "hm" : "")) {
                    copy = copy \ (indent + "cap replace " + dtvar + "=" + text + "(" + text0 + "," + char(34) + "MDY" +
                        (text == "clock" ? seconds : "") + char(34) + year + ") if " + dtvar + "==.")
                }
            }
            found = ""
        }
        copy = copy \ lines[i]
    }
    if (order == "") return("")
    fh = fopen(target, "w")
    for (i = 1; i <= rows(copy); i++) fput(fh, copy[i])
    fclose(fh)
    return(order)
}
end
