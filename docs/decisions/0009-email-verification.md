# ADR-0009: Email verification with email-first registration and a transactional outbox

- **Status:** Accepted (2026-12-05, plan v2, decisions D1′–D6′ approved by the owner). Implemented and
  deployed (2026-12-06, API 0.7.0; link checks when a link page opens, 2026-12-11, API 0.8.0;
  [rollout record](../../infrastructure/production-rollout.md#14-rollout-record-2026-12-06-to-2026-12-11)).
  Public registration stays closed while decision D1 (click tracking and content retention, below) is
  open; D1 is **not** accepted.
- **Amends:** [ADR-0006](0006-session-authentication-security.md) (registration no longer signs in; login is
  the only session-creating operation).

## Context

Accounts were created and signed in by `POST /api/v1/auth/register` without any proof that the email
address belongs to the person registering. `409 EMAIL_ALREADY_REGISTERED` revealed which addresses had
an account. Email verification has to prove address control without enumeration, without letting
someone who registered another person's address keep control of it, and without depending on the email
provider being up.

## Decisions

1. **Email-first registration (D1′).** `POST /api/v1/auth/register` takes the email only and answers the
   same `202` for every address. The account (and its wallet) is created only by
   `POST /api/v1/auth/registration/complete`, from the emailed link, with the password, display name and
   18+ confirmation chosen there. Nobody but the address owner ever chooses credentials, so there is no
   "pending account" that could be taken over, replaced or must be recovered. A second person
   registering the same address only causes another email to the owner.
2. **No session from a link (D2′).** Completion and confirmation answer without a session; only
   `POST /api/v1/auth/login` signs in. A used link answers `409 VERIFICATION_LINK_USED` ("sign in").
3. **Links:** 256-bit tokens from an unseeded `SecureRandom`, Base64url (43 characters), stored only as
   SHA-256, valid 24 hours, single use, bound to a purpose (`REGISTRATION`, `VERIFICATION`). The token is
   in the URL fragment (`#token=…`): never sent to a web server or in a `Referer`. The frontend removes
   the fragment from the address at once and sends the token only in the body of an explicit `POST`
   with the CSRF token. Opening a link (e.g. by a mail security scanner) changes nothing.
4. **Concurrency:** issuing a link (outbox worker) and using one take the same transaction-level
   advisory lock per address; the token row (and, for verification, the account row) is locked and
   every condition is checked again under the locks: existence, purpose, consumption, expiry, account
   state, registration availability, unchanged password hash. Using a link consumes all active links of
   the address and purpose.
5. **Existing accounts (D4′).** V11 verifies no existing account. Existing players verify with a link
   and their **current password** (so an address owner cannot activate an account whose password someone
   else chose before V11), then sign in. Their player sessions from before V11 are ended on the next
   request (session marker attribute set by every login; `VerifiedSessionFilter`). The bootstrap
   administrator is exempt: created from the owner's secret store, and administration must not depend on
   email delivery. Disabled accounts cannot be verified and still get the generic `401` at login.
6. **Transactional outbox (D5′).** Requests only queue a row in `email_outbox` (one pending row per kind
   and recipient). A scheduled worker claims one row at a time with a lease (`lease_token`,
   `lease_expires_at`, `FOR UPDATE SKIP LOCKED`); every later update matches the lease token, so a
   worker whose lease was taken over changes nothing. The token of a link is created by the worker at
   sending time, so no plaintext token is ever stored. Because a hashed token cannot be re-sent, a retry
   creates a new token; earlier links are never invalidated by a retry (a timed-out email may have been
   delivered). A token whose email was certainly not sent is deleted. At most 10 active links per
   address and purpose: at the limit no link is issued and the row waits until the first one expires; no
   link is evicted. Rows that became unnecessary are skipped. Retries back off up to 24 hours (8
   attempts). Delivery is **at least once**; Brevo documents no idempotency key.
7. **Accepted race:** if a link is used between preparing and sending another email of the same address,
   that obsolete email is still delivered; its link answers "already used" and cannot grant access.
8. **Provider:** Brevo transactional REST API (`POST /v3/smtp/email`, header `api-key`) with Spring
   `RestClient` (no new dependency), selected by `APP_EMAIL_PROVIDER=brevo`; `file` (default, local and
   end-to-end tests) writes the emails to files outside the repository (owner-only permissions where
   supported, deleted after 24 hours) and is refused on a public deployment. Every automated test
   context registers an in-memory recorder and overrides the email settings with the highest precedence,
   so tests cannot reach Brevo even with real credentials in a local `.env`.
9. **Throttling:** 5 registration/resend requests per address and hour (counted for every address),
   20 resend requests and 30 link uses per client IP and hour; wrong passwords in a confirmation count
   towards the login limits.

## Consequences

- Breaking API change (0.7.0) for the registration client; the frontend changed in the same change.
- New migration V11 (`users.email_verified_at`, `email_verification_tokens`, `email_outbox`); the planned
  `user_preferences` migration moves to V12.
- **Click tracking and content retention (blocker for public registration; decision D1 open).** Brevo
  rewrites hyperlinks for click tracking and documents no per-message switch (only account-level
  changes on request). Confirmed with the real account on 2026-12-06: every HTML hyperlink points to
  Brevo's redirector, which holds the whole link including the fragment and its token from the moment
  the email is sent; the link printed as text is intact; no tracking pixel is added
  (`contactPixelTrackingConsent=false`). Brevo also keeps the sent content, and it can be read back
  through the API with the backend's own restricted key. Anyone who obtains a **registration** link
  that way (a holder of the key, of the Brevo account, Brevo or an attacker inside it) can use it before
  the address owner and create the account for that address with their own password; the owner then
  sees "Link already used" and, without a password reset, needs an administrator. Verification links
  also require the current password and cannot be misused this way. The risk, the controls and the
  options are in [production-rollout.md §9](../../infrastructure/production-rollout.md#9-click-tracking-and-content-retention-risk);
  it is **not accepted** until the owner decides explicitly, and public registration stays closed until
  then.
- Without a custom sending domain, Brevo replaces a free-mail sender address and deliverability is
  limited; a custom domain with DKIM/DMARC would improve it (not required: owner decision, 2026-12-06).
