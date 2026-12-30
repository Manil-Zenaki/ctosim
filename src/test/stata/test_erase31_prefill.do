version 16.0
do "$CTOSIM_TESTDIR/erase31-help.do" prefill

mata:
e31_require(e31_unavailable, "The pre-filled answer is outside the offered choices.")
e31_require("\b(?:(?:not|never) (?:be |appear |shown as |automatically )?(?:select|check|tick|mark|chos|choose)" +
            "|(?:nothing|none|no (?:answer|choice|option)) (?:is |gets |will be )?(?:selected|checked|ticked|chosen)" +
            "|unselected|unchecked|unticked)",
            "An unavailable pre-filled answer is not selected.")
end
