"""Spec 02, Amendment 11. Sensor stream settings belong in the field catalog."""

import json

import pytest

from ctosim_xlsform import convert_xlsform
from xform_assertions import assert_row_mentioned, bind_for


def _written_fields(result, tmp_path):
    result.write(tmp_path / "stream.xml")
    catalog = (tmp_path / "stream.fields.json").read_text(encoding="utf-8")
    return json.loads(catalog)["fields"]


@pytest.mark.parametrize(
    ("cell_type", "catalog_type"),
    [
        ("sensor_stream", "sensor_stream"),
        ("sensor_stream accelerometer", "sensor_stream accelerometer"),
        ("  sensor_stream\t gyroscope  xyz  ", "sensor_stream gyroscope xyz"),
    ],
    ids=["bare", "one-argument", "padded-multiple-arguments"],
)
def test_stream_appearance_is_the_fifth_key_after_row(
    workbook_factory, tmp_path, cell_type, catalog_type
):
    path = workbook_factory([
        ["type", "name", " appearance "],
        [cell_type, "motion", "  rate=25  "],
    ])
    result = convert_xlsform(path)

    field, = result.fields
    assert (field.name, field.type, field.xpath, field.row, field.appearance) == (
        "motion", catalog_type, "/data/motion", 2, "rate=25"
    )
    entry, = _written_fields(result, tmp_path)
    assert list(entry.items()) == [
        ("name", "motion"),
        ("type", catalog_type),
        ("xpath", "/data/motion"),
        ("row", 2),
        ("appearance", "rate=25"),
    ]


@pytest.mark.parametrize(
    "text",
    [
        "0",
        "UnKnown=Äççélération;;  Hz=坏\tHz=5\nحركة",
        'raw="${missing}" & <tag> ; selected(foo, ‘x’)',
    ],
    ids=["single-character", "unicode-and-interior-spacing", "expression-like"],
)
def test_stream_settings_are_opaque_except_for_trimming(workbook_factory, tmp_path, text):
    result = convert_xlsform(workbook_factory([
        ["type", "name", "appearance"],
        ["sensor_stream light", "reading", f" \t{text}\n  "],
    ]))

    assert result.fields[0].appearance == text
    assert _written_fields(result, tmp_path)[0]["appearance"] == text
    warning, = result.warnings
    assert_row_mentioned(warning, 2)
    assert "reading" in warning
    assert "sensor_stream light" in warning


@pytest.mark.parametrize(
    "cells",
    [[], [None], [""], ["  \t\n "], ['="uncached"']],
    ids=["no-column", "empty-cell", "empty-string", "whitespace", "uncached-formula"],
)
def test_absent_stream_settings_mean_none_and_no_json_key(workbook_factory, tmp_path, cells):
    header = ["type", "name"] + (["appearance"] if cells else [])
    result = convert_xlsform(workbook_factory([
        header,
        ["sensor_stream light", "lux", *cells],
    ]))

    assert result.fields[0].appearance is None
    entry, = _written_fields(result, tmp_path)
    assert list(entry.items()) == [
        ("name", "lux"), ("type", "sensor_stream light"), ("xpath", "/data/lux"), ("row", 2)
    ]


def test_stream_appearance_uses_trimmed_formula_cache(workbook_factory, set_formula_cache, tmp_path):
    path = workbook_factory([
        ["type", "name", "appearance"],
        ["sensor_stream light", "lux", '="rate="&5'],
    ])
    set_formula_cache(path, 1, "C2", "  rate=5  ")
    result = convert_xlsform(path)

    assert result.fields[0].appearance == "rate=5"
    assert _written_fields(result, tmp_path)[0]["appearance"] == "rate=5"


def test_only_the_first_type_word_selects_a_stream_among_other_catalog_rows(
    workbook_factory, tmp_path
):
    result = convert_xlsform(workbook_factory([
        ["type", "name", "label", "appearance"],
        ["text audit", "events", None, " eventlog "],
        ["sensor_stream light", "lux", None, " low "],
        ["sensor_statistic sensor_stream", "stats", None, "skip-me"],
        ["sensor_stream light", "empty", None, "  "],
        ["text", "sensor_stream", "Description", "multiline"],
        ["sensor_stream light", "more_lux", None, " high "],
        ["audio audit", "sound", None, " p=50 "],
    ]))

    expected = [
        ("events", "eventlog"), ("lux", "low"), ("stats", None), ("empty", None),
        ("sensor_stream", None), ("more_lux", "high"), ("sound", "p=50"),
    ]
    assert [(f.name, f.appearance) for f in result.fields] == expected
    entries = _written_fields(result, tmp_path)
    assert [e["name"] for e in entries] == [name for name, _ in expected]
    for entry, (_, setting) in zip(entries, expected):
        if setting is None:
            assert "appearance" not in entry
        else:
            assert entry["appearance"] == setting


def test_stream_settings_follow_enabled_rows_inside_a_disabled_group(workbook_factory, tmp_path):
    result = convert_xlsform(workbook_factory([
        ["type", "name", "label", "appearance", "disabled"],
        ["begin repeat", "visits", "Visits"],
        ["begin group", "hidden", "Hidden", "field-list", "yes"],
        ["sensor_stream gps", "discard", None, "wrong", " YeS "],
        ["sensor_stream gps", "track", None, " keep ", "no"],
        ["end group"],
        ["end repeat"],
    ]))

    expected = [
        ("visits", 2, "/data/visits", None),
        ("track", 5, "/data/visits/track", "keep"),
    ]
    assert [(f.name, f.row, f.xpath, f.appearance) for f in result.fields] == expected
    entries = _written_fields(result, tmp_path)
    assert [(e["name"], e["row"], e["xpath"], e.get("appearance")) for e in entries] == expected
    assert "appearance" not in entries[0]


def test_stream_settings_leave_the_hidden_calculation_and_xform_unchanged(workbook_factory):
    def convert(setting):
        return convert_xlsform(workbook_factory([
            ["type", "name", "label", "appearance"],
            ["text", "note_text", "Observation", "multiline"],
            ["sensor_stream accelerometer", "motion", None, setting],
        ]))

    baseline = convert(None)
    configured = convert("  stream_only=81  ")
    assert configured.fields[1].appearance == "stream_only=81"
    assert bind_for(configured, "motion").get("calculate") == "''"
    assert "stream_only" not in configured.xform
    assert configured.xform == baseline.xform
    assert configured.warnings == baseline.warnings
