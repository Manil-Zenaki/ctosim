# Essai de fidélité : ce que nous n'avons jamais vérifié

Quatre formulaires fictifs, à remplir par vous-même. **Comptez 75 à 90 minutes**, en
plusieurs fois si vous voulez.

| Formulaire | Contenu | Remplissages |
|---|---|---|
| `ctosim_essai_fidelite.xlsx` | audios, questions calculées, listes, rosters, retours en arrière | 3 sur téléphone, 1 sur le web |
| `ctosim_essai_douteux.xlsx` | réglages absents de la documentation de SurveyCTO | 1 sur téléphone, 1 sur le web |
| `ctosim_essai_gps.xlsx` | aire et périmètre d'un terrain, distances | 2 sur téléphone, 1 sur le web |
| `ctosim_essai_suivi.xlsx` | roster qui suit les produits cochés ([guide](README_SUIVI.md)) | 1 sur téléphone, 1 sur le web |
| `ctosim_essai_suivi2.xlsx` | le même roster quand le premier produit n'est pas coché ([guide](README_SUIVI2.md)) | 1 sur téléphone, 1 sur le web |
| `ctosim_essai_once.xlsx` | `once()` pour figer un filtre ([guide](README_ONCE.md)) | 1 sur téléphone, 1 sur le web |

**Le micro s'active** pendant le premier formulaire, peut-être pendant le deuxième, et cinq
secondes au début du troisième.
Installez-vous seul(e) au calme et ne dites rien de personnel. Je n'ai pas besoin
d'écouter les enregistrements : ne me les envoyez pas.

## 1. Préparer

1. Importez `ctosim_essai_fidelite.xlsx` avec `produits_fidelite.csv` en pièce jointe,
   puis `ctosim_essai_douteux.xlsx` et `ctosim_essai_gps.xlsx` (sans pièce jointe).
   Déployez les trois.
2. Autorisez la saisie sur le web pour les trois.
3. Sur le téléphone (Android), téléchargez-les ; autorisez le micro et la position.

Si le serveur refuse un formulaire, copiez-moi son message et continuez avec les autres.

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

## 4. Troisième formulaire : le GPS

Vous mesurez **le même terrain** de quatre façons : deux en marchant, deux sur la carte.

**Le lieu.** Ce formulaire enregistre votre vraie position. Choisissez un lieu public loin de chez
vous, où vous pouvez faire le tour à pied : terrain de sport, place, parc. Prenez-le **grand
(au moins 50 m de côté)**, dégagé, avec quatre coins visibles aussi sur la carte : le GPS se trompe
de quelques mètres, ce qui fausserait beaucoup un petit terrain. Il faut Internet pour la carte.

### Passage 1 (téléphone, sur place)

Prenez toujours les coins **dans le même ordre**, en partant du même coin.

| Question | Méthode | À faire |
|---|---|---|
| 2 | en marchant | allez à chaque coin, attendez une précision de 5 m ou mieux, enregistrez ; refusez le cinquième |
| 3 | en marchant | **Start GeoTrace**, mode manuel : un point à chaque coin ; enregistrez comme **polygon** |
| 4 | sur la carte | placez l'épingle sur chacun des quatre coins ; refusez le cinquième |
| 5 | sur la carte | **Start GeoShape**, puis un **appui long** sur chaque coin ; enregistrez (disquette) |
| 6 | en marchant | **Start GeoTrace** : quatre points, sans forcément refaire le tour ; enregistrez comme **polyline** |

Faites une capture du dernier écran, qui affiche les aires et les périmètres, puis finalisez. Si
vous connaissez les vraies dimensions du terrain, notez-les.

### Passage 2 (téléphone, n'importe où)

Seulement **deux coins** à la question 4, sur la carte et loin de chez vous. À la question 2,
refusez dès le premier coin ; laissez les questions 3, 5 et 6 vides. Faites une capture du dernier
écran, puis finalisez. Si un message d'erreur bloque, faites une capture et dites-le-moi ; ne
cherchez pas à le contourner.

### Passage 3 (web, chez vous)

**N'autorisez pas la localisation** dans le navigateur. À la question 2, refusez dès le premier coin.
À la question 4, placez quatre coins sur la carte, loin de chez vous. Laissez les questions 3, 5 et 6
vides : le web ne propose pour elles qu'un seul point. Notez ce qui s'affiche.

## 5. M'envoyer

1. L'export **WIDE** et l'export **LONG** (un fichier par roster) des trois formulaires,
   avec les do-files.
2. Les pièces jointes **CSV** : `TA_….csv` et le fichier du capteur, s'il existe. Pas les audios.
3. Les captures et vos notes.

Pour cacher les vraies positions, ne modifiez pas les fichiers : choisissez plutôt un lieu public.

**N'ouvrez pas les CSV dans Excel** : il modifie les dates et les codes.

Tout reste dans `samples/private/essai_fidelite/`, qui n'est jamais publié.

## 6. Ce que nous cherchons

Premier formulaire :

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

Formulaire GPS :

- les mesures en marchant et sur la carte donnent-elles la même chose ? Elles seront **proches, pas
  identiques** : quelques mètres d'erreur à chaque coin suffisent à changer l'aire de plusieurs pour cent ;
- le format des réponses est-il le même (altitude, précision, premier point répété à la fin) ?
- que donne `area()` avec deux coins, ou sans réponse ?
- `distance-between()` calcule-t-elle comme ctosim, et que modifie `geo-scatter()` ?

SurveyCTO n'a pas de fonction documentée pour le **périmètre** : le formulaire additionne la longueur
des côtés, ce que vos équipes peuvent reprendre si l'essai le confirme.
