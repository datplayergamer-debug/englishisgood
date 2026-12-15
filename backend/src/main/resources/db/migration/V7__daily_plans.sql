CREATE TABLE daily_plans (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    plan_date DATE NOT NULL,
    difficulty ENUM('EASY','MEDIUM','HARD') NOT NULL,
    active_seconds INT NOT NULL DEFAULT 0,
    streak_count INT NOT NULL DEFAULT 0,
    completed_at DATETIME(3) NULL,
    UNIQUE KEY uq_daily_plan_date (user_id, plan_date),
    UNIQUE KEY uq_daily_plan_owner (user_id, id),
    FOREIGN KEY (user_id) REFERENCES users(id),
    CHECK (active_seconds >= 0 AND streak_count >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE daily_tasks (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    plan_id BIGINT NOT NULL,
    slot_number INT NOT NULL,
    task_type ENUM('FLASHCARD','QUIZ','STORY') NOT NULL,
    target_id BIGINT NOT NULL,
    story_mode ENUM('EASY','HARD') NULL,
    completed_at DATETIME(3) NULL,
    UNIQUE KEY uq_daily_task_slot (plan_id, slot_number),
    FOREIGN KEY (plan_id) REFERENCES daily_plans(id),
    CHECK (slot_number > 0 AND target_id > 0),
    CHECK (task_type = 'STORY' OR story_mode IS NULL)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE point_transactions (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    plan_id BIGINT NOT NULL,
    delta INT NOT NULL,
    reason VARCHAR(30) NOT NULL,
    source_type VARCHAR(30) NOT NULL,
    source_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    event_type ENUM('FLASHCARD','QUIZ','STORY') NULL,
    event_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NULL,
    created_at DATETIME(3) NOT NULL,
    UNIQUE KEY uq_point_source (user_id, reason, source_type, source_id),
    UNIQUE KEY uq_point_event (user_id, event_type, event_id),
    FOREIGN KEY (user_id, plan_id) REFERENCES daily_plans(user_id, id),
    CHECK ((event_id IS NULL) = (event_type IS NULL)),
    CHECK (reason NOT IN ('TASK_COMPLETED','EXTRA_STUDY') OR event_id IS NOT NULL)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE daily_flashcard_sessions (
    id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
    user_id BIGINT NOT NULL,
    topic_id BIGINT NOT NULL,
    vocabulary_ids JSON NOT NULL,
    completed_at DATETIME(3) NULL,
    FOREIGN KEY (user_id) REFERENCES users(id),
    FOREIGN KEY (topic_id) REFERENCES topics(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
