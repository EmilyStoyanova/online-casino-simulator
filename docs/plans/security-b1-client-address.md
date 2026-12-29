# Security task: trustworthy client address and login throttling (B1)

- **Status:** open, not started (created 2026-12-11). Nothing in this task is implemented; each phase
  needs the owner's approval, and production configuration changes need their own approval.
- **Current state:** **temporarily mitigated, not resolved.** Since 2026-12-11 Render has no
  `APP_SECURITY_ORIGIN_SECRET`, so every request uses the TCP peer (Render's proxy) as its client
  address. That address is shared by all visitors: nobody can choose an address, but one visitor can
  exhaust a per-IP limit for everyone.
- **Related:** [production-rollout.md §4.1, §10 D, §12, §14](../../infrastructure/production-rollout.md#41-client-address-behind-vercel-and-render-b1),
  [render/README.md → Client address](../../infrastructure/render/README.md#client-address),
  [ADR-0006](../decisions/0006-session-authentication-security.md).

## 1. Finding (2026-12-11, production)

`TrustedProxyClientAddressFilter` trusted the **left-most** `X-Forwarded-For` entry of every request
that carried the origin secret set by the Vercel route. The design assumed Vercel always overwrites a
client-supplied `X-Forwarded-For`. On the real path it did not:

| Through Vercel, on an exhausted limit | Result |
|---|---|
| No forged header | always `429` (correct) |
| Forged `X-Origin-Secret` or `X-Real-IP` | always `429` (Vercel replaces the secret; `X-Real-IP` is not read) |
| Forged `X-Forwarded-For` | `202` in about half of the requests |
| One forged value repeated | the escaping requests counted on **one** key: the forged value was the client address |

The behaviour varied per request, also when the requests were pinned to one Vercel edge address. Direct
requests to Render were never affected (no secret → TCP peer). Impact while it was enabled: per-IP
limits on login, resend and link use could be bypassed by rotating the header; the per-recipient email
limit (5 per address and hour) still held. Review of the vulnerable period: no evidence of suspicious
login activity ([§14](../../infrastructure/production-rollout.md#14-rollout-record-2026-12-06-to-2026-12-11)).

## 2. Goals

1. A client address for throttling that a visitor **cannot choose**, backed by a documented or
   empirically verified guarantee of the infrastructure, not by an assumption.
2. Login protection that does **not depend on the client address** at all.
3. Production regression tests that must pass **before** a trusted client address is enabled again,
   and that are repeated after every change to Vercel, Render or the routing.

## 3. Work items

1. **Investigate the real proxy chain (read-only, diagnostics first).**
   - Record, for many requests through Vercel and directly, exactly which headers reach the backend
     (`X-Forwarded-For` with all entries, `X-Real-IP`, `X-Vercel-Forwarded-For`, `X-Vercel-*`,
     `CF-Connecting-IP`, `True-Client-IP`, `Forwarded`) and the TCP peer, with and without forged values,
     over IPv4 and IPv6, from at least two networks.
   - Diagnostics must never log raw addresses or secrets: a temporary, separately approved
     diagnostic build records shapes only (number of entries, position of a marker value, whether an
     entry equals a test marker, HMAC of the address).
   - Check Vercel's and Render's documentation for **guarantees** (which header is set by the platform
     and cannot be supplied by a client, how many entries each hop appends). A fixed position counted
     from the right is **not** accepted as secure unless both the documentation and the measurements
     show that the number of trusted hops is constant.
   - Outcome: a short decision record (ADR) with the chosen source of the address, or the conclusion
     that no trustworthy source exists on the free plans (then the shared address stays).
2. **Candidate designs, evaluated against item 1** (none chosen yet):
   - a platform header that a client cannot set (for example one that Vercel documents as overwritten),
     if the measurements confirm it;
   - a right-most-trusted-hop rule, only with a verified constant hop count;
   - a custom domain or a proxy under the project's control in front of Render (cost decision);
   - keep the shared address and rely on account-based throttling (item 3) plus generous IP limits.
3. **Account-based login throttling, independent of IP limits.**
   - A limit per normalised account email alone (HMAC key, like the existing scopes), with
     exponential back-off or a fixed window, sized so that an attacker cannot lock a player out for long
     (for example short lock-outs that grow, reset by a successful login).
   - Also for unknown addresses, with the same timing, so that it reveals nothing about which accounts
     exist.
   - Contract: existing `429 TOO_MANY_ATTEMPTS` with `Retry-After`; no new error code expected.
   - Tests: unit and integration tests (Testcontainers) for distributed attempts from many addresses
     against one account, lock-out duration, reset on success, no enumeration.
4. **Production regression tests (gate).** Scripted, read-only for data, run from two networks, before
   and after enabling a trusted address:
   - forged `X-Forwarded-For`, `X-Real-IP`, `Forwarded`, `X-Origin-Secret`, vendor headers, through
     Vercel and directly: an exhausted limit never answers `202`;
   - the same forged value repeated never forms its own bucket;
   - a second network gets its own limit (the purpose of B1);
   - the scripts live in `infrastructure/` and their results are recorded like §14.
5. **Operational fix (L8, optional in this task):** run the throttle cleanup also shortly after start-up,
   because Render Free sleeps before the hourly job runs.

## 4. Acceptance criteria

- The source of the client address is justified by documentation **and** measurements (item 1), in an
  ADR.
- No request can choose its client address: every check of item 4 passes from two networks.
- Distributed login attempts against one account are limited without relying on the client address.
- Existing tests (`TrustedProxyClientAddressFilterTest`, `TrustedProxyThrottlingIT`, `RenderProxyIT`,
  `ClientAddressIT`, `VercelProxyIT`) are updated to the chosen design; the CI is green.
- The runbooks (`production-rollout.md`, `render/README.md`, `vercel/README.md`) describe the new state.
- Until all of this holds, `APP_SECURITY_ORIGIN_SECRET` stays unset in Render and public registration
  stays closed (also because of D1).
