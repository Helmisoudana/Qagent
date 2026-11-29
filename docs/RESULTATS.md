# Journal des resultats

Chaque lancement de QAgent sur banque-app est evalue avec `python scripts/evaluer.py <lancement>`
(methode decrite dans `demo/BUGS.md`). Ce journal sert de base au chapitre "Evaluation" du rapport.

## Essai 0 : point de depart (etape 1)

| Parametre | Valeur |
|---|---|
| Date | 2026-11-29 |
| Version QAgent | etape 1 (generation seule, sans compilation ni correction) |
| Modele | `qwen2.5:3b` (profil `dev`, 100 % sur GPU GTX 1650, ~49 tokens/s) |
| Mode | SINGLE, tests unitaires seulement |
| Classes | `CalculateurFrais`, `CalculateurInterets`, `ValidateurIban` (filtre `include`) |

| Mesure | Resultat |
|---|---|
| Classes traitees | 3 |
| Fichiers de test generes | 2 (`ValidateurIban` : le modele a boucle jusqu'au timeout) |
| Fichiers qui compilent | **0 / 2** |
| Bugs detectes | **0 / 9** |
| Duree de generation | 26 s et 37 s pour les deux classes reussies |

Erreurs de compilation relevees :

- `CalculateurFraisTest` : deux methodes de test portent le meme nom.
- `CalculateurInteretsTest` : `thenReturn(int)` sur une methode qui retourne un `BigDecimal`.

Constats :

1. Sans compilation ni correction, un petit modele ne produit aucun test exploitable :
   c'est la motivation directe de l'etape 3 (boucle compiler -> executer -> corriger).
2. Un petit modele peut boucler sans fin. Sans limite de longueur de reponse, la generation continue
   sur le GPU meme apres le timeout du client et bloque Ollama pour les requetes suivantes.
   Correction : option `max-tokens` (`num_predict` d'Ollama), 2048 en profil `dev`, 4096 sinon.
