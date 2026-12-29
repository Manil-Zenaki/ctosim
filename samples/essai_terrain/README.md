# Formulaire d'essai : ce que SurveyCTO fait vraiment

`ctosim_essai_terrain.xlsx` répond à quatre questions que la simulation ne peut
pas trancher seule :

1. La colonne `today` est-elle vide quand la ligne contient aussi un calcul ?
2. SurveyCTO efface-t-il une réponse quand la case `filter` de sa modalité est vide ?
3. Que devient une réponse à une liste `search()` quand la réponse dont elle
   dépend est changée ensuite ?
4. Que devient une réponse pré-remplie que la liste ne propose pas ?

Comptez dix à quinze minutes, sur un téléphone ou une tablette Android avec
SurveyCTO Collect. Tout est fictif : ne tapez aucune vraie information. Les
fichiers sont produits par `build_essai_form.py`.

## 1. Préparer

1. Sur votre serveur SurveyCTO, importez `ctosim_essai_terrain.xlsx` et joignez-y
   `produits_essai.csv`, puis déployez le formulaire.
2. Sur le téléphone, téléchargez « ctosim essai terrain ».

Si le serveur refuse le formulaire, copiez-moi son message.

## 2. Remplir trois fois

Chaque question dit quoi répondre. Si une modalité demandée n'est pas proposée,
notez-le : c'est un résultat, pas une erreur.

| Passage | À la dernière page (question 10) |
|---|---|
| **1** | Finalisez directement, sans jamais revenir en arrière. |
| **2** | Ouvrez la liste des questions (menu « Aller à »), touchez la question 3, choisissez **Nord**, puis retournez **directement** à la fin par le même menu. Finalisez. |
| **3** | Même chose, mais après avoir choisi **Nord**, avancez **écran par écran** jusqu'à la fin sans toucher aux réponses. Finalisez. |

Faites une capture d'écran de la question 2, de la question 6 et de la dernière
page de chaque passage.

## 3. Envoyer et récupérer

1. Envoyez les trois formulaires.
2. Exportez les données au format « wide », avec les pièces jointes (`TA_….csv`).
3. Déposez le tout, captures comprises, dans `samples/private/essai_terrain/`,
   **sans ouvrir ni enregistrer les CSV dans Excel**. Ce dossier reste sur votre
   ordinateur.
