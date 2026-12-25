# Audit — NQIYA face au deck

Date : 2026-12-13. Périmètre : `backend/` (Spring Boot) et `frontend/` (Angular).

## 1. Ce qui existe déjà et fonctionne

| Parcours du deck | État dans le code |
|---|---|
| **Report** | Photo BEFORE live, gate IA, brouillon titre/description, GPS ≤ 100 m, public ou solo anonyme |
| **Discover** | Carte Leaflet, filtres par état, rayon 1–10 km, aperçu, distances |
| **Join** | Inscription, ticket QR personnel, scan organisateur, check-in |
| **Act** | Premier check-in → `CLEANING`, démarrage solo, durée minimale anti-fraude |
| **Prove** | Photo AFTER, comparaison BEFORE/AFTER par l'IA, payout transactionnel |
| **Gamification** | XP, pièces, 5 rangs, multiplicateurs, cadeaux de rang, podium, boutique |
| **Compte** | Login sans mot de passe (code 6 chiffres), JWT court + refresh rotatif, admin |
| **Sécurité** | Rate limiting, CSP, uploads ré-encodés, anti-rejeu d'image (dHash), verrous optimistes |

## 2. Écarts avec le deck (corrigés par ce lot)

| Élément promis | Écart constaté | Correction |
|---|---|---|
| Timeline d'un spot | Absente | Table `spot_event`, API timeline, composant timeline |
| Impact mesurable | Absent | `/api/impact`, page Impact, kg estimés, quartiers |
| IA non juge final | Rejet IA bloquant | Recours humain + file admin + décisions journalisées |
| Confirmations communautaires | Absentes | `POST /spots/{id}/confirm`, expiration planifiée |
| Détection d'anomalies | Seulement le rejeu d'image | `anomaly_suspected` dans la réponse IA + revue |
| Badges / missions vérifiées | Absents | Catalogue `badge`, `user_badge`, compteur vérifié |
| Catégories de besoins | Absentes | Colonne `spot.category` (défaut `WASTE`) |
| Organisations / RSE | Absentes | Orgs, membres, missions sponsorisées, export PDF |
| Marque centralisée | Nom en dur à plusieurs endroits | `brand.ts` + config serveur + villes |
| Localisation Maroc | Centre Mohammedia, pas de villes | Casablanca par défaut, table `city` |
| i18n FR/AR/EN | Anglais uniquement | Service i18n + dictionnaires + RTL |
| Mode démo jury | Aucun | `DEMO_MODE`, login démo, seed Casablanca |

## 3. Risques et points de vigilance

1. **Gemini free tier** (~20 req/jour/modèle) : le fallback existe ; l'estimation kg et
   l'anomalie ajoutent des champs mais **pas** d'appel supplémentaire.
2. **PDF arabe** : les polices PDF standard ne gèrent pas l'arabe. Le rapport RSE est
   produit en français ; à internationaliser avec une police embarquée si nécessaire.
3. **Communautés** : le comptage s'appuie sur des rectangles de quartiers seedés pour
   Casablanca. Les autres villes n'auront pas de quartiers tant qu'ils ne sont pas ajoutés.
4. **Expressions darija** : à valider par un locuteur marocain avant publication.
5. **Données de démo** : le flag `is_demo` est filtré côté serveur ; ne jamais exposer le
   seed en production réelle.
6. **Paiement** : volontairement absent.

## 4. Vérifications de départ

- `backend` : compilation `mvnw -o -DskipTests compile` OK.
- `frontend` : `npm run build` OK (bundle initial ~342 kB).
- Tests backend existants : 43 tests, parcours complet inclus.
