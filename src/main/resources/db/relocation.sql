CREATE TABLE IF NOT EXISTS relocation_items (
    application_id BIGINT NOT NULL REFERENCES applications(id),
    item_name VARCHAR(64) NOT NULL,
    completed BOOLEAN NOT NULL DEFAULT FALSE,
    PRIMARY KEY (application_id, item_name)
);
