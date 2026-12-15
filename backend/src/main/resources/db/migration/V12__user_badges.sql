CREATE TABLE user_badges (
    user_id BIGINT NOT NULL,
    badge_code VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    earned_at DATETIME(3) NOT NULL,
    PRIMARY KEY (user_id, badge_code),
    CONSTRAINT fk_badge_owner FOREIGN KEY (user_id) REFERENCES users(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
