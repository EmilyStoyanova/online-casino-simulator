# Infrastructure

| Location | Contents | Stage |
|---|---|---|
| `neon/` | Read-only checks against a Neon branch, run with `readonly-query.sh` (psql in Docker, verified TLS, credentials from `.env.neon`, everything in a rolled-back `READ ONLY` transaction): `preflight.sql` before the first migration of an empty branch; `verify-migrations.sql` for the schema state (recognises V5, V7, V8 and V9); `verify-wallets.sql` for the wallet invariants after V6/V7 ([docs/database.md](../docs/database.md#neon)); `verify-roulette.sql` for the round–ledger reconciliation at V9 (Week 4, [docs/database.md](../docs/database.md#roulette-rounds-and-bets-v9); not run against Neon yet). The three `verify-*` scripts are tested on PostgreSQL 17 and 18 (`MigrationCompatibilityIT`) | Deployment foundation, Weeks 3–4 |
| `render/` | Runbook for the backend staging service on Render: settings, environment variables, browser steps, verification, Free plan limits, public security configuration ([render/README.md](render/README.md)) | Deployment foundation |
| [`../backend/Dockerfile`](../backend/Dockerfile) | Backend image: multi-stage Maven build, Temurin 21 JRE (Alpine), non-root, pinned base images; build context `backend/` | Deployment foundation |
| `vercel/` | Runbook for the frontend staging project on Vercel: dashboard settings, the same-origin `/api` rewrite (`frontend/vercel.json`), the required backend CORS origin, cookie and header semantics, cold starts versus the proxy timeout, verification ([vercel/README.md](vercel/README.md)) | Deployment foundation |
| [`wallet-rollout.md`](wallet-rollout.md) | Runbook for the Week 3 wallet on staging (Flyway V6/V7 at Render start-up): preconditions, read-only preflight, Neon restore point, deploy, read-only checks, success/failure criteria, rollback. **Executed on 2026-11-15** with approval (rollout record at its top); kept as the template for later migrations | Week 3 |
| [`roulette-rollout.md`](roulette-rollout.md) | Runbook for the Week 4 roulette backend on staging (Flyway V7 → V9 at Render start-up): preconditions and approvals, read-only preflight at V7, restore point `staging-before-week-04`, manual deploy, Flyway V8/V9 behaviour, read-only checks with `verify-migrations.sql`, `verify-wallets.sql` and `verify-roulette.sql`, authentication/CSRF smoke checks, an optional approved spin with virtual coins, stop conditions and rollback limits. **Prepared in W4-09, not executed**; every shared-system step is marked APPROVAL REQUIRED | Week 4 |
| final hosting decision | Production routing and hosting (ADR-0007) | 12 |

**Current staging state:** Render (`https://online-casino-simulator.onrender.com`) runs the Week 3
build of `main` (manual deploy, Auto-Deploy Off). Vercel (`https://online-casino-simulator.vercel.app`)
has its automatic production deployments switched off (by the owner, before the Week 5, Bulgarian-language
and visual-redesign merges, PR #11–#13), so it still serves an earlier build. The Neon `staging` branch is at schema **V7** since the Week 3 rollout of
2026-11-15, and its V5 restore point `staging-before-week-03` is kept. Registration stays closed. Neon
`production` is untouched. The Week 4 roulette backend (V8/V9) is merged into `main` (PR #10) but
**not deployed**; its staging rollout waits for a separate approval ([roulette-rollout.md](roulette-rollout.md)).

## Postponed cloud rollout (2026-12-03)

The cloud rollout is postponed because the Neon account is temporarily unavailable. Nothing below has
been run. Development and testing continue on the local Docker PostgreSQL.

Pending, in this order, each with the owner's separate approval and following the existing runbooks
(their procedures and safety requirements are unchanged):

1. Manual Neon verification: the read-only preflight of [roulette-rollout.md §3](roulette-rollout.md#3-read-only-preflight-at-v7).
2. Creation of the restore point [`staging-before-week-04`](roulette-rollout.md#4-restore-point-staging-before-week-04).
3. Render backend rollout: a manual deploy of `main` ([roulette-rollout.md §5](roulette-rollout.md#5-deployment)).
4. Flyway V8/V9 on Neon `staging`, applied at that start-up, then the read-only checks
   ([§6](roulette-rollout.md#6-flyway-v8-and-v9-at-start-up), [§7](roulette-rollout.md#7-read-only-post-deployment-verification)).
5. A controlled frontend deployment on Vercel, only after the backend is verified
   ([vercel/README.md](vercel/README.md)).

If a migration after V9 reaches `main` before the rollout, precondition P3 and the preflight of
`roulette-rollout.md` are updated first. **This now applies:** V10 (W6-1, an index for the round history)
is on `main` since 2026-12-03, so the first Render start of `main` would apply V8, V9 and V10; P3 must
be updated for V10 before the rollout is executed (`verify-migrations.sql` already recognises V10).
**Also V11** (email verification, [ADR-0009](../docs/decisions/0009-email-verification.md); local only so
far): `verify-migrations.sql` recognises it. Before a deploy that contains V11, in addition:

- `APP_EMAIL_PROVIDER=brevo`, `BREVO_API_KEY` (restricted to transactional emails),
  `BREVO_SENDER_EMAIL`, `BREVO_SENDER_NAME` and `APP_PUBLIC_BASE_URL` (the HTTPS frontend origin) in
  Render's secret store; the backend does not start without them on the `render` profile;
- Render's outbound IP ranges of the service region added to Brevo's Authorized IPs (IP blocking
  stays on);
- the click-tracking exposure of link tokens resolved (ADR-0009, Consequences): a **blocker for any
  public deployment**;
- a separately approved **manual Brevo test** (pending; automated tests never contact Brevo): a local
  backend with `APP_EMAIL_PROVIDER=brevo`, the key only in the local `.env`, one address of the owner.
  It checks that Brevo accepts the request as sent (HTML and plain-text content together,
  `contactPixelTrackingConsent=false`; both are unverified against the live API), that the email
  arrives with both parts and the expected sender, whether the delivered hyperlink was rewritten by
  click tracking (the plain-text link must stay intact), and that the registration and verification
  links complete the flow in the browser;
- existing staging players must verify their address before their next login (no account is verified
  automatically); the bootstrap administrator is exempt.

Local development infrastructure lives in the repository-root `docker-compose.yml` (PostgreSQL).
