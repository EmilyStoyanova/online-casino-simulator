# Render: backend staging deployment

The Spring Boot backend runs as a Docker web service on Render. It uses the Neon `staging` branch
(see [docs/database.md → Neon](../../docs/database.md#neon)). The frontend runs on Vercel
([vercel/README.md](../vercel/README.md)) and reaches this service through a same-origin rewrite.

**Current state (observed 2026-12-29):** `https://online-casino-simulator.onrender.com` serves API 0.13.0 with
Neon `staging` at schema V16; Auto-Deploy Off. Records exist for the rollouts up to V11
([wallet-rollout.md](../wallet-rollout.md#rollout-record-2026-11-15),
[production-rollout.md](../production-rollout.md#14-rollout-record-2026-12-06-to-2026-12-11)), not for V12–V16.

This page is the runbook: what is configured where, the browser steps, and how to verify the
result. Nothing here deploys automatically.

## What the repository provides

| File | Purpose |
|---|---|
| [`backend/Dockerfile`](../../backend/Dockerfile) | Multi-stage image: Maven build on Temurin 21 JDK, runtime on Temurin 21 JRE (Alpine), non-root user `10001`, base images pinned by version and digest |
| [`backend/.dockerignore`](../../backend/.dockerignore) | Keeps `.env*`, keys, `target/` and IDE files out of the build context |
| [`application-render.yml`](../../backend/src/main/resources/application-render.yml) | Profile `render`: `PORT`, HTTPS-only (HSTS + `Secure` cookies) without trusting forwarded headers, `__Host-SESSION`, no default CORS origin, registration closed unless `APP_REGISTRATION_ENABLED=true`, Swagger UI off, 20 s shutdown phase |
| [`application-neon.yml`](../../backend/src/main/resources/application-neon.yml) | Profile `neon`: verified TLS to the Neon direct endpoint |

The image contains **no configuration values**. Profiles, database and secrets come from Render's
environment variables at runtime. The Dockerfile declares no build arguments, so Render's
environment variables (which it also passes to `docker build`) are never written into the image.

A `render.yaml` Blueprint is deliberately not used. One service is quicker to set up and review in
the dashboard, and a Blueprint could not hold the secrets anyway (`sync: false`). Revisit when there
are several services (Week 12).

## Render settings

| Setting | Value |
|---|---|
| Service type | **Web Service** |
| Language (runtime) | **Docker** |
| Repository | `EmilyStoyanova/online-casino-simulator` (GitHub) |
| Branch | `main`, after this configuration is merged with green CI |
| Region | **Frankfurt (EU Central)**, the same region as Neon (AWS Europe Central 1) |
| Root Directory | `backend` (only changes below it can trigger deploys) |
| Dockerfile Path | `./Dockerfile` (relative to the root directory) |
| Docker Build Context Directory | `.` (that is, `backend/`) |
| Docker Command | empty (the image's `java -jar app.jar`) |
| Instance type | **Free** (limits below) |
| Health Check Path | `/actuator/health/readiness` |
| Auto-Deploy | **Off** until the staging configuration is reviewed; later "After CI Checks Pass" |
| Pre-deploy command | none: Flyway migrates at start-up, and pre-deploy commands are not available on Free |

## Environment variables

Enter them only in Render: **Service → Environment → Add Environment Variable**. Type or paste
each value directly from its source, never through a chat, a ticket, a commit or a shell command.

| Variable | Value | Secret |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | `neon,render` | no |
| `NEON_DB_HOST` | Direct endpoint of the **staging** branch (`ep-….eu-central-1.aws.neon.tech`, **no** `-pooler`) | no, but do not publish it |
| `NEON_DB_NAME` | `neondb` | no |
| `NEON_DB_USERNAME` | The staging role (for example `neondb_owner`) | no |
| `NEON_DB_PASSWORD` | That role's password | **yes** |
| `APP_SECURITY_THROTTLE_SECRET` | A **new** value, different from every local one (see below) | **yes** |
| `APP_REGISTRATION_ENABLED` | `false` until the deployment is verified ([registrations](#registrations-on-a-public-url)) | no |
| `APP_CORS_ALLOWED_ORIGINS` | Only once the Vercel project exists: its exact production origin, e.g. `https://online-casino-simulator.vercel.app` ([frontend](#frontend-on-vercel-same-origin-api-rewrite)) | no |
| `APP_SECURITY_ORIGIN_SECRET` | **Not set (removed on 2026-12-11, B1 mitigation; do not set it again** until the [security task](../../docs/plans/security-b1-client-address.md) is done). It was the origin secret that the Vercel rewrite sends as `X-Origin-Secret` ([client address](#client-address)) | **yes** |

Do not set the following:
- `PORT`: Render provides it (10000).
- `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`: the local database settings.
- `APP_BOOTSTRAP_ADMIN_*`: no administrator on staging unless decided separately.

Optional, only when needed:
- `JDK_JAVA_OPTIONS`: JVM flags (memory notes below).
- `SERVER_FORWARD_HEADERS_STRATEGY` and `SERVER_TOMCAT_REMOTEIP_INTERNAL_PROXIES`: only after the
  [client address](#client-address) has been verified.

**Generate the throttling secret without displaying it.** In Git Bash this copies the value
straight to the clipboard; paste it into Render, then copy something else:

```bash
openssl rand -base64 32 | tr -d '\n' | clip
```

**Use the staging branch only.** Copy the four `NEON_DB_*` values from Neon Console → branch
`staging` → **Connect** (Connection pooling **off**). After the first start, check in the log that
Flyway reports the schema as up to date: staging is at v16 (observed
2026-12-29; v11 after the rollout of 2026-12-06, [production-rollout.md](../production-rollout.md)). If it reports migrations being applied, stop the service: it is pointing at a different
database. **Exception:** a deploy that brings new migrations on purpose applies exactly those, under
its own approved runbook (Week 3: V6 and V7, [wallet-rollout.md](../wallet-rollout.md); Week 4: V8–V11,
[production-rollout.md](../production-rollout.md)).

## Deploy in the browser

1. **Prerequisite:** this configuration is merged into `main` with green CI. Render builds from
   GitHub, never from the local working tree.
2. Render Dashboard → **New → Web Service** → connect GitHub (only this repository) → select
   `online-casino-simulator`.
3. Fill in the [settings](#render-settings): name (for example `casino-backend-staging`, which
   becomes the URL `https://casino-backend-staging.onrender.com`), language Docker, branch, region,
   Root Directory, instance type Free.
4. **Environment Variables:** add the first seven [variables](#environment-variables), including
   `APP_REGISTRATION_ENABLED=false`. `APP_CORS_ALLOWED_ORIGINS` follows once the frontend exists.
5. **Advanced:**
   - Health Check Path `/actuator/health/readiness`;
   - Dockerfile Path `./Dockerfile`;
   - Docker Build Context Directory `.`;
   - Auto-Deploy **Off**.
6. **Create Web Service.** This starts the first build and deploy. The build takes a few minutes (about 2.5 min locally),
   and starting on a Free instance takes about 2 min more.
7. Follow **Logs**. Expected:
   - `The following 2 profiles are active: "neon", "render"`;
   - `Registration is closed (APP_REGISTRATION_ENABLED=false): POST /api/v1/auth/register answers 403`;
   - `Schema "public" is up to date. No migration necessary.`;
   - `Tomcat started on port 10000`;
   - `Started CasinoSimulatorApplication`.
8. Run the [verification](#verify-after-a-deploy).

## Verify after a deploy

Replace `<service>` with the service name. These commands print no secrets.

```bash
B=https://<service>.onrender.com
curl -s --max-time 300 $B/actuator/health/readiness   # {"status":"UP"}; up to ~2 min after a spin-down
curl -s $B/api/v1/system/status                       # "database":{"status":"UP","schemaVersion":"5"} ("7" since the Week 3 rollout; "9" after a Week 4 rollout)
```

**HTTPS: HSTS and cookie flags.** This is the check that matters most. Cookie values are masked:

```bash
curl -s -D - -o /dev/null $B/api/v1/auth/csrf | tr -d '\r' \
  | grep -i -E '^(strict-transport-security|set-cookie):' | sed -E 's/(XSRF-TOKEN|SESSION)=[^;]*/\1=<value>/'
```

Expected:
- `strict-transport-security: max-age=31536000 ; includeSubDomains`;
- `set-cookie: XSRF-TOKEN=<value>; Path=/; Secure` (no `HttpOnly`: the frontend must read it).

Both come from the profile `render` (`app.security.https-only`) and do not depend on forwarded
headers. If they are missing, the deployed version predates this setting, or the profile is not
active: check `The following 2 profiles are active: "neon", "render"` in the log.

To check in a browser, open `$B/api/v1/auth/csrf`, then **DevTools → Application → Cookies**:
`XSRF-TOKEN` must show ✓ in the **Secure** column.

The session cookie (`__Host-SESSION; Path=/; Secure; HttpOnly; SameSite=Lax`) only appears after a
sign-in. While registration is closed there is no account to sign in with, so it is covered by the
automated tests (`RenderProxyIT`). Once an account exists, check it the same way in DevTools after
signing in.

**Security regression checks** (each must give the shown status):

```bash
curl -s -o /dev/null -w '%{http_code}\n' -X OPTIONS -H 'Origin: https://evil.example' \
  -H 'Access-Control-Request-Method: POST' $B/api/v1/auth/login                    # 403 (CORS)
curl -s -o /dev/null -w '%{http_code}\n' -X POST -H 'Content-Type: application/json' \
  -d '{}' $B/api/v1/auth/login                                                     # 403 (CSRF)
curl -s -o /dev/null -w '%{http_code}\n' $B/swagger-ui.html                        # 404
curl -s -o /dev/null -w '%{http_code}\n' $B/actuator/env                           # 401
curl -s -o /dev/null -w '%{http_code}\n' http://<service>.onrender.com/actuator/health   # 3xx redirect to HTTPS
```

**Registration is closed.** The request carries a CSRF token from a temporary cookie jar and an
empty body, so it can never create an account:

```bash
J=$(mktemp)
curl -s -c "$J" -o /dev/null $B/api/v1/auth/csrf
curl -s -b "$J" -H "X-XSRF-TOKEN: $(awk '$6=="XSRF-TOKEN"{print $7}' "$J")" \
  -H 'Content-Type: application/json' -d '{}' $B/api/v1/auth/register; echo
rm -f "$J"
```

Expected while closed: `403` with `"code":"REGISTRATION_DISABLED"`. Once registration has been
opened, the same request gets `400 VALIDATION_FAILED`: the empty body is rejected and no account is
created.

## Client address

**Current state (since 2026-12-11): every request uses the TCP peer, as described below.** From
2026-12-06 to 2026-12-11, requests that carried the Vercel rewrite's secret (`X-Origin-Secret`,
`APP_SECURITY_ORIGIN_SECRET`) used the left-most `X-Forwarded-For` entry as the client address
(`TrustedProxyClientAddressFilter`, B1 of
[production-rollout.md](../production-rollout.md#41-client-address-behind-vercel-and-render-b1)). The
production check showed that Vercel does not reliably overwrite a client-supplied `X-Forwarded-For`, so
a visitor could choose the address; the variable was removed (B1 **temporarily mitigated, not
resolved**). Do not set it again before the
[security task](../../docs/plans/security-b1-client-address.md) is done. Without the variable the
filter changes nothing.

Login and registration throttling count attempts per client address (`request.getRemoteAddr()`).
Behind Render, the profile `render` **ignores every forwarded header**:
- `X-Forwarded-For`, `X-Forwarded-Proto`, `Forwarded`;
- vendor headers such as `X-Real-IP`, `CF-Connecting-IP` and `True-Client-IP`.

The address is therefore the TCP peer, Render's proxy, and **all clients share it**:
- **Safe:** no client can choose its address or escape a limit. This is tested with forged headers
  in `RenderProxyIT` and `ClientAddressIT`.
- **Limitation:**
  - 50 failed logins per 15 minutes from anyone block logins for everyone;
  - 5 failed logins for one account block that account for everyone;
  - registrations share the limit of 10 per hour.

  This is acceptable for a staging service with closed registration, **not for real users**.

**Why the address is not taken from the headers:**
- Render does not document its proxy addresses, and it does not remove a client-supplied
  `X-Forwarded-For`; it only appends to it.
- Trusting a guessed range would let clients choose their address. On the first deployment, the
  range assumed earlier (`10.0.0.0/8`) had no effect.

**Safe procedure to use the real client address.** It needs a short diagnostic deploy (a Render
settings change, so it needs separate approval):

1. Add these variables temporarily (Save and deploy). They log one line per request with the TCP
   peer and the forwarded headers. These contain client IP addresses, so remove them again
   afterwards.

   ```text
   SERVER_TOMCAT_ACCESSLOG_ENABLED=true
   SERVER_TOMCAT_ACCESSLOG_DIRECTORY=/dev
   SERVER_TOMCAT_ACCESSLOG_PREFIX=stdout
   SERVER_TOMCAT_ACCESSLOG_SUFFIX=
   SERVER_TOMCAT_ACCESSLOG_FILE_DATE_FORMAT=
   SERVER_TOMCAT_ACCESSLOG_BUFFERED=false
   SERVER_TOMCAT_ACCESSLOG_PATTERN=access peer=%h xff="%{X-Forwarded-For}i" proto="%{X-Forwarded-Proto}i" %r %s
   ```

2. Send a few requests from two different networks, once with a forged header
   (`curl -H 'X-Forwarded-For: 6.6.6.6' $B/api/v1/system/status`). Note for every `access` line:
   - the `peer` range: is it stable, and private or public?
   - the `xff` chain: which entries Render appends, for example a Cloudflare edge address after
     your own address, and where the forged value ends up.
3. Remove the access-log variables again (Save and deploy).
4. Only if the peer range is stable and exclusive to Render's proxy, set:
   - `SERVER_FORWARD_HEADERS_STRATEGY=native`;
   - `SERVER_TOMCAT_REMOTEIP_INTERNAL_PROXIES` = a regular expression for exactly that range.

   If Render appends a Cloudflare edge address, the client address is then that edge address. To
   reach the real client, also set `SERVER_TOMCAT_REMOTEIP_TRUSTED_PROXIES` to Cloudflare's published
   ranges. Never use a pattern that matches every address: Tomcat would then take the left-most,
   client-written entry.
5. Verify with forged headers that the throttle still blocks after 5 failed logins
   (`RenderProxyIT` shows the procedure). Then record the result in this runbook.

## Free plan: limits and measurements

Render's Free web service:
- spins down after **15 minutes** without inbound traffic;
- may be restarted at any time;
- has no shell access and an ephemeral filesystem;
- has **750 instance hours per workspace and month**.

Sessions and all data are in Neon, so restarts and spin-downs lose nothing.

Measured locally with the same image, PostgreSQL 18.6 and Docker limits of **512 MB RAM and
0.1 CPU** (the Free instance's size as shown in the dashboard). Render's real CPU share may differ:

| Measurement | Result |
|---|---|
| Start until ready (also every cold start after a spin-down) | **~112–123 s** |
| Memory after start / peak under light load | 238 MiB / 258 MiB of 512 MiB, no OOM |
| Registration (BCrypt cost 12) | ~16 s |
| Login | 5–12 s |
| 40 parallel authenticated requests | 140 s in total |
| Graceful shutdown (SIGTERM) | 2 s |
| Start with 1 CPU, for comparison | ~9 s |

What this means:
- **Cold starts** take about 2 minutes. Browsers see Render's loading page; API clients need a long
  timeout.
- **The Free instance is enough for smoke tests and demos, not for real users.** BCrypt cost 12 is
  part of the security policy (ADR-0006) and is not lowered to make it faster.
- Under parallel load, the readiness check (5 s timeout) can fail. After 60 s of failures Render
  restarts the instance.
- For anything beyond staging smoke tests, use a paid instance with more CPU. That is a separate
  decision with costs.

**Memory settings** (`JDK_JAVA_OPTIONS` in the Dockerfile, which can be overridden in Render):
- heap at most 60 % of the container limit;
- Serial GC;
- C1 compiler only;
- 512 KiB thread stacks;
- capped metaspace (192 MiB) and code cache (64 MiB);
- exit on `OutOfMemoryError`, so that Render restarts the instance.

Tomcat runs at most 50 request threads, and the Neon pool has 5 connections.

## Security configuration (public HTTPS)

| Concern | Configuration |
|---|---|
| TLS | Render terminates HTTPS and redirects HTTP (301) before forwarding. `app.security.https-only` sends HSTS on every response, because requests arrive as plain HTTP and `request.isSecure()` is false. |
| Reverse proxy | `forward-headers-strategy=none`: no forwarded header is trusted ([client address](#client-address)). `framework` is rejected at start-up; `native` needs an exact proxy list. |
| Client IP for throttling | The TCP peer (Render's proxy), shared by every client: `APP_SECURITY_ORIGIN_SECRET` is not set since 2026-12-11 (B1 mitigation, [client address](#client-address)). Forged headers never choose the address (`RenderProxyIT`; production check of 2026-12-11). |
| Session cookie | `__Host-SESSION`, `Secure`, `HttpOnly`, `SameSite=Lax`, `Path=/`, no `Domain` (tested in the container). Sessions in Neon survive restarts (tested). |
| CSRF | Unchanged (`csrf.spa()`, ADR-0006). The `XSRF-TOKEN` cookie is always `Secure` with `app.security.https-only` (tested). |
| CORS | No origin allowed by default on Render, and `localhost` is rejected (tested). `APP_CORS_ALLOWED_ORIGINS` = the exact Vercel production origin, needed for sign-in through the rewrite; preview origins and wildcards are never added (`VercelProxyIT`). |
| Errors | Problem Details without stack traces or internal details (`server.error.include-stacktrace=never`). The log has no passwords, emails or session ids (checked in the test run). |
| Actuator | Only `health` (status only, no details) and `info` (empty) are exposed; everything else is `401`. |
| API docs | Swagger UI and `/v3/api-docs` off; the contract `/openapi.yaml` stays public. |
| Registration | Closed on Render by default (`APP_REGISTRATION_ENABLED`, [below](#registrations-on-a-public-url)): `403 REGISTRATION_DISABLED`, after the CSRF check and before any throttling or body parsing. |
| Start-up validation | Missing throttling secret, missing Neon values or a forwarded-header strategy of `framework`: the backend refuses to start (tested). |

### Registrations on a public URL

New accounts are controlled by `APP_REGISTRATION_ENABLED`. It is server configuration only: no
request, header or frontend can change it.

- **Closed** (`false`, and the default of the profile `render` when the variable is missing): every
  `POST /api/v1/auth/register` gets `403 REGISTRATION_DISABLED`, still after the CSRF check. Nothing
  is read, counted or stored. Login, logout, sessions and login throttling are unchanged.
- **Open** (`true`, the local default): registration as before, throttled at 10 attempts per hour per
  client address (on Render currently the proxy's address, shared by all clients; see [client address](#client-address)).

**Open registration after the deployment has been verified.** The value is read at start-up, so a
change needs a deploy, but no rebuild:
1. Run every [verification](#verify-after-a-deploy) step with registration closed.
2. Render → service → **Environment** → `APP_REGISTRATION_ENABLED` → change the value to `true` →
   **Save and deploy**.
3. Wait for the deploy to finish. The log no longer shows `Registration is closed`.
4. Check: the [registration probe](#verify-after-a-deploy) now gets `400 VALIDATION_FAILED`.

**Close it again** the same way with `false`. Existing accounts and sessions stay valid.

Until registration is opened on purpose, do not share the URL or invite real users.

## Frontend on Vercel (same-origin `/api` rewrite)

The frontend runs on Vercel. A rewrite forwards `/api/*` to this service, so the browser sees a
single origin and the cookies stay first-party. The runbook is
[vercel/README.md](../vercel/README.md). The final hosting decision remains ADR-0007 (Week 12).

For this service, it means:
- **Required:** `APP_CORS_ALLOWED_ORIGINS` = the exact Vercel production origin. Without it, sign-in
  and sign-out through the rewrite get `403 Invalid CORS request`, because the browser's `Origin`
  differs from Render's `Host` (`VercelProxyIT`).
- **Client IP:** unchanged. Throttling still sees one shared address
  ([client address](#client-address)).
- **Cold start:** Vercel waits at most 120 s for this service. A cold start on the Free instance can
  take longer, so the first request after a spin-down may get a `502` from Vercel
  ([details](../vercel/README.md#render-free-cold-starts-and-vercels-proxy-timeout)).
