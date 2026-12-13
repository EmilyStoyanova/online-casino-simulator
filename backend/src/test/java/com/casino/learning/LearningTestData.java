package com.casino.learning;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Test quizzes written straight into the database, as the private seed does in real environments. In every
 * test quiz the correct option of question {@code n} (position 1…) has the original index {@code n % 4}, so
 * tests can answer correctly or wrongly by the stable option index.
 */
public final class LearningTestData {

    private LearningTestData() {
    }

    /** A published quiz with {@code questions} questions; returns the quiz id. */
    public static UUID insertQuiz(JdbcTemplate jdbc, String slug, int questions) {
        UUID quizId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO learning_quizzes (id, slug, topic, title_en, title_bg, description_en, description_bg, sort_order, published)
                VALUES (?, ?, 'SPORTS', ?, ?, 'Description', 'Описание', 0, TRUE)""",
                quizId, slug, "Title " + slug, "Заглавие " + slug);
        for (int n = 1; n <= questions; n++) {
            jdbc.update("""
                    INSERT INTO learning_questions (id, quiz_id, position, prompt_en, prompt_bg, options_en, options_bg, correct_index)
                    VALUES (?, ?, ?, ?, ?, ?::varchar[], ?::varchar[], ?)""",
                    UUID.randomUUID(), quizId, n, "Question " + n + "?", "Въпрос " + n + "?",
                    "{A " + n + ",B " + n + ",C " + n + ",D " + n + "}", "{А " + n + ",Б " + n + ",В " + n + ",Г " + n + "}",
                    correctIndex(n));
        }
        return quizId;
    }

    public static int correctIndex(int position) {
        return position % 4;
    }

    /** The quiz's question ids by position (1…). */
    public static List<UUID> questionIds(JdbcTemplate jdbc, UUID quizId) {
        return jdbc.queryForList("SELECT id FROM learning_questions WHERE quiz_id = ? ORDER BY position", UUID.class, quizId);
    }

    /** Answers as JSON-ready pairs: the first {@code correct} questions right, the rest wrong. */
    public static List<Object[]> answers(JdbcTemplate jdbc, UUID quizId, int correct) {
        List<UUID> ids = questionIds(jdbc, quizId);
        List<Object[]> answers = new ArrayList<>();
        for (int i = 0; i < ids.size(); i++) {
            int position = i + 1;
            int index = i < correct ? correctIndex(position) : (correctIndex(position) + 1) % 4;
            answers.add(new Object[] {ids.get(i), index});
        }
        return answers;
    }

    /** The same answers as a request body. */
    public static String answersJson(List<Object[]> answers) {
        StringBuilder json = new StringBuilder("{\"answers\":[");
        for (int i = 0; i < answers.size(); i++) {
            json.append(i > 0 ? "," : "").append("{\"questionId\":\"").append(answers.get(i)[0])
                    .append("\",\"optionIndex\":").append(answers.get(i)[1]).append('}');
        }
        return json.append("]}").toString();
    }
}
