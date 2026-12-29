"""Builds the small form that shows what SurveyCTO does where ctosim had to assume.

It covers the `today` field, answers that a choice filter no longer offers, `search()` lists
and pre-filled answers. Fill it in as README.md says. All values are fictitious.

Run:  .venv/Scripts/python samples/essai_terrain/build_essai_form.py
"""

import csv
from pathlib import Path

from openpyxl import Workbook

HERE = Path(__file__).parent
HEADER = ["type", "name", "label", "appearance", "relevance", "required", "calculation",
          "repeat_count", "choice_filter"]

SURVEY = [
    dict(type="start", name="starttime"),
    dict(type="end", name="endtime"),
    dict(type="text audit", name="text_aud", appearance="p=100;eventlog;choices"),
    # The `today` field, with and without a calculation in its row.
    dict(type="today", name="today", calculation="format-date-time(today(), '%Y-%b-%e')"),
    dict(type="today", name="jour_simple"),
    dict(type="today", name="jour_iso", calculation="format-date-time(today(), '%Y-%m-%d')"),
    dict(type="calculate", name="jour_texte", calculation="format-date-time(today(), '%Y-%b-%e')"),
    dict(type="calculate", name="jour_brut", calculation="today()"),
    dict(type="select_one passage", name="passage", label="1. Numéro du passage (voir le mode d'emploi)",
         required="yes"),
    dict(type="note", name="n_jour",
         label="2. Les dates. today : [${today}]<br>simple : [${jour_simple}]<br>iso : [${jour_iso}]<br>"
               "texte : [${jour_texte}]<br>brut : [${jour_brut}]<br>Avancez."),
    # Lists that depend on an earlier answer.
    dict(type="select_one region", name="region", label="3. Région. Choisissez Sud.", required="yes"),
    dict(type="select_one ville", name="ville", label="4. Ville (liste filtrée). Choisissez Sud-A.",
         choice_filter="region = ${region}"),
    dict(type="select_one produit", name="produit", label="5. Produit (liste search). Choisissez Produit du Sud.",
         appearance="search('produits_essai', 'matches', 'region', ${region})"),
    dict(type="calculate", name="ville_connue", calculation="'11'"),
    dict(type="select_one ville", name="ville_pre",
         label="6. Ville pré-remplie avec Nord-A. Ne touchez à rien, avancez.",
         calculation="${ville_connue}", choice_filter="region = ${region}"),
    # A choice with a blank filter cell in a list that depends on all the answers of the repeat.
    dict(type="begin repeat", name="membre", label="Membre", repeat_count="3"),
    dict(type="calculate", name="m_pos", calculation="index()"),
    dict(type="select_one ouinon", name="m_nouveau",
         label="7. Membre ${m_pos} : nouveau ? Membres 1 et 2 : Oui. Membre 3 : Non.", required="yes"),
    dict(type="select_one lien", name="lien",
         label="8. Membre ${m_pos} : lien. Membre 1 : Chef. Membre 2 : Adulte non apparenté "
               "(s'il n'est pas proposé : Enfant).",
         relevance="${m_nouveau} = 1", required="yes",
         choice_filter="${lien} = filter or not(selected(${liens}, filter))"),
    dict(type="calculate", name="lien_lab", calculation="jr:choice-name(selected-at(${lien}, 0), '${lien}')"),
    dict(type="note", name="n_lien", label="9. Membre ${m_pos}, lien enregistré : [${lien_lab}]. Avancez."),
    dict(type="end repeat", name="membre"),
    dict(type="calculate", name="liens", calculation="join(' ', ${lien})"),
    dict(type="note", name="n_fin",
         label="10. Dernier écran. Ville : [${ville}] Produit : [${produit}] Pré-remplie : [${ville_pre}] "
               "Liens : [${liens}]<br>Suivez le mode d'emploi avant de finaliser."),
]

CHOICES = [
    ("passage", "1", "Passage 1", None, None), ("passage", "2", "Passage 2", None, None),
    ("passage", "3", "Passage 3", None, None),
    ("ouinon", "1", "Oui", None, None), ("ouinon", "0", "Non", None, None),
    ("region", "1", "Nord", None, None), ("region", "2", "Sud", None, None),
    ("ville", "11", "Nord-A", "1", None), ("ville", "12", "Nord-B", "1", None),
    ("ville", "21", "Sud-A", "2", None), ("ville", "22", "Sud-B", "2", None),
    ("produit", "code", "nom", None, None),
    ("lien", "0", "Chef", None, "0"), ("lien", "8", "Enfant", None, "99"),
    ("lien", "14", "Adulte non apparenté", None, None),
]

PRODUCTS = [("code", "nom", "region"), ("101", "Produit du Nord", "1"), ("201", "Produit du Sud", "2"),
            ("202", "Autre produit du Sud", "2")]


def main() -> None:
    wb = Workbook()
    survey = wb.active
    survey.title = "survey"
    survey.append(HEADER)
    for row in SURVEY:
        survey.append([row.get(column) for column in HEADER])
    choices = wb.create_sheet("choices")
    choices.append(["list_name", "value", "label", "region", "filter"])
    for row in CHOICES:
        choices.append(row)
    settings = wb.create_sheet("settings")
    settings.append(["form_title", "form_id", "version", "default_language"])
    settings.append(["ctosim essai terrain", "ctosim_essai_terrain", "2612290001", "french"])
    wb.save(HERE / "ctosim_essai_terrain.xlsx")
    with open(HERE / "produits_essai.csv", "w", encoding="utf-8", newline="") as file:
        csv.writer(file).writerows(PRODUCTS)


if __name__ == "__main__":
    main()
