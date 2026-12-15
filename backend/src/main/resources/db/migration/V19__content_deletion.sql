ALTER TABLE topics
    ADD COLUMN deleted_at DATETIME(3) NULL,
    ADD CONSTRAINT ck_topics_deleted_status CHECK (deleted_at IS NULL OR status = 'HIDDEN');

ALTER TABLE vocabulary
    ADD COLUMN deleted_at DATETIME(3) NULL,
    ADD CONSTRAINT ck_vocabulary_deleted_status CHECK (deleted_at IS NULL OR status = 'HIDDEN');

ALTER TABLE quizzes
    ADD COLUMN deleted_at DATETIME(3) NULL,
    ADD CONSTRAINT ck_quizzes_deleted_status CHECK (deleted_at IS NULL OR status = 'HIDDEN');

ALTER TABLE stories
    ADD COLUMN deleted_at DATETIME(3) NULL,
    ADD CONSTRAINT ck_stories_deleted_status CHECK (deleted_at IS NULL OR status = 'HIDDEN');
