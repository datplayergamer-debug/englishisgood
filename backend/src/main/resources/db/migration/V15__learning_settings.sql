CREATE TABLE learning_settings (
    id INT PRIMARY KEY CHECK (id = 1),
    revision INT NOT NULL DEFAULT 0,
    settings JSON NULL
) ENGINE=InnoDB;

INSERT INTO learning_settings (id) VALUES (1);

ALTER TABLE daily_plans ADD COLUMN rules JSON NULL;
