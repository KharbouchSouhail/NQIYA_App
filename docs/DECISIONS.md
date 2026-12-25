# Décisions produit et techniques — NQIYA

Ce fichier consigne les décisions structurantes. En cas de conflit entre un support de
présentation (deck) et le code, **le code fait foi**, et le support est corrigé.

## D1. Pile de référence : celle du code

| Couche | Réel (code) |
|---|---|
| Frontend | Angular 21 (standalone, signals, zoneless, lazy routes), Leaflet + OSM, PWA |
| Backend | Java 21, Spring Boot 4, Spring Security + JWT, Bean Validation, Flyway |
| Base | PostgreSQL (JPA/Hibernate en `validate`, schéma possédé par Flyway) |
| IA | Groq vision ou Google Gemini (ou `stub` hors production) |
| Infra | Docker multi-stage, nginx (une seule origine), docker-compose |

La slide « Architecture » du deck (Angular / Java / Spring Boot / JWT / Docker) est donc
**déjà cohérente** avec ce dépôt. La description React 19 / Hono / postgres.js / Neon /
Vercel qui figurait dans l'addendum concerne un autre prototype : elle **ne s'applique pas**
à `nqiya-app` et ne doit pas servir de base à une réécriture.

> Décision du propriétaire : conserver la pile réelle. Aucune réécriture.

## D2. Marque et domaine

- Marque affichée : **NQIYA**.
- Le nom technique des paquets (`ma.nqiya`), des tables et du dépôt n'est pas renommé.
- Le domaine est **configurable** (`app.brand.domain`, `BRAND_DOMAIN`) et n'est jamais
  codé en dur dans l'interface.
- Domaine cible : à acheter par le propriétaire. En attendant, `nqiya.ma` sert de valeur
  par défaut dans la configuration locale, et l'e-mail par défaut est `no-reply@nqiya.ma`.

## D3. Voix et langues

- Ton ludique en darija marocaine conservé (« Yallah! », « Saha! », « Mabrouk! »).
- **Ces expressions doivent être validées par un locuteur marocain avant publication.**
  Aucune nouvelle expression darija n'est inventée par l'agent.
- Messages d'erreur API : anglais simple côté serveur (les codes stables permettent au
  client de traduire), français/arabe/anglais côté interface.
- i18n : **FR** (défaut), **AR** (RTL complet), **EN** (secours). Choix persistant
  (`localStorage`), détection navigateur au premier chargement.

## D4. Carte et villes

- Centre par défaut : **Casablanca** (33.5731, -7.5898), zoom 13.
- Si la géolocalisation est refusée ou échoue, la carte **reste sur Casablanca** (aucune
  erreur bloquante).
- Table `city` (slug, nom, centre, zoom) pour l'extension multi-villes. Table
  `neighborhood` (rectangles) pour compter les communautés touchées sans dépendre d'un
  service de géocodage externe.

## D5. Niveau numérique (« Lvl 12 »)

Le deck montre « Rang : Lvl 12 ». **Décision du propriétaire : retirer le niveau numérique
du deck.** Les 5 rangs (Bronze → Diamond) et la barre de progression vers le rang suivant
restent le système officiel. Aucune colonne « niveau » n'est ajoutée.

## D6. Couleurs des états

Décision du propriétaire : **conserver les couleurs actuelles de l'application**
(DIRTY = rouge, CLEANING = jaune/ambre, CLEAN = vert). Le deck doit être aligné sur
l'application, pas l'inverse.

## D7. Données de démonstration

- Tout objet seedé porte `is_demo = true`.
- Les spots de démonstration ne sont **jamais** listés en production réelle : le serveur
  les exclut sauf si `DEMO_MODE=true`.
- `DEMO_MODE=true` est **interdit** avec le profil `prod` (contrôle au démarrage).
- Le seed est idempotent et se lance via `npm run seed:demo` (voir `docs/DEMO.md`).

## D8. Vérification IA, recours et anomalies

- Le verdict IA reste **calculé côté serveur** ; le client ne peut pas le fournir.
- L'IA n'est pas le juge final : une photo rejetée peut être soumise à **revue humaine**
  (file d'attente admin). La décision est journalisée.
- Une anomalie (`anomaly_suspected`) **ne bloque pas seule** : elle place le spot en revue
  humaine. L'interface n'accuse jamais l'utilisateur.
- Le hachage perceptuel existant continue d'empêcher la réutilisation d'une même image.

## D9. Impact

- Chiffres calculés **uniquement en base** : missions terminées, heures de bénévolat, kg
  estimés, communautés (quartiers) touchées.
- Les kg sont une **estimation IA** issue de la photo BEFORE, affichée avec une fourchette
  et la mention « estimation ». Jamais présentés comme une mesure.
- Les chiffres du deck (1 250 missions, 8 400 h, 14 000 kg, 45 communautés) sont des
  projections et ne sont **jamais** affichés comme des données réelles.
- Heures de bénévolat : durée entre le premier check-in et la fin, multipliée par le nombre
  de bénévoles check-in, plafonnée (8 h par mission) pour éviter les valeurs aberrantes.

## D10. Organisations et monétisation

- Tables `organization`, `organization_member`, `sponsored_mission`.
- Rôles : `OWNER`, `MANAGER`, `MEMBER`.
- **Aucun paiement en ligne.** La facturation B2B est hors application. Aucune passerelle
  de paiement n'est intégrée.
- Rapport d'impact RSE : export PDF par organisation et par période. Le PDF est généré en
  **français** (les polices PDF standard ne couvrent pas l'arabe correctement) ; l'écran
  reste traduit.

## D11. Périmètre différé

Signalements à distance pour hauts rangs, chat de groupe, rappels, alertes, équipes et
ligues : **plus tard**, conformément au plan principal.
