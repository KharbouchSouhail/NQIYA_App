# PLAN_OPENCODE — NQIYA (exécution)

Ce plan remplace l'ordre initial. Il reprend l'audit, le MVP, la base, le déploiement, puis
les phases A → D de l'addendum. Les décisions structurantes sont dans `docs/DECISIONS.md`.

## Phase 0 — Audit et socle (fait)
- [x] Audit du code et des écarts vs deck (`docs/AUDIT.md`).
- [x] Décisions consignées (`docs/DECISIONS.md`).
- [x] Compilation backend et build frontend vérifiés.

## Phase A — Rebrand et localisation Maroc (fait)
- [x] `frontend/src/app/core/brand.ts` : nom, slogan, couleurs, domaine, partage.
- [x] Configuration serveur `app.brand.*` + exposition via `/api/config`.
- [x] Carte centrée sur Casablanca (fallback si géoloc refusée).
- [x] Tables `city` et `neighborhood` + endpoint `/api/cities`.
- [x] Recherche des textes Algérie : seul `shared/ranks.ts`/`Rank.java` portait
      « Morocco's cleanup superhero » (déjà Maroc). Aucun « Algeria » dans ce dépôt.
- [x] Prompts IA contextualisés Maroc + réponse dans la langue de l'interface.
- [x] Seed démo Casablanca (`DEMO_MODE`, `is_demo`), script `npm run seed:demo`.

## Phase B — i18n FR / AR (RTL) / EN (fait)
- [x] Service i18n sans dépendance externe (signals), dictionnaires FR/AR/EN.
- [x] Langue persistante + détection navigateur.
- [x] Bascule `dir="rtl"` et police arabe.
- [x] Écrans principaux traduits : navigation, carte, connexion, signalement, spot,
      profil, impact, organisations. Les écrans secondaires (boutique, admin) restent en
      anglais et sont listés comme reste à faire.
- [x] **Reviews tab admin** : `GET /api/admin/reviews` + `POST /api/admin/reviews/{photoId}` (implementé).

## Phase C1 — Timeline d'un spot (fait)
- [x] Table `spot_event`, journal sur chaque transition.
- [x] `GET /api/spots/{id}/timeline` + composant timeline (avant/après côte à côte).

## Phase C2 — Impact (fait)
- [x] `GET /api/impact` global et par ville.
- [x] Missions, heures plafonnées, kg estimés (fourchette), quartiers.
- [x] Page Impact + note « estimations ».

## Phase C3 — Recours humain et confirmations (fait)
- [x] `POST /api/spots/reviews` (propriétaire d'une photo rejetée).
- [x] File admin `GET /api/admin/reviews` + décision journalisée.
- [x] `POST /api/spots/{id}/confirm` (confirmations communautaires).
- [x] Expiration planifiée des spots périmés (`@Scheduled`).

## Phase C4 — Anomalies (fait)
- [x] `anomalySuspected`, `anomalyReason`, `anomalyConfidence` dans l'IA.
- [x] Hachage perceptuel conservé (rejeu d'image) + revue humaine si anomalie.
- [x] Aucune accusation dans l'interface.

## Phase C5 — Profil, badges, progression (fait)
- [x] Catalogue `badge` + `user_badge`, attribution automatique.
- [x] Compteur « missions vérifiées » + barre de progression (existante).
- [x] Lvl numérique retiré (décision D5).

## Phase C6 — Catégories (fait)
- [x] `spot.category` (`WASTE` par défaut, `SCHOOL`, `ACCESSIBILITY`, `OTHER`).
- [x] Champ dans le formulaire de signalement + filtre/tags.

## Phase C7 — Organisations et RSE (fait)
- [x] `organization`, `organization_member`, `sponsored_mission`.
- [x] Gestion de cohorte (inviter, rôles, participation, classement interne).
- [x] Missions sponsorisées (récompense, budget, équipement, dates).
- [x] Export PDF RSE par organisation et période.
- [x] Aucun paiement en ligne.

## Phase D — Mode démo jury (fait)
- [x] `DEMO_MODE`, login de démonstration, interdit en `prod`.
- [x] Accueil public : la carte est déjà accessible sans compte.
- [x] Seed de 20 spots Casablanca, 3 états, comptes de démo, rangs variés.
- [ ] Parcours téléphone sur réseau mobile moyen : à refaire manuellement sur l'URL de
      démonstration (non automatisable ici).

## Reste à faire / différé
- Traduire boutique et admin en entier.
- Valider les expressions darija avec un locuteur marocain.
- Domaine définitif et DNS/Resend.
- Signalements à distance, chat, rappels, alertes, équipes et ligues.
- Tests E2E navigateur (Playwright) sur les nouveaux écrans.
