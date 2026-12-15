ALTER TABLE point_transactions
    MODIFY plan_id BIGINT NULL,
    ADD CONSTRAINT fk_point_owner FOREIGN KEY (user_id) REFERENCES users(id),
    ADD UNIQUE KEY uq_point_owner_id (user_id, id),
    ADD CHECK (
        (reason = 'ITEM_PURCHASE' AND plan_id IS NULL AND delta < 0
            AND source_type = 'STREAK_FREEZE' AND event_id IS NULL)
        OR (reason <> 'ITEM_PURCHASE' AND plan_id IS NOT NULL)
    );

CREATE TABLE streak_freeze_uses (
    user_id BIGINT NOT NULL,
    protected_date DATE NOT NULL,
    purchase_id BIGINT NOT NULL,
    PRIMARY KEY (user_id, protected_date),
    UNIQUE KEY uq_freeze_purchase (purchase_id),
    CONSTRAINT fk_freeze_purchase FOREIGN KEY (user_id, purchase_id)
        REFERENCES point_transactions(user_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
