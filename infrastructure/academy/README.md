# Academy quiz content

The three Academy quizzes (Sports, Automotive, Geography;
10 questions each) are **not** in the repository, because they contain the answer keys. V12 creates the
tables; the content comes from a private seed:

- `infrastructure/academy/private/learning-quizzes.sql` — git-ignored, kept by the owner (back it up
  outside the repository). Written by hand from [docs/academy/materials](../../docs/academy/materials).
- Safe to run repeatedly: fixed ids, `INSERT … ON CONFLICT (id) DO UPDATE`, nothing deleted, one
  transaction. Past submissions keep their stored results (`learning_submissions` is append-only).

## Format

```sql
INSERT INTO learning_quizzes (id, slug, topic, title_en, title_bg, description_en, description_bg, sort_order, published)
VALUES ('<uuid>', 'example-quiz', 'SPORTS', 'Title', 'Заглавие', 'Description', 'Описание', 10, TRUE)
ON CONFLICT (id) DO UPDATE SET …;

INSERT INTO learning_questions (id, quiz_id, position, prompt_en, prompt_bg, options_en, options_bg, correct_index)
VALUES ('<uuid>', '<quiz uuid>', 1, 'Question?', 'Въпрос?', ARRAY['A', 'B', 'C', 'D'], ARRAY['А', 'Б', 'В', 'Г'], 2)
ON CONFLICT (id) DO UPDATE SET …;
```

Topics: `SPORTS`, `AUTOMOTIVE`, `GEOGRAPHY`. Exactly 4 options per language;
`correct_index` is 0–3. Vary the position of the correct option.

## Applying it

Local Docker database (after the backend has applied V12):

```sh
docker exec -i casino-postgres psql -U <user> -d casino -v ON_ERROR_STOP=1 < infrastructure/academy/private/learning-quizzes.sql
```

Neon (staging or production): only with the owner's approval, after the deployment that applies V12,
following the rollout runbook (restore branch first, read-only checks before and after).
