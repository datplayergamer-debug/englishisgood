CREATE TABLE quizzes (
    id BIGINT NOT NULL AUTO_INCREMENT,
    topic_id BIGINT NOT NULL,
    replaces_quiz_id BIGINT NULL,
    title VARCHAR(200) NOT NULL,
    status VARCHAR(12) NOT NULL DEFAULT 'DRAFT',
    published_at DATETIME(3) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uq_quizzes_replaces (replaces_quiz_id),
    INDEX ix_quizzes_topic_status (topic_id, status),
    CONSTRAINT fk_quizzes_topic FOREIGN KEY (topic_id) REFERENCES topics(id) ON DELETE RESTRICT,
    CONSTRAINT fk_quizzes_previous FOREIGN KEY (replaces_quiz_id) REFERENCES quizzes(id) ON DELETE RESTRICT,
    CONSTRAINT ck_quizzes_title CHECK (CHAR_LENGTH(TRIM(title)) > 0),
    CONSTRAINT ck_quizzes_status CHECK (
        (BINARY status = 'DRAFT' AND published_at IS NULL)
        OR (BINARY status = 'PUBLISHED' AND published_at IS NOT NULL)
        OR BINARY status = 'HIDDEN'
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE quiz_questions (
    id BIGINT NOT NULL AUTO_INCREMENT,
    quiz_id BIGINT NOT NULL,
    position INT NOT NULL,
    prompt TEXT NOT NULL,
    option_a VARCHAR(500) NOT NULL,
    option_b VARCHAR(500) NOT NULL,
    option_c VARCHAR(500) NOT NULL,
    option_d VARCHAR(500) NOT NULL,
    correct_key CHAR(1) NOT NULL,
    explanation TEXT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uq_quiz_questions_position (quiz_id, position),
    UNIQUE KEY uq_quiz_questions_quiz_id (quiz_id, id),
    CONSTRAINT fk_quiz_questions_quiz FOREIGN KEY (quiz_id) REFERENCES quizzes(id) ON DELETE RESTRICT,
    CONSTRAINT ck_quiz_questions_position CHECK (position > 0),
    CONSTRAINT ck_quiz_questions_text CHECK (
        CHAR_LENGTH(TRIM(prompt)) > 0
        AND CHAR_LENGTH(TRIM(option_a)) > 0 AND CHAR_LENGTH(TRIM(option_b)) > 0
        AND CHAR_LENGTH(TRIM(option_c)) > 0 AND CHAR_LENGTH(TRIM(option_d)) > 0
    ),
    CONSTRAINT ck_quiz_questions_correct_key CHECK (BINARY correct_key IN ('A', 'B', 'C', 'D'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE quiz_attempts (
    attempt_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    user_id BIGINT NOT NULL,
    quiz_id BIGINT NOT NULL,
    request_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    correct_count INT NOT NULL,
    total_count INT NOT NULL,
    score DECIMAL(4,2) NOT NULL,
    submitted_at DATETIME(3) NOT NULL DEFAULT (UTC_TIMESTAMP(3)),
    PRIMARY KEY (attempt_id),
    UNIQUE KEY uq_quiz_attempts_quiz_attempt (quiz_id, attempt_id),
    INDEX ix_quiz_attempts_user_time (user_id, submitted_at, attempt_id),
    CONSTRAINT fk_quiz_attempts_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE RESTRICT,
    CONSTRAINT fk_quiz_attempts_quiz FOREIGN KEY (quiz_id) REFERENCES quizzes(id) ON DELETE RESTRICT,
    CONSTRAINT ck_quiz_attempts_count CHECK (total_count > 0 AND correct_count BETWEEN 0 AND total_count),
    CONSTRAINT ck_quiz_attempts_score CHECK (score BETWEEN 0 AND 10)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE quiz_answers (
    attempt_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    question_id BIGINT NOT NULL,
    quiz_id BIGINT NOT NULL,
    selected_key CHAR(1) NULL,
    is_correct BOOLEAN NOT NULL,
    PRIMARY KEY (attempt_id, question_id),
    CONSTRAINT fk_quiz_answers_attempt FOREIGN KEY (quiz_id, attempt_id)
        REFERENCES quiz_attempts(quiz_id, attempt_id) ON DELETE RESTRICT,
    CONSTRAINT fk_quiz_answers_question FOREIGN KEY (quiz_id, question_id)
        REFERENCES quiz_questions(quiz_id, id) ON DELETE RESTRICT,
    CONSTRAINT ck_quiz_answers_selected_key CHECK (BINARY selected_key IN ('A', 'B', 'C', 'D')),
    CONSTRAINT ck_quiz_answers_correct CHECK (is_correct IN (0, 1) AND (selected_key IS NOT NULL OR is_correct = 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
