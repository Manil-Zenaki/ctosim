version 16.0
import delimited using "diary_WIDE.csv", varnames(1) encoding("utf-8") bindquotes(strict) clear
rename logbook imported_audit
keep in 2/3
