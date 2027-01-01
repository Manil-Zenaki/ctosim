"""Builds the trial forms for the unverified features of docs/FIDELITY.md.

`ctosim_essai_fidelite.xlsx` is the main one. `ctosim_essai_douteux.xlsx` has the
settings that SurveyCTO's documentation does not mention, so that a refusal by the
server does not stop the main trial. `ctosim_essai_gps.xlsx` measures the same plot
on foot (corners in a repeat, geotrace) and on the map (corners, geoshape). `ctosim_essai_reprise.xlsx` is a short one for the
points that the first trial left open (README_REPRISE.md). `ctosim_essai_roster.xlsx` tries the protection
that the report suggests for a roster whose size goes down, and `ctosim_essai_roster2.xlsx` the same condition on the repeat itself
(README_ROSTER2.md). `ctosim_essai_suivi.xlsx` tries one instance for each choice of a list, against one for each
ticked choice (README_SUIVI.md). `ctosim_essai_once.xlsx` tries `once()` to keep the value of a filter that
changes by itself (README_ONCE.md). `ctosim_essai_obligatoire.xlsx` has required questions that a later answer
reveals (README_OBLIGATOIRE.md). Fill them in as README.md says. All values are
fictitious.

Run:  .venv/Scripts/python samples/essai_fidelite/build_essai_fidelite.py
"""

from pathlib import Path

from openpyxl import Workbook

HERE = Path(__file__).parent
HEADER = ["type", "name", "label", "appearance", "constraint", "constraint message", "relevance",
          "required", "read only", "calculation", "repeat_count", "choice_filter"]
SEARCH = "search('produits_fidelite', 'matches', 'region', ${region})"


def calc(name, expression):
    return dict(type="calculate", name=name, calculation=expression)


def audio(name, appearance, **more):
    return dict(type="audio audit", name=name, appearance=appearance, **more)


def begin(name, **more):
    return dict(type="begin repeat", name=name, label=name, **more)


def end(name):
    return dict(type="end repeat", name=name)


FIDELITE = [
    dict(type="start", name="starttime"),
    dict(type="end", name="endtime"),
    dict(type="deviceid", name="deviceid"),
    # No appearance: one line per question, the format of the forms without eventlog.
    dict(type="text audit", name="text_aud"),
    # Audio audits by time exclude each other; those on questions do not (documentation).
    audio("aud_temps", "p=100;s=5;d=15"),
    audio("aud_temps_2", "p=100;s=30-60;d=5"),
    audio("aud_a1", "p=100;s=a1;d=a1"),
    audio("aud_a2_a3", "p=100;s=a2;d=a3"),
    audio("aud_sans_p", "s=a3;d=a3"),
    audio("aud_p0", "p=0;s=a1;d=a1"),
    audio("aud_jamais", "p=100;s=a_jamais;d=a3"),
    audio("aud_cache", "p=100;s=a1;d=a1", relevance="1 = 2"),
    calc("appareil", "device-info()"),
    calc("jour", "format-date(today(), '%Y-%m-%d')"),
    calc("duree", "duration()"),
    dict(type="select_one passage", name="passage", label="1. Numéro du passage (voir le mode d'emploi)",
         required="yes"),
    dict(type="integer", name="a1", label="2. Comptez à voix haute jusqu'à 5, puis tapez 1."),
    dict(type="integer", name="a_jamais", label="Cette question ne doit jamais s'afficher.", relevance="1 = 2"),
    dict(type="integer", name="a2", label="3. Comptez à voix haute jusqu'à 5, puis tapez 2."),
    dict(type="integer", name="a3", label="4. Comptez à voix haute jusqu'à 5, puis tapez 3."),
    # Visible questions with a calculation, read only or not.
    dict(type="integer", name="base", label="5. Nombre de base. Tapez 10.", required="yes"),
    dict(type="integer", name="v_int_lecture", label="6. Lecture seule : base x 2. Avancez.",
         calculation="${base} * 2", **{"read only": "yes"}),
    dict(type="text", name="v_txt_lecture", label="7. Lecture seule : texte. Avancez.",
         calculation="concat('base ', ${base})", **{"read only": "yes"}),
    dict(type="text", name="v_txt_libre", label="8. Texte modifiable (voir le mode d'emploi).",
         calculation="concat('base ', ${base})"),
    dict(type="select_one abc", name="v_un_lecture", label="9. Lecture seule : un choix. Avancez.",
         calculation="'2'", **{"read only": "yes"}),
    dict(type="select_multiple abc", name="v_multi_lecture", label="10. Lecture seule : plusieurs choix. Avancez.",
         calculation="'1 3'", **{"read only": "yes"}),
    dict(type="select_multiple abc", name="v_multi_libre", label="11. Plusieurs choix (voir le mode d'emploi).",
         calculation="'1 3'"),
    # Several choices, from a file and from a filter.
    dict(type="select_one region", name="region", label="12. Région. Choisissez Sud.", required="yes"),
    dict(type="select_multiple produit", name="multi_search", label="13. Cochez Riz du Sud et Sel du Sud.",
         appearance=SEARCH),
    dict(type="select_multiple ville", name="multi_filtre", label="14. Cochez Sud-A et Sud-B.",
         choice_filter="region = ${region}"),
    dict(type="datetime", name="dt_mois", label="15. Mois et heure. Mettez mars 2025, 14 h 30.",
         appearance="month-year"),
    dict(type="datetime", name="dt_sans_cal", label="16. Date et heure. Mettez le 5 mars 2025, 14 h 30.",
         appearance="no-calendar"),
    # A roster whose size changes.
    dict(type="integer", name="n_pers", label="17. Nombre de personnes. Tapez 3.", required="yes",
         constraint=". >= 0 and . <= 4"),
    begin("personne", repeat_count="${n_pers}"),
    calc("p_index", "index()"),
    calc("p_position", "position(..)"),
    dict(type="integer", name="p_age", label="18. Âge de la personne ${p_index}. "
         "Tapez 11 pour la première, 22 pour la deuxième, 33 pour la troisième."),
    end("personne"),
    calc("ages", "join(' ', ${p_age})"),
    calc("ages_somme", "sum(${p_age})"),
    # A roster that the enumerator extends and shortens.
    begin("achat"),
    calc("ac_index", "index()"),
    calc("ac_position", "position(..)"),
    dict(type="integer", name="ac_prix", label="19. Prix de l'achat. "
         "Tapez 100 pour le premier, 200 pour le deuxième, 300 pour le troisième."),
    end("achat"),
    calc("prix", "join(' ', ${ac_prix})"),
    # An answer hidden, then shown again.
    dict(type="select_one ouinon", name="voir", label="20. Montrer la question suivante ? Choisissez Oui.",
         required="yes"),
    dict(type="text", name="cachee", label="21. Tapez abc.", relevance="${voir} = 1"),
    # A constraint that an earlier answer breaks afterwards.
    dict(type="integer", name="plafond", label="22. Plafond. Tapez 100.", required="yes"),
    dict(type="integer", name="montant", label="23. Montant (au plus le plafond). Tapez 80.", required="yes",
         constraint=". <= ${plafond}", **{"constraint message": "CONTRAINTE : le montant dépasse le plafond."}),
    # The order of the calculations: the blank filter cell of the first trial.
    begin("membre", repeat_count="2"),
    calc("m_pos", "index()"),
    dict(type="select_one lien", name="lien", required="yes",
         label="24. Membre ${m_pos} : lien. Membre 1 : Chef. Membre 2 : Adulte non apparenté.",
         choice_filter="${lien} = filter or not(selected(${liens}, filter))"),
    calc("lien_lab", "jr:choice-name(selected-at(${lien}, 0), '${lien}')"),
    end("membre"),
    calc("liens", "join(' ', ${lien})"),
    # Four levels of repeats, computed without any screen.
    begin("niv1", repeat_count="2"), calc("n1", "position(..)"),
    begin("niv2", repeat_count="2"), calc("n2", "position(..)"),
    begin("niv3", repeat_count="2"), calc("n3", "position(..)"),
    calc("code3", "concat(${n1}, '-', ${n2}, '-', ${n3})"),
    begin("niv4", repeat_count="2"), calc("n4", "position(..)"),
    calc("code4", "concat(${n1}, '-', ${n2}, '-', ${n3}, '-', ${n4})"),
    end("niv4"), end("niv3"), end("niv2"), end("niv1"),
    dict(type="note", name="n_fin",
         label="25. DERNIER ÉCRAN<br>Base : [${base}] x2 : [${v_int_lecture}] Texte lu : [${v_txt_lecture}] "
               "Texte modifiable : [${v_txt_libre}]<br>Choix lu : [${v_un_lecture}] Choix lus : [${v_multi_lecture}] "
               "Choix modifiables : [${v_multi_libre}]<br>Région : [${region}] Produits : [${multi_search}] "
               "Villes : [${multi_filtre}]<br>Personnes : [${n_pers}] Âges : [${ages}] Somme : [${ages_somme}]<br>"
               "Prix : [${prix}]<br>Cachée : [${cachee}] Plafond : [${plafond}] Montant : [${montant}] "
               "Liens : [${liens}]"),
]

FIDELITE_CHOICES = [
    ("passage", "1", "Passage 1", None, None), ("passage", "2", "Passage 2", None, None),
    ("passage", "3", "Passage 3", None, None), ("passage", "4", "Passage 4", None, None),
    ("abc", "1", "A", None, None), ("abc", "2", "B", None, None), ("abc", "3", "C", None, None),
    ("ouinon", "1", "Oui", None, None), ("ouinon", "0", "Non", None, None),
    ("region", "1", "Nord", None, None), ("region", "2", "Sud", None, None),
    ("produit", "code", "nom", None, None),
    ("ville", "11", "Nord-A", "1", None), ("ville", "12", "Nord-B", "1", None),
    ("ville", "21", "Sud-A", "2", None), ("ville", "22", "Sud-B", "2", None),
    ("lien", "0", "Chef", None, "0"), ("lien", "8", "Enfant", None, "99"),
    ("lien", "14", "Adulte non apparenté", None, None),
]

DOUTEUX = [
    dict(type="start", name="starttime"),
    dict(type="end", name="endtime"),
    dict(type="deviceid", name="deviceid"),
    dict(type="text audit", name="text_aud", appearance="p=100;eventlog;choices"),
    dict(type="sensor_stream conversation", name="capteur", appearance="period=#"),
    calc("appel_journal", "phone-call-log()"),
    calc("appel_duree", "phone-call-duration()"),
    calc("point", "'13.5 2.1 0 0'"),
    calc("aire_point", "area(${point})"),
    dict(type="date", name="date_fond", label="1. Date (background). Si elle s'affiche, mettez le 5 mars 2025.",
         appearance="background"),
    dict(type="time", name="heure_fond", label="2. Heure (background). Si elle s'affiche, mettez 14 h 30.",
         appearance="background"),
    dict(type="acknowledge", name="accord", label="3. Accusé de réception. Cochez ou validez ce qui est proposé."),
    dict(type="select_one soutien or_other", name="soutien", label="4. Choisissez Autre, puis tapez xyz."),
    dict(type="select_multiple soutien or_other", name="soutiens",
         label="5. Cochez Famille et Autre, puis tapez xyz."),
    dict(type="integer", name="entier_long", label="6. Essayez de taper 1234567890 (dix chiffres), puis avancez."),
    begin("ligne", repeat_count="3"),
    dict(type="integer", name="valeur", label="7. Tapez 10, puis 20, puis 30."),
    end("ligne"),
    calc("deuxieme", "${valeur}[2]"),
    dict(type="note", name="n_fin", label="8. DERNIER ÉCRAN<br>Date : [${date_fond}] Heure : [${heure_fond}] "
         "Accusé : [${accord}]<br>Soutien : [${soutien}] Soutiens : [${soutiens}]<br>"
         "Entier : [${entier_long}] Deuxième valeur : [${deuxieme}] Aire : [${aire_point}]"),
]

DOUTEUX_CHOICES = [
    ("soutien", "1", "Famille", None, None), ("soutien", "2", "Voisins", None, None),
]

def corners(name, label, **more):
    """A plot measured corner by corner, with its area and, as SurveyCTO has no function for it, its perimeter."""
    gps, index, count, side, last = (f"${{{name}{x}}}" for x in ("_gps", "_index", "_nb", "_cote", "_cote_fin"))
    return [
        begin(name),
        calc(f"{name}_index", "index()"),
        dict(type="geopoint", name=f"{name}_gps", label=label, required="yes", **more),
        dict(type="calculate", name=f"{name}_cote", relevance=f"{index} > 1",
             calculation=f"distance-between({gps}, indexed-repeat({gps}, ${{{name}}}, {index} - 1))"),
        end(name),
        calc(f"{name}_nb", f"count(${{{name}}})"),
        calc(f"{name}_aire", f"area({gps})"),
        dict(type="calculate", name=f"{name}_cote_fin", relevance=f"{count} > 2",
             calculation=f"distance-between(indexed-repeat({gps}, ${{{name}}}, {count}), "
                         f"indexed-repeat({gps}, ${{{name}}}, 1))"),
        calc(f"{name}_perimetre", f"sum({side}) + coalesce({last}, 0)"),
    ]


GPS = [
    dict(type="start", name="starttime"),
    dict(type="end", name="endtime"),
    dict(type="deviceid", name="deviceid"),
    # A single audio audit: is the name of the field in the name of the file?
    audio("aud_seul", "p=100;s=5;d=5"),
    dict(type="select_one passage", name="passage", label="1. Numéro du passage (voir le mode d'emploi)",
         required="yes"),
    # The same plot in four ways: corners on foot, trace on foot, corners and shape on the map.
    *corners("pas", "2. EN MARCHANT. Coin ${pas_index} : allez-y, attendez une bonne précision, enregistrez."),
    dict(type="geotrace", name="trace_polygone",
         label="3. EN MARCHANT. Faites le tour du même terrain et enregistrez comme un polygone."),
    calc("aire_polygone", "area(${trace_polygone})"),
    *corners("coin", "4. SUR LA CARTE. Coin ${coin_index} : placez l'épingle.", appearance="placement-map"),
    dict(type="calculate", name="coin1", relevance="${coin_nb} > 0",
         calculation="indexed-repeat(${coin_gps}, ${coin}, 1)"),
    dict(type="calculate", name="coin1_court", relevance="${coin_nb} > 0", calculation="short-geopoint(${coin1})"),
    dict(type="calculate", name="coin1_brouille", relevance="${coin_nb} > 0",
         calculation="once(geo-scatter(${coin1}, 20))"),
    dict(type="geoshape", name="forme", label="5. SUR LA CARTE. Dessinez le même terrain (GeoShape)."),
    calc("aire_forme", "area(${forme})"),
    dict(type="geotrace", name="trace_ligne", label="6. EN MARCHANT. Quatre points, enregistrés comme une ligne."),
    calc("aire_ligne", "area(${trace_ligne})"),
    dict(type="note", name="n_fin", label="7. DERNIER ÉCRAN<br>"
         "2. Coins en marchant : [${pas_nb}] aire [${pas_aire}] m2, périmètre [${pas_perimetre}] m<br>"
         "3. Tour en marchant : aire [${aire_polygone}] m2<br>"
         "4. Coins sur la carte : [${coin_nb}] aire [${coin_aire}] m2, périmètre [${coin_perimetre}] m<br>"
         "5. Forme sur la carte : aire [${aire_forme}] m2<br>6. Ligne : aire [${aire_ligne}] m2"),
]


def roster(name, number, question, age):
    """A roster of three people whose size changes on the last screen."""
    return [
        dict(type="integer", name=f"n_{name}", label=f"{number}. Roster {name.upper()} : nombre de personnes. Tapez 3.",
             required="yes", constraint=". >= 0 and . <= 4"),
        begin(f"roster_{name}", repeat_count=f"${{n_{name}}}"),
        calc(f"{name}_index", "index()"),
        dict(type="integer", name=f"{name}_age", label=f"{question}. Roster {name.upper()}, personne "
             f"${{{name}_index}} : âge. Tapez {age}1, puis {age}2, puis {age}3."),
        end(f"roster_{name}"),
        calc(f"{name}_ages", f"join(' ', ${{{name}_age}})"),
    ]


REPRISE = [
    dict(type="start", name="starttime"),
    dict(type="end", name="endtime"),
    dict(type="deviceid", name="deviceid"),
    # The log of the visits tells what was done, and in what order.
    dict(type="text audit", name="text_aud", appearance="p=100;eventlog;choices"),
    dict(type="select_one passage", name="passage", label="1. Numéro du passage (voir le mode d'emploi)",
         required="yes"),
    dict(type="integer", name="base", label="2. Nombre de base. Tapez 10.", required="yes"),
    dict(type="text", name="t_accepte", label="3. N'Y TOUCHEZ PAS : avancez.", calculation="concat('base ', ${base})"),
    dict(type="text", name="t_modifie", label="4. Effacez ce texte et tapez MODIF.",
         calculation="concat('base ', ${base})"),
    dict(type="select_multiple abc", name="m_modifie", label="5. Décochez A et cochez B. Il doit rester B et C.",
         calculation="if(${base} = 10, '1 3', '1')"),
    *roster("a", 6, 7, 1),
    *roster("b", 8, 9, 2),
    dict(type="integer", name="plafond", label="10. Plafond. Tapez 100.", required="yes"),
    dict(type="integer", name="montant", label="11. Montant (au plus le plafond). Tapez 80.", required="yes",
         constraint=". <= ${plafond}", **{"constraint message": "CONTRAINTE : le montant dépasse le plafond."}),
    dict(type="note", name="n_fin", label="12. DERNIER ÉCRAN<br>Base : [${base}] Accepté : [${t_accepte}] "
         "Modifié : [${t_modifie}] Choix : [${m_modifie}]<br>Roster A : [${n_a}] âges [${a_ages}]<br>"
         "Roster B : [${n_b}] âges [${b_ages}]<br>Plafond : [${plafond}] Montant : [${montant}]"),
]


def members(name, first, title, age, protected, on_repeat=False):
    """A roster and what the functions make of it; protected: its question is hidden beyond the count,
    on_repeat: the whole person is."""
    index, value = f"${{{name}_index}}", f"${{{name}_age}}"
    question = dict(type="integer", name=f"{name}_age", required="yes",
                    label=f"{first + 1}. {title}, personne {index} : âge. Tapez {age}1, puis {age}2, puis {age}3.")
    group = [dict(type="begin group", name=f"{name}_groupe", label=title, relevance=f"index() <= ${{n_{name}}}"),
             question, dict(type="end group", name=f"{name}_groupe")]
    return [
        dict(type="integer", name=f"n_{name}", label=f"{first}. {title} : nombre de personnes. Tapez 3.",
             required="yes", constraint=". >= 0 and . <= 4"),
        begin(f"roster_{name}", repeat_count=f"${{n_{name}}}",
              **(dict(relevance=f"index() <= ${{n_{name}}}") if on_repeat else {})),
        calc(f"{name}_index", "index()"),
        *(group if protected else [question]),
        end(f"roster_{name}"),
        calc(f"{name}_ages", f"join(' ', {value})"),
        calc(f"{name}_somme", f"sum({value})"),
        calc(f"{name}_max", f"max({value})"),
        calc(f"{name}_reponses", f"count({value})"),
        calc(f"{name}_personnes", f"count(${{roster_{name}}})"),
        calc(f"{name}_adultes", f"count-if({value}, {value} > 10)"),
    ]


def shown(title, name):
    return (f"{title} : [${{n_{name}}}] âges [${{{name}_ages}}] somme [${{{name}_somme}}] max [${{{name}_max}}] "
            f"réponses [${{{name}_reponses}}] personnes [${{{name}_personnes}}] plus de 10 ans [${{{name}_adultes}}]")


ROSTER = [
    dict(type="start", name="starttime"),
    dict(type="end", name="endtime"),
    dict(type="deviceid", name="deviceid"),
    # The log tells whether the question of the third person was displayed again.
    dict(type="text audit", name="text_aud", appearance="p=100;eventlog"),
    dict(type="select_one passage", name="passage", label="1. Numéro du passage (voir le mode d'emploi)",
         required="yes"),
    *members("t", 2, "Roster TÉMOIN (sans protection)", 1, False),
    *members("a", 4, "Roster A (protégé)", 2, True),
    *members("b", 6, "Roster B (protégé)", 3, True),
    dict(type="note", name="n_fin", label="8. DERNIER ÉCRAN<br>" + "<br>".join(
        [shown("Témoin", "t"), shown("A", "a"), shown("B", "b")])),
]


ROSTER2 = [
    *ROSTER[:5],
    *members("r", 2, "Roster", 1, False, on_repeat=True),
    dict(type="note", name="n_fin", label="4. DERNIER ÉCRAN<br>" + shown("Roster", "r")),
]


def kilos(name, number, title, base, repeat, code):
    """A repeat on the ticked products and what the functions make of it; code: the product of the instance."""
    value = f"${{{name}_kg}}"
    return [
        begin(f"suivi_{name}", **repeat),
        calc(f"{name}_index", "index()"),
        calc(f"{name}_code", code),
        calc(f"{name}_nom", f"choice-label(${{produits}}, ${{{name}_code}})"),
        dict(type="integer", name=f"{name}_kg", required="yes",
             label=f"{number}. {title}. Kilos de ${{{name}_nom}} : tapez {base}1 pour Tomates, {base}2 pour Riz, "
                   f"{base}3 pour Mangues."),
        end(f"suivi_{name}"),
        calc(f"{name}_noms", f"join(' ', ${{{name}_nom}})"),
        calc(f"{name}_kilos", f"join(' ', {value})"),
        calc(f"{name}_somme", f"sum({value})"),
        calc(f"{name}_instances", f"count(${{suivi_{name}}})"),
        calc(f"{name}_riz", f"sum-if({value}, ${{{name}_code}} = 2)"),
    ]


def followed(title, name):
    return (f"{title} : [${{{name}_noms}}] kilos [${{{name}_kilos}}] somme [${{{name}_somme}}] "
            f"instances [${{{name}_instances}}] riz [${{{name}_riz}}]")


MINUTE = "filter = substr(format-date-time(now(), '%M'), 1, 2)"  # the last digit of the minute

SUIVI = [
    *ROSTER[:3],
    dict(type="text audit", name="text_aud", appearance="p=100;eventlog;choices"),
    ROSTER[4],
    dict(type="select_multiple produit", name="produits", label="2. Produits vendus. Cochez les trois.", required="yes"),
    *kilos("t", 3, "TÉMOIN", 1, dict(repeat_count="count-selected(${produits})"),
           "selected-at(${produits}, index() - 1)"),
    *kilos("p", 4, "PROTÉGÉ", 2, dict(repeat_count="3", relevance="selected(${produits}, index())"), "index()"),
    dict(type="note", name="n_fin", label="5. RÉSUMÉ<br>" + followed("Témoin", "t") + "<br>"
         + followed("Protégé", "p")),
    # When is the list of a choice filter made again? None is required: a list may lose the answer.
    dict(type="integer", name="declencheur", label="6. Tapez 1."),
    dict(type="select_one minute", name="l_heure", label="7. HEURE. Notez le choix affiché, puis cochez-le.",
         choice_filter=MINUTE),
    dict(type="select_one minute", name="l_heure_ref",
         label="8. HEURE et question 6. Notez le choix affiché, puis cochez-le.",
         choice_filter=f"{MINUTE} and ${{declencheur}} != ''"),
    dict(type="select_one numero", name="l_hasard", label="9. HASARD. Faites une capture, puis cochez le premier choix.",
         choice_filter="random() < 0.5"),
    dict(type="note", name="n_listes", label="10. DERNIER ÉCRAN<br>heure [${l_heure}] heure et question 6 "
         "[${l_heure_ref}] hasard [${l_hasard}]"),
]
SUIVI_CHOICES = [
    ["produit", 1, "Tomates"], ["produit", 2, "Riz"], ["produit", 3, "Mangues"],
    *[["minute", 10 + k, f"Minute qui finit par {k}", None, k] for k in range(10)],
    *[["numero", k, f"Numéro {k}"] for k in range(1, 13)],
]


def inside(rows, relevance):
    """The same repeat with the relevance on a group around its question, not on the repeat."""
    k = next(i for i, row in enumerate(rows) if row["type"] == "integer")
    return [*rows[:k], dict(type="begin group", name="g_groupe", label="g_groupe", relevance=relevance), rows[k],
            dict(type="end group", name="g_groupe"), *rows[k + 1:]]


# The products ticked at first do not start the list: are the instances after a hidden one made?
SUIVI2 = [
    *SUIVI[:5],
    dict(type="select_multiple produit", name="produits", label="2. Produits vendus (voir le mode d'emploi).",
         required="yes"),
    *kilos("p", 3, "CONDITION SUR LE ROSTER", 2, dict(repeat_count="3", relevance="selected(${produits}, index())"),
           "index()"),
    *inside(kilos("g", 4, "CONDITION SUR LE GROUPE", 3, dict(repeat_count="3"), "index()"),
            "selected(${produits}, ${g_code})"),
    dict(type="note", name="n_fin", label="5. RÉSUMÉ<br>" + followed("Roster", "p") + "<br>" + followed("Groupe", "g")),
    dict(type="select_one minute", name="l_heure", label="6. HEURE. Faites une capture, puis cochez le choix affiché.",
         choice_filter=MINUTE),
    dict(type="select_one numero", name="l_hasard", label="7. HASARD. Faites une capture, puis cochez le premier choix.",
         choice_filter="random() < 0.5"),
    dict(type="note", name="n_listes", label="8. DERNIER ÉCRAN<br>heure [${l_heure}] hasard [${l_hasard}]"),
]

LAST_DIGIT = "substr(format-date-time(now(), '%M'), 1, 2)"

# Does once() keep the list of a filter? 2 and 5 have no protection. None is required: a list may lose the answer.
ONCE = [
    *SUIVI[:5],
    calc("heure_figee", f"once({LAST_DIGIT})"),
    calc("hasard_fige", "once(int(random() * 4) + 1)"),
    dict(type="select_one minute", name="h_temoin", label="2. HEURE, TÉMOIN. Cochez le choix affiché.",
         choice_filter=MINUTE),
    dict(type="select_one minute", name="h_once", label="3. HEURE, PROTÉGÉE (calculate). Cochez le choix affiché.",
         choice_filter="filter = ${heure_figee}"),
    dict(type="calculate_here", name="heure_ici", calculation=f"once({LAST_DIGIT})"),
    dict(type="select_one minute", name="h_ici", label="4. HEURE, PROTÉGÉE (calculate_here). Cochez le choix affiché.",
         choice_filter="filter = ${heure_ici}"),
    dict(type="select_one numero", name="a_temoin", label="5. HASARD, TÉMOIN. Cochez le premier choix.",
         choice_filter="random() < 0.5"),
    dict(type="select_one groupe", name="a_once", label="6. HASARD, PROTÉGÉ. Cochez le premier choix.",
         choice_filter="filter = ${hasard_fige}"),
    dict(type="integer", name="declencheur", label="7. Tapez 1."),
    dict(type="note", name="n_fin", label="8. DERNIER ÉCRAN<br>Heure : témoin [${h_temoin}] calculate [${h_once}] "
         "calculate_here [${h_ici}]<br>Hasard : témoin [${a_temoin}] protégé [${a_once}]<br>Valeurs figées : "
         "[${heure_figee}] [${heure_ici}] [${hasard_fige}]"),
]
# Three numbers for each of the four values of hasard_fige.
ONCE_CHOICES = [*SUIVI_CHOICES[3:], *[["groupe", k, f"Numéro {k}", None, (k - 1) % 4 + 1] for k in range(1, 13)]]


# Required questions that only the answer to question 3 reveals, one case per submission: going forward from
# one of them would otherwise show the next ones. The optional one comes first, to see whether it is skipped.
OBLIGATOIRE = [
    *SUIVI[:4],
    calc("combien", "if(${cas} = '3', 2, 0)"),
    dict(type="select_one appareil", name="appareil", label="1. Sur quoi remplissez-vous ce formulaire ?", required="yes"),
    dict(type="integer", name="c_facultative", label="CACHÉE, FACULTATIVE. Laissez vide.", relevance="${cas} = '1'"),
    dict(type="integer", name="c_simple", label="CACHÉE, OBLIGATOIRE (cas 1). Tapez 11.", relevance="${cas} = '1'",
         required="yes"),
    dict(type="begin group", name="c_groupe", label="Groupe caché", relevance="${cas} = '2'"),
    dict(type="select_one ouinon", name="c_choix", label="CACHÉE, OBLIGATOIRE (cas 2). Cochez Oui.", required="yes"),
    dict(type="end group", name="c_groupe"),
    begin("c_roster", repeat_count="${combien}"),
    dict(type="integer", name="c_ligne", label="CACHÉE, OBLIGATOIRE (cas 3). Tapez 30 plus le numéro de la ligne.",
         required="yes"),
    end("c_roster"),
    dict(type="integer", name="milieu", label="2. Tapez 5."),
    dict(type="select_one cas", name="cas", label="3. Quel cas essayez-vous ? (voir le mode d'emploi)", required="yes"),
    dict(type="note", name="n_fin", label="4. DERNIER ÉCRAN<br>cas [${cas}] facultative [${c_facultative}] "
         "simple [${c_simple}] groupe [${c_choix}] roster [${n_lignes}] total [${t_lignes}]"),
]
OBLIGATOIRE.insert(-1, calc("n_lignes", "count(${c_roster})"))
OBLIGATOIRE.insert(-1, calc("t_lignes", "sum(${c_ligne})"))
OBLIGATOIRE_CHOICES = [["appareil", "1", "Téléphone"], ["appareil", "2", "Web"],
                       *[["cas", str(k), f"Cas {k}"] for k in (1, 2, 3)],
                       ["ouinon", "1", "Oui"], ["ouinon", "0", "Non"]]


def write(name, title, version, survey_rows, choice_rows):
    wb = Workbook()
    survey = wb.active
    survey.title = "survey"
    survey.append(HEADER)
    for row in survey_rows:
        assert set(row) <= set(HEADER), row
        survey.append([row.get(column) for column in HEADER])
    choices = wb.create_sheet("choices")
    choices.append(["list_name", "value", "label", "region", "filter"])
    for row in choice_rows:
        choices.append(row)
    settings = wb.create_sheet("settings")
    settings.append(["form_title", "form_id", "version", "default_language"])
    settings.append([title, name, version, "french"])
    wb.save(HERE / f"{name}.xlsx")


def main() -> None:
    write("ctosim_essai_fidelite", "ctosim essai fidelite", "2612300001", FIDELITE, FIDELITE_CHOICES)
    write("ctosim_essai_douteux", "ctosim essai douteux", "2612300001", DOUTEUX, DOUTEUX_CHOICES)
    write("ctosim_essai_gps", "ctosim essai gps", "2612300003", GPS, FIDELITE_CHOICES[:3])
    write("ctosim_essai_reprise", "ctosim essai reprise", "2612300001", REPRISE,
          FIDELITE_CHOICES[:3] + FIDELITE_CHOICES[4:7])
    write("ctosim_essai_roster", "ctosim essai roster", "2612310001", ROSTER, FIDELITE_CHOICES[:3])
    write("ctosim_essai_roster2", "ctosim essai roster2", "2612310001", ROSTER2, FIDELITE_CHOICES[:2])
    write("ctosim_essai_suivi", "ctosim essai suivi", "2612310002", SUIVI, FIDELITE_CHOICES[:2] + SUIVI_CHOICES)
    write("ctosim_essai_suivi2", "ctosim essai suivi2", "2612310001", SUIVI2, FIDELITE_CHOICES[:2] + SUIVI_CHOICES)
    write("ctosim_essai_once", "ctosim essai once", "2612310001", ONCE, FIDELITE_CHOICES[:2] + ONCE_CHOICES)
    write("ctosim_essai_obligatoire", "ctosim essai obligatoire", "2701020001", OBLIGATOIRE, OBLIGATOIRE_CHOICES)


if __name__ == "__main__":
    main()
