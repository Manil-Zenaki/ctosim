version 16.0
do "$CTOSIM_TESTDIR/notices36-help.do"

mata:
e31_hits = a36_near("\br\(unknowncolumns\)",190)
e31_require("filter|unknown column|absent column|missing column", "what r(unknowncolumns) counts")

e31_hits = a36_near("\bcolumns?\b",380)
e31_require("\bchoices\b","the choices sheet")
e31_require("\bfilter\w*|choice_filter", "choice filters")
e31_require("unknown|absent|missing|does not exist|not (?:present|in|found|available|exist)|cannot (?:be )?use|unusable", "a column unavailable to the filter")
e31_require("\bvalues?\b", "the choice values")
e31_require("cop(?:y|ies|ied|ying)|duplicat|put (?:the |its |those )?values", "copy the values")
e31_require("(?:other|another|new|different|extra|separate|second|additional|fresh) (?:\w+ ){0,2}column|column (?:of its own|with a different name)", "a separate column")
e31_require("filter(?:s|ing)? (?:\w+ ){0,3}(?:on|by|using|with)|(?:use|refer to|name) .{0,90}(?:filter|instead)|(?:filter|choice_filter) .{0,40}(?:use|refer|point)", "filter on the copy")
end
