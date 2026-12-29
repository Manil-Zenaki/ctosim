version 16.0
// Build each workbook in this test's private working directory.
args book id appearance
quietly {
    putexcel set "`book'", replace sheet(survey)
    putexcel A1="type" B1="name" C1="label" D1="required" E1="appearance"
    putexcel A2="integer" B2="quantity" C2="Quantity" D2="yes"
    putexcel A3="text" B3="answer" C3="Answer" D3="yes"
    putexcel A4="text audit" B4="logbook"
    if "`appearance'" != "" putexcel E4="`appearance'"
    putexcel set "`book'", modify sheet(settings)
    putexcel A1="form_id" B1="form_title" C1="version"
    putexcel A2="`id'" B2="`id'" C2="007"
    putexcel clear
}
