CREATE TABLE notebook_ai_words (
    user_id BIGINT NOT NULL,
    normalized_word VARCHAR(50) COLLATE utf8mb4_bin NOT NULL,
    word VARCHAR(50) NOT NULL,
    meaning_vi VARCHAR(500) NOT NULL,
    example_en VARCHAR(500) NOT NULL,
    example_vi VARCHAR(500) NOT NULL,
    saved_at DATETIME(3) NOT NULL DEFAULT (UTC_TIMESTAMP(3)),
    PRIMARY KEY (user_id, normalized_word),
    CONSTRAINT fk_notebook_ai_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
