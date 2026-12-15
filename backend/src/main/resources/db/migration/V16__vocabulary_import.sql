ALTER TABLE vocabulary
    ADD COLUMN word_atlas_id VARCHAR(120) CHARACTER SET ascii COLLATE ascii_bin NULL,
    ADD COLUMN word_atlas_commit CHAR(40) CHARACTER SET ascii COLLATE ascii_bin NULL,
    ADD CONSTRAINT uq_vocabulary_word_atlas UNIQUE (topic_id, word_atlas_id);
