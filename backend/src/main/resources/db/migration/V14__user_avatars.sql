CREATE TABLE user_avatars (
    user_id BIGINT NOT NULL,
    jpeg BLOB NOT NULL,
    PRIMARY KEY (user_id),
    CONSTRAINT fk_user_avatars_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT ck_user_avatars_size CHECK (OCTET_LENGTH(jpeg) BETWEEN 1 AND 46080)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
