ALTER TABLE vocabulary ADD UNIQUE KEY uq_vocabulary_topic_id (topic_id, id);

CREATE TABLE stories (
    id BIGINT NOT NULL AUTO_INCREMENT,
    topic_id BIGINT NOT NULL,
    replaces_story_id BIGINT NULL,
    title VARCHAR(200) NOT NULL,
    body_template TEXT NOT NULL,
    status VARCHAR(12) NOT NULL DEFAULT 'DRAFT',
    sentence_count INT NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uq_stories_topic_id (topic_id, id),
    UNIQUE KEY uq_stories_replaces (replaces_story_id),
    INDEX ix_stories_topic_status (topic_id, status),
    CONSTRAINT fk_stories_topic FOREIGN KEY (topic_id) REFERENCES topics(id) ON DELETE RESTRICT,
    CONSTRAINT fk_stories_previous FOREIGN KEY (topic_id, replaces_story_id)
        REFERENCES stories(topic_id, id) ON DELETE RESTRICT,
    CONSTRAINT ck_stories_text CHECK (CHAR_LENGTH(TRIM(title)) > 0 AND CHAR_LENGTH(TRIM(body_template)) > 0),
    CONSTRAINT ck_stories_status CHECK (BINARY status IN ('DRAFT', 'PUBLISHED', 'HIDDEN')),
    CONSTRAINT ck_stories_sentence_count CHECK (sentence_count > 0 AND
        (BINARY status <> 'PUBLISHED' OR sentence_count BETWEEN 10 AND 15))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE story_keywords (
    id BIGINT NOT NULL AUTO_INCREMENT,
    story_id BIGINT NOT NULL,
    topic_id BIGINT NOT NULL,
    vocabulary_id BIGINT NOT NULL,
    blank_number INT NOT NULL,
    answer_form VARCHAR(120) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uq_story_keywords_position (story_id, blank_number),
    UNIQUE KEY uq_story_keywords_story_id (story_id, id),
    CONSTRAINT fk_story_keywords_story FOREIGN KEY (topic_id, story_id)
        REFERENCES stories(topic_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_story_keywords_vocabulary FOREIGN KEY (topic_id, vocabulary_id)
        REFERENCES vocabulary(topic_id, id) ON DELETE RESTRICT,
    CONSTRAINT ck_story_keywords_position CHECK (blank_number > 0),
    CONSTRAINT ck_story_keywords_answer CHECK (CHAR_LENGTH(TRIM(answer_form)) > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE story_attempts (
    attempt_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    user_id BIGINT NOT NULL,
    story_id BIGINT NOT NULL,
    mode VARCHAR(4) NOT NULL,
    request_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    correct_count INT NOT NULL,
    total_count INT NOT NULL,
    score DECIMAL(4,2) NOT NULL,
    submitted_at DATETIME(3) NOT NULL DEFAULT (UTC_TIMESTAMP(3)),
    PRIMARY KEY (attempt_id),
    UNIQUE KEY uq_story_attempts_story_attempt (story_id, attempt_id),
    INDEX ix_story_attempts_user_time (user_id, submitted_at, attempt_id),
    CONSTRAINT fk_story_attempts_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE RESTRICT,
    CONSTRAINT fk_story_attempts_story FOREIGN KEY (story_id) REFERENCES stories(id) ON DELETE RESTRICT,
    CONSTRAINT ck_story_attempts_mode CHECK (BINARY mode IN ('EASY', 'HARD')),
    CONSTRAINT ck_story_attempts_count CHECK (total_count > 0 AND correct_count BETWEEN 0 AND total_count),
    CONSTRAINT ck_story_attempts_score CHECK (score BETWEEN 0 AND 10)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE story_answers (
    attempt_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    keyword_id BIGINT NOT NULL,
    story_id BIGINT NOT NULL,
    submitted_text VARCHAR(120) NULL,
    is_correct BOOLEAN NOT NULL,
    PRIMARY KEY (attempt_id, keyword_id),
    CONSTRAINT fk_story_answers_attempt FOREIGN KEY (story_id, attempt_id)
        REFERENCES story_attempts(story_id, attempt_id) ON DELETE RESTRICT,
    CONSTRAINT fk_story_answers_keyword FOREIGN KEY (story_id, keyword_id)
        REFERENCES story_keywords(story_id, id) ON DELETE RESTRICT,
    CONSTRAINT ck_story_answers_correct CHECK (is_correct IN (0, 1) AND (submitted_text IS NOT NULL OR is_correct = 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
