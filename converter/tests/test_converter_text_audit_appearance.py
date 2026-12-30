"""Spec 02, Amendment 9 — text audit settings belong only in the catalog."""

import json
import subprocess
import sys

import pytest

from ctosim_xlsform import convert_xlsform
from xform_assertions import bind_for, elements


BASE_KEYS = ["name", "type", "xpath", "row"]
SETTINGS = "p=100;eventlog;choices"


def _written_fields(result, tmp_path):
    result.write(tmp_path / "out.xml")
    return json.loads((tmp_path / "out.fields.json").read_text(encoding="utf-8"))["fields"]


def _assert_appearances(result, tmp_path, expected):
    """Check the same ordered rows in memory and on disk, distinguishing null from omission."""
    assert [(field.name, field.appearance) for field in result.fields] == expected
    entries = _written_fields(result, tmp_path)
    assert [(entry["name"], entry.get("appearance")) for entry in entries] == expected
    for entry, (_, value) in zip(entries, expected):
        keys = BASE_KEYS if value is None else BASE_KEYS + ["appearance"]
        assert list(entry) == keys, entry
    return entries


def test_example_entry_appends_appearance_after_the_physical_row(workbook_factory, tmp_path):
    path = workbook_factory([
        ["type", "name", "label", "appearance"],
        ["text", "answer", "Answer"],
        [],
        ["text audit", "text_aud", None, f"  {SETTINGS}  "],
    ])
    result = convert_xlsform(path)
    catalog = tmp_path / "custom.json"
    result.write(tmp_path / "form.xml", catalog)
    entries = json.loads(catalog.read_text(encoding="utf-8"))["fields"]
    assert list(entries[1].items()) == [
        ("name", "text_aud"),
        ("type", "text audit"),
        ("xpath", "/data/text_aud"),
        ("row", 4),
        ("appearance", SETTINGS),
    ]


@pytest.mark.parametrize("text", [
    "x",
    "0",
    "p=0",
    "  ChOiCes ;  p=12.5;;\tEVENTlog;choices;  ",
    '\t p=bad;“café”  東京 & "quoted";\nunknown \\ option \n',
], ids=["one-character", "zero-text", "zero-percent", "spacing-and-case", "unicode-and-escapes"])
def test_only_outer_whitespace_is_removed(workbook_factory, tmp_path, text):
    path = workbook_factory([
        ["type", "name", "appearance"],
        ["text audit", "audit", text],
    ])
    _assert_appearances(convert_xlsform(path), tmp_path, [("audit", text.strip())])


@pytest.mark.parametrize("headers, cells", [
    ([], []),
    (["appearance"], [None]),
    (["appearance"], [""]),
    (["appearance"], [" \t\r\n "]),
    (["appearance"], ['="eventlog"']),
], ids=["no-column", "blank-cell", "empty-string", "whitespace", "uncached-formula"])
def test_empty_appearance_is_none_and_has_no_json_key(workbook_factory, tmp_path, headers, cells):
    path = workbook_factory([
        ["type", "name", *headers],
        ["text audit", "audit", *cells],
    ])
    _assert_appearances(convert_xlsform(path), tmp_path, [("audit", None)])


def test_cached_appearance_text_is_trimmed_like_a_literal(workbook_factory, set_formula_cache, tmp_path):
    path = workbook_factory([
        ["type", "name", "appearance"],
        ["text audit", "audit", '=CONCATENATE(" p=",25," ")'],
    ])
    set_formula_cache(path, 1, "C2", " p=25 ")
    _assert_appearances(convert_xlsform(path), tmp_path, [("audit", "p=25")])


def test_header_and_type_normalization_do_not_collapse_setting_spaces(workbook_factory, tmp_path):
    path = workbook_factory([
        ["  appearance  ", "name", "type"],
        ["  p=75;   choices  ", "audit", "  text  \t audit  "],
    ])
    _assert_appearances(convert_xlsform(path), tmp_path, [("audit", "p=75;   choices")])


def test_each_audit_keeps_its_own_settings_across_disabled_rows(workbook_factory, tmp_path):
    path = workbook_factory([
        ["type", "name", "appearance", "disabled"],
        ["text audit", "first", " eventlog "],
        ["text audit", "skip", "p=99", " YeS "],
        ["text audit", "blank", "  "],
        ["text audit", "second", "choices", "no"],
        ["text audit", "third", "p=10"],
    ])
    result = convert_xlsform(path)
    _assert_appearances(result, tmp_path, [
        ("first", "eventlog"), ("blank", None), ("second", "choices"), ("third", "p=10"),
    ])


def test_enabled_audit_keeps_settings_when_parent_is_removed(workbook_factory, tmp_path):
    path = workbook_factory([
        ["type", "name", "label", "disabled", "appearance"],
        ["begin repeat", "visits", "Visits"],
        ["begin group", "removed", "Removed", "yes", "field-list"],
        ["text audit", "audit", None, None, " p=50 "],
        ["end group"],
        ["end repeat"],
    ])
    result = convert_xlsform(path)
    entries = _assert_appearances(result, tmp_path, [("visits", None), ("audit", "p=50")])
    audit = result.fields[1]
    assert (audit.xpath, audit.row) == ("/data/visits/audit", 4)
    assert entries[1] == {
        "name": "audit", "type": "text audit", "xpath": "/data/visits/audit",
        "row": 4, "appearance": "p=50",
    }


def test_other_types_never_gain_catalog_appearance(workbook_factory, tmp_path):
    path = workbook_factory([
        ["type", "name", "label", "appearance"],
        ["begin group", "details", "Details", "field-list"],
        ["text", "text_audit", "Notes", "multiline"],
        ["end group"],
        ["audio audit", "recording", None, "p=40"],
        ["speed violations audit", "speed", None, "eventlog"],
        ["text audit", "log", None, "choices"],
        ["select_one colors or_other", "color", "Color", "minimal"],
    ], choices=[["list_name", "name", "label"], ["colors", "red", "Red"]])
    _assert_appearances(convert_xlsform(path), tmp_path, [
        ("details", None), ("text_audit", None), ("recording", "p=40"), ("speed", None),
        ("log", "choices"), ("color", None), ("color_other", None),
    ])


def test_reconversion_clears_old_settings_and_preserves_earlier_result(workbook_factory, tmp_path):
    def survey(value):
        return workbook_factory([
            ["type", "name", "appearance"],
            ["text audit", "audit", value],
        ])

    path = survey(SETTINGS)
    original = convert_xlsform(path)
    assert convert_xlsform(path).fields == original.fields
    _assert_appearances(original, tmp_path, [("audit", SETTINGS)])
    cleared = convert_xlsform(survey(None))
    _assert_appearances(cleared, tmp_path, [("audit", None)])
    assert original.fields[0].appearance == SETTINGS


def test_audit_settings_leave_the_xform_unchanged_and_keep_question_appearance(workbook_factory):
    def convert(appearance):
        return convert_xlsform(workbook_factory([
            ["type", "name", "label", "appearance"],
            ["text", "notes", "Notes", "multiline"],
            ["text audit", "audit", None, appearance],
        ]))

    baseline = convert(None)
    configured = convert(SETTINGS)
    assert configured.xform == baseline.xform
    assert SETTINGS not in configured.xform
    assert bind_for(configured, "audit").get("calculate") == "''"
    assert any(control.get("ref") == "/data/notes" and control.get("appearance") == "multiline"
               for control in elements(configured.xform, "input"))


def test_cli_writes_the_trimmed_setting_only_to_the_catalog(workbook_factory, tmp_path):
    path = workbook_factory([
        ["type", "name", "appearance"],
        ["text audit", "audit", f"  {SETTINGS}  "],
    ])
    xml = tmp_path / "cli.xml"
    subprocess.run([sys.executable, "-m", "ctosim_xlsform", str(path), "-o", str(xml)],
                   check=True, capture_output=True)
    catalog = json.loads(xml.with_suffix(".fields.json").read_text(encoding="utf-8"))
    assert list(catalog["fields"][0]) == BASE_KEYS + ["appearance"]
    assert catalog["fields"][0]["appearance"] == SETTINGS
    assert SETTINGS not in xml.read_text(encoding="utf-8")
