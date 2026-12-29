# Rollout of the Educational Academy (V12, API 0.9.0)

**State observed on 2026-12-29:** V12 (and V13–V16) are applied on the public deployment, API 0.13.0. Which steps
of this checklist were followed is not recorded, so its boxes stay open.

Checklist for the public deployment (Render + Neon `staging` + Vercel). Every step
marked **A** needs the owner's explicit approval at the time it runs. Pattern and details:
[production-rollout.md](production-rollout.md) (§6 migrations, §7 order, §11 rollback) and
[roulette-rollout.md §4](roulette-rollout.md#4-restore-point-staging-before-week-04) (restore point).

> **Update 2026-12-13.** A deploy of the current `main` (once the legal compliance change is committed) also
> applies **V13** (legal acceptance and account deletion, [legal-compliance.md](../docs/plans/legal-compliance.md)):
> every existing player must accept the Terms of Use and acknowledge the Privacy Policy before playing.
> Expect two migrations in §3 (`12 - create learning`, `13 - add legal acceptance and account deletion`,
> "now at version v13") and `V13: legal acceptance and account deletion` in §4. Do **not** set
> `VITE_ACADEMY_VIDEOS` in Vercel: the videos stay off, and the video smoke test in §7 is skipped.

## 0. Before the rollout

- [ ] The Academy commit is on `main` and CI is green; the deploy commit SHA is noted.
- [ ] Every item of [Public deployment blockers](../docs/plans/week-07-08-learning.md#public-deployment-blockers-unresolved)
      and of [legal-compliance.md](../docs/plans/legal-compliance.md#public-deployment-blockers) is closed.
- [ ] The private seed `infrastructure/academy/private/learning-quizzes.sql` exists locally and is backed up
      outside the repository.
- [ ] The 9 videos still exist and allow embedding (oEmbed check, as on 2026-12-12).

## 1. Read-only preflight at V11 (A: reads Neon)

```sh
bash infrastructure/neon/readonly-query.sh < infrastructure/neon/verify-migrations.sql   # V11: email verification, unexpected_tables 0
bash infrastructure/neon/readonly-query.sh < infrastructure/neon/verify-wallets.sql      # all violation counters 0
bash infrastructure/neon/readonly-query.sh < infrastructure/neon/verify-roulette.sql     # all violation counters 0
```

Note the baseline counts (players, wallets, ledger entries). Stop on any non-zero violation.

## 2. Restore point (A)

Neon Console → `staging` → **Create branch** `staging-before-academy` from the current point in time,
directly before step 3. Nothing connects to it. If it cannot be created (branch limit), **stop**: no
branch is deleted to make room without a separate decision.

## 3. Render deployment and Flyway V12 (A: migrates Neon)

Render → **Manual Deploy** → the deploy commit. Expected log:

```
Current version of schema "public": 11
Migrating schema "public" to version "12 - create learning"
Successfully applied 1 migration to schema "public", now at version v12 (execution time …)
Started CasinoSimulatorApplication
```

- V12 creates three empty tables and replaces the two checks of `wallet_transactions` (a short
  `ACCESS EXCLUSIVE` lock while the existing rows are checked); it writes no rows.
- The previous instance keeps serving until the new one is healthy; it ignores the new tables.
- **Stop** (Suspend) on a current version other than 11 or on any other migration.

## 4. Read-only checks at V12 (A: reads Neon)

- [ ] `verify-migrations.sql` reports `V12: Academy quizzes`, `unexpected_tables` 0, the baseline counts.
- [ ] `verify-wallets.sql` and `verify-roulette.sql`: all violation counters 0.
- [ ] `GET /api/v1/system/status` → `schemaVersion` 12.

## 5. Private quiz content (A: writes Neon)

Run the private seed once against `staging` (one transaction, re-runnable): either Neon Console → SQL
Editor on branch `staging` with the file's content, or `psql` with the credentials of `.env.neon` in the
same container pattern as `readonly-query.sh`, but without its read-only wrapper. The file never goes into
the repository, a ticket, a chat or a log.

Then, read-only (`readonly-query.sh`), the Academy consistency query of §8: expected `3, 30, 0, 0, 0, 0`.

## 6. Vercel deployment (A)

Vercel → Deployments → the canceled deployment of the **same commit** → **Redeploy** with "Use project's
Ignore Build Step" cleared; check the deployed commit SHA. Order matters: the backend (step 3) first, so
the new frontend never calls a missing API.

- [ ] Response headers of `/academy` contain `frame-src https://www.youtube-nocookie.com` and
      `Referrer-Policy: same-origin`.

## 7. Production smoke tests

Signed out:
- [ ] `/terms` and `/privacy` open in English and Bulgarian; the footer links work on every page.

As an existing test player (V13):
- [ ] After sign-in only the acceptance page shows; after both confirmations the wallet loads.

As an existing test player (approval A for the steps that write):
- [ ] `/academy` lists Sports, Automotive and Geography, each with 10 questions and "3 attempts left today".
- [ ] DevTools → the quiz response contains no answer key (no `correctIndex` field).
- [ ] Only if the videos are enabled: video page, DevTools → Network shows **no** request to YouTube before
      "Load video"; after it, the player loads from `youtube-nocookie.com` and plays (no error 153).
- [ ] As the administrator, `GET /api/v1/learning/quizzes` answers `403`.
- [ ] **(A, writes; point of no return for an application rollback, §9)** Pass one quiz: result
      "Quiz passed", +100 coins in the header and a "Learning reward" entry in the wallet history; a second
      pass of the same quiz shows "Practice attempt: the reward for this quiz was already received." and no new entry.

## 8. Wallet and database consistency (read-only, after §5 and after §7)

`verify-wallets.sql` and `verify-roulette.sql` (all 0), then this query through `readonly-query.sh`:

```sql
SELECT (SELECT count(*) FROM learning_quizzes WHERE published) AS published_quizzes,
       (SELECT count(*) FROM learning_questions) AS questions,
       (SELECT count(*) FROM learning_quizzes q
         WHERE (SELECT count(*) FROM learning_questions x WHERE x.quiz_id = q.id) <> 10) AS quizzes_without_10_questions,
       (SELECT count(*) FROM wallet_transactions WHERE type = 'LEARNING_REWARD')
         - (SELECT count(*) FROM learning_submissions WHERE reward_status = 'GRANTED') AS unmatched_reward_entries,
       (SELECT count(*) FROM learning_submissions s
          JOIN wallet_transactions t ON t.id = s.reward_transaction_id
          JOIN wallets w ON w.id = t.wallet_id
         WHERE t.type <> 'LEARNING_REWARD' OR t.amount <> s.reward_coins OR w.user_id <> s.user_id
            OR t.reference <> s.id::text) AS mismatched_rewards,
       (SELECT count(*) FROM (SELECT 1 FROM learning_submissions
                               WHERE reward_status = 'GRANTED' GROUP BY user_id, quiz_id HAVING count(*) > 1) d) AS double_rewards;
```

Expected: `3, 30, 0, 0, 0, 0`. Any other value: stop and investigate before further use.

## 9. Rollback

- **V12 fails:** Flyway rolls the migration back (one transaction); the schema stays at V11 and the old
  instance keeps serving. Fix forward.
- **Hide the Academy without a deploy (A, writes):** `UPDATE learning_quizzes SET published = false;` —
  the list becomes empty and submissions answer `404`; wallets and past results are untouched.
- **Application rollback to `99cd7db`** (Render → previous deploy, Vercel → Instant Rollback): safe
  **only while no `LEARNING_REWARD` entry exists** (the old build does not know that ledger type and would
  fail to read such a wallet history). The extra tables are ignored, and Flyway ignores the newer V12.
  After the first reward: fix forward instead.
- **Database restore** to `staging-before-academy` removes V12 **and every account, wallet entry, round and
  submission created since**; last resort only, with its own approval. The next deploy applies V12 again.
- Restore points are kept; deleting `staging-before-academy` needs a separate approval.
