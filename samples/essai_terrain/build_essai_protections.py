"""Builds the second trial form: the traps of the first one, with a protection on each.

It shows whether the protections work on a phone. Fill it in as README_PROTECTIONS.md says.
It uses the `produits_essai.csv` of the first form. All values are fictitious.

Run:  .venv/Scripts/python samples/essai_terrain/build_essai_protections.py
"""

from pathlib import Path

from openpyxl import Workbook

HERE = Path(__file__).parent
HEADER = ["type", "name", "label", "appearance", "constraint", "constraint message", "relevance",
          "required", "calculation", "repeat_count", "choice_filter"]
SEARCH = "search('produits_essai', 'matches', 'region', ${region})"

SURVEY = [
    dict(type="start", name="starttime"),
    dict(type="end", name="endtime"),
    dict(type="text audit", name="text_aud", appearance="p=100;eventlog;choices"),
    dict(type="select_one passage", name="passage", label="1. Numéro du passage (voir le mode d'emploi)",
         required="yes"),
    dict(type="select_one region", name="region", label="2. Région. Choisissez Sud.", required="yes"),
    # Choice filter: required.
    dict(type="select_one ville", name="ville", label="3. Ville (filtre + obligatoire). Choisissez Sud-A.",
         required="yes", choice_filter="region = ${region}"),
    # search(): a constraint that reads the region of the product again.
    dict(type="select_one produit", name="produit",
         label="4. Produit (search + contrainte). Choisissez Produit du Sud.", appearance=SEARCH,
         constraint="pulldata('produits_essai', 'region', 'code', .) = ${region}", required="yes",
         **{"constraint message": "CONTRAINTE : ce produit n'est pas dans la région choisie. "
                                  "Sélectionnez-le à nouveau."}),
    # search(): a blocking note, the other way to protect it.
    dict(type="select_one produit_b", name="produit_b",
         label="5. Produit bis (search + note bloquante). Choisissez Produit du Sud.", appearance=SEARCH,
         required="yes"),
    dict(type="calculate", name="produit_b_region",
         calculation="pulldata('produits_essai', 'region', 'code', ${produit_b})"),
    dict(type="note", name="n_bloquante",
         label="5 bis. NOTE BLOQUANTE : le produit bis n'est pas dans la région choisie. "
               "Revenez à la question 5 et sélectionnez-le à nouveau.",
         relevance="${produit_b} != '' and ${produit_b_region} != ${region}", required="yes"),
    # Pre-filled answer: required, with the expected value on the screen.
    dict(type="calculate", name="ville_connue", calculation="'11'"),
    dict(type="select_one ville", name="ville_pre",
         label="6. Ville pré-remplie (obligatoire). Selon nos fichiers : Nord-A. "
               "Essayez d'abord d'avancer sans répondre, puis choisissez Sud-A.",
         required="yes", calculation="${ville_connue}", choice_filter="region = ${region}"),
    # Every filter cell of the list is filled in.
    dict(type="begin repeat", name="membre", label="Membre", repeat_count="2"),
    dict(type="calculate", name="m_pos", calculation="index()"),
    dict(type="select_one lien", name="lien",
         label="7. Membre ${m_pos} : lien. Membre 1 : Chef. Membre 2 : Adulte non apparenté.", required="yes",
         choice_filter="${lien} = filter or not(selected(${liens}, filter))"),
    dict(type="calculate", name="lien_lab", calculation="jr:choice-name(selected-at(${lien}, 0), '${lien}')"),
    dict(type="end repeat", name="membre"),
    dict(type="calculate", name="liens", calculation="join(' ', ${lien})"),
    dict(type="note", name="n_fin",
         label="8. Dernier écran. Région : [${region}] Ville : [${ville}] Produit : [${produit}] "
               "Produit bis : [${produit_b}] Pré-remplie : [${ville_pre}] Liens : [${liens}]<br>"
               "Suivez le mode d'emploi avant de finaliser."),
]

CHOICES = [
    ("passage", "1", "Passage 1", None, None), ("passage", "2", "Passage 2", None, None),
    ("passage", "3", "Passage 3", None, None), ("passage", "4", "Passage 4", None, None),
    # Est has no town and no product: its lists are empty.
    ("region", "1", "Nord", None, None), ("region", "2", "Sud", None, None), ("region", "3", "Est", None, None),
    ("ville", "11", "Nord-A", "1", None), ("ville", "12", "Nord-B", "1", None),
    ("ville", "21", "Sud-A", "2", None), ("ville", "22", "Sud-B", "2", None),
    ("produit", "code", "nom", None, None), ("produit_b", "code", "nom", None, None),
    ("lien", "0", "Chef", None, "0"), ("lien", "8", "Enfant", None, "99"),
    ("lien", "14", "Adulte non apparenté", None, "99"),
]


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
    settings.append(["ctosim essai protections", "ctosim_essai_protections", "2612300001", "french"])
    wb.save(HERE / "ctosim_essai_protections.xlsx")


if __name__ == "__main__":
    main()
