# API REST maintenance

Toutes les routes sont sous `/api/interventions` et requièrent un jeton Bearer.
Les mêmes services et contrôles d'accès Oracle que les pages `/interventions`
sont utilisés : un prestataire ne voit que ses interventions, tandis que le
gestionnaire peut consulter la liste complète et l'historique des corrections.

| Méthode | Route | Accès et résultat |
| --- | --- | --- |
| `GET` | `/api/interventions` | Liste du gestionnaire ou interventions du prestataire connecté |
| `GET` | `/api/interventions/{id}` | Détail accessible au gestionnaire ou au prestataire affecté |
| `GET` | `/api/interventions/{id}/rapports` | Historique des rapports accessible selon les mêmes droits de lecture |
| `GET` | `/api/interventions/{id}/corrections` | Historique réservé au gestionnaire |
| `POST` | `/api/interventions/{id}/avancer` | Prestataire affecté ; JSON optionnel avec `dateDebut`, `dateFin`, `rapport`, `checklist`, `referencesPieces`, `cout` |
| `POST` | `/api/interventions/{id}/cloturer` | Gestionnaire ; répond `200` avec l'intervention mise à jour |
| `POST` | `/api/interventions/{id}/corriger` | Gestionnaire ; JSON avec `motif` et les champs à corriger |
| `POST` | `/api/interventions/{id}/relancer-rapport` | Gestionnaire ; répond `204` après demande de relance |

Les transitions, l'affectation et la validation des états restent pilotées par
`InterventionService`. Les erreurs de validation sont en `400`, les refus d'accès
en `403`, les ressources absentes en `404` et les transitions métier impossibles
en `409`.
