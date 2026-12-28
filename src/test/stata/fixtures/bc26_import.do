version 16.0
import delimited using "Main interview_WIDE.csv", clear varnames(1) encoding("utf-8") bindquotes(strict)
confirm variable cost
generate double imported_cost = cost + 1
keep survey_id imported_cost
