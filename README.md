# Online Casino Simulator

A full-stack web application that recreates authentic casino rules and win/loss probabilities —
starting with **European roulette** — using **virtual currency only**. The goal is education:
players see how the odds really work, learn from short modules and quizzes, and use
responsible-play tools.

> **No real money, ever.** There are no deposits, withdrawals, purchases of virtual currency or
> cash-equivalent prizes. Virtual coins have no monetary value.
>
> **Not a treatment.** The platform is a simulator and educational tool. It is not presented as a
> clinically validated treatment for gambling addiction.

**Audience:** adults (18+) who want to understand casino probabilities without risk, and the
developers and reviewers of this project. It is built as part of the **SAP mentorship program**
following a 12-week implementation plan
([`docs/OnlineCasinoSimulator_ImplementationPlan_v1.1.pdf`](docs/OnlineCasinoSimulator_ImplementationPlan_v1.1.pdf), version 1.1;
the original version 1.0 is [`docs/OnlineCasinoSimulator_ImplementationPlan.pdf`](docs/OnlineCasinoSimulator_ImplementationPlan.pdf)).

---

## Status

| Stage | Weeks | Scope | Status |
|---|---|---|---|
| 1 — Foundation | 1 | Repository, tooling, database, CI, documentation | ✅ Done |
| | 2 | Authentication, users, roles, profile & interests | ✅ Done |
| Deployment foundation | — | Neon staging database, Render backend staging, Vercel frontend staging | ✅ Done: Render backend and Vercel frontend deployed and verified (registration closed); Neon `staging` at V16, the same as `main` ([deployed state](docs/database.md#migrations), observed 2026-12-29) |
| 2 — Virtual currency & game logic | 3 | Virtual wallet and immutable ledger | ✅ Done: merged into `main` (PR #9) and deployed to staging; Neon `staging` migrated V5 → V7 and verified ([rollout record](infrastructure/wallet-rollout.md#rollout-record-2026-11-15)) |
| | 4 | Roulette engine | ✅ Done: merged into `main` (PR #10, [Week 4 plan](docs/plans/week-04.md)) and deployed on 2026-12-06 (V8/V9, [production rollout](infrastructure/production-rollout.md)) |
| 3 — Casino UI | 5–6 | Roulette UI, wheel animation | 🚧 Week 5, the Bulgarian language and the visual redesign are merged into `main` (PR #11, #12, #13), with the Three.js wheel that replaced Phaser; verified locally; manual screen-reader test deferred by the owner (not performed). Deployed on 2026-12-06. Week 6 in progress (paused for email verification, now done) ([Week 5 plan](docs/plans/week-05.md), [Week 6 status](docs/plans/week-06.md)) |
| 4 — Learning & rewards | 7–8 | Learning library, quizzes, rewards | 🚧 Academy MVP implemented (three quizzes, optional YouTube videos, coin rewards, privacy page; Flyway V12, API 0.9.0); part of the deployed build, without a rollout record ([plan](docs/plans/week-07-08-learning.md), [rollout checklist](infrastructure/academy-rollout.md)) |
| 5 — Statistics & responsible play | 9–10 | Dashboard, limits, admin panel | Planned |
| 6 — QA & release | 11–12 | Testing, deployment, beta release | Planned |

### What works today

- **Accounts:** registration with 18+ confirmation and automatic sign-in, login, logout. Passwords
  are hashed with BCrypt and must be 12 characters to 72 UTF-8 bytes long, different from the email
  and the display name, and not on a list of common passwords.
- **Sessions:** server-side sessions in PostgreSQL (Spring Session JDBC) with an `HttpOnly` cookie.
  They end after 30 minutes of inactivity or 12 hours after sign-in. CSRF protection applies to
  every state-changing request.
- **Abuse protection:** throttling of failed logins and of registrations (`429` with
  `Retry-After`).
- **Roles:** `PLAYER` for everyone who registers. `ADMIN` only for an administrator created once
  from the environment. `/api/v1/admin/**` is reserved for administrators, but there are no admin
  endpoints yet.
- **Profile:** a protected `/profile` page to change the display name and choose up to 8
  educational interests.
- **Platform status:** a page and an endpoint showing backend, database and schema version.

Week 3 (on `main`, deployed to staging):

- **Virtual wallet:** every player gets a wallet with 1,000 virtual coins at registration, in the
  same transaction as the account; players who existed before receive theirs from a one-time
  migration (V7). Administrators have no wallet.
- **Immutable ledger:** every balance change is one append-only ledger entry; balances never go
  below 0 or above 2⁵³ − 1, and repeated operations (idempotency keys) never apply twice.
- **Read-only API for players:** `GET /api/v1/wallet` (balance) and `GET /api/v1/wallet/transactions`
  (history in pages). There is no endpoint that adds or removes coins. The wallet UI came
  with Week 5 (below).

### Week 4 (on `main`, deployed 2026-12-06)

Week 4 (PR #10) adds the European roulette backend. It uses Flyway V8 and V9:

- **Roulette engine:** single-zero wheel 0–36, each number drawn on the server with `SecureRandom`;
  five bet categories (straight number, red/black, even/odd, low/high, dozens) with standard payouts
  (35:1, 1:1, 2:1). Every bet has a house edge of 1/37 ≈ 2.7027 % (RTP 36/37 ≈ 97.2973 %).
- **`POST /api/v1/games/roulette/spins`:** players only, CSRF token and `Idempotency-Key` required;
  1–10 bets of 1–1,000 virtual coins. Stake, result, payout, round and bets are stored in one database
  transaction; a repeated request with the same key returns the original round without charging again
  ([API](docs/api.md#roulette-spin-post-apiv1gamesroulettespins)).
- **Ledger:** stakes and payouts appear in the wallet history as `ROULETTE_STAKE` and
  `ROULETTE_PAYOUT`; rounds and bets are append-only (V9).
- The roulette screen came with Week 5 (below); round history is part of Week 6.

### Week 5 (on `main`, deployed 2026-12-06)

Week 5 (PR #11, merged 2026-12-01) gives the frontend the player interface for the Week 3 wallet and
the Week 4 roulette backend
([plan](docs/plans/week-05.md); architecture: [§4](docs/architecture.md#4-frontend-structure)).

- **Player lobby and navigation:** players see Lobby · Roulette · Wallet and their balance in the
  header; `/roulette` and `/wallet` are for signed-in players only (administrators get a notice).
- **One shared balance:** every page shows the same server-confirmed balance; the browser never
  calculates it.
- **Wallet page (`/wallet`):** the balance and the transaction history, newest first, 20 entries per
  page with "Load older entries".
- **Roulette page (`/roulette`):** chips, the single-zero table with the five bet types, a bet slip,
  an explicit review step, and the result of each round as the server sent it. An "Odds and rules"
  panel explains the probabilities, payouts and the house edge of 1/37.
- **3D wheel (Three.js):** the wheel and the ball turn to the number the **server** drew, then the
  result is shown. It never decides a number (with "reduce motion" it shows the final position at
  once); without WebGL a still SVG wheel is shown instead.
- **Safe retries:** every spin has one `Idempotency-Key`. If the answer is lost, the spin stays
  "not confirmed" until the player presses **Retry spin**, which resends the same key and bets, so a
  round is never charged twice.
- **Older backends:** if the server has no roulette endpoint (a build from before Week 4), the roulette page says so and the wallet keeps working.
- **Accessibility and responsible presentation:** keyboard operation with managed focus, layouts from
  320 px, 44 px touch targets for the betting and history controls, wins and losses shown alike, no urgency or "play again" prompts.
  Lighthouse scores 100 for accessibility on both pages. A manual screen-reader test has not been
  performed: it is deferred to a later stage ([plan §16.9](docs/plans/week-05.md#169-screen-reader-test-deferred-merge-readiness-2026-11-26)).

Verified so far (final verification W5-10, 2026-11-25, local only; reviewed and approved): lint, typecheck,
533 frontend tests and the build; `./mvnw -o verify`; the Playwright suite 15/15 (W2-16 and a roulette
scenario); and the **real** Spring Boot backend and PostgreSQL with several bets, insufficient funds, an
offline browser, a backend stopped during a spin, lost answers, reloads, two players in one tab, and the
older Week 3 backend
([W5-10 record](docs/plans/week-05.md#167-w5-10-final-verification-2026-11-25),
[first run](docs/plans/week-05.md#165-first-real-local-integration-run-2026-11-25-accepted)).

### Visual redesign (on `main`, deployed 2026-12-06)

Merged into `main` with PR #13, after the Week 5 (#11) and Bulgarian-language (#12) branches
([plan](docs/plans/visual-redesign.md), [ADR-0007](docs/decisions/0007-visual-design-system.md),
[ADR-0008](docs/decisions/0008-threejs-roulette-renderer.md)):

- **Design system:** one source of design tokens (`theme/tokens.css`) with tested contrast, and the self-hosted Manrope font.
- **Restyled pages:** a new app shell, a lobby with game cards, and restyled sign-in, registration, profile and wallet pages.
- **Scene-based roulette:** betting, confirmation, spin and result.
- **3D wheel:** a procedural Three.js wheel replaces Phaser. It falls back to a still SVG wheel without WebGL.
- **Code splitting:** the pages behind the sign-in are loaded on demand.
- **Bundle (gzip):**
  - main JavaScript 113.6 kB (baseline 126.5 kB);
  - the wheel 140.7 kB (Phaser was 358.9 kB);
  - the 3D chunk loads only at "Review bets".
- **Not changed:** the backend, the REST contract, game rules, wallet behaviour and the meaning of the texts.
- **Verified locally (2026-12-01):**
  - lint, typecheck and the build;
  - 726 frontend tests;
  - Playwright 16/16;
  - every page in English and Bulgarian at 320–1440 px under the production CSP;
  - keyboard operation, reduced motion and the wheel's fallbacks.
- **Layout shift on a reload:** at most 0.053 on every page, for players and visitors.
- **Open:** the manual screen-reader test and a physical phone (not performed)
  ([record](docs/plans/visual-redesign.md#20-implemented-in-r7-and-r8-performance-and-final-verification-2026-11-30-to-2026-12-01-approved-with-corrections)).

### Deployed to staging

The public deployment (Render backend, Vercel frontend, Neon branch `staging`) serves API **0.13.0** with
schema **V16**, the same versions as `main` (`e81bcfa`). This was observed on 2026-12-29 with public read-only
requests; Vercel completed its deployment of `e81bcfa` on 2026-12-18. It includes the Academy, the legal pages
and account deletion, the preferences and the free balance restore.

- **No rollout record for V12–V16:** the last recorded rollout ended on 2026-12-11 with API 0.8.0 and V11
  ([record](infrastructure/production-rollout.md#14-rollout-record-2026-12-06-to-2026-12-11)). The restore point,
  the read-only database checks and the state of the documented [deployment blockers](docs/plans/legal-compliance.md#public-deployment-blockers)
  for the later deployment are not recorded.
- Both platforms are set to manual deployments (Render Auto-Deploy Off, Vercel automatic production builds
  ignored).

- **Public registration was closed** (`403 REGISTRATION_DISABLED`) at the last recorded check (2026-12-11), until decision D1 (Brevo click
  tracking and content retention) is taken; existing players confirm their address once before signing in.
- **B1 is temporarily mitigated, not resolved:** throttling uses Render's proxy address, shared by
  every client, because a visitor could choose the trusted client address through Vercel
  ([security task](docs/plans/security-b1-client-address.md)).

### Blackjack (branch `feature/blackjack`, not deployed)

- **`/blackjack`:** six decks shuffled on the server for every round, bets of 10–500 coins, Hit, Stand and Double
  Down, Blackjack pays 3:2, the dealer stands on 17. House edge about 1 % with optimal play
  ([calculation](docs/analysis/blackjack-house-edge.md)). No Split, Insurance or Surrender.
- An open round survives a refresh, a new sign-in and a backend restart. Lost answers and second tabs never draw,
  debit or pay twice ([plan](docs/plans/blackjack.md), [API](docs/api.md#blackjack-0140)). Flyway V17.
- The Privacy Policy has a new version (2026-12-29), so existing players must accept it before they play again.

### Week 6 (in progress on `main`)

- **Round history API (W6-1):** `GET /api/v1/games/roulette/history` lists the signed-in player's own
  rounds, newest first, in pages (`limit`, `cursor`); each round exactly as the spin returned it,
  with the balance after that round ([API](docs/api.md#roulette-history-get-apiv1gamesroulettehistory)).
  Flyway V10 adds the index for it. There is no screen for it yet (W6-2).
- **Preferences (W6-4, W6-5):** reduced motion (System / On / Off) and sound effects (off by default) on the
  profile page, stored per user (V14, V15).

### Email verification (done; deployed 2026-12-06 and 2026-12-11)

- Registration starts with the **email only**. The server emails a link; on its page the address owner
  chooses the display name, the password and the 18+ confirmation, and only then the account and its
  wallet exist. No step signs in: the user signs in afterwards ([API](docs/api.md#registration-with-email-verification-since-070),
  [ADR-0009](docs/decisions/0009-email-verification.md)).
- Players from before email verification confirm their address with a link and their current password
  before their next login; the bootstrap administrator is exempt. Flyway V11.
- Emails: `APP_EMAIL_PROVIDER=file` (default) writes them to `~/.online-casino-simulator/mail` instead of
  sending them; `brevo` sends them with Brevo (see [Email locally](#email-locally)).
- The link pages check their link read-only as soon as they open (API 0.8.0), so a used, expired or
  invalid link is reported before any form is filled in.
- Open: decision D1 (Brevo tracking; public registration stays closed until then) and the owner's
  remaining mailbox checks ([record](infrastructure/production-rollout.md#14-rollout-record-2026-12-06-to-2026-12-11)).

### Planned (later weeks)

Week 6: the round history screen and statistics ([status and order](docs/plans/week-06.md)). The manual
screen-reader smoke test is deferred to a later stage. Later: statistics and play limits (Week 9), the admin panel (Week 10), and
the release (Weeks 11–12). See the table above.

## Architecture at a glance

```
 Browser ──► React + TypeScript (Vite) ──/api/v1──► Spring Boot modular monolith ──► PostgreSQL
             renders server results only            common · auth · user · wallet   Flyway-managed
                                                    · game (learning ·              schema
                                                     responsibleplay · admin later)
```

- The backend is one deployable with explicit module boundaries, checked by ArchUnit.
- The API is **design-first**: [`openapi.yaml`](backend/src/main/resources/static/openapi.yaml) is
  the source of truth, and contract tests keep the code in sync with it.
- Authentication uses session cookies and CSRF tokens, with no tokens in browser storage.
- The backend is **authoritative** for every balance (Week 3) and, with the Week 4 roulette engine, for
  every game outcome and payout; the frontend only renders server-confirmed results.
- The interface is available in English (default) and Bulgarian (EN / BG switcher in the header, no
  extra dependency); only the chosen language is remembered, in `localStorage` (`casino.locale`).
  Details: [architecture §4.11](docs/architecture.md#411-interface-languages-english-bulgarian).

Details: [`docs/architecture.md`](docs/architecture.md).

## Tech stack

| Area | Technology |
|---|---|
| Backend | Java 21, Spring Boot 4.1, Spring Web MVC, Spring Security, Spring Session JDBC, Spring Data JPA (Hibernate 7), Bean Validation |
| Database | PostgreSQL 17 locally, 18 on Neon; Flyway migrations |
| API | Design-first OpenAPI 3.1 contract, springdoc-openapi / Swagger UI |
| Frontend | React 19, TypeScript 6, Vite 8, React Router 8, Tailwind CSS 4 |
| Testing | JUnit Jupiter, Mockito, Spring Security Test, Testcontainers, ArchUnit, JaCoCo, Vitest, React Testing Library, Playwright (local) |
| Tooling | Maven Wrapper (Maven 3.9), Docker Compose, GitHub Actions |
| Hosting (staging) | Vercel (frontend), Render (backend, Docker), Neon (PostgreSQL); final hosting decision in Week 12 (ADR-0007) |
| Game rendering | Three.js 0.187 (the 3D roulette wheel, procedural, with an SVG fallback; replaced Phaser 4 in the visual redesign, ADR-0008) |
| Later stages | Playwright in CI (Week 11) |

Exact versions and the reasons for them: [ADR-0002](docs/decisions/0002-technology-baseline.md).

## Repository layout

```
├── backend/                 Spring Boot application (Maven Wrapper: ./mvnw)
│   └── src/main/java/com/casino/<module>/   one package per module (common, auth, user, wallet, game)
├── frontend/                React + Vite single-page application
├── infrastructure/          Deployment runbooks: Neon read-only checks (neon/), Render (render/), Vercel (vercel/), Week 3 and Week 4 rollouts
├── docs/                    Architecture, API, database, plans, ADRs
├── .github/workflows/       CI pipeline
├── docker-compose.yml       Local PostgreSQL
└── .env.example             Template for the local configuration
```

---

## Getting started (Windows 11 + Git Bash)

The primary development environment is **Windows 11 with Git Bash**. All commands below are Git
Bash commands. On macOS and Linux they are the same, except for the `JAVA_HOME` path.

### Prerequisites

| Tool | Version | Check (Git Bash) |
|---|---|---|
| Git for Windows (includes Git Bash and `openssl`) | current | `git --version`, `openssl version` |
| JDK | 21 (e.g. Eclipse Temurin) | `"$JAVA_HOME/bin/java" -version` |
| Node.js + npm | Node ≥ 22.12; 24 LTS recommended ([`frontend/.nvmrc`](frontend/.nvmrc)) | `node --version`, `npm --version` |
| Docker Desktop (Docker Compose v2) | current | `docker info --format '{{.ServerVersion}}'`, `docker compose version` |

Maven does **not** need to be installed: the Maven Wrapper (`backend/mvnw`) downloads the pinned
version on first use.

### Startup order

| Step | Working directory | Command | Keeps running |
|---|---|---|---|
| 1. Configure once | repository root | `cp .env.example .env` + secret (below) | — |
| 2. Database | repository root | `docker compose up -d` | in the background |
| 3. Backend | `backend/` | `./mvnw spring-boot:run` | yes, terminal 1 |
| 4. Frontend | `frontend/` | `npm ci` (first time), then `npm run dev` | yes, terminal 2 |

Docker Desktop must be running before step 2. The frontend works without the backend, but every API
call then fails.

### 1. Java 21 for Git Bash

The Maven Wrapper needs `JAVA_HOME`. Without it, it stops with
`The JAVA_HOME environment variable is not defined correctly`. Add these two lines to `~/.bashrc`,
with the folder of **your** JDK 21 installation, then open a new Git Bash window:

```bash
export JAVA_HOME="C:/Program Files/Eclipse Adoptium/jdk-21.x.x-hotspot"   # your JDK 21 folder
export PATH="$JAVA_HOME/bin:$PATH"
```

Check it from `backend/` with `./mvnw -v`. The output must show `Java version: 21…`.

### 2. Configure the environment

```bash
cp .env.example .env
```

Then edit `.env` in an editor:

- Change `POSTGRES_PASSWORD`, and set `DB_PASSWORD` to the same value.
- Set the **required** throttling secret. This command writes a random value into `.env` without
  showing it:

  ```bash
  sed -i "s|^APP_SECURITY_THROTTLE_SECRET=.*|APP_SECURITY_THROTTLE_SECRET=$(openssl rand -base64 32)|" .env
  grep -c '^APP_SECURITY_THROTTLE_SECRET=.' .env    # prints 1 when a value is set
  ```

How the configuration is loaded:

- `.env` is **git-ignored** (`.gitignore`); only `.env.example` with placeholders is committed.
- Docker Compose reads `.env` from the repository root.
- The backend imports it itself (`spring.config.import` in
  [`application.yml`](backend/src/main/resources/application.yml)), when started from `backend/` or
  from the repository root. **Do not `export` or `source` the file**: the backend does not need it,
  and exported values would leak into every program started from that shell.
- Real environment variables override `.env`. A forgotten `export DB_URL=…` in `~/.bashrc` wins
  over the file.
- Write values without quotes and without spaces around `=`. The backend reads the file as Java
  properties and would keep the quotes.

All variables are listed in the [configuration reference](#configuration-reference).

### 3. Start the database

```bash
docker compose up -d     # PostgreSQL 17 on 127.0.0.1:${POSTGRES_PORT} (default 5432)
docker compose ps        # wait until STATUS shows "(healthy)"
```

The data is kept in the Docker volume `postgres-data` across restarts. `docker compose down` stops
the container and keeps the data.

**Check the port before starting the backend.** If another program already uses 5432, set
`POSTGRES_PORT` (e.g. `5434`) in `.env` **and** the same port in `DB_URL`. Never assume that whatever
listens on 5432 is this project's database: with the default `DB_URL` the backend would connect to it
and Flyway would try to migrate it. `docker compose ps` shows the port of this project's container.

### 4. Start the backend (http://localhost:8080)

```bash
cd backend
./mvnw spring-boot:run
```

On start-up Flyway applies pending migrations; the log ends with `Started CasinoSimulatorApplication`.
The first start of a build with the wallet applies V6 and V7 to your local database: every local player
account gets a wallet with 1,000 coins (once; [database.md](docs/database.md#v7-wallets-for-existing-players)).
A build of `main` since Week 4 also applies V8 (roulette ledger types) and V9 (roulette tables), and since
W6-1 V10 (an index for the round history), and the later migrations up to V16. Flyway
has no undo: they stay in your local database when you switch back to an older branch, and a build
without the roulette types cannot read the ledger entries of rounds played locally.
Stop it with `Ctrl+C`. In PowerShell or `cmd.exe` the wrapper is `mvnw.cmd` instead of `./mvnw`.

### 5. Start the frontend (http://localhost:5173)

```bash
cd frontend
npm ci          # first time and after dependency changes: installs exactly package-lock.json
npm run dev
```

Open **http://localhost:5173** (not `127.0.0.1`: only `http://localhost:5173` is an allowed origin,
see [Troubleshooting](#troubleshooting)). The Vite dev server proxies `/api/*` to the backend, so the
browser talks to a single origin.

In the browser:

- The home page shows the **Platform status**.
- **Create account** (`/register`) and **Sign in** (`/login`) use the real backend. Registration asks for
  the email only; open the link from the email (see [Email locally](#email-locally)) to choose the display
  name and password, then sign in.
- **My profile** (`/profile`, signed-in users only) edits the display name and the interests.
- After a page reload the session is restored from the cookie.

#### Email locally

By default (`APP_EMAIL_PROVIDER=file`) no email is sent: each one is written as a `.txt` and a `.html`
file to `~/.online-casino-simulator/mail` (Windows: `%USERPROFILE%.online-casino-simulatormail`;
`APP_EMAIL_FILE_DIR` changes it). Open the newest `.txt` file and copy the link into the browser. The
files contain secret links, are outside the repository and are deleted after 24 hours.

To send real emails with Brevo, put these lines into your **local** `.env` yourself (never commit them,
never paste the key anywhere else): `APP_EMAIL_PROVIDER=brevo`, `BREVO_API_KEY=…`,
`BREVO_SENDER_EMAIL=…`, `BREVO_SENDER_NAME=Online Casino Simulator`. Automated tests never use them.

#### Roulette and wallet (since Week 5)

These pages need a backend from `main` since Week 4
(schema V9 or later; `GET /api/v1/system/status` shows `schemaVersion`; `main` is at 16). Sign in as a **player** (a new account
from **Create account** starts with 1,000 virtual coins); administrators have no wallet.

1. **Lobby (`/`):** the balance card and the "European roulette" and "Wallet" cards. The header shows
   the balance and the links Lobby · Roulette · Wallet.
2. **Place bets (`/roulette`):** choose a chip (1–500 coins), then numbers or outside bets; each click
   adds the chip value. The bet slip lists the bets and the total stake (1–10 bets, 1–1,000 coins per
   bet, at most 10,000 in total). "Odds and rules" explains the chances and payouts.
3. **Review and confirm:** "Review bets" shows the exact bets, the total stake and your balance.
   **Confirm and spin** sends the bets once, with a new `Idempotency-Key` and the CSRF token
   (DevTools → Network shows both on `POST /api/v1/games/roulette/spins`).
4. **The result:** the server draws the number and settles the wallet. The 3D wheel then turns to
   exactly that number, and only after it stops the result appears: the number and colour, each bet's
   outcome and payout, the totals and the balance after the round. The header balance is the server's.
5. **Wallet history (`/wallet`):** the round appears as "Roulette stake" (and "Roulette payout" on a
   win), newest first, each with "Balance after". "Load older entries" pages back; "Refresh history"
   reloads.
6. **Unresolved spin:** if the answer is lost (for example the connection drops), the page shows
   **"Spin not confirmed"** and locks betting. **Retry spin** resends the same key and bets: if the
   server had already played the round it returns that round, without charging again. **Check balance**
   only reads the wallet. Nothing is retried automatically, also not after a reload in the same tab.

Against a backend without the roulette endpoint (an older build, such as the current staging backend)
the roulette page shows "Roulette is not available on this server yet"; the wallet page still works.

### 6. Optional: create the first administrator

Registration always creates a `PLAYER`. To get one `ADMIN` account, set **both** variables in `.env`
and start the backend once:

```properties
APP_BOOTSTRAP_ADMIN_EMAIL=admin@example.com
APP_BOOTSTRAP_ADMIN_PASSWORD=<12+ characters, not a common password>
```

How the bootstrap behaves:

- The password must meet the registration policy. With only one of the two variables set, or with
  invalid values, the backend does not start, and the error names the rule but never the value.
- An existing account with that email is never changed or promoted.
- **Remove both lines from `.env` after the first start.** The password is then only stored as a
  BCrypt hash.

### 7. Optional: use the Neon cloud database

The steps above use the local Docker database, and that stays the default. To run the backend
against the Neon staging branch instead:
- put the connection values into the git-ignored `.env.neon` (template
  [`.env.neon.example`](.env.neon.example));
- start the backend with `SPRING_PROFILES_ACTIVE=neon`.

TLS is always verified. Follow [docs/database.md → Neon](docs/database.md#neon) for the first
start: it covers the read-only pre-flight check, how the migrations are applied, and how to find
the tables in Neon Console.

### 8. Optional: build and run the backend image

The image that Render deploys can also be built locally (Docker Desktop running):

```bash
docker build -t casino-backend backend    # build context backend/, about 2–3 minutes
```

It contains no configuration. A container needs a database, the throttling secret and the
profiles at runtime, for example `SPRING_PROFILES_ACTIVE=render` with `DB_*` values for a test
database. Pass them with `--env-file` so values never appear on the command line. Deployment on
Render, its settings and the Free plan's limits are described in
[infrastructure/render/README.md](infrastructure/render/README.md).

### 9. Optional: the frontend as Vercel serves it

Vercel builds `frontend/` with [`vercel.json`](frontend/vercel.json): the same `npm run build`, plus a
rewrite of `/api/*` to the Render backend and a fallback to `index.html` for client-side routes.
Local development is unchanged: the Vite dev server proxies `/api` to `VITE_DEV_PROXY_TARGET`.

| Vercel setting | Value |
|---|---|
| Root Directory | `frontend` |
| Framework Preset | Vite (build, install and output come from `vercel.json`) |
| Node.js Version | 24.x |
| Environment Variables | none (`VITE_API_BASE_URL` stays unset: same origin) |

The backend must allow the exact Vercel origin in `APP_CORS_ALLOWED_ORIGINS`, otherwise sign-in
through the rewrite fails with `403 Invalid CORS request`. The steps, verification and limits
(Render Free cold starts versus Vercel's 120-second proxy timeout) are in
[infrastructure/vercel/README.md](infrastructure/vercel/README.md).

### Useful URLs

| URL | Purpose |
|---|---|
| http://localhost:5173 | Frontend (Vite dev server) |
| http://localhost:8080/api/v1/system/status | Platform status (backend, database, schema version) |
| http://localhost:8080/swagger-ui.html | Swagger UI: the API contract by default, plus the generated implementation view |
| http://localhost:8080/openapi.yaml | API contract, the source of truth ([`openapi.yaml`](backend/src/main/resources/static/openapi.yaml)) |
| http://localhost:8080/v3/api-docs | Specification generated from the code (verified against the contract by tests) |
| http://localhost:8080/actuator/health | Health check (`/liveness` and `/readiness` below it) |

---

## Testing

```bash
# Backend (from backend/)
./mvnw test        # unit, web slice and ArchUnit tests; no Docker needed
./mvnw verify      # + integration tests against a real PostgreSQL via Testcontainers (Docker must run)

# Frontend (from frontend/)
npm run lint
npm run typecheck
npm test           # Vitest + React Testing Library
npm run build
```

- The tests need **no `.env`**: integration tests start their own PostgreSQL container, and the
  throttling secret is random per test run.
- `./mvnw verify` also runs the API contract tests (`OpenApiContractTest`, `OpenApiContractIT`).
- CI ([`.github/workflows/ci.yml`](.github/workflows/ci.yml)) runs exactly these checks on every push
  to `main` and on every pull request.
- Test reports: `backend/target/surefire-reports/` (unit) and `backend/target/failsafe-reports/`
  (integration).
- **Coverage (JaCoCo):** `./mvnw verify` fails if `com.casino.wallet.service` (and, since Week 4,
  `com.casino.game.model` and `com.casino.game.service`) drops below 80 % lines or 70 % branches
  (measured: 100 % / 100 % for each).
- **Roulette randomness (since Week 4):** the deterministic tests run in every build; the statistical
  check of the real wheel is opt-in:
  `./mvnw test -Dtest=SecureRandomRouletteWheelStatisticsTest -Droulette.statistics=true`. Reports: `backend/target/site/jacoco/index.html`
  (unit + integration) and `backend/target/site/jacoco-unit/` (unit only).
- **Docker resources:** each cached Spring test context runs its own PostgreSQL container; at most 6
  are cached at a time (`backend/src/test/resources/spring.properties`). If other local Docker
  stacks use most of Docker's memory, a container can miss its start-up wait: stop them yourself
  before `./mvnw verify`, or give Docker Desktop more memory.

### Browser acceptance tests (Playwright)

The W2-16 acceptance scenarios and the administrator bootstrap check run in a real Google Chrome
against the real frontend, backend and PostgreSQL (`frontend/e2e/`). They are not part of
`npm test` or CI yet.

```bash
cd backend && ./mvnw -DskipTests package    # the tests start this jar
cd ../frontend && npm run test:e2e           # Docker running, JAVA_HOME set, Google Chrome installed
```

What the tests use:

- **Their own isolated stack:** a throwaway PostgreSQL container `casino-e2e-pg` on port 5441, the
  backend on 8091 and Vite on `127.0.0.1:5174`, with random secrets that are never printed. The
  bootstrap test restarts the backend with a throwaway administrator that exists only in that
  container. Your local
  database (`POSTGRES_PORT`), `.env` and dev servers on 8080/5173 are not used. The container and its data are
  removed afterwards.
- **The installed Chrome** (`channel: 'chrome'`), so no Playwright browser download is needed.
- **Real waits:** the session-expiry scenario waits for a real 1-minute idle timeout, and some tests
  restart the backend, so a run takes about 5 minutes.
- **Reports:** failures leave a screenshot and a trace in `frontend/test-results/`; the HTML report
  is in `frontend/playwright-report/` (`npx playwright show-report`). Both are git-ignored. Traces
  contain the disposable test passwords.
- **Week 5:** `e2e/w5-roulette.spec.ts` adds two roulette scenarios (a round with several bets
  checked against the database; a lost answer that is retried with the same key after a reload). The
  whole suite passed 15/15 on `feature/week-05-roulette-ui` (2026-11-25). The W5 scenario registers its
  players through the form: after W2-16 the fixture address has used its 10 registrations per hour
  ([record](docs/plans/week-05.md#167-w5-10-final-verification-2026-11-25)).

- **Blackjack:** `e2e/blackjack.spec.ts` adds four scenarios with real random cards (reload of an open round,
  double down, a lost deal and a lost action), checked against the ledger.

## Configuration reference

**Backend** variables are read from the environment or from `.env` (see
[`application.yml`](backend/src/main/resources/application.yml)). **Required** means that the
backend or Compose does not start without a value. Values of secrets belong only in `.env` locally
and in the hosting provider's secret store in production.

| Variable | Used by | Required | Default | Description |
|---|---|---|---|---|
| `POSTGRES_DB` / `POSTGRES_USER` / `POSTGRES_PASSWORD` | Docker Compose | **yes** | — | Database container settings; the password is a secret. They take effect only when the volume is created. |
| `POSTGRES_PORT` | Docker Compose | no | `5432` | Host port, bound to `127.0.0.1` only. Change `DB_URL` with it. |
| `DB_URL` | Backend | no | `jdbc:postgresql://localhost:5432/casino` | JDBC URL |
| `DB_USERNAME` / `DB_PASSWORD` | Backend | **yes** | — | Database credentials (password = secret) |
| `SPRING_PROFILES_ACTIVE` | Backend | no | none (local database) | `neon` connects to Neon ([database.md](docs/database.md#neon)); `render` adds the public HTTPS settings for Render ([runbook](infrastructure/render/README.md)), used as `neon,render` |
| `NEON_DB_HOST` / `NEON_DB_NAME` / `NEON_DB_USERNAME` / `NEON_DB_PASSWORD` | Backend with profile `neon`, `infrastructure/neon/readonly-query.sh` | **yes** with `neon` | — | Direct (non-pooler) Neon endpoint, database, role and password (secret). Only in the git-ignored `.env.neon` |
| `APP_SECURITY_THROTTLE_SECRET` | Backend | **yes** | — | **Secret.** Base64, at least 32 random bytes; HMAC key of the throttle counters ([database.md](docs/database.md#throttling-secret)) |
| `SERVER_PORT` | Backend | no | `8080` | HTTP port (also change `VITE_DEV_PROXY_TARGET`) |
| `PORT` | Backend with profile `render` | set by Render | `8080` | Port Render routes traffic to (10000 on Render) |
| `JDK_JAVA_OPTIONS` | Backend image | no | memory flags for 512 MB (see `backend/Dockerfile`) | JVM options of the container |
| `APP_CORS_ALLOWED_ORIGINS` | Backend | no | `http://localhost:5173`; empty with profile `render` | Comma-separated exact browser origins allowed to send unsafe requests. On Render: the exact Vercel production origin ([runbook](infrastructure/vercel/README.md#backend-setting-required-app_cors_allowed_origins)); never a wildcard or a preview origin |
| `APP_SESSION_COOKIE_NAME` | Backend | no | `SESSION` | Production: `__Host-SESSION` |
| `APP_SESSION_COOKIE_SECURE` | Backend | no | `false` | Production: `true` (HTTPS) |
| `APP_SESSION_COOKIE_SAME_SITE` | Backend | no | `lax` | `SameSite` of the session cookie |
| `APP_SESSION_TIMEOUT` | Backend | no | `30m` | Inactivity timeout of a session |
| `APP_SESSION_ABSOLUTE_TIMEOUT` | Backend | no | `12h` | Maximum session lifetime after sign-in |
| `APP_SECURITY_BCRYPT_STRENGTH` | Backend | no | `12` | BCrypt cost (at least 10) |
| `SERVER_FORWARD_HEADERS_STRATEGY` | Backend | no | `none` | `none` ignores `X-Forwarded-*`. `native` requires `SERVER_TOMCAT_REMOTEIP_INTERNAL_PROXIES`, and `framework` is rejected at start-up. |
| `SERVER_TOMCAT_REMOTEIP_INTERNAL_PROXIES` | Backend | with `native` only | — | Regular expression matching only the hosting platform's proxies (Week 12) |
| `APP_SECURITY_HTTPS_ONLY` | Backend | no | `false`; `true` with profile `render` | Behind a TLS-terminating proxy that redirects HTTP (Render): HSTS on every response and a `Secure` CSRF cookie, without trusting forwarded headers. Never `true` where plain HTTP reaches the backend |
| `APP_BOOTSTRAP_ADMIN_EMAIL` / `APP_BOOTSTRAP_ADMIN_PASSWORD` | Backend | no (both or neither) | empty = disabled | First administrator; password = secret; remove after the first start |
| `APP_REGISTRATION_ENABLED` | Backend | no | `true`; `false` with profile `render` | `false` closes registration (`403 REGISTRATION_DISABLED`); login is unaffected. Opening it on Render: [runbook](infrastructure/render/README.md#registrations-on-a-public-url) |
| `APP_WALLET_STARTING_BALANCE` | Backend | no | `1000` | Coins of a new player's wallet (1 … 2⁵³ − 1; an invalid value stops the start). Affects only wallets opened afterwards; V7 always used 1,000. Since Week 3 |
| `APP_WALLET_LOCK_TIMEOUT` | Backend | no | `5s` | Longest wait for a wallet's row lock (100 ms … 1 min); then `503`, nothing changed. Since Week 3; since Week 4 it also bounds the lock of a roulette spin |
| `VITE_API_BASE_URL` | Frontend build | no | empty (same origin) | Leave empty: the API is on the page's own origin (Vite proxy locally, Vercel rewrite on staging). A backend on another site would break cookie sign-in (ADR-0006) |
| `VITE_DEV_PROXY_TARGET` | Frontend dev server | no | `http://localhost:8080` | Target of the Vite `/api` proxy |

Frontend variables go into `frontend/.env.local` (git-ignored, template
[`frontend/.env.example`](frontend/.env.example)). Only `VITE_*` variables reach the browser, so
they must never hold secrets.

---

## Troubleshooting

The diagnostic commands below only read state; none of them prints secret values.

| Symptom | Cause and fix | Diagnose with |
|---|---|---|
| `error during connect` / `Cannot connect to the Docker daemon` | Docker Desktop is not running. Start it and wait until it reports "Engine running". | `docker info --format '{{.ServerVersion}}'` |
| Compose: `required variable POSTGRES_… is missing a value` | `.env` is missing, not in the repository root, or lacks that variable. | `ls -a` in the root shows `.env` |
| Container not `(healthy)`, or exits | See its log. | `docker compose ps`, `docker compose logs --tail 50 postgres` |
| `port is already allocated` (database) | Another service uses the port. Set `POSTGRES_PORT` (e.g. `5434`) in `.env` and the same port in `DB_URL`. | `netstat -ano \| grep LISTENING \| grep ':5432 '`, then `tasklist //FI "PID eq <pid>"` |
| `The JAVA_HOME environment variable is not defined correctly` | `JAVA_HOME` is not set in Git Bash. See [Java 21 for Git Bash](#1-java-21-for-git-bash). | `echo "$JAVA_HOME"`, `./mvnw -v` |
| Backend: `Missing throttling secret` / `Invalid throttling secret: …` | The secret is missing, not Base64, shorter than 32 bytes, or in quotes (the message names the reason, never the value). Generate it as in [step 2](#2-configure-the-environment). | `grep -c '^APP_SECURITY_THROTTLE_SECRET=.' .env` |
| Backend: `Connection to localhost:5432 refused` | The database is not running, or `DB_URL` has the wrong port. | `docker compose ps` |
| Backend: `password authentication failed for user` | `DB_USERNAME`/`DB_PASSWORD` differ from the credentials the volume was **created** with (changing `POSTGRES_PASSWORD` later has no effect on an existing volume). Put the original values back into `.env`, or change the password inside the database: `docker exec -it casino-postgres psql -U <user> -d <db>` and then `\password <user>`. | — |
| Backend: `Validate failed: Migrations have failed validation` | An applied migration file was changed. Restore it (`git diff backend/src/main/resources/db/migration`); changes always go into a new migration. | — |
| Backend: `Port 8080 was already in use` | Another instance is running. Stop it, or set `SERVER_PORT` and the same port in `VITE_DEV_PROXY_TARGET`. | `netstat -ano \| grep LISTENING \| grep ':8080 '` |
| Backend uses unexpected settings | It was not started from `backend/` or the repository root, so `.env` was not found, or an exported variable overrides `.env`. | `env \| cut -d= -f1 \| grep -E '^(DB_\|APP_\|SERVER_\|POSTGRES_)'` (names only) |
| Vite: `http proxy error … ECONNREFUSED` | The backend is not running, or `VITE_DEV_PROXY_TARGET` points to the wrong port. | `curl -s http://localhost:8080/api/v1/system/status` |
| Vite: `Port 5173 is already in use` | Another dev server is running; the port is fixed (`strictPort`). Stop the other one. | `netstat -ano \| grep LISTENING \| grep ':5173 '` |
| `403` with body `Invalid CORS request` | The page's origin is not in `APP_CORS_ALLOWED_ORIGINS`, e.g. the app was opened at `http://127.0.0.1:5173`. Use `http://localhost:5173`. On Vercel: set the exact production origin on Render; preview deployments are rejected by design. | browser address bar |
| Vercel: `502` / "The server is starting up…" | The Render Free backend was asleep and its start took longer than Vercel's 120 s proxy timeout. Wait a moment and try again. | `curl -s --max-time 150 <vercel-url>/api/v1/system/status` |
| `403 CSRF_TOKEN_INVALID` | Unsafe requests need the `XSRF-TOKEN` cookie value in the `X-XSRF-TOKEN` header. The SPA handles this; with curl or Swagger UI, call `GET /api/v1/auth/csrf` first and again after login, registration and logout ([api.md](docs/api.md#authentication-and-csrf-for-clients)). | browser DevTools → Network |
| `401 SESSION_EXPIRED` / signed out unexpectedly | The session ended after 30 min of inactivity or 12 h after sign-in, or the backend database was reset. Sign in again. | — |
| `429 TOO_MANY_ATTEMPTS` | Too many failed logins (5 per account and IP, 50 per IP in 15 min) or registrations (10 per IP and hour). Wait for `Retry-After`. | response header `Retry-After` |
| Integration tests: `Could not find a valid Docker environment` | Docker Desktop is not running. | `docker info --format '{{.ServerVersion}}'` |

**Resetting the local database** (`docker compose down -v`) deletes every local account and all data
in the volume. It is a last resort, not a routine fix.

---

## Limitations and next milestones

Limitations:

- Sessions of a user are not revoked automatically when their role or status changes; there is no
  feature for that yet (Week 10). The manual runbook is in
  [`docs/database.md`](docs/database.md#session-revocation-runbook).
- No password reset or MFA (post-MVP). Email verification is done; public registration stays closed
  until decision D1.
- Staging only: the Render Free backend spins down when idle, and its first request afterwards
  can take about 2 minutes (through Vercel possibly a `502`; try again). Throttling sees one shared
  proxy address for all clients, and login throttling has no limit per account alone (B1, temporarily
  mitigated; [security task](docs/plans/security-b1-client-address.md)). Not for real users yet (Week 12).

Next milestones:

- **Week 3:** virtual wallet with an immutable ledger and a starting balance on registration —
  done: merged (PR #9), deployed to staging and verified
  ([rollout record](infrastructure/wallet-rollout.md#rollout-record-2026-11-15)).
- **Week 4:** server-side European roulette engine (stakes and payouts through the wallet) —
  done: merged into `main` (PR #10), including the removal of the test-only ledger types
  `TEST_CREDIT`/`TEST_DEBIT` (release gate, Week 3 plan §7.13), and deployed on 2026-12-06. Plan:
  [`docs/plans/week-04.md`](docs/plans/week-04.md).
- **Week 5:** the roulette and wallet user interface — done: merged into `main` (PR #11), together with the
  Bulgarian language (#12) and the visual redesign (#13, which replaced the Phaser wheel), and deployed on
  2026-12-06; manual screen-reader test deferred, not performed
  ([`docs/plans/week-05.md`](docs/plans/week-05.md)).
- **Week 6:** the round history screen and statistics are open; sound and the reduced-motion setting are done
  ([`docs/plans/week-06.md`](docs/plans/week-06.md)).

## Documentation

- [Architecture](docs/architecture.md) — modules, layers, security, frontend, deployment checklist
- [API](docs/api.md) — conventions, authentication and CSRF, every implemented operation (incl. the wallet and the roulette spin)
- [Database](docs/database.md) — migrations (V1–V17) and where each is applied, tables incl. wallets, ledger and roulette rounds, read-only verification scripts, Neon, session revocation runbook
- [User scenarios](docs/user-scenarios.md)
- [Architecture decision records](docs/decisions/)
- [Week 2 implementation plan](docs/plans/week-02.md), [Week 3 implementation plan](docs/plans/week-03.md),
  [Week 4 implementation plan](docs/plans/week-04.md), [Week 5 implementation plan](docs/plans/week-05.md),
  [visual redesign](docs/plans/visual-redesign.md), [Week 6 status](docs/plans/week-06.md)
- Deployment: [Render](infrastructure/render/README.md), [Vercel](infrastructure/vercel/README.md),
  [Week 3 wallet rollout](infrastructure/wallet-rollout.md) (executed),
  [Week 4 roulette rollout](infrastructure/roulette-rollout.md) (superseded),
  [production rollout of Weeks 4–6 and email verification](infrastructure/production-rollout.md) (executed),
  [security task B1](docs/plans/security-b1-client-address.md) (open)

## Development workflow

One developer, no regular code reviewer:

- **`main` is the development branch.** Features, fixes and documentation are committed directly to it.
- **Separate branches only** for substantial experimental, risky or architectural changes. They are
  merged back with a merge commit; a pull request is optional.
- **Commits:** small and logically scoped (Conventional Commits).
- **Checks before every commit:**
  - backend: `./mvnw verify`;
  - frontend: `npm run lint`, `npm run typecheck`, `npm test`, `npm run build`;
  - Playwright locally when a user flow changes.

  CI runs the same checks on every push to `main`.
- **Pushes** to `main` only after the owner's approval. No history rewriting, no force-push.
- **Deployments:** none are automatic (Vercel production deployments off, Render Auto-Deploy Off).
  Every deployment and every cloud database migration needs the owner's explicit approval and follows
  the runbooks in [`infrastructure/`](infrastructure/README.md).

Tasks are tracked with GitHub Issues/Projects (Backlog → Ready → In Progress → Testing → Done).
