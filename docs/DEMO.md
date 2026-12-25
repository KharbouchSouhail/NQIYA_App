# Mode Démo — NQIYA

Le mode démo permet de tester l'application en remplaçant les données réelles par un jeu de données
prédéfiné (20 spots Casablanca, 4 comptes démo, 1 organisation, 1 photo en file de revue humaine).

## Démarrage rapide

```bash
# 1. Démarrer le backend avec le mode démo activé
cd backend
./mvnw spring-boot:test-run \
  -Dspring-boot.run.arguments="--app.demo.enabled=true --app.demo.seed-and-exit=true"
# Windows: .\mvnw.cmd spring-boot:test-run -Dspring-boot.run.arguments="--app.demo.enabled=true --app.demo.seed-and-exit=true"

# 2. Le dataset est inséré et le serveur s'arrête proprement.
# 2. L'API est accessible sur http://localhost:8080
```

### Via npm (un seul appel)

```bash
cd frontend
npm run seed:demo
```

> Le script `npm run seed:demo` (déclaré dans `package.json`) exécute la commande Maven `mvnw spring-boot:test-run`
> avec les arguments `DEMO_MODE=true DEMO_SEED_AND_EXIT=true` et s'arrête juste après.

## Comptes de démo

| Email | Mot de passe | Rôle | XP | Pièces | Badges |
|---|---|---|---|---|---|
| `jury@demo.nqiya.ma` | code dans les logs (visible avec `AUTH_DEV_MODE=true`) | USER | 420 | 900 | FIRST_CLEANUP |
| `moderateur@demo.nqiya.ma` | — | ADMIN | 180 | 300 | FIRST_CLEANUP, TEN_CLEANUPS, ORGANIZER_5 |
| `salma@demo.nqiya.ma` | — | USER | 680 | 1250 | FIRST_CLEANUP, TEN_CLEANUPS, ORGANIZER_5 |
| `youssef@demo.nqiya.ma` | — | USER | 1520 | 2100 | FIRST_CLEANUP, TEN_CLEANUPS, FIFTY_CLEANUPS, ORGANIZER_5 |
| `amine@demo.nqiya.ma` | — | USER | 260 | 400 | FIRST_CLEANUP |
| `khadija@demo.nqiya.ma` | — | USER | 340 | 520 | FIRST_CLEANUP, COMMUNITY_VOICE |
| `mehdi@demo.nqiya.ma` | — | USER | 90 | 120 | — |
| `imane@demo.nqiya.ma` | — | USER | 45 | 60 | — |

> Le code à 6 chiffres est affiché dans la réponse API quand `AUTH_DEV_MODE=true`. En production
> (`prod` profile), `AUTH_DEV_MODE` est interdit et le code est refusé.

## Restrictions de production

- Le mode démo **est interdit** avec le profil `prod` : au démarrage, si `DEMO_MODE=true` et
  `SPRING_PROFILES_ACTIVE=prod`, l'application s'arrête avec une erreur explicite.
- Tous les objets seedés portent la champ `is_demo = true`. Le serveur filtre systématiquement les
  données démo hors mode démo (requêtes `WHERE NOT is_demo` ou `WHERE is_demo = false`).
- Les spots de démo n'apparaissent **jamais** dans la production réelle.

## Queue de revue (admin)

Le mode démo insère une **photo en attente de revue humaine** :

- Propriétaire : `amine@demo.nqiya.ma`
- Raison d'anomalie : `"Photo floue et cadrage trop large"`
- Confiance IA : `0.72`
- Statut : `PENDING`

L'administrateur peut visualiser cette photo via `GET /api/admin/reviews?page=0` et décider :
- **Approuver** : la photo est acceptée, le spot devient `CLEANING` ou `DIRTY` selon l'état,
  les participants reçoivent XP/coins.
- **Conserver le refus** : la photo reste rejetée, l'admin peut ajouter une note.

## Seed idempotent

La commande `npm run seed:demo` peut être exécutée plusieurs fois sans effet secondaire :
si le dataset existe déjà, le seeder vérifie qu'une photo en file de revue existe déjà
et n'en ajoute pas une deuxième. Si une photo a déjà été décidée par un admin, la file est vide
et aucun nouvel insert n'a lieu.

## Variables d'environnement (`.env`)

| Variable | Valeur par défaut | Description |
|---|---|---|
| `DEMO_MODE` | `false` | Active le mode démo et insère les données. Interdit avec `prod`. |
| `DEMO_SEED_AND_EXIT` | `false` | Si `true`, le serveur seed et s'arrête immédiatement (script `npm run seed:demo`). |
