version 16.0
import delimited using "Alerts_WIDE.csv", clear varnames(1) encoding("utf-8") bindquotes(strict)
generate byte changed_alert = low__shown == 1 & low__final == 0
