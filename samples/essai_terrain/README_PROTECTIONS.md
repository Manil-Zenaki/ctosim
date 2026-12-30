# Deuxième essai : les protections marchent-elles sur un téléphone ?

`ctosim_essai_protections.xlsx` reprend les pièges du premier essai, avec une
protection sur chacun :

| Question | Piège | Protection essayée |
|---|---|---|
| 3. Ville | filtre : réponse effacée | obligatoire |
| 4. Produit | `search()` : réponse fausse conservée | contrainte `pulldata()` |
| 5. Produit bis | le même | note bloquante (5 bis) |
| 6. Ville pré-remplie | réponse absente de la liste | obligatoire, valeur attendue affichée |
| 7. Lien | case `filter` vide | toutes les cases remplies |

Comptez quinze à vingt minutes, avec SurveyCTO Collect sur Android. Tout est
fictif : ne tapez aucune vraie information.

## 1. Préparer

1. Sur votre serveur, importez `ctosim_essai_protections.xlsx` et joignez-y
   `produits_essai.csv` (le même fichier que la première fois), puis déployez.
2. Sur le téléphone, téléchargez « ctosim essai protections ».

Si le serveur refuse le formulaire, copiez-moi son message : c'est peut-être la
contrainte de la question 4 qu'il n'accepte pas.

## 2. Remplir quatre fois

Répondez comme chaque question le demande, jusqu'au dernier écran (question 8).
« Aller à » est le menu qui ouvre la liste des questions.

| Passage | Au dernier écran |
|---|---|
| **1** | Finalisez directement. |
| **2** | « Aller à » → question 2 → **Nord** → « Aller à » → **directement** à la fin. Finalisez. |
| **3** | « Aller à » → question 2 → **Nord**, puis avancez **écran par écran sans toucher aux réponses**. |
| **4** | « Aller à » → question 2 → **Est** (aucune ville, aucun produit) → « Aller à » → directement à la fin. Finalisez. |

**Quand le téléphone vous bloque** (passages 2, 3 et 4) :

1. faites une capture de l'écran, message compris ;
2. choisissez une réponse du **Nord** à la question qui bloque, puis continuez ou
   finalisez à nouveau ;
3. recommencez à chaque blocage, jusqu'à ce que le formulaire soit accepté.

À la note bloquante 5 bis, revenez à la question 5 pour choisir le produit du Nord.
Au passage 4, la liste sera vide : après la capture, retournez à la question 2,
choisissez **Nord**, puis finalisez à nouveau.

**S'il ne vous bloque pas**, c'est aussi un résultat : finalisez.

## 3. Ce que nous attendons

| Passage | Attendu |
|---|---|
| 1 | Question 6 : rien n'est coché et le téléphone refuse d'avancer sans réponse. Ensuite, aucun blocage. |
| 2 | À la finalisation, le téléphone renvoie aux questions 3, 4, 5 bis et 6. |
| 3 | Les questions 3, 4, 5 et 6 sont vides et refusent d'avancer sans réponse. |
| 4 | Le téléphone renvoie à la question 3, dont la liste est vide. **Nous ne savons pas** ce qu'il permet alors. |

Aux passages 1 à 4, le membre 2 garde « Adulte non apparenté ».

## 4. Envoyer et récupérer

1. Notez, pour chaque passage, les questions où vous avez été bloqué, dans l'ordre.
2. Envoyez les formulaires, puis exportez les données au format « wide », avec les
   pièces jointes (`TA_….csv`).
3. Donnez-moi le tout, captures comprises, **sans ouvrir ni enregistrer les CSV dans
   Excel**.
