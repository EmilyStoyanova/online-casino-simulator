# Infrastructure

| Location | Contents | Stage |
|---|---|---|
| `neon/` | Read-only checks against a Neon branch, run with `readonly-query.sh` (psql in Docker, verified TLS, credentials from `.env.neon`, everything in a rolled-back `READ ONLY` transaction): `preflight.sql` before the first migration of an empty branch; `verify-migrations.sql` for the schema state (recognises V5 and V7–V11); `verify-wallets.sql` for the wallet invariants after V6/V7 ([docs/database.md](../docs/database.md#neon)); `verify-roulette.sql` for the round–ledger reconciliation at V9 (Week 4, [docs/database.md](../docs/database.md#roulette-rounds-and-bets-v9); not run against Neon yet). The three `verify-*` scripts are tested on PostgreSQL 17 and 18 (`MigrationCompatibilityIT`) | Deployment foundation, Weeks 3–4 |
| `render/` | Runbook for the backend staging service on Render: settings, environment variables, browser steps, verification, Free plan limits, public security configuration ([render/README.md](render/README.md)) | Deployment foundation |
| [`../backend/Dockerfile`](../backend/Dockerfile) | Backend image: multi-stage Maven build, Temurin 21 JRE (Alpine), non-root, pinned base images; build context `backend/` | Deployment foundation |
| `vercel/` | Runbook for the frontend staging project on Vercel: dashboard settings, the same-origin `/api` rewrite (`frontend/vercel.json`), the required backend CORS origin, cookie and header semantics, cold starts versus the proxy timeout, verification ([vercel/README.md](vercel/README.md)) | Deployment foundation |
| [`wallet-rollout.md`](wallet-rollout.md) | Runbook for the Week 3 wallet on staging (Flyway V6/V7 at Render start-up): preconditions, read-only preflight, Neon restore point, deploy, read-only checks, success/failure criteria, rollback. **Executed on 2026-11-15** with approval (rollout record at its top); kept as the template for later migrations | Week 3 |
| [`roulette-rollout.md`](roulette-rollout.md) | Runbook for the Week 4 roulette backend on staging (Flyway V7 → V9 at Render start-up): preconditions and approvals, read-only preflight at V7, restore point `staging-before-week-04`, manual deploy, Flyway V8/V9 behaviour, read-only checks with `verify-migrations.sql`, `verify-wallets.sql` and `verify-roulette.sql`, authentication/CSRF smoke checks, an optional approved spin with virtual coins, stop conditions and rollback limits. **Prepared in W4-09, not executed**; every shared-system step is marked APPROVAL REQUIRED | Week 4 |
| [`production-rollout.md`](production-rollout.md) | Runbook for bringing `main` (Weeks 4–6 and email verification, Flyway V7 → V11) to the public deployment: decisions, preconditions, new Render variables (Brevo, `APP_PUBLIC_BASE_URL`), Render outbound ranges in Brevo's authorized IPs, V8–V11 on Neon, execution order with approvals, click-tracking assessment, production end-to-end checklist, rollback additions, remaining blockers, local Brevo test record. Replaces the execution order of `roulette-rollout.md`, whose procedures it reuses. **Prepared on 2026-12-06, not executed** | Weeks 4–6 |
| final hosting decision | Production routing and hosting (ADR-0007) | 12 |

**Current state (observed 2026-12-29):** the public backend on Render serves API 0.13.0 with schema **V16** on Neon
`staging`, the same versions as `main` (`e81bcfa`); Vercel completed its deployment of that commit on
2026-12-18. Deployments are manual. The rollout of V12–V16 has **no record** in this repository (restore point,
read-only checks, closed blockers); the last record is
[production-rollout.md §14](production-rollout.md#14-rollout-record-2026-12-06-to-2026-12-11) (V11). According to
the records, Neon `production` is untouched.

## Postponed cloud rollout (2026-12-03)

> **Executed since then:** the rollout of V8–V11 ran on 2026-12-06 and 2026-12-11 with
> [production-rollout.md](production-rollout.md) (record in its §14). At its end the public deployment
> ran `99cd7db` (API 0.8.0, Neon `staging` at V11) with registration closed. Open: decision D1 (Brevo
> tracking) and B1, **temporarily mitigated, not resolved** (the trusted client address is switched
> off; [security task](../docs/plans/security-b1-client-address.md)). The text below is the plan as it
> was written on 2026-12-03.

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
far): `verify-migrations.sql` recognises it. **The rollout of V8–V11 now follows
[production-rollout.md](production-rollout.md)** (P3 updated there to V8–V11), which also covers:

- the new Render variables `BREVO_API_KEY` (restricted to transactional emails), `BREVO_SENDER_EMAIL`,
  `BREVO_SENDER_NAME` and `APP_PUBLIC_BASE_URL` (the HTTPS frontend origin); the backend does not start
  without them on the `render` profile;
- Render's outbound IP ranges of the service region added to Brevo's Authorized IPs (IP blocking
  stays on);
- the shared client address behind Render (B1): resolved in the code with an origin secret between
  Vercel and Render (§4.1); verified on the real path by the end-to-end check, part D;
- click tracking and content retention, including interception of a registration link before its
  legitimate use: confirmed on real emails; the owner decides (decision D1, §9; not accepted); until
  then a **blocker for public registration** (not for the rollout with registration closed);
- the **manual Brevo test**, done locally on 2026-12-05/06 (record in §13): requests accepted (`201`),
  emails delivered, registration and sign-in completed; still open: whether the tracking redirect keeps
  the `#token` fragment and the `text/plain` part, both checked in the production end-to-end test;
- existing staging players must verify their address before their next login (no account is verified
  automatically); the bootstrap administrator is exempt.

Local development infrastructure lives in the repository-root `docker-compose.yml` (PostgreSQL).
