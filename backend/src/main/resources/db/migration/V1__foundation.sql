CREATE TABLE users (
    id BIGINT NOT NULL AUTO_INCREMENT,
    email VARCHAR(255) COLLATE utf8mb4_0900_as_cs NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    display_name VARCHAR(100) NOT NULL,
    avatar_url VARCHAR(500) NULL,
    role VARCHAR(10) NOT NULL DEFAULT 'USER',
    created_at DATETIME(3) NOT NULL DEFAULT (UTC_TIMESTAMP(3)),
    PRIMARY KEY (id),
    CONSTRAINT uq_users_email UNIQUE (email),
    CONSTRAINT ck_users_email CHECK (CHAR_LENGTH(TRIM(email)) > 0 AND BINARY email = BINARY LOWER(TRIM(email))),
    CONSTRAINT ck_users_password CHECK (CHAR_LENGTH(password_hash) = 60 AND LEFT(password_hash, 4) IN ('$2a$', '$2b$', '$2y$')),
    CONSTRAINT ck_users_name CHECK (CHAR_LENGTH(TRIM(display_name)) > 0),
    CONSTRAINT ck_users_role CHECK (BINARY role IN ('USER', 'ADMIN'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE topics (
    id BIGINT NOT NULL AUTO_INCREMENT,
    name VARCHAR(150) NOT NULL,
    description TEXT NULL,
    status VARCHAR(12) NOT NULL DEFAULT 'DRAFT',
    PRIMARY KEY (id),
    CONSTRAINT ck_topics_name CHECK (CHAR_LENGTH(TRIM(name)) > 0),
    CONSTRAINT ck_topics_status CHECK (BINARY status IN ('DRAFT', 'PUBLISHED', 'HIDDEN'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE vocabulary (
    id BIGINT NOT NULL AUTO_INCREMENT,
    topic_id BIGINT NOT NULL,
    word VARCHAR(120) NOT NULL,
    phonetic VARCHAR(120) NOT NULL,
    meaning_vi VARCHAR(500) NOT NULL,
    example_en TEXT NOT NULL,
    example_vi TEXT NULL,
    status VARCHAR(12) NOT NULL DEFAULT 'DRAFT',
    PRIMARY KEY (id),
    INDEX ix_vocabulary_topic_status (topic_id, status),
    CONSTRAINT fk_vocabulary_topic FOREIGN KEY (topic_id) REFERENCES topics(id) ON DELETE RESTRICT,
    CONSTRAINT ck_vocabulary_word CHECK (CHAR_LENGTH(TRIM(word)) > 0),
    CONSTRAINT ck_vocabulary_phonetic CHECK (CHAR_LENGTH(TRIM(phonetic)) > 0),
    CONSTRAINT ck_vocabulary_meaning CHECK (CHAR_LENGTH(TRIM(meaning_vi)) > 0),
    CONSTRAINT ck_vocabulary_example CHECK (CHAR_LENGTH(TRIM(example_en)) > 0),
    CONSTRAINT ck_vocabulary_status CHECK (BINARY status IN ('DRAFT', 'PUBLISHED', 'HIDDEN'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE notebook_entries (
    user_id BIGINT NOT NULL,
    vocabulary_id BIGINT NOT NULL,
    saved_at DATETIME(3) NOT NULL DEFAULT (UTC_TIMESTAMP(3)),
    PRIMARY KEY (user_id, vocabulary_id),
    INDEX ix_notebook_vocabulary (vocabulary_id),
    CONSTRAINT fk_notebook_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE RESTRICT,
    CONSTRAINT fk_notebook_vocabulary FOREIGN KEY (vocabulary_id) REFERENCES vocabulary(id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
