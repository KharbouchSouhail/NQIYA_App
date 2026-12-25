# NQIYA 🇲🇦 — Spot a mess. Clean it together. Level up.

A mobile-first platform that turns cleaning public spaces into a ranked, social quest.

| | |
|---|---|
| **Frontend** | Angular 21 (standalone components, signals, zoneless, lazy routes), Leaflet + OpenStreetMap/CARTO, `qrcode`, `jsqr`, `canvas-confetti` |
| **Backend**  | Java 21, Spring Boot 4 (Web MVC, Data JPA, Security + OAuth2 resource server/JWT, Validation, Mail, Actuator), Flyway, PostgreSQL, springdoc OpenAPI |
| **AI**       | Groq vision model via the OpenAI-compatible API (JSON mode, fallback model chain), or Google Gemini, or an offline `stub` for development |
| **Infra**    | Docker multi-stage images, nginx serving the SPA and proxying `/api` (single origin), docker-compose |

```
nqiya-app/
├── backend/                     Spring Boot REST API
│   ├── src/main/java/ma/nqiya/
│   │   ├── auth/                passwordless login (6-digit email code → JWT)
│   │   ├── spot/                report, map, join, QR check-in, finish + payout
│   │   ├── ai/                  photo gate: Groq, Gemini, or stub
│   │   ├── reward/              XP / coins ledger, ranks, level-up gifts
│   │   ├── shop/                partner vouchers, wallet, redeem
│   │   ├── leaderboard/         podium + my position
│   │   ├── admin/               moderation + audit log
│   │   ├── user/ photo/ security/ config/ common/
│   ├── src/main/resources/db/migration   Flyway SQL
│   └── src/test/                unit tests + end-to-end test on real PostgreSQL
├── frontend/                    Angular mobile-first PWA
│   └── src/app/
│       ├── core/                models, services, interceptor, guards
│       ├── shared/components/   icon, logo, bottom nav, toasts, rank badge, celebration, QR…
│       └── features/            map, auth, report, spot, leaderboard, shop, profile, admin
└── docker-compose.yml
```

## Run it locally (no install besides Java 21+ and Node 22+; Maven comes with the wrapper)

```bash
# 1. API on :8080 with an embedded PostgreSQL (data kept in backend/target/dev-pg)
cd backend
./mvnw spring-boot:test-run -Dspring-boot.run.arguments="--app.admin-emails=you@example.com"   # Windows: .\mvnw.cmd

# same, with the real Groq photo check (bash; in PowerShell: $env:AI_PROVIDER="groq"; $env:GROQ_API_KEY="gsk_...")
AI_PROVIDER=groq GROQ_API_KEY=gsk_... ./mvnw spring-boot:test-run

# 2. App on :4200 (proxies /api to :8080)
cd frontend
npm install
npm start
```

Open http://localhost:4200 on your phone-sized browser window. In dev mode the login code is shown in the app and logged by the API, so you don't need SMTP.
API docs: http://localhost:8080/swagger-ui.html

To use your own PostgreSQL instead: `./mvnw spring-boot:run` with `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`.

## Run with Docker

```bash
cp .env.example .env      # set JWT_SECRET, DB_PASSWORD, GROQ_API_KEY and SMTP_* (see Security below)
docker compose up --build
```

App: http://localhost:8081. The backend isn't published, only reachable through nginx's `/api` proxy.
The compose file runs the `prod` profile, which refuses to start with an unsafe configuration and lists what to fix.
For a quick local demo without SMTP, set `SPRING_PROFILES_ACTIVE=default` and `AUTH_DEV_MODE=true` in `.env`.

## Configuration (environment variables)

| Variable | Default | Purpose |
|---|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | local `nqiya` db | PostgreSQL |
| `JWT_SECRET` | – (**required**) | HS256 signing key, 32+ random bytes: `openssl rand -base64 48` |
| `AI_PROVIDER` | `stub` | `groq` or `gemini` to enable the real photo gate |
| `GROQ_API_KEY`, `GROQ_MODELS` | – / `qwen/qwen3.8-27b` | Groq key and ordered list of vision models |
| `GEMINI_API_KEY`, `GEMINI_MODELS` | – / `gemini-2.5-flash,…` | Gemini key and ordered fallback chain |
| `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD`, `MAIL_FROM` | – | login code emails (logged when no host is set; in docker-compose use `SMTP_*` from `.env`) |
| `AUTH_DEV_MODE` | `false` (`true` in `LocalDevApplication`) | show the login code in the API response; refused in `prod` |
| `AUTH_COOKIE_SECURE` | `true` | `Secure` flag on the session cookie (HTTPS or http://localhost) |
| `RATE_LIMIT_ENABLED` | `true` | per-IP limits on login, AI uploads and the whole API |
| `ADMIN_EMAILS` | – | comma-separated emails promoted to admin on login |
| `CORS_ORIGINS` | `http://localhost:4200` | only needed if the SPA isn't served from the same origin |

## How a cleanup works (API)

1. `POST /api/spots/analyze` (multipart `photo`): the AI (Groq or Gemini) checks the BEFORE photo is a real mess and drafts title/description, dirt level and waste type. Rejected photos can't be published.
2. `POST /api/spots`: publish with the accepted `photoId`, a fresh GPS fix (accuracy ≤ 100 m), and either **PUBLIC** + meeting time or **PRIVATE** (solo, optionally anonymous).
3. `POST /api/spots/{id}/join`: volunteers join. Each user has a personal ticket code (`GET /api/me` → `ticketCode`, shown as a QR code).
4. `POST /api/spots/{id}/check-in` `{ticketCode}`: the organizer scans tickets. The first check-in flips the spot to **CLEANING**. Solo cleanups use `POST /api/spots/{id}/start`.
5. `POST /api/spots/{id}/finish` (multipart `photo`): the AI compares BEFORE/AFTER (same place? clean?). On pass, **every checked-in participant** gets 100 XP + 100 coins and the organizer gets +50/+50, all in one transaction with rank multipliers and level-up gifts. The verdict is always computed server-side.

Ranks: Bronze 0 · Silver 100 (+100 coins) · Gold 400 (+250) · Platinum 1200 (×2 coins, +500) · Diamond 3000 (×2 XP, ×2 coins, +1000).

## Engineering notes

- **Layering**: controller → service (transactions, business rules) → Spring Data repository, with DTOs as Java records, Bean Validation, and RFC 9457 problem details carrying a stable `code`.
- **Security**: see the section below.
- **AI calls happen outside DB transactions**. Model fallback chain for free-tier quotas.
- **Schema** is owned by Flyway; Hibernate only validates it.
- **Frontend**: signals + `rxResource`, OnPush everywhere, functional interceptor/guards, lazy-loaded feature routes, client-side photo compression, toasts on every action, safe-area padding, 44 px tap targets, `prefers-reduced-motion` respected.

## Security

| Threat | Protection |
|---|---|
| Misconfigured production | `ProductionSafetyCheck` stops the `prod` profile on: example/short `JWT_SECRET`, `AUTH_DEV_MODE=true`, stub AI, no SMTP, default DB password, insecure cookie, rate limiting off. `JWT_SECRET` has no default at all. |
| Stolen token | 15-minute access tokens kept **in memory only** (never `localStorage`). The session is a refresh token in an `HttpOnly; Secure; SameSite=Strict` cookie scoped to `/api/auth`, stored hashed, **rotated on every use**; replaying a used token revokes all the user's sessions. Logout revokes server-side. |
| Admin demotion | `/api/admin/**` re-checks the role in the database on every call, and a role change revokes the user's sessions. |
| Brute force, email bombing, AI cost | Per-IP limits in the backend (`RateLimitFilter`: login code 10/15 min, verify 20/15 min, AI uploads 30/h, API 300/min) and in nginx; per-email code limits; per-user AI quota (30/day). nginx overwrites `X-Forwarded-For` so the client IP can't be spoofed. |
| XSS / clickjacking | Strict CSP (`script-src 'self'`, no inline scripts), `X-Frame-Options: DENY`, `frame-ancestors 'none'`, `nosniff`, HSTS, `Permissions-Policy`, COOP. |
| Malicious uploads | Format from magic bytes (JPEG/PNG only), dimension check before decoding (decompression bombs), full re-encode to JPEG: **EXIF/GPS metadata and hidden payloads are dropped**. Photos served with `Content-Security-Policy: sandbox`. |
| Reward farming | Same picture (perceptual hash) can't be reused; one open spot per 25 m; 5 reports/day; cleanups must last ≥ 10 min; payouts capped at 3 cleanups/day/user; AI verdict needs confidence ≥ 0.6. |
| Prompt injection via photos | Prompts tell the model to ignore any text inside images; model output is treated as untrusted (enums forced, text cleaned and truncated). |
| Races | `@Version` on users, spots and purchases: no double spend, no double redeem. Voucher codes: 8 chars from 32 symbols. |
| Containers | Backend and nginx run as non-root, `no-new-privileges`, read-only backend filesystem, database not published. Dependabot watches Maven, npm, Docker and Actions. |

**HTTPS** must be provided by whatever is in front of nginx (Caddy, Traefik, Cloudflare, your host's load balancer). nginx redirects to HTTPS when that proxy reports `X-Forwarded-Proto: http`. If a proxy sits in front of nginx, enable nginx's `realip` module so rate limits see the real client IP.

**Still on you**: encrypted, tested database backups; watching the `WARN` logs (`Failed login attempt`, `Rate limit`, `Refresh token reuse`); `npm audit` / Dependabot PRs.

## Tests

```bash
cd backend && ./mvnw test     # 43 tests incl. security (tokens, uploads, duplicates, IDOR, rate limits) and full report→join→check-in→finish→payout→shop flow on real PostgreSQL
cd frontend && npx ng build
```
