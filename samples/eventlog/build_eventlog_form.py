"""Builds the small form that shows what a SurveyCTO text audit with `eventlog;choices` holds.

Fill it in as README.md says. All values are fictitious.

Run:  .venv/Scripts/python samples/eventlog/build_eventlog_form.py
"""

from pathlib import Path

from openpyxl import Workbook

HEADER = ["type", "name", "label", "appearance", "constraint", "constraint message", "relevance",
          "required", "calculation", "repeat_count", "choice_filter", "minimum_seconds"]

SURVEY = [
    dict(type="start", name="starttime"),
    dict(type="end", name="endtime"),
    dict(type="text audit", name="text_aud", appearance="p=100;eventlog;choices"),
    dict(type="calculate", name="duration", calculation="duration()"),
    dict(type="select_one passage", name="passage", label="1. Numéro du passage (voir le mode d'emploi)", required="yes"),
    dict(type="note", name="n_intro", label="2. Une note. Restez 5 secondes, puis avancez."),
    dict(type="integer", name="age", label="3. Âge. Passage 1 : tapez 200 (refusé), avancez, puis corrigez en 30.",
         constraint=". >= 0 and . <= 120", required="yes",
         **{"constraint message": "Entre 0 et 120"}),
    dict(type="text", name="prenom", label="4. Prénom. Passage 1 : essayez d'avancer sans répondre, puis tapez Awa.",
         required="yes"),
    dict(type="select_one ouinon", name="marche", label="5. Allez-vous au marché ? Répondez Oui.", required="yes"),
    dict(type="text", name="marche_nom", label="6. Nom du marché. Tapez Central.", relevance="${marche} = '1'"),
    dict(type="select_multiple produits", name="achats", label="7. Achats. Cochez Riz et Huile (ordre aléatoire).",
         appearance="randomized"),
    dict(type="begin group", name="ecran", label="8. Trois questions sur un écran", appearance="field-list"),
    dict(type="integer", name="riz_kg", label="Riz (kg). Tapez 5."),
    dict(type="integer", name="huile_l", label="Huile (litres). Tapez 2."),
    dict(type="select_one region", name="region", label="Région. Choisissez Nord."),
    dict(type="end group", name="ecran"),
    dict(type="select_one district", name="district", label="9. District (liste filtrée). Choisissez Nord-A.",
         choice_filter="region = ${region}"),
    dict(type="begin repeat", name="membre", label="Membre", repeat_count="2"),
    dict(type="text", name="m_nom", label="10. Nom du membre. Tapez Un, puis Deux."),
    dict(type="integer", name="m_age", label="11. Âge du membre. Tapez 10, puis 20."),
    dict(type="end repeat", name="membre"),
    dict(type="text", name="lent", label="12. Minimum 8 secondes. Passage 1 : tapez A et avancez tout de suite.",
         minimum_seconds=8),
    dict(type="integer", name="pause", label="13. Passage 1 : ouvrez une autre application 20 secondes, revenez, tapez 1."),
    dict(type="text", name="libre", label="14. Commentaire. Laissez vide et avancez."),
    dict(type="note", name="n_fin", label="15. Dernier écran. Suivez le mode d'emploi avant de finaliser."),
]

CHOICES = [
    ("passage", "1", "Passage 1", None), ("passage", "2", "Passage 2", None),
    ("ouinon", "1", "Oui", None), ("ouinon", "0", "Non, jamais", None),
    ("produits", "1", "Riz", None), ("produits", "2", "Huile", None), ("produits", "3", "Sucre, sel", None),
    ("region", "1", "Nord", None), ("region", "2", "Sud", None),
    ("district", "11", "Nord-A", "1"), ("district", "12", "Nord-B", "1"), ("district", "21", "Sud-A", "2"),
]


def main() -> None:
    wb = Workbook()
    survey = wb.active
    survey.title = "survey"
    survey.append(HEADER)
    for row in SURVEY:
        survey.append([row.get(column) for column in HEADER])
    choices = wb.create_sheet("choices")
    choices.append(["list_name", "value", "label", "region"])
    for row in CHOICES:
        choices.append(row)
    settings = wb.create_sheet("settings")
    settings.append(["form_title", "form_id", "version", "default_language"])
    settings.append(["ctosim eventlog test", "ctosim_eventlog", "2612290001", "french"])
    wb.save(Path(__file__).parent / "ctosim_eventlog.xlsx")


if __name__ == "__main__":
    main()
