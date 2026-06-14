CREATE TABLE IF NOT EXISTS happy_things
(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    text_content TEXT
);

CREATE TABLE IF NOT EXISTS class_bookings (
    id INTEGER PRIMARY KEY AUTOINCREMENT, -- auto-incrementing primary key
    external_id INTEGER DEFAULT 0, -- the unique booking ID provided by external source
    site_id TEXT NOT NULL, -- site identifier
    class_date TEXT NOT NULL, -- class date in YYYY-MM-DD format, used for exact matching
    class_time TEXT NOT NULL, -- class time in MM:HH
    class_name TEXT NOT NULL, -- class name
    seat_priorities TEXT, -- comma-separated list of seat priorities, ordered by priority
    booking_status TEXT NOT NULL,
    current_seat INTEGER DEFAULT 0,
    booking_starts_at DATETIME NOT NULL,
    booking_ends_at DATETIME NOT NULL,
    schedule_id INTEGER,
    class_extra TEXT,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL
);

CREATE UNIQUE INDEX IF NOT EXISTS idx_class_bookings_external_id
    ON class_bookings (external_id);

CREATE UNIQUE INDEX IF NOT EXISTS idx_class_bookings_site_time_date
    ON class_bookings (site_id, class_date, class_time);

CREATE TABLE IF NOT EXISTS quotes (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    chat_id         INTEGER NOT NULL,        -- group the quote belongs to (from_chat_id)
    message_id      INTEGER NOT NULL,        -- original message id, used to re-forward
    author_id       INTEGER,                 -- original author user id
    author_name     TEXT,                    -- display name snapshot (for previews)
    text_content    TEXT,                    -- snapshot of text/caption (preview + fallback)
    added_by_id     INTEGER NOT NULL,        -- who ran /add_quote
    created_at      TEXT    NOT NULL DEFAULT (datetime('now'))
);

CREATE UNIQUE INDEX IF NOT EXISTS idx_quotes_chat_msg ON quotes (chat_id, message_id);

CREATE TABLE IF NOT EXISTS class_schedules (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    site_id TEXT NOT NULL,
    class_name TEXT NOT NULL,
    instructor TEXT,
    day_of_week INTEGER NOT NULL,
    class_time TEXT NOT NULL,
    seat_priorities TEXT,
    active INTEGER NOT NULL DEFAULT 1,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL
);

