# Une instance par produit, et des listes qui changent avec le temps

`ctosim_essai_suivi.xlsx`, sans pièce jointe ni micro. **Deux passages d'environ dix
minutes**, dont deux attentes de deux minutes : 1 sur le téléphone, 2 sur le web. Prenez bien la
version **2612310002** du formulaire.

**Partie A, ce que l'on vérifie.** Quand un produit est décoché, ses kilos passent au produit suivant
(roster « TÉMOIN »). Dans le roster « PROTÉGÉ », chaque produit de la liste a sa propre instance,
affichée seulement s'il est coché : les kilos ne devraient plus changer de produit.

**Partie B, ce que l'on vérifie.** Trois questions ont un filtre qui dépend de l'heure ou du hasard.
SurveyCTO refait-il la liste quand on revient sur la question, et à la finalisation ? La réponse
déjà cochée est-elle alors perdue ?

Si le serveur refuse le formulaire, envoyez-moi une capture du message : c'est déjà un résultat.

## Partie A : questions 1 à 5 (les deux passages)

1. Question 2 : cochez **les trois produits**. Tapez ensuite les kilos **selon le produit affiché** :

   | | Tomates | Riz | Mangues |
   |---|---|---|---|
   | 3. TÉMOIN | 11 | 12 | 13 |
   | 4. PROTÉGÉ | 21 | 22 | 23 |

   À la question 5, **première capture**.
2. Par « Aller à », question 2 : décochez **Tomates**. Allez directement à la question 5,
   **sans retaper de kilos**, **deuxième capture**.
3. Par « Aller à », question 2 : cochez **Tomates** à nouveau. Allez à la question 5,
   **troisième capture**.
4. Par « Aller à », question 2 : décochez **Riz**. Avancez **écran par écran** sans rien retaper et
   notez les produits et les kilos affichés aux questions 3 et 4. À la question 5,
   **quatrième capture**. **Ne finalisez pas encore.**

## Partie B : questions 6 à 10 (les deux passages)

5. Question 6 : tapez **1**. Questions 7 et 8 : **notez le choix affiché** (« Minute qui finit
   par… »), puis cochez-le. Question 9 : **capture** de la liste, puis cochez le premier choix.
   À la question 10, **capture**.
6. Restez sur la question 10 et **attendez deux minutes**. Revenez en arrière, écran par écran,
   jusqu'à la question 7, **sans rien toucher**. À chaque question (9, 8, 7), **capture** : on doit
   voir les choix affichés et si votre réponse est toujours cochée.
7. Revenez à la question 6 et remplacez 1 par **2**. Avancez écran par écran. Aux questions 7, 8
   et 9, **capture** avant de toucher à quoi que ce soit ; ensuite, si rien n'est coché, cochez le
   premier choix affiché. À la question 10, **capture**.
8. Restez sur la question 10 et **attendez encore deux minutes**, sans revenir en arrière. Puis
   **finalisez et envoyez**.

Si une question n'affiche aucun choix, notez-le et avancez : les questions 6 à 9 ne sont pas
obligatoires.

Si SurveyCTO vous bloque : capture, numéro de la question, puis continuez comme vous le pouvez.

## M'envoyer

L'export WIDE, les deux `TA_….csv`, les captures et vos notes.
