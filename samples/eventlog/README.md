# Formulaire d'essai pour les audits de texte (`eventlog;choices`)

`ctosim_eventlog.xlsx` sert à obtenir de vrais fichiers d'audit SurveyCTO, pour
que ctosim en produise d'identiques. Comptez une dizaine de minutes, sur une
tablette ou un téléphone Android avec SurveyCTO Collect. Tout est fictif : ne
tapez aucune vraie information. Le fichier est produit par
`build_eventlog_form.py`.

## 1. Préparer

1. Sur votre serveur SurveyCTO, importez et déployez `ctosim_eventlog.xlsx`.
2. Sur la tablette, téléchargez le formulaire « ctosim eventlog test ».

Chaque question dit quoi répondre. Les gestes en plus sont ci-dessous.
Notez l'heure quand vous faites un geste inhabituel ou si vous vous trompez :
une erreur n'est pas grave si elle est notée.

## 2. Passage 1 : un entretien mouvementé

1. Remplissez les questions 1 à 7 en suivant les consignes à l'écran.
2. À la question 7, **revenez en arrière** jusqu'à la question 5, répondez
   « Non, jamais », avancez d'un écran, revenez, remettez « Oui », puis continuez.
3. Remplissez les questions 8 à 14 (question 13 : passez 20 secondes dans une
   autre application).
4. À la question 15, ouvrez la **liste des questions** (menu « Aller à »),
   touchez la question 3, mettez 31, puis revenez à la fin par le même menu.
5. **Enregistrez sans finaliser** et quittez le formulaire. Attendez une minute.
6. Rouvrez-le (« Modifier un formulaire enregistré »), allez à la fin,
   **finalisez**. N'envoyez pas encore.

## 3. Passage 2 : un entretien simple, corrigé après coup

1. Remplissez tout le formulaire sans revenir en arrière (question 3 : 40 ;
   question 4 : Ali), puis **finalisez**. N'envoyez pas encore.
2. Attendez une minute, **rouvrez** le formulaire finalisé, changez la question 3
   en 41, allez à la fin et finalisez de nouveau.

## 4. Envoyer et récupérer

1. Envoyez les deux formulaires.
2. Exportez les données avec les pièces jointes (SurveyCTO Desktop, ou la
   console du serveur) : il faut le CSV « wide » et les deux fichiers
   `TA_….csv`.
3. Déposez le tout dans `samples/private/eventlog/`, **sans ouvrir ni
   enregistrer les CSV dans Excel** (Excel change les dates et les guillemets).
   Ajoutez vos notes. Ce dossier reste sur votre ordinateur.
