# Privacy Policy, Terms of Use and application compliance

- **Status:** implemented (2026-12-13), on `main` (`fc2e0ea`) and, as observed on 2026-12-29,
  **deployed** (schema V16). Whether the [blockers](#public-deployment-blockers) below were closed first is not recorded. The legal texts are drafts for
  the operator's review and are **not ready for production**. The application is **not** claimed to be
  GDPR-compliant, and it has **no** approval from YouTube or Google.
- **Product decisions (owner, 2026-12-13):** adults 18+; virtual coins without monetary value; no
  real-money deposits, withdrawals, redeemable prizes or gambling; public Terms of Use and Privacy Policy in
  English and Bulgarian; explicit acceptance; no unnecessary email click tracking; minimal personal data.

## Implemented

| Area | What |
|---|---|
| Pages | `/terms` and `/privacy` (public, EN/BG, footer links), texts in `frontend/src/features/legal`; a draft notice lists what is still missing |
| Acceptance | Registration: separate, unchecked controls "I accept the Terms of Use" and "I have read the Privacy Policy" (an acknowledgement, not a consent) next to the 18+ confirmation, validated by the backend. Flyway **V13** stores `terms_version`, `terms_accepted_at`, `privacy_version`, `privacy_acknowledged_at`. Existing players see an acceptance page; the backend answers `403 LEGAL_ACCEPTANCE_REQUIRED` for every protected operation until they accept (checked on every protected request with one primary-key read; no session cache, so concurrent first requests cannot collide). Profile, correction, deletion, sign-out, the documents and the public operations stay open. Unchanged versions are never asked again; new `app.legal.*` versions are. Administrators are exempt |
| Deletion | Profile → "Delete account": confirmation, current password (login throttling), CSRF. One transaction (V13 status `DELETED`); details below |
| Email | Links are plain text, never hyperlinks (Brevo rewrites hyperlinks only) |
| YouTube | `VITE_ACADEMY_VIDEOS=true` shows the videos; unset (the production default) hides the library and answers every video address with "not found". Quizzes and rewards are unchanged and never depend on videos; loading a video stays a separate, optional choice, not part of the acceptance |

Versions: `app.legal.terms-version` / `privacy-version` (application.yml) must equal `TERMS_VERSION` /
`PRIVACY_VERSION` in the frontend (currently `2026-12-13`).

## Account deletion: what can still identify a user

| Data | After deletion |
|---|---|
| `users` row | Kept (referenced by wallet, ledger, rounds, submissions). Email `deleted-<id>@deleted.invalid`, name `Deleted player`, unusable password, status `DELETED`; interests, preferences (V14), last sign-in and email-verified time removed. **Kept:** id, `adult_confirmed_at`, `created_at`, `updated_at`, the legal acceptance times |
| Wallet, ledger, rounds, quiz submissions | Unchanged, linked to the id: **pseudonymised, not anonymous** (a backup, log or provider record that links the id to the person re-identifies them) |
| Email links, outbox rows, sessions | Deleted (also rows addressed to the former address) |
| `auth_throttle` | Keyed hashes of the address and IP; deleted about a day after their window |
| Application logs (Render) | Contain account ids (e.g. "Registration completed: player account …", "Account … deleted"); retention set by Render |
| Neon | Point-in-time history and restore branches (e.g. `staging-before-week-03`, `staging-before-week-04`) keep full copies until they are deleted |
| Brevo | Keeps sent emails (address and content) and logs; deletion per recipient exists in its API (`DELETE /v3/smtp/log/{email}`), not called (needs approval) |
| Vercel, Render request logs | IP addresses and request data; retention set by the providers |

**Unresolved (owner and legal review):** retention periods for each row above, whether pseudonymised history
may be kept, the erasure of backups and restore branches, deletion of Brevo logs, a manual process for
requests the profile does not cover (access, portability), and the response time (GDPR Art. 12(3): one
month).

## Brevo (checked 2026-12-13, account settings not changed)

- Official API docs: no per-message switch for click tracking. `contactPixelTrackingConsent=false`
  anonymises open and click events only when the per-contact consent feature is enabled; `removeTrackingPixel`
  is Enterprise-only and leaves click tracking. Content retention is not documented; logs can be deleted per
  recipient through the API.
- **Real delivery, 2026-12-13** (owner-approved; one registration email to the sender address, new backend
  jar, throwaway database): Brevo events `requests` → `delivered`; Brevo's stored copy has **0 hyperlinks**
  and **0 images**, and the registration link is intact as plain text; no `opened` or `clicked` event. So
  this email gives Brevo nothing to rewrite and no pixel; the recipient's mail app may still make the link
  clickable itself. Brevo still **stores the content** (including the link) and its logs: decision D1
  (retention, deletion via the API) stays open. Account-wide Brevo settings were not changed.

## YouTube

- The made-for-kids status of the 9 videos cannot be read without a YouTube Data API key (oEmbed and the
  public page do not show it): **unverified**.
- Open: the "indirect incentive" reading of topic-matched quizzes; the Referer check with the real player.
- Videos stay off in production until both are resolved (`VITE_ACADEMY_VIDEOS` unset).

## Missing information (owner)

Operator identity and contact; legal grounds per purpose; retention periods; transfers outside the EU by the
providers and their safeguards; liability, warranties, governing law and disputes for the Terms of Use; the
operator's rules for disabling accounts; decision D1 (Brevo); legal review of both documents.

## Public deployment blockers

1. The information above, and both documents reviewed and marked final (no draft notice).
2. Decision D1 (Brevo content retention); the real delivery check passed on 2026-12-13.
3. YouTube items above (or videos stay off).
4. The Academy rollout ([academy-rollout.md](../../infrastructure/academy-rollout.md)) plus V13: every existing
   player must accept after the deployment.
