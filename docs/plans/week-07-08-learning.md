# Weeks 7–8: Educational Academy — plan and record

- **Status:** approved by the owner (2026-12-11, simplified MVP); committed to `main` (2026-12-13). The
  deployed build contains it (observed 2026-12-29, schema V16); whether the
  [public deployment blockers](#public-deployment-blockers-unresolved) were closed first is not recorded. AI question generation (Ollama, Qwen,
  Whisper) is postponed.
- **Scope:** an Academy page with three predefined quizzes (10 questions each) and optional YouTube videos;
  coins only for passed quizzes, through the existing wallet; EN/BG.

## Rules (`app.learning.*`)

| Rule | Value |
|---|---|
| Quizzes | Sports, Automotive, Geography; 10 questions, 4 options, one correct |
| Order | questions and options shuffled on every `GET`; answers use stable ids (question id, original option index) |
| Pass mark | 80 % (8 of 10) |
| Reward | 100 coins for the first pass of a quiz, once per player and quiz (`LEARNING_REWARD`) |
| Daily limits (UTC) | 3 submissions per quiz; 200 reward coins, summed from the reward ledger entries' timestamps |
| Disclosure | score, pass and reward status only; the correct answers are never sent |
| Idempotency | `Idempotency-Key` per submission; the same key and answers return the stored result |
| Videos | static frontend list, optional, never required or rewarded, no link to quizzes |

## Implementation

| Area | Files |
|---|---|
| Database | `V12__create_learning.sql`: `learning_quizzes`, `learning_questions`, `learning_submissions` (append-only; unique `(user_id, request_id)`; partial unique index = one reward per player and quiz); `LEARNING_REWARD` ledger type |
| Content | private, git-ignored seed `infrastructure/academy/private/learning-quizzes.sql` (re-runnable); procedure in [infrastructure/academy/README.md](../../infrastructure/academy/README.md); source texts in [docs/academy/materials](../academy/materials) |
| Backend | module `learning` (`LearningService`, `LearningController`), `WalletService.sumOfEntriesSince`, `SecurityConfig` rule `/api/v1/learning/**` → PLAYER, OpenAPI 0.9.0 |
| Frontend | `/academy`, `/academy/videos/:youtubeId`, `/academy/quizzes/:quizId`; `features/academy` (`videos.ts`, `YouTubeEmbed`, `useQuizzes`); nav item, lobby card, wallet label, EN/BG; CSP `frame-src https://www.youtube-nocookie.com` |

Submission (one transaction, like a roulette spin): lock the player's wallet → replay if the request id is
known → check the quiz, the answers and the daily submission limit → grade → if passed, not yet rewarded and
within the daily coin limit, credit `LEARNING_REWARD` (key `learning-reward:<quizId>`) → store the result.

## YouTube

Plain iframe on `youtube-nocookie.com`, loaded only after the viewer's click; referrer
`strict-origin-when-cross-origin` on the iframe; 16:9 with a 200 × 200 px minimum; no autoplay, no IFrame
API, no playback data; "Watch on YouTube" fallback link. All 9 videos were checked with YouTube's oEmbed
endpoint (they exist, allow embedding and come from the credited channels: TED-Ed, Animagraffs, Engineering
Explained, CrashCourse) on 2026-12-12.

**Switch (2026-12-13):** the videos are shown only when the frontend build sets `VITE_ACADEMY_VIDEOS=true`;
production keeps them off until the concerns below are resolved ([legal-compliance.md](legal-compliance.md)).
The quizzes, rewards and their rules are unchanged.

### YouTube compliance review (2026-12-13)

Our own reading of the current
[Developer Policies](https://developers.google.com/youtube/terms/developer-policies),
[policy guide](https://developers.google.com/youtube/terms/developer-policies-guide),
[Required Minimum Functionality](https://developers.google.com/youtube/terms/required-minimum-functionality)
and the [embed help page](https://support.google.com/youtube/answer/171780) against the code. **This is not
an approval by YouTube or Google**; the policies apply to every use of the embedded player.

| Requirement | Implementation | Result |
|---|---|---|
| No incentives or rewards for viewing, directly or indirectly (III.F.3.c; guide: "A user's decision to watch a video needs to be their own choice") | No table, endpoint or field links videos to quizzes or coins; quizzes are graded on answers only; no coin or reward wording on the video pages (Vitest) | met |
| No charging or gating of a video beyond the play button (III.F.3.a, b) | Videos cost nothing. The Academy, like every player page, needs a player sign-in; inside it the only extra step is the privacy notice, which the guide allows ("overlays for the purposes of obtaining user consent") | met, see concern 1 |
| Quizzes independent of videos | A player who never opened a video passes and is rewarded (Playwright, no YouTube request) | met |
| No overlays; branding, controls, ads and attribution not obscured; player not modified (RMF) | The notice replaces the player before loading and is never drawn over it; the iframe is unmodified, without custom controls or CSS over it | met |
| Player only after an informed action | Nothing is requested from YouTube before "Load video"; the notice says what YouTube receives and links to the privacy policy, the Google Privacy Policy and the YouTube Terms of Service | met |
| No playback tracking | No IFrame Player API, no `postMessage` listener, no analytics | met |
| Viewport at least 200 × 200 px (RMF) | `min-h-[200px] min-w-[200px]`, 16:9, full width up to 768 px (recommended 480 × 270 reached on most screens) | met |
| HTTP Referer for identification (RMF, error 153) | `referrerpolicy="strict-origin-when-cross-origin"` on the iframe (YouTube's recommendation), page `Referrer-Policy: same-origin` | met in code; to confirm in production (concern 2) |
| YouTube shown as the source (III.F.2) | Player title "YouTube video player: …", channel name, "Watch on YouTube" link | met |
| Privacy policy that mentions the use of YouTube, links the Google Privacy Policy, discloses cookies (III.A.2) | Public `/privacy` page (EN/BG) linked in every footer and in the video notice | met, see concern 3 |
| Link to the YouTube Terms of Service (III.A.1) | In the video notice and on the privacy page | met, see concern 3 |

**Concerns (owner decision, not resolved by code):**

1. **"Indirectly."** The video topics match the quiz topics, and quizzes pay coins. The separation (no link,
   no wording, no tracking) is our mitigation; YouTube could still read topic-matched rewards as an
   indirect incentive. The videos are also only on signed-in pages (like the rest of the app), not behind any
   action tied to the video. Fallback if needed: remove the video library or choose videos on other topics.
2. **Referer in production.** Not verified against the real player (tests block YouTube): check one video
   on the deployed site (rollout §7).
3. **Agreement and terms.** III.A.1 and III.A.2 ask API clients to state in their own terms that users are
   bound by the YouTube Terms of Service and to have users agree to the privacy policy before using the
   client. The app has no Terms of Use page and no acceptance step; the notice before each video informs,
   it does not record agreement. Whether a Terms of Use page and an acceptance step (for example at
   registration) are needed is an owner/legal decision; nothing was added.
4. **Made for Kids.** III.E.4.j: if an embedded video is "made for kids", tracking must be off. The status
   of the 9 videos is not visible through oEmbed; check it (or replace such videos) before release.
5. **Casino theme.** The policies forbid promoting unlawful online gambling (III.I). The site uses virtual
   coins with no monetary value and no prizes; no rule against simulators was found, but this is our
   reading.

## Privacy policy (2026-12-13)

`/privacy` (public, EN/BG, `features/privacy/privacyPolicy.ts`), linked from every footer and from the video
notice. It covers accounts and email confirmation (Brevo, including its click tracking), sign-in, cookies
and browser storage, throttling hashes, wallet, roulette and quiz records, embedded YouTube, and the
providers (Vercel, Render, Neon, Brevo, Google/YouTube). Only facts from the code and the deployment
documentation are stated (for example the automatic deletion of email records after 1/7 days). Cookies
and storage are strictly necessary ones only, so no cookie banner was added; YouTube is opt-in per video.

**Missing information (owner approval needed before public registration):** the operator's identity and
contact details; the legal grounds for each processing; how long account, wallet, game and quiz data are
kept (records are append-only and accounts cannot be deleted through the API); how users exercise their
rights; international transfers by the providers; whether a Terms of Use page and an acceptance step are
needed (concern 3); decision D1 on Brevo click tracking ([ADR-0009](../decisions/0009-email-verification.md)).

## Public deployment blockers (unresolved)

The application is **not** claimed to be GDPR-compliant, and it has **no** approval from YouTube or Google.
These items go to a separate, focused task (owner decision 2026-12-13) and must be closed before a public
deployment of the Academy:

1. Privacy policy completion: operator identity and contact, legal grounds, data retention, how users
   exercise their rights, international transfers.
2. Terms of Use page and whether users must accept it and the privacy policy (YouTube III.A.1, III.A.2).
3. Age restrictions and the "made for kids" status of the 9 embedded videos (III.E.4.j).
4. Decision D1 on Brevo click tracking and content retention ([ADR-0009](../decisions/0009-email-verification.md)).
5. YouTube compliance: the "indirect incentive" reading of topic-matched quizzes (concern 1) and the
   Referer check in production (concern 2).

## Deployment (separate approval)

Checklist: [infrastructure/academy-rollout.md](../../infrastructure/academy-rollout.md) (restore branch,
read-only checks, Render with Flyway V12, private seed, Vercel, smoke tests, consistency query, rollback).
W6-4 (`user_preferences`) takes **V13**.

## Deferred

AI question generation, progress and reward history
page (rewards show in the wallet history), recommendations by interests, answer review after a pass, admin
interface, more topics, Playwright in CI.

The free balance restore (plan v1.1 / S5) is implemented separately: `POST /api/v1/wallet/restore`
(API 0.13.0, V16, [api.md](../api.md#free-balance-restore-0130)); it requires no learning activity.
