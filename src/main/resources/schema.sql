CREATE TABLE IF NOT EXISTS happy_things
(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    text_content TEXT
);

CREATE TABLE IF NOT EXISTS scrape_targets
(
    id                INTEGER PRIMARY KEY AUTOINCREMENT,
    name              TEXT    NOT NULL,
    url               TEXT    NOT NULL,
    scrape_details    TEXT    NOT NULL,
    trigger_condition TEXT    NOT NULL,
    is_active         INTEGER NOT NULL DEFAULT 1,
    created_at        TEXT    NOT NULL DEFAULT (datetime('now')),
    updated_at        TEXT    NOT NULL DEFAULT (datetime('now'))
);
