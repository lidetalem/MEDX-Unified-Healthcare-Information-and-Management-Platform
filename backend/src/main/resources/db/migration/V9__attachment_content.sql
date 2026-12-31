-- File bytes, used when STORAGE_TYPE=database
CREATE TABLE attachment_content (
    storage_key  VARCHAR(200) PRIMARY KEY,
    data         BYTEA        NOT NULL
);
