ALTER TABLE stories
    ADD COLUMN ever_published BOOLEAN NOT NULL DEFAULT FALSE,
    DROP CHECK ck_stories_text,
    DROP CHECK ck_stories_sentence_count,
    ADD CONSTRAINT ck_stories_text CHECK (
        CHAR_LENGTH(TRIM(title)) > 0 AND
        (BINARY status = 'DRAFT' OR CHAR_LENGTH(TRIM(body_template)) > 0)
    ),
    ADD CONSTRAINT ck_stories_sentence_count CHECK (
        sentence_count >= 0 AND (BINARY status <> 'PUBLISHED' OR sentence_count BETWEEN 10 AND 15)
    );

UPDATE stories SET ever_published = TRUE WHERE status IN ('PUBLISHED', 'HIDDEN');
