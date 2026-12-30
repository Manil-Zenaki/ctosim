# Essai de fidélité : ce que nous n'avons jamais vérifié

Deux formulaires fictifs, à remplir par vous-même. **Comptez 45 à 60 minutes**, en
plusieurs fois si vous voulez.

| Formulaire | Contenu | Remplissages |
|---|---|---|
| `ctosim_essai_fidelite.xlsx` | audios, questions calculées, listes, rosters, retours en arrière | 3 sur téléphone, 1 sur le web |
| `ctosim_essai_douteux.xlsx` | réglages absents de la documentation de SurveyCTO | 1 sur téléphone, 1 sur le web |

**Le micro s'active** pendant le premier formulaire, et peut-être pendant le second.
Installez-vous seul(e) au calme et ne dites rien de personnel. Je n'ai pas besoin
d'écouter les enregistrements : ne me les envoyez pas.

## 1. Préparer

1. Importez `ctosim_essai_fidelite.xlsx` avec `produits_fidelite.csv` en pièce jointe,
   puis `ctosim_essai_douteux.xlsx` (sans pièce jointe). Déployez les deux.
2. Autorisez la saisie sur le web pour les deux.
3. Sur le téléphone (Android), téléchargez-les et autorisez le micro.

Si le serveur refuse un formulaire, copiez-moi son message et continuez avec l'autre.

## 2. Premier formulaire

« Aller à » est le menu qui ouvre la liste des questions. Le **dernier écran** est la
question 25 : il affiche vos réponses.

### Remplir (les quatre passages)

Répondez comme chaque question le demande. Trois précisions :

- **Questions 2, 3 et 4** : comptez vraiment jusqu'à 5 à voix haute avant de répondre.
- **Questions 8 et 11** :

| Passage | Question 8 | Question 11 |
|---|---|---|
| 1 et 3 | avancez sans rien toucher | avancez sans rien toucher |
| 2 et 4 | remplacez le texte par **MODIF** | décochez **A**, cochez **B** |

- **Question 19** : ajoutez **trois** achats (100, 200, 300), puis refusez le quatrième.

### Passage 1 (téléphone)

Au dernier écran, faites une capture, puis finalisez.

### Passage 2 (téléphone) : modifier, puis aller droit à la fin

Au dernier écran, faites ces changements dans l'ordre. Après chacun, revenez
**directement** au dernier écran par « Aller à », sans passer par les autres questions.

| | Changement | Capture du dernier écran |
|---|---|---|
| a | Question 5 : **20** au lieu de 10 | |
| b | Question 12 : **Nord** au lieu de Sud | oui |
| c | Question 17 : **2** au lieu de 3 | oui |
| d | Question 17 : **3** à nouveau, sans retaper l'âge | oui |
| e | Question 19 : **supprimez le premier achat** (100) | oui |
| f | Question 20 : **Non** | |
| g | Question 20 : **Oui** à nouveau, sans retaper la réponse 21 | |
| h | Question 22 : **50** au lieu de 100 | oui |

Pour supprimer l'achat, placez-vous sur sa question et cherchez « Supprimer le groupe »
dans le menu, ou appuyez longuement sur la question. Si vous ne trouvez pas, notez-le et passez à la suite.

Finalisez. Si le téléphone vous renvoie à une question, faites une capture et notez son
numéro. À la question 23, tapez **40**. Ailleurs, donnez une réponse possible. Finalisez à nouveau.

### Passage 3 (téléphone) : modifier, puis tout revoir

Au dernier écran, faites ces cinq changements par « Aller à » : question 5 → **20** ;
question 12 → **Nord** ; question 17 → **2** ; question 20 → **Non** ; question 22 → **50**.

Retournez ensuite à la question 5 et avancez **écran par écran, sans toucher aux
réponses**. Si une question vous bloque, notez son numéro ; à la question 23, tapez **40**.
Faites une capture du dernier écran, puis finalisez.

### Passage 4 (web)

Comme le passage 2, dans le navigateur de l'ordinateur. Si « Aller à » n'existe pas,
revenez avec le bouton « Précédent » et notez-le.

## 3. Second formulaire

Une fois sur téléphone, une fois sur le web. Répondez comme chaque question le demande et notez :

- si les questions 1 et 2 **s'affichent**, et si elles sont déjà remplies ;
- à quoi ressemble la question 3 ;
- ce qui se passe à la question 6 avec dix chiffres (si c'est refusé, tapez 123) ;
- ce qu'affiche le dernier écran (capture).

Restez au moins une minute dans le formulaire, pour le capteur.

## 4. M'envoyer

1. L'export **WIDE** et l'export **LONG** (un fichier par roster) des deux formulaires,
   avec les do-files.
2. Les pièces jointes **CSV** : `TA_….csv` et le fichier du capteur, s'il existe. Pas les audios.
3. Les captures et vos notes.

**N'ouvrez pas les CSV dans Excel** : il modifie les dates et les codes.

Tout reste dans `samples/private/essai_fidelite/`, qui n'est jamais publié.

## 5. Ce que chaque question doit nous apprendre

| Questions | Ce que nous cherchons |
|---|---|
| 2 à 4 | nom des fichiers audio ; ce que contient la colonne sans enregistrement (`p=0`, début jamais atteint, audit non affiché) |
| 5 à 11 | une valeur calculée se met-elle à jour quand la base change ? Et si l'enquêteur l'a modifiée ? |
| 12 à 14 | colonnes 0/1 d'un choix multiple avec `search()` ; réponses qui ne sont plus proposées |
| 15 et 16 | jour et heure réellement enregistrés |
| 17 et 18 | un membre supprimé puis rajouté retrouve-t-il ses réponses ? |
| 19 | `index()` et `position(..)` après une suppression |
| 20 et 21 | une réponse masquée puis réaffichée est-elle conservée ? |
| 22 et 23 | une contrainte devenue fausse bloque-t-elle à la fin ? |
| 24 | l'ordre des calculs efface-t-il une réponse ? |
| sans écran | noms des colonnes à trois et quatre niveaux de rosters ; modèle du téléphone (`device-info()`) ; audit de texte sans `eventlog` après des retours en arrière |
