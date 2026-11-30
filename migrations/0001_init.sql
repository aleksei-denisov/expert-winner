-- Multi-user schema for «Дом: счётчики и расходы».
-- users: one row per account (open self-signup, PBKDF2 hash + per-user salt).
-- state: one row per user, optimistic concurrency via rev (mirrors the old KV shape).
-- backups: daily snapshot per user, cleaned up after 90 days by the worker.
CREATE TABLE users (
  id         TEXT PRIMARY KEY,
  login      TEXT NOT NULL UNIQUE,
  pw_hash    TEXT NOT NULL,
  salt       TEXT NOT NULL,
  created_at TEXT NOT NULL
);

CREATE TABLE state (
  user_id    TEXT PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
  rev        INTEGER NOT NULL DEFAULT 0,
  updated_at TEXT,
  data       TEXT NOT NULL
);

CREATE TABLE backups (
  user_id    TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  day        TEXT NOT NULL,
  updated_at TEXT NOT NULL,
  data       TEXT NOT NULL,
  PRIMARY KEY (user_id, day)
);
