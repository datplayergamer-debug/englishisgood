ALTER TABLE quiz_answers
    ADD COLUMN display_position INT NULL,
    ADD COLUMN option_order CHAR(4) CHARACTER SET ascii COLLATE ascii_bin NULL,
    ADD UNIQUE KEY uq_quiz_answers_display_position (attempt_id, display_position),
    ADD CONSTRAINT ck_quiz_answers_display_order CHECK (
        (display_position IS NULL AND option_order IS NULL)
        OR (display_position IS NOT NULL AND display_position > 0 AND option_order IS NOT NULL)
    );
