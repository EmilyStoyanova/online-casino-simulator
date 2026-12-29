# Rollout of `main` to the public deployment: Weeks 4–6 and email verification (V8–V11)

This runbook brings `main` (the commit that contains the client-address change of §4.1, with green CI)
to the public deployment that the other runbooks call **staging**:

```
Vercel https://online-casino-simulator.vercel.app ──/api──▶ Render https://online-casino-simulator.onrender.com ──▶ Neon branch `staging` (V7 → V11)
                                                                  └──▶ Brevo API (transactional emails)
```

**Status: executed** on 2026-12-06 (`e8963fd`, API 0.7.0, Neon `staging` V7 → V11) and 2026-12-11
(`99cd7db`, API 0.8.0, no migration); record in [§14](#14-rollout-record-2026-12-06-to-2026-12-11).
Public registration is **closed**. **B1 is temporarily mitigated, not resolved:** part D showed that
Vercel does not reliably overwrite `X-Forwarded-For`, so the trusted client address was switched off
on 2026-12-11 (§4.1); the permanent fix is the separate
[security task](../docs/plans/security-b1-client-address.md). Decision D1 is open.
**Later state:** on 2026-12-29 the public deployment served API 0.13.0 with schema V16. That later rollout is not
part of this record. The original preparation note follows.

**Prepared on 2026-12-06.** Blocker B1 (shared client address) was resolved in the code (§4.1); its behaviour on the
real Vercel–Render path is verified in §10 part D. Decision D1 is open. It replaces the execution order of [roulette-rollout.md](roulette-rollout.md) (V8/V9
only) and reuses that runbook's procedures and safety rules, which stay valid: read-only preflight,
restore point, manual deploy, stop conditions, rollback limits, and the "never" list of its §11. Neon
`production` and `staging-before-week-03` are never touched.

Every step marked **APPROVAL REQUIRED** needs the owner's explicit go-ahead when it is done; an
approval of one step does not cover the next. Steps marked **OWNER** are done by the owner in a
dashboard, because they involve secrets or account settings; nobody pastes a secret into a chat,
ticket, commit or shell command.

## Contents

1. [What changes](#1-what-changes)
2. [Decisions before the rollout](#2-decisions-before-the-rollout)
3. [Preconditions](#3-preconditions)
4. [Render environment variables](#4-render-environment-variables)
5. [Brevo: authorized IPs for Render](#5-brevo-authorized-ips-for-render)
6. [Migrations V8–V11 on Neon](#6-migrations-v8v11-on-neon)
7. [Execution order](#7-execution-order)
8. [URLs, CORS, HTTPS, cookies and email links](#8-urls-cors-https-cookies-and-email-links)
9. [Click tracking and content retention: risk](#9-click-tracking-and-content-retention-risk)
10. [Production end-to-end checklist](#10-production-end-to-end-checklist)
11. [Rollback](#11-rollback)
12. [Remaining blockers and limits](#12-remaining-blockers-and-limits)
13. [Local Brevo test record](#13-local-brevo-test-record)
14. [Rollout record (2026-12-06 to 2026-12-11)](#14-rollout-record-2026-12-06-to-2026-12-11)

## 1. What changes

| Layer | Today | After the rollout |
|---|---|---|
| Render backend | Week 3 build (API 0.4.0) | `main`: roulette (Week 4), round history (W6-1), email verification (API 0.7.0) |
| Neon `staging` | V7 | V11 (V8, V9, V10, V11 applied by Flyway at the first start) |
| Vercel frontend | Week 3/4 build | `main`: roulette UI, wallet, Bulgarian, redesign, email-verification pages |
| Brevo | used locally only | sends registration, verification and "account exists" emails from Render |
| Existing players | sign in with password | must confirm their address once (link + current password) before signing in; the bootstrap administrator is exempt |
| Client address for throttling | Render's proxy, shared by every client | the visitor's address for requests through Vercel (with the origin secret); the proxy's address for every other request (§4.1) |

## 2. Decisions before the rollout

| Id | Decision | Recommendation |
|---|---|---|
| D1 | Click tracking and content retention at Brevo (§9): accept the residual risk, including the interception of a registration link before its legitimate use, or not | **Open: the owner decides.** §9 states the risk and the options; nothing is accepted until the owner says so explicitly. Without acceptance, public registration stays closed |
| D2 | Registration during the rollout | Closed (`APP_REGISTRATION_ENABLED=false`); opened only for the approved end-to-end test (§10 part C) |
| D3 | Registration after the test | Closed until every check of §10 has passed (including part D, the client address) **and** D1 is decided |
| D4 | Target | The existing public stack above (Neon branch `staging`). A move to the Neon `production` branch is a separate decision (ADR-0007, Week 12) |

## 3. Preconditions

View-only checks; if one does not hold, stop. P1–P10 of
[roulette-rollout.md §2](roulette-rollout.md#2-preconditions-and-approvals) apply, with these changes:

| # | Check | How |
|---|---|---|
| P0 | **The Neon account is accessible again** (the reason for the postponement on 2026-12-03) | Neon Console |
| P1′ | The deploy commit (with §4.1) is on `main` with green CI | GitHub Actions |
| P3′ | `main` contains exactly V1–V11, and V1–V7 are byte-for-byte those on staging | `git diff --name-status b07e656 <deploy commit> -- backend/src/main/resources/db/migration` prints exactly four lines: `A …/V8__…`, `A …/V9__…`, `A …/V10__…`, `A …/V11__…` (true for `05deeed`, checked 2026-12-06) |
| P7′ | Render: no wallet overrides; the variables of §4 are present ("Save only", §7 step 3) | Render → Environment (view only) |
| P11 | Render outbound ranges authorized in Brevo (§5) | Brevo → Security → Authorized IPs (view only) |
| P12 | `APP_CORS_ALLOWED_ORIGINS` = `https://online-casino-simulator.vercel.app` exactly | Render → Environment (view only) |
| P13 | The Vercel deployment for the deploy commit exists as *Canceled by Ignored Build Step* (it is redeployed deliberately in step 9) | Vercel → Deployments |
| P14 | The origin secret is set in **both** places (§4.1): Vercel `ORIGIN_SECRET` (Production) and Render `APP_SECURITY_ORIGIN_SECRET` | Vercel → Settings → Environment Variables; Render → Environment (names only) |

## 4. Render environment variables

Unchanged (keep as they are; values never shown): `SPRING_PROFILES_ACTIVE=neon,render`,
`NEON_DB_HOST`, `NEON_DB_NAME`, `NEON_DB_USERNAME`, `NEON_DB_PASSWORD` (secret),
`APP_SECURITY_THROTTLE_SECRET` (secret), `APP_REGISTRATION_ENABLED=false`,
`APP_CORS_ALLOWED_ORIGINS` (P12).

**New (OWNER, Render → service → Environment, "Save only"):**

| Variable | Value | Secret | If missing |
|---|---|---|---|
| `BREVO_API_KEY` | The existing restricted Brevo API key (`xkeysib-…`), typed or pasted only into Render | **yes** | the backend refuses to start (`APP_EMAIL_PROVIDER=brevo requires BREVO_API_KEY`) |
| `BREVO_SENDER_EMAIL` | The existing verified sender address | no, but personal | refuses to start |
| `BREVO_SENDER_NAME` | e.g. `Online Casino Simulator` (no quotes) | no | refuses to start |
| `APP_PUBLIC_BASE_URL` | `https://online-casino-simulator.vercel.app` (no path, no trailing slash) | no | refuses to start (`render` has no default; `http` is refused) |
| `APP_SECURITY_ORIGIN_SECRET` | The origin secret of §4.1 (the same value as Vercel's `ORIGIN_SECRET`). **Removed on 2026-12-11 (B1 mitigation); do not set it again** until the [security task](../docs/plans/security-b1-client-address.md) is done | **yes** | starts; every client keeps the proxy's shared address (B1 not resolved) |

Optional: `APP_EMAIL_PROVIDER=brevo` (already the default of the `render` profile; `file` is refused
there).

Do **not** set: `APP_EMAIL_FILE_DIR`, `APP_EMAILVERIFICATION_TOKENTTL` (the emails and the
check-email page both say 24 hours), `SERVER_FORWARD_HEADERS_STRATEGY` (stays `none`: the origin
secret replaces the forwarded-header procedure of
[render/README.md → Client address](render/README.md#client-address)).

Use **"Save only"**, not "Save and deploy": the variables are read by the new build in step 7. The
running Week 3 instance ignores them.

### 4.1 Client address behind Vercel and Render (B1)

> **Switched off on 2026-12-11; B1 is temporarily mitigated, not resolved.** On the real path, Vercel
> passed a client-supplied `X-Forwarded-For` through as the **left-most** entry in roughly half of the
> requests (varying from request to request inside Vercel's network, also on one edge address). With a
> valid secret the backend trusted that entry, so a visitor could choose the client address and escape
> every per-IP limit (§10 part D, §14). Mitigation: `APP_SECURITY_ORIGIN_SECRET` removed from Render,
> so every request uses the proxy's shared address again (the behaviour before B1). The design below is
> kept as the record of what was deployed; it must not be re-enabled. The permanent fix (verified proxy
> chain, account-based login throttling, production regression tests first) is the separate
> [security task](../docs/plans/security-b1-client-address.md).

Throttling keys on `request.getRemoteAddr()`. Behind Render that is Render's proxy, the same for every
client, so the per-IP limits were global. The fix keeps every limit and every call site unchanged and
only changes which address `getRemoteAddr()` returns, in one filter that runs before everything else
(`TrustedProxyClientAddressFilter`):

```
Browser ─▶ Vercel rewrite ─────────────▶ Cloudflare/Render proxy ─────────▶ Spring Boot
           sets X-Origin-Secret (set op)   appends to X-Forwarded-For        secret valid → left-most X-Forwarded-For
           overwrites X-Forwarded-For                                       otherwise     → TCP peer (as before)
           with the visitor's address
Direct ───────────────────────────────▶ Cloudflare/Render proxy ─────────▶ no/wrong secret → TCP peer (shared)
```

- **Trust anchor:** the header `X-Origin-Secret`, set by a `routes` transform in
  [`frontend/vercel.json`](../frontend/vercel.json) from the Vercel environment variable `ORIGIN_SECRET`
  (Vercel's documented way to restrict an origin to Vercel traffic). The `set` operation replaces any
  value a visitor sends, so only requests that passed through the rewrite carry the right value. The
  comparison is constant-time (SHA-256 digests); the header is hidden from the application afterwards
  and never logged.
- **Client address:** Vercel documents that it overwrites `X-Forwarded-For` with the visitor's public
  address and does not forward client-supplied values; Render's proxy appends to the header. With a
  valid secret the **left-most** entry is therefore Vercel's value. It must be an IP literal (no host
  name, port or zone id), otherwise the TCP peer is used. IPv6 addresses are keyed by their /64 network.
- **Everything else** (no or a wrong secret, for example requests sent to Render directly with forged
  headers) keeps the TCP peer. Such requests can only share the proxy's bucket among themselves; they
  can neither choose an address nor touch the limits of visitors coming through Vercel.
- **Off by default:** without `APP_SECURITY_ORIGIN_SECRET` (local development, tests) nothing changes.
  If Vercel does not send the header (variable missing there), the backend falls back to the shared
  address: safe, but B1 is then not resolved (detected by §10 part D).
- **Tests:** `TrustedProxyClientAddressFilterTest` (secret handling, rotation, forged and malformed
  headers, IPv6 /64, hidden header, weak secrets refused) and `TrustedProxyThrottlingIT` (real HTTP with
  the `render` profile: twenty forged addresses without or with a wrong secret share one limit; through
  the proxy, one blocked visitor does not block another; one IPv6 /64 shares a limit). `RenderProxyIT`,
  `ClientAddressIT` and `VercelProxyIT` pass unchanged.

**Create and set the secret (OWNER),** without displaying it, in Git Bash:

```bash
openssl rand -hex 32 | tr -d '\n' | clip
```

1. Vercel → project → Settings → **Environment Variables** → add `ORIGIN_SECRET`, environment
   **Production** only, mark it *Sensitive*, paste. It takes effect with the next deployment (step 9).
2. Render → service → Environment → add `APP_SECURITY_ORIGIN_SECRET`, paste the same value, **Save only**.
3. Copy something else to clear the clipboard.

**Rotation:** set Render to `old,new` (comma-separated) and deploy, change Vercel's `ORIGIN_SECRET` to
`new` and redeploy, then set Render to `new` and deploy. A suspected leak is handled the same way.

## 5. Brevo: authorized IPs for Render

Brevo blocks API calls from unknown addresses ("Block unknown IP addresses" stays on). Render sends
outbound traffic from **fixed ranges per region**, shared by all Render services in that region
(Frankfurt for this service):

1. **OWNER:** Render Dashboard → the service → **Connect** → **Outbound** → copy the listed CIDR
   ranges (Render replaced all regional ranges on 2025-10-27; use only what the dashboard shows).
2. **OWNER:** Brevo → Security → **Authorized IPs** → add each range as *IPv4 range (CIDR)*. This adds
   entries; the blocking policy and every other Brevo setting stay unchanged.
3. Optionally remove the home address that was authorized for the local test once it is no longer
   needed (home addresses change; the local backend gets `401` again after a change, as seen on
   2026-12-06).

Consequence: any Render service in Frankfurt passes Brevo's IP check; the restricted API key remains
the actual credential. Fully exclusive addresses need Render dedicated IPs (Pro workspace, cost).

## 6. Migrations V8–V11 on Neon

| | V8 | V9 | V10 | V11 |
|---|---|---|---|---|
| Change | replaces two checks on `wallet_transactions` | `roulette_rounds`, `roulette_bets`, append-only triggers | one index on `roulette_rounds` (empty at that moment) | nullable `users.email_verified_at`; tables `email_verification_tokens`, `email_outbox` |
| Rows written | none | none | none | none (no account is verified) |
| Locks | short `ACCESS EXCLUSIVE` on `wallet_transactions` (few rows) | new objects only | the new, empty table | short `ACCESS EXCLUSIVE` on `users` for a metadata-only column add |

- Each migration is its own transaction; a failed one is rolled back and retried at the next start.
- Flyway validates V1–V7 checksums first (P3′), runs before the web server accepts requests, and
  its advisory lock prevents parallel migration (direct endpoint, no `-pooler`).
- Tested from V7 with data on PostgreSQL 17 and 18 (`MigrationCompatibilityIT`); not yet on Neon.
- **The Week 3 instance that keeps serving during the deploy** uses `ddl-auto: validate`, which
  ignores the extra column and tables of V10/V11; its compatibility with V9 is verified locally
  ([roulette-rollout.md §6](roulette-rollout.md#6-flyway-v8-and-v9-at-start-up)), with V10/V11 it
  is expected (additive changes only) but not run.
- Read-only checks: [`verify-migrations.sql`](neon/verify-migrations.sql) recognises V5–V11;
  `verify-wallets.sql` and `verify-roulette.sql` are unchanged.

Expected Render log at the first start:

```
The following 2 profiles are active: "neon", "render"
Registration is closed (APP_REGISTRATION_ENABLED=false): POST /api/v1/auth/register answers 403
Current version of schema "public": 7
Migrating schema "public" to version "8 - add roulette wallet transaction types"
Migrating schema "public" to version "9 - create roulette rounds"
Migrating schema "public" to version "10 - index roulette rounds history"
Migrating schema "public" to version "11 - create email verification"
Successfully applied 4 migrations to schema "public", now at version v11 (execution time …)
Started CasinoSimulatorApplication
```

Stop (Suspend, A6) on an empty schema, a current version other than 7, or other migrations.

## 7. Execution order

| Step | What | Who | Approval |
|---|---|---|---|
| 1 | Decisions D1–D4 (§2) | owner | — |
| 2 | Brevo authorized IPs for Render (§5) | OWNER | yes |
| 3 | Origin secret in Vercel and Render (§4.1); Render variables of §4 with "Save only"; check P7′, P12, P14 | OWNER | yes |
| 4 | Read-only preflight at V7: `verify-migrations.sql`, `verify-wallets.sql`, baseline counts ([roulette-rollout.md §3](roulette-rollout.md#3-read-only-preflight-at-v7)) | owner or assistant, with `.env.neon` | yes (reads Neon) |
| 5 | Restore point `staging-before-week-04` from the current V7 state ([§4](roulette-rollout.md#4-restore-point-staging-before-week-04)) | OWNER | **A1** |
| 6 | Quiet window starts; nobody uses staging | owner | — |
| 7 | Render → Manual Deploy → the deploy commit; watch the log (§6) | OWNER | **A3** (migrates Neon) |
| 8 | Read-only checks at V11: `verify-migrations.sql` (`V11: email verification`, `unexpected_tables` 0), `verify-wallets.sql` and `verify-roulette.sql` (all 0), §10 part A | owner or assistant | yes (reads Neon) |
| 9 | Vercel → Deployments → the canceled deployment of the **same commit** → Redeploy with "Use project's Ignore Build Step" **cleared**; check the deployed commit SHA | OWNER | yes |
| 10 | §10 part B (existing player verification) | owner | **A4** |
| 11 | §10 part C (temporary registration; registration closed again at its end) | owner | yes (env change + deploy, twice) |
| 12 | §10 part D (client address on the real path) | owner | yes (sends throttled requests) |
| 13 | Rollout record and documentation updates ([roulette-rollout.md §12](roulette-rollout.md#12-after-the-rollout); ADR-0009 only after decision D1) | assistant | commit/push approval |

Steps 7 and 9 follow each other closely: between them the old frontend talks to the new backend, which
shows existing players a generic error at sign-in instead of the "confirm your address" offer, and
does not yet send the origin secret (those requests keep the shared address, as today).

Public registration stays closed after step 11 until parts A–D have passed and D1 is decided (D3).

## 8. URLs, CORS, HTTPS, cookies and email links

| Item | Configuration | Verified by |
|---|---|---|
| Email links | `https://online-casino-simulator.vercel.app/complete-registration#token=…` and `/verify-email#token=…`; the base URL is checked at start-up (absolute `https` origin, no path) | `VerificationLinksTest`, start-up validation |
| SPA routes | `vercel.json` sends every path except `/api/*` and `/assets/*` to `index.html`, so both link paths load the app (after step 9) | §10 B3 |
| Token handling | in the fragment only: never in a request line, server log or `Referer` (`Referrer-Policy: same-origin` too); the page removes it from the address bar and sends it only in a `POST` body with CSRF | E2E `email-verification.spec.ts`, §10 B3 |
| HTTPS | Render terminates TLS; `app.security.https-only` sends HSTS and makes `XSRF-TOKEN` `Secure`; Vercel serves `*.vercel.app` over HTTPS | §10 A |
| Session cookie | `__Host-SESSION`, `Secure`, `HttpOnly`, `SameSite=Lax`, `Path=/`, first-party through the rewrite | §10 A, `VercelProxyIT` |
| CORS | exactly the Vercel production origin (P12); preview origins and wildcards never | §10 A |
| CSP | unchanged; the new pages load no external resource | §10 A |
| `vercel.json` | now `routes` instead of `rewrites`/`headers` (only routes can set a request header); the same paths, destinations and response headers, plus the origin-secret transform on `/api/*` | `vercelConfig.test.ts`, §10 A |

## 9. Click tracking and content retention: risk

**Decision D1 is open.** This section states the risk; it does not accept it.

**What was observed** (2026-12-06, the real account, §13):
- Brevo rewrites every HTML hyperlink to its tracking redirector (`…sendibt*.com/tr/cl/…`). The
  redirector must store the full destination, including the `#token=…` fragment, to redirect to it,
  and it does so when the email is sent, whether or not anyone clicks. A click passes the link through
  Brevo again (the redirect response contains it).
- The link printed as text is not rewritten; no open-tracking pixel is added.
- Brevo keeps the sent content, including the link, for its log retention period (not changed). The
  stored content **was retrieved through the API with the same restricted key** that the backend uses
  (`GET /v3/smtp/emails/{uuid}`).
- Brevo documents no per-message switch for click tracking; account-level changes are excluded by
  decision.

**Who can obtain a live link besides the recipient:**
1. anyone who holds the Brevo API key (it is in Render and in the owner's local `.env`);
2. anyone with access to the Brevo account;
3. Brevo itself, its tracking infrastructure and logs, or an attacker who compromises them;
4. as with every emailed link: the recipient's mail provider and anyone with access to the mailbox
   (outside this assessment).

**Interception before legitimate use (registration links).** Whoever obtains a registration link in
the 24 hours before the address owner uses it can open it first and complete the registration with
their own display name and password. Then:
- an account exists for the owner's address, controlled by the interceptor, with its own 1,000-coin
  wallet; the interceptor can sign in and play with virtual coins under that address;
- the owner's link answers "Link already used"; registering again only sends "You already have a
  profile"; the owner cannot sign in and, without a password reset (L4), needs an administrator;
- the interceptor gains no access to any other account, no real money and no data beyond the address
  itself; every other link of that address is consumed at the same moment.

**Verification links** (existing accounts) cannot be misused this way: confirming also requires the
account's current password, and no session is ever created from a link. **"Account exists"** emails
contain no token.

**Controls already in place:** 256-bit tokens stored only as SHA-256; single use; 24 h lifetime; all
links of an address consumed at the first use; token only in the fragment, sent only in a `POST` with
CSRF; opening a link changes nothing; at most 5 emails per address and hour; the owner sees a used link.

**Options** (none applied; each needs the owner's decision):

| Option | Effect on the risk | Cost |
|---|---|---|
| Accept as residual risk (D1) | none; documented in ADR-0009 | — |
| Shorter link lifetime (`APP_EMAILVERIFICATION_TOKENTTL`, whole hours) | shrinks the 24 h window | the "24 hours" text of the check-email page must change too; slow mail fails more often |
| Link as text only, no hyperlink | removes only the redirector path; Brevo still stores the content | worse usability (copy, or rely on the mail client's autolinking); a code change |
| A Brevo key that may send but not read logs, if Brevo offers that permission | removes vector 1 for a leaked key | a key change; to be checked in Brevo |
| Account-level tracking off on request, or another provider | removes the redirector path | excluded by the current constraints |

Until D1 is decided, public registration stays closed (D3). The rollout itself (registration closed,
existing players verify with their password) is not affected by this risk.

## 10. Production end-to-end checklist

`B=https://online-casino-simulator.onrender.com`, `F=https://online-casino-simulator.vercel.app`.
Record status codes, counts and yes/no only; never cookies, tokens, full links or addresses.

**A. Read-only (after step 7, again after step 9)**

- [ ] `curl -s --max-time 300 $B/actuator/health/readiness` → `{"status":"UP"}` (allow for a cold start)
- [ ] `curl -s $B/api/v1/system/status` → `"schemaVersion":"11"`
- [ ] `curl -s $B/openapi.yaml | grep -m1 'version:'` → `0.7.0` (Render directly: on Vercel this path is an SPA route)
- [ ] Security regressions of [render/README.md → Verify after a deploy](render/README.md#verify-after-a-deploy): HSTS, cookie flags, CORS `403` for a foreign origin, Swagger `404`, actuator `401`, registration probe `403 REGISTRATION_DISABLED`
- [ ] Authentication and CSRF smoke checks of [roulette-rollout.md step 11](roulette-rollout.md#step-11-api-smoke-checks-authentication-and-csrf-read-only-for-data)
- [ ] `$F/complete-registration` and `$F/verify-email` (without a fragment) load the app and say the link is missing or invalid, not a 404 (after step 9)
- [ ] Render log: no `ERROR`; no email address, token or key in any line

**B. Existing player (A4: writes a session, a token and an outbox row)**

1. [ ] Sign in at `$F/login` as the existing staging player → "confirm your address" message with a button to send a link (`403 EMAIL_NOT_VERIFIED`, only after the right password)
2. [ ] Send the link → Render log `Brevo accepted an email (HTTP 201)` and `Outbox email … sent (verification-link)`; the email arrives (inbox or spam), sender as configured (Brevo shows a `brevosend.com` address without a custom domain)
3. [ ] Open the link with the **button** (through the tracking redirect) → `/verify-email` with the fragment already removed from the address bar; confirm with the current password → success, no session yet. This also proves that the redirector keeps the fragment
4. [ ] Sign in → home page with balance; wallet history and roulette work; one spin is optional (point of no return for an application rollback, [roulette-rollout.md §8](roulette-rollout.md#8-functional-spin-test-separate-approval))
5. [ ] Open the same link again → "Link already used"
6. [ ] Gmail "Show original": a `text/plain` and a `text/html` part

**C. New registration (temporary; APP_REGISTRATION_ENABLED=true, Save and deploy; afterwards back per D3)**

1. [ ] `$F/register` with an owner alias (e.g. `name+casino-prod@gmail.com`) → "Check your email"; Render log `HTTP 201`
2. [ ] After the cooldown, "Send a new link" → a second email arrives
3. [ ] Open the **first** link → complete registration (display name, password, 18+) → "Your account is ready"; sign in → 1,000 coins
4. [ ] Open the first link again and then the second → both "Link already used"
5. [ ] Register the same alias again → no new link; an "already have a profile" email arrives instead
6. [ ] Brevo → Transactional → Logs: every message `delivered`; click events present (confirms the rewrite is active, §9)
7. [ ] Read-only outbox check, counts only:

   ```sql
   SELECT state, kind, count(*), max(attempts) FROM email_outbox GROUP BY 1, 2 ORDER BY 1, 2;
   ```

   run as `bash infrastructure/neon/readonly-query.sh` with that statement on standard input:
   every row `SENT`, none `PENDING` or `FAILED`.
8. [ ] Set `APP_REGISTRATION_ENABLED` back to `false` (Save and deploy, D3); the registration probe answers `403` again

**D. Client address on the real path (after part C, with registration closed again)**

Resend requests for unknown addresses send no email while registration is closed, but they count
towards the limit of 20 resend requests per client address and hour. This part uses up that limit for the network it runs from
for up to an hour, so it runs last. In Git Bash:

```bash
F=https://online-casino-simulator.vercel.app
J=$(mktemp); curl -s -c "$J" -o /dev/null $F/api/v1/auth/csrf; T=$(awk '$6=="XSRF-TOKEN"{print $7}' "$J")
probe() {  # $1 = forged address
  curl -s -o /dev/null -w '%{http_code} ' -b "$J" -H "X-XSRF-TOKEN: $T" -H 'Content-Type: application/json' \
    -H "X-Forwarded-For: $1" -H "X-Real-IP: $1" -H "X-Origin-Secret: forged-$1" \
    -d "{\"email\":\"probe-$RANDOM$RANDOM@example.com\",\"language\":\"en\"}" "$F/api/v1/auth/email-verification/resend"
}
for i in $(seq 1 21); do probe 198.51.100.$i; done; echo
rm -f "$J"
```

1. [ ] Through Vercel with a different forged address, and a forged secret, in every request: twenty
   `202`, then `429`. The forged values did not create new identities, and Vercel replaced the forged
   secret.
2. [ ] Right after it, the same script from a **second network** (for example a phone hotspot): `202`
   at first. The first network's limit is its own, not a shared one (B1 resolved).
3. [ ] Render log: `Requests with a valid X-Origin-Secret (the Vercel rewrite) use the left-most
   X-Forwarded-For entry` at start-up; no `ERROR`.

Stop conditions:
- step 1 never answers `429`: forged addresses reach the backend as client addresses (Vercel did not
  overwrite `X-Forwarded-For`). Remove `APP_SECURITY_ORIGIN_SECRET` in Render and deploy (back to the
  shared address, safe), then investigate with the access-log diagnostic of
  [render/README.md → Client address](render/README.md#client-address);
- step 2 answers `429` at once: every visitor still shares one address (Vercel does not send the
  secret, or the values differ). Check `ORIGIN_SECRET` in Vercel and redeploy the frontend.

**Not tested live (covered by integration tests):** link expiry after 24 h
(`RegistrationIT.unknownExpiredAndOtherPurposeLinksAreInvalid`), parallel use of one link
(`EmailVerificationIT.concurrentConfirmationsVerifyOnceAndNeverCreateASession`), throttling
(`EmailVerificationIT.resendIsThrottledPerAddressForEveryAddressAndPerClient`), Brevo error handling
(`BrevoEmailSenderTest`, `EmailOutboxWorkerIT`).

## 11. Rollback

[roulette-rollout.md §11](roulette-rollout.md#11-rollback-and-recovery) applies, with these additions:

- **V10/V11 failed:** the schema stays at V9/V10; the old instance keeps serving; fix forward.
- **Application rollback to the Week 3 build** after V11 (no round played): expected to work
  (additive schema; not run on V11). Email verification is then off again; outbox rows wait unsent.
- **Brevo misbehaves** (rejections, quota): emails stay `PENDING` and are retried for at most 24 h, then
  `FAILED`; nothing else is affected. Fix the cause (IPs, key, quota); no deploy needed for IP changes.
- **Database restore** to `staging-before-week-04` also removes V8–V11 and every account, token and
  outbox row created since; the next deploy applies V8–V11 again.

## 12. Remaining blockers and limits

| # | Item | Severity | Resolution |
|---|---|---|---|
| B1 | Shared client address: per-IP limits are global behind Render | **Temporarily mitigated, not resolved** (2026-12-11): the trusted client address of §4.1 failed part D (a forged `X-Forwarded-For` chose the address) and is switched off; all clients share the proxy's address again, which is safe against spoofing but lets one visitor exhaust a limit for everyone | separate [security task](../docs/plans/security-b1-client-address.md) |
| B2 | Click tracking and content retention at Brevo, including interception of a registration link before its legitimate use (§9) | **Blocker for public registration** until D1 is decided; not for the rollout with registration closed | owner decision D1, or one of the options of §9 |
| L1 | No custom domain: the sender appears as `…@<id>.brevosend.com`; deliverability is limited (spam folder likely) | accepted limit | — |
| L2 | Brevo free plan quota (daily sending limit of the account) | capacity limit | watch Brevo → Usage |
| L3 | Render Free: ~2 min cold starts (a first request through Vercel may get `502`); the outbox worker sleeps while the instance is spun down, so retries wait for the next request | operational limit | paid instance (cost decision) |
| L4 | No password reset: a player who forgets the password, or whose address was registered through a misused link, needs an administrator | product gap | later feature |
| L5 | Render's outbound ranges are shared with other Render customers (§5) | accepted | dedicated IPs (cost) |
| L6 | Visitors behind one public address (NAT, a company or mobile carrier) or one IPv6 /64 share a per-IP limit | inherent to per-IP limits; unchanged | — |
| L7 | Login throttling is keyed by client address only (`LOGIN_IP`, `LOGIN_ACCOUNT_IP`); there is no limit per account alone. With the shared address (B1 mitigation) it is effectively global | security gap while client addresses are not trustworthy | security task, item 3 |
| L8 | The hourly cleanup of ended throttle windows starts only after one hour of uptime; Render Free sleeps after 15 idle minutes, so it practically never runs (a counter from 2026-11-09 is still stored). Keys are HMACs (no address or email), so this is a data-retention, not a privacy issue | operational limit | later fix (run the cleanup at start-up too) |

## 13. Local Brevo test record

On 2026-12-05/06, a local backend (`APP_EMAIL_PROVIDER=brevo`, key only in the local `.env`, local Docker PostgreSQL at
V11), owner's own addresses. Values are not recorded here.

| Check | Result |
|---|---|
| Key and IP | first `401 unauthorized` (home address not authorized); after authorizing it, the key is valid and restricted (`403` for `/v3/account`) |
| Request as sent (HTML + text, `contactPixelTrackingConsent=false`) | accepted: `201` with a message ID for 3 emails (account exists, registration, resend) |
| Outbox | all three `SENT`; the earlier `401`/`CONNECT_FAILED` attempts were retried as designed |
| Delivery | `delivered` within about 1 s (Brevo events) |
| Sender | shown as a `brevosend.com` address (no custom domain) |
| Click tracking | HTML hyperlinks rewritten to Brevo's redirector; text link intact; no tracking pixel |
| Registration, completion, sign-in | completed in the browser; account verified; both links consumed at completion; session from the login form only |
| Reused link | "Link already used" |
| Not yet checked | whether the redirector keeps the `#token` fragment (§10 B3), and the `text/plain` part in the delivered message (§10 B6) |

## 14. Rollout record (2026-12-06 to 2026-12-11)

Times in UTC. Values that identify people, addresses, tokens or secrets are not recorded.

**Execution**

| Date | Step | Result |
|---|---|---|
| 2026-12-06 | Steps 2–3: Brevo authorized IPs for Render, Render variables, origin secret in Vercel and Render (owner) | done |
| 2026-12-06 | Step 4: read-only preflight at V7 | passed |
| 2026-12-06 | Step 5 (A1): restore point `staging-before-week-04` (owner) | created |
| 2026-12-06 ~20:40 | Step 7 (A3): Render manual deploy of `e8963fd`; Flyway V8–V11 applied | Live, API 0.7.0, schema 11 |
| 2026-12-06 ~20:50 | Step 9: Vercel redeploy of `e8963fd` | Ready |
| 2026-12-06 | Steps 10–12 (parts A, B, D direct path) | see below |
| 2026-12-11 | Part C (temporary registration, owner), registration closed again afterwards | see below |
| 2026-12-11 | `99cd7db` (link pages check their link when they open, API 0.8.0): CI green, Render and Vercel deployed (owner); no migration (11 applied, the last on 2026-12-06) | Live |
| 2026-12-11 | Part D through Vercel | **failed** (B1), see below |
| 2026-12-11 ~09:15 | B1 mitigation: `APP_SECURITY_ORIGIN_SECRET` removed from Render, Save and deploy (owner) | Live; checked below |

**Results**

| Check | Status |
|---|---|
| A: health, schema 11, OpenAPI 0.7.0 then 0.8.0, HSTS, `Secure` `XSRF-TOKEN`, CORS `403`, CSRF `403`, Swagger `404`, actuator `401`, anonymous wallet `401`, spin without CSRF `403`, SPA routes for both link pages | PASS |
| A: registration probe `403 REGISTRATION_DISABLED`, directly and through Vercel (after part C too) | PASS |
| A (0.8.0): link checks, directly and through Vercel: unknown token `400 VERIFICATION_LINK_INVALID`, malformed `400 VALIDATION_FAILED`, no CSRF `403`, `GET` `405`; registration check `403 REGISTRATION_DISABLED` while closed | PASS |
| A (0.8.0): both link pages in Chrome on production with an unknown token: the outcome at once, no form, fragment removed from the address bar, token only in the `POST` body, never in a URL or `Referer` | PASS |
| B1–B2: sign-in → "confirm your address"; link sent from Render through Brevo; outbox `SENT` at the first attempt with a provider message id | PASS |
| B3: link opened through the email **button** (tracking redirect keeps the fragment) | PENDING (owner's answer) |
| B4: account verified, token consumed, sign-in, 1,000 coins, one `STARTING_BALANCE` entry, no round | PASS |
| B5: the same link again → "Link already used" | PASS (owner, 2026-12-06) |
| B6: `text/plain` and `text/html` parts in the delivered message | PENDING (owner's answer) |
| C1–C3: registration of an owner alias, a second link, completion with the first link; one account, verified, 1,000 coins, no session from the link | PASS |
| C4: both links "Link already used"; both consumed at the same moment | PASS (owner and database) |
| C4 after 0.8.0: a used link shows "Link already used" when the page opens | PASS for unknown links on production and for used links in the local end-to-end test; with a real used production link PENDING (owner's mailbox) |
| C5: registering the alias again sends "already have a profile" | PENDING: not run live (no `ACCOUNT_EXISTS` email in the outbox); covered by `RegistrationIT`; registration is not reopened for it |
| C6: Brevo logs `delivered`, click events | PENDING (owner) |
| C7: outbox: 3 emails, all `SENT` at the first attempt, none `PENDING` or `FAILED` | PASS |
| C8: registration closed again (`403`) | PASS |
| D (direct to Render): 21 forged addresses share one limit (20 × `202`, then `429`); a forged `CF-Connecting-IP` is refused by Cloudflare (`403`) | PASS |
| D1 (through Vercel): without forged headers exactly 20 × `202`, then `429`; a forged `X-Origin-Secret` or `X-Real-IP` never escapes; **a forged `X-Forwarded-For` escaped the exhausted limit in about half of the requests, and repeated requests with one forged value counted on one key** | **FAIL** → B1 mitigation |
| D2: second network | NOT RUN (pointless after D1; part of the security task) |
| D after the mitigation (09:15–09:20): 30 resend requests alternating through Vercel and directly, each with a different forged `X-Forwarded-For`, `X-Real-IP` and `X-Origin-Secret`: 19 × `202` (one was already counted), then only `429`; one shared limit, no forged header escapes. Side effect: the resend limit was exhausted for every client until ~10:20 (no real user affected; registration closed). Afterwards: registration `403` directly and through Vercel, schema 11, API 0.8.0, database checks unchanged | PASS |
| Expired link live | not testable (no expired link exists); covered by `RegistrationIT` |
| Database (2026-12-11, read-only): `verify-migrations` V11, 0 failed, 0 unexpected tables; `verify-wallets` and `verify-roulette` 0 in every column; 2 players, both verified, no duplicate addresses; 2 wallets of 1,000 and 2 `STARTING_BALANCE` entries; 0 rounds; tokens: 2 registration and 1 verification, all consumed, none live; outbox 3 `SENT`; the probe requests of part D sent no email | PASS |
| Secrets: no key, secret, token or full link in responses, the JavaScript bundle, documents or commits | PASS (Render log lines are reviewed by the owner) |

**Login activity during the vulnerable period** (2026-12-06 ~20:50, Vercel redeploy with the origin
secret, until the mitigation on 2026-12-11), read-only from the database: the application does not log
login attempts, but every failed login stores a counter per client address (`LOGIN_IP`) and per
account and address (`LOGIN_ACCOUNT_IP`), and the cleanup job has deleted nothing in this period (L8: a
counter from 2026-11-09 is still there). An attack with rotated `X-Forwarded-For` values would leave one
counter per forged address. Found: one `LOGIN_IP` counter and one `LOGIN_ACCOUNT_IP` counter, both
from 2026-12-06 20:52 (the owner's part B test, at most four failures); last successful sign-ins only
at 2026-12-06 21:04 and 2026-12-11 06:21 (the owner's tests); no account changed otherwise. **No
evidence of suspicious login activity.**

**Open after this rollout:** D1 (§9), B1 permanent fix (security task), the owner's answers for B3, B6,
C6 and a used production link after 0.8.0, C5 not run live, L7, L8.
