ALTER TABLE daily_plans ADD COLUMN active_millis BIGINT NOT NULL DEFAULT 0,
    ADD CHECK (active_millis >= 0);
UPDATE daily_plans SET active_millis = CAST(active_seconds AS SIGNED) * 1000;
ALTER TABLE daily_plans DROP CHECK daily_plans_chk_1, DROP COLUMN active_seconds,
    ADD CONSTRAINT ck_daily_streak_nonnegative CHECK (streak_count >= 0);

CREATE TABLE daily_study_sessions (
    id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
    user_id BIGINT NOT NULL,
    started_at DATETIME(3) NOT NULL,
    last_received_at DATETIME(3) NOT NULL,
    last_sequence BIGINT NOT NULL DEFAULT 0,
    active_owner BIGINT NULL,
    UNIQUE KEY uq_daily_study_active_owner (active_owner),
    FOREIGN KEY (user_id) REFERENCES users(id),
    CHECK (active_owner IS NULL OR active_owner = user_id),
    CHECK (last_sequence >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
