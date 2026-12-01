-- Copy of a user's state taken just before its version (data.v) is raised,
-- e.g. the last v2 state before the first v3 write. Never cleaned up.
CREATE TABLE snapshots (
  user_id    TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  v          INTEGER NOT NULL,
  rev        INTEGER NOT NULL,
  updated_at TEXT,
  data       TEXT NOT NULL,
  PRIMARY KEY (user_id, v)
);
