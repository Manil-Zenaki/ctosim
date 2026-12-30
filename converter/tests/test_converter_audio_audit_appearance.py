"""Spec 02, Amendment 10: audio audit appearance belongs in the catalog."""

import json
import subprocess
import sys

import pytest

from ctosim_xlsform import convert_xlsform
from xform_assertions import assert_row_mentioned, bind_for


def audio_form(workbook_factory, appearance, *, header="appearance", kind="audio audit"):
    return workbook_factory([
        ["type", "name", "label", header],
        ["text", "answer", "Answer", None],
        [kind, "recording", None, appearance],
    ])


def written_fields(result, tmp_path):
    result.write(tmp_path / "out.xml")
    return json.loads((tmp_path / "out.fields.json").read_text(encoding="utf-8"))["fields"]


@pytest.mark.parametrize(("cell", "expected"), [
    ("p=100", "p=100"),
    ("  0  ", "0"),
    (" \tP=120;;  unknown=One   Two;\tp=-1;\nend;  ", "P=120;;  unknown=One   Two;\tp=-1;\nend;"),
    ('  “صوت” & <é> "音" 🎙  ', '“صوت” & <é> "音" 🎙'),
    (" selected(${missing}, 1) ", "selected(${missing}, 1)"),
])
def test_audio_appearance_is_trimmed_but_never_interpreted(
    workbook_factory, tmp_path, cell, expected
):
    result = convert_xlsform(audio_form(workbook_factory, cell))
    assert result.fields[1].appearance == expected
    assert written_fields(result, tmp_path)[1]["appearance"] == expected


def test_normalized_audio_type_and_header_give_a_fifth_key_after_row(
    workbook_factory, tmp_path
):
    path = audio_form(workbook_factory, "  A   B ", header=" appearance ", kind=" audio   audit ")
    result = convert_xlsform(path)
    assert result.fields[1].appearance == "A   B"
    assert list(written_fields(result, tmp_path)[1].items()) == [
        ("name", "recording"),
        ("type", "audio audit"),
        ("xpath", "/data/recording"),
        ("row", 3),
        ("appearance", "A   B"),
    ]


@pytest.mark.parametrize("cell", [None, "", "  \t\n  ", '="uncached"'])
def test_empty_audio_appearance_is_none_and_omitted(workbook_factory, tmp_path, cell):
    result = convert_xlsform(audio_form(workbook_factory, cell))
    assert result.fields[1].appearance is None
    assert list(written_fields(result, tmp_path)[1]) == ["name", "type", "xpath", "row"]


def test_audio_audit_without_appearance_column_keeps_four_keys(workbook_factory, tmp_path):
    path = workbook_factory([
        ["type", "name", "label"],
        ["text", "answer", "Answer"],
        ["audio audit", "recording", None],
    ])
    result = convert_xlsform(path)
    assert result.fields[1].appearance is None
    assert list(written_fields(result, tmp_path)[1]) == ["name", "type", "xpath", "row"]


def test_audio_appearance_uses_trimmed_cached_text(workbook_factory, set_formula_cache, tmp_path):
    path = audio_form(workbook_factory, '="  p="&50&"  "')
    set_formula_cache(path, 1, "D3", "  p=50  ")
    result = convert_xlsform(path)
    assert result.fields[1].appearance == "p=50"
    assert written_fields(result, tmp_path)[1]["appearance"] == "p=50"


def test_only_enabled_audits_keep_their_own_nonblank_settings(workbook_factory, tmp_path):
    path = workbook_factory([
        ["type", "name", "label", "appearance", "disabled"],
        ["text", "comment", "Comment", "multiline", None],
        ["audio audit", "first", None, " p=20 ", None],
        ["audio audit", "skipped", None, "p=99", " YeS "],
        ["audio audit", "blank", None, "  ", None],
        ["text audit", "events", None, " eventlog ", None],
        ["audio audit", "last", None, " p=80 ", "no"],
        ["text audit", "empty", None, None, None],
    ])
    result = convert_xlsform(path)
    expected = [
        ("comment", 2, None),
        ("first", 3, "p=20"),
        ("blank", 5, None),
        ("events", 6, "eventlog"),
        ("last", 7, "p=80"),
        ("empty", 8, None),
    ]
    assert [(f.name, f.row, f.appearance) for f in result.fields] == expected
    entries = written_fields(result, tmp_path)
    assert [(e["name"], e["row"]) for e in entries] == [(n, r) for n, r, _ in expected]
    for entry, (_, _, setting) in zip(entries, expected):
        if setting is None:
            assert "appearance" not in entry
        else:
            assert entry["appearance"] == setting


def test_enabled_audio_in_disabled_group_keeps_settings_and_enclosing_repeat_path(
    workbook_factory, tmp_path
):
    path = workbook_factory([
        ["type", "name", "label", "appearance", "disabled"],
        ["begin repeat", "visits", "Visits", None, None],
        ["begin group", "omitted", "Omitted", "field-list", "yes"],
        ["text", "answer", "Answer", None, None],
        ["audio audit", "clip", None, " p=30 ", "no"],
        ["end group"],
        ["end repeat"],
    ])
    result = convert_xlsform(path)
    clip = result.fields[2]
    assert (clip.xpath, clip.row, clip.appearance) == ("/data/visits/clip", 5, "p=30")
    assert written_fields(result, tmp_path)[2] == {
        "name": "clip", "type": "audio audit", "xpath": "/data/visits/clip",
        "row": 5, "appearance": "p=30",
    }


def test_audio_settings_leave_the_hidden_calculate_and_xform_unchanged(workbook_factory):
    baseline = convert_xlsform(audio_form(workbook_factory, None))
    configured = convert_xlsform(audio_form(workbook_factory, " p=75;opaque "))
    assert bind_for(configured, "recording").get("calculate") == "''"
    assert configured.xform == baseline.xform


def test_unrecognized_audio_settings_do_not_change_conversion_warning(workbook_factory):
    baseline = convert_xlsform(audio_form(workbook_factory, None))
    configured = convert_xlsform(audio_form(workbook_factory, "p=bogus;unknown;;"))
    assert configured.warnings == baseline.warnings
    warning, = configured.warnings
    assert_row_mentioned(warning, 3)
    assert "recording" in warning
    assert "audio audit" in warning


def test_cli_writes_audio_appearance_in_default_catalog(workbook_factory, tmp_path):
    path = audio_form(workbook_factory, "  p=10;音  ")
    output = tmp_path / "converted.xml"
    subprocess.run(
        [sys.executable, "-m", "ctosim_xlsform", str(path), "-o", str(output)],
        check=True,
    )
    catalog = json.loads(output.with_suffix(".fields.json").read_text(encoding="utf-8"))
    assert catalog["fields"][1]["appearance"] == "p=10;音"
