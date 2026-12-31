"""Spec 02, Amendment 12 — translated media on survey and choice rows."""

from collections import Counter
import re
import xml.etree.ElementTree as ET

import pytest

from ctosim_xlsform import convert_xlsform
from xform_assertions import bind_for, elements


def _translations(result, default, *languages):
    root = ET.fromstring(result.xform)
    itext, = elements(root, "itext")
    translations = elements(itext, "translation")
    assert Counter(t.get("lang") for t in translations) == Counter((default, *languages))
    assert [t.get("lang") for t in translations if t.get("default") == "true()"] == [default]
    return root, {t.get("lang"): t for t in translations}


def _control(root, field):
    body, = elements(root, "body")
    control, = [node for node in body.iter() if node.get("ref") == f"/data/{field}"]
    return control


def _question_id(root, field, part="label"):
    node = _control(root, field).find(f"{{*}}{part}")
    assert node is not None
    return _itext_id(node.get("ref", ""))


def _itext_id(ref):
    match = re.fullmatch(r"""jr:itext\(\s*(['"])(.+?)\1\s*\)""", ref.strip())
    assert match, ref
    return match[2]


def _choice_id(root, field, value):
    # Follow the actual itemset, including when or_other uses a separate list.
    itemset, = elements(_control(root, field), "itemset")
    source = re.match(r"""instance\(['"]([^'"]+)['"]\)""", itemset.attrib["nodeset"].strip())
    assert source
    instance, = [n for n in elements(root, "instance") if n.get("id") == source[1]]
    item, = [n for n in elements(instance, "item") if n.findtext("{*}name") == value]
    label, = elements(itemset, "label")
    key = re.fullmatch(r"jr:itext\(\s*([\w.-]+)\s*\)", label.attrib["ref"].strip())
    assert key, label.attrib
    text_id = item.findtext(f"{{*}}{key[1]}")
    assert text_id, (field, value)
    return text_id


def _value(translation, text_id, form=None):
    texts = [n for n in elements(translation, "text") if n.get("id") == text_id]
    where = (translation.get("lang"), text_id, form)
    assert len(texts) == 1, where
    values = [n.text for n in elements(texts[0], "value") if n.get("form") == form]
    assert len(values) == 1, (where, values)
    return values[0]


def _file(translation, text_id, kind):
    # Ignore the XForm resource URI prefix only. Keep the entire filename.
    return re.sub(r"^jr://[^/]+/", "", _value(translation, text_id, kind))


@pytest.mark.parametrize("sheet", ["survey", "choices"])
@pytest.mark.parametrize("kind,ext", [("image", "jpg"), ("audio", "mp3"), ("video", "mp4")])
@pytest.mark.parametrize("prefix,separator", [
    ("media:", ":"), ("media:", "::"), ("media::", ":"), ("media::", "::"),
    ("", ":"), ("", "::"),
])
def test_each_media_header_routes_both_files_to_their_language(
    workbook_factory, sheet, kind, ext, prefix, separator
):
    survey = [["type", "name", "label"], ["select_one fruit", "pick", "Pick one"]]
    choices = [["list_name", "value", "label"], ["fruit", "pear", "Pear"]]
    rows = survey if sheet == "survey" else choices
    rows[0].extend([f"{prefix}{kind}{separator}Afan oromo", f"media{separator}{kind}"])
    rows[1].extend([f"Local.{ext}", f"Base.{ext}"])

    result = convert_xlsform(workbook_factory(survey, choices=choices))
    root, translations = _translations(result, "default", "Afan oromo")
    target = (_question_id(root, "pick") if sheet == "survey"
              else _choice_id(root, "pick", "pear"))
    assert _file(translations["default"], target, kind) == f"Base.{ext}"
    assert _file(translations["Afan oromo"], target, kind) == f"Local.{ext}"
    assert result.warnings == ()


@pytest.fixture
def multilingual_form(workbook_factory):
    return workbook_factory(
        [
            ["type", "name", "label", "media:image", "media:image:Amharic",
             "media:image:Afan oromo", "label:Amharic", "media::audio:Amharic",
             "video::Afan oromo"],
            ["text", "place", "Where?", "map.jpg", "ከተማ & 1.JPG", "Map OR.png",
             "የት?", "place AM.mp3", "place OR.mp4"],
            ["select_one roads", "road", "Road", "road.jpg", "road AM.png", "road OR.jpg",
             "መንገድ", "road AM.mp3", "road OR.mp4"],
        ],
        choices=[
            ["list_name", "name", "label", "label:Amharic", "media:image:Afan oromo",
             "media:image", "media:image:Amharic", "audio:Amharic", "media:video::Afan oromo"],
            ["roads", "east", "East", "ምሥራቅ", "east OR.jpg", "east.jpg", "east AM.jpg",
             "east AM.mp3", "Baha & 2.MP4"],
            ["roads", "west", "West", "ምዕራብ", "west OR.jpg", "west.jpg", "west AM.jpg",
             "west AM.mp3", "west OR.mp4"],
        ],
        settings=[["form_id", "default_language"], ["roads_form", "English"]],
    )


def test_same_language_on_both_sheets_keeps_each_rows_label_and_media(multilingual_form):
    root, translations = _translations(
        convert_xlsform(multilingual_form), "English", "Amharic", "Afan oromo"
    )
    english = translations["English"]
    amharic = translations["Amharic"]
    oromo = translations["Afan oromo"]
    targets = [
        (_question_id(root, "place"), "Where?", "የት?", "map.jpg", "ከተማ & 1.JPG",
         "Map OR.png", "place AM.mp3", "place OR.mp4"),
        (_question_id(root, "road"), "Road", "መንገድ", "road.jpg", "road AM.png",
         "road OR.jpg", "road AM.mp3", "road OR.mp4"),
        (_choice_id(root, "road", "east"), "East", "ምሥራቅ", "east.jpg", "east AM.jpg",
         "east OR.jpg", "east AM.mp3", "Baha & 2.MP4"),
        (_choice_id(root, "road", "west"), "West", "ምዕራብ", "west.jpg", "west AM.jpg",
         "west OR.jpg", "west AM.mp3", "west OR.mp4"),
    ]
    for target, en, am, base_image, am_image, or_image, audio, video in targets:
        assert _value(english, target) == en
        assert _value(amharic, target) == am
        assert _file(english, target, "image") == base_image
        assert _file(amharic, target, "image") == am_image
        assert _file(oromo, target, "image") == or_image
        assert _file(amharic, target, "audio") == audio
        assert _file(oromo, target, "video") == video


def test_translated_media_conversion_is_deterministic(multilingual_form):
    first = convert_xlsform(multilingual_form)
    second = convert_xlsform(multilingual_form)
    assert second == first


@pytest.mark.parametrize("kind", ["select_one", "select_multiple"])
def test_other_and_its_companion_include_languages_only_named_by_media(workbook_factory, kind):
    path = workbook_factory(
        [
            ["type", "name", "label", "  media:audio::አማርኛ  "],
            [f"{kind} fruit or_other", "pick", "Choose fruit", "ድምፅ.MP3"],
        ],
        choices=[
            ["list_name", "value", "label", " media::video:Afan oromo "],
            ["fruit", "pear", "Pear", "Pear OR.mp4"],
        ],
        settings=[["form_id", "default_language"], ["fruit_form", ""]],
    )
    result = convert_xlsform(path)
    root, translations = _translations(result, "default", "አማርኛ", "Afan oromo")
    assert _file(translations["አማርኛ"], _question_id(root, "pick"), "audio") == "ድምፅ.MP3"
    pear = _choice_id(root, "pick", "pear")
    assert _file(translations["Afan oromo"], pear, "video") == "Pear OR.mp4"
    other = _choice_id(root, "pick", "other")
    companion = _question_id(root, "pick_other")
    for translation in translations.values():
        assert _value(translation, other) == "Other"
        assert _value(translation, companion) == "Specify other."
    assert [(f.name, f.type, f.xpath, f.row) for f in result.fields] == [
        ("pick", f"{kind} fruit or_other", "/data/pick", 2),
        ("pick_other", "text", "/data/pick_other", 2),
    ]
    assert result.warnings == ()


@pytest.fixture
def timed_forms(workbook_factory):
    def convert(with_translation):
        survey = [
            ["type", "name", "label", "label:French", "hint", "hint:French",
             "required", "required message", "required message:French",
             "minimum_seconds", "media:audio", "calculation"],
            ["integer", "age", "Age", "Âge", "Years", "Années",
             "yes", "Enter age", "Indiquez votre âge", 2.5, "age.mp3", None],
            ["calculate_here", "stamp", None, None, None, None,
             None, None, None, None, None, "once(duration())"],
        ]
        if with_translation:
            survey[0].insert(3, "media::audio:French")
            survey[1].insert(3, "Âge & années.MP3")
            survey[2].insert(3, None)
        return convert_xlsform(workbook_factory(survey))

    return convert(False), convert(True)


def test_adding_translated_media_preserves_catalog_and_existing_warning(timed_forms):
    original, translated = timed_forms
    assert translated.fields == original.fields
    assert len(original.warnings) == 1
    assert translated.warnings == original.warnings


def test_translated_media_coexists_with_text_messages_and_custom_binds(timed_forms):
    _, result = timed_forms
    root, translations = _translations(result, "default", "French")
    label = _question_id(root, "age")
    hint = _question_id(root, "age", "hint")
    bind = bind_for(result, "age")
    message = _itext_id(bind.attrib["{http://openrosa.org/javarosa}requiredMsg"])
    for language, title, units, prompt, filename in [
        ("default", "Age", "Years", "Enter age", "age.mp3"),
        ("French", "Âge", "Années", "Indiquez votre âge", "Âge & années.MP3"),
    ]:
        translation = translations[language]
        assert _value(translation, label) == title
        assert _value(translation, hint) == units
        assert _value(translation, message) == prompt
        assert _file(translation, label, "audio") == filename
    assert bind.get("{urn:ctosim:xforms}minimum-seconds") == "2.5"
    stamp = bind_for(result, "stamp")
    assert stamp.get("{urn:ctosim:xforms}calculate-here") == "once(duration())"
