-- MuzLove: music catalog schema (PostgreSQL 17).
--
-- You normally do NOT need to run this file: the backend uses
-- spring.jpa.hibernate.ddl-auto=update and creates the same table from the
-- Track entity on the next start. It is kept here as a readable reference and
-- for creating the table by hand. It is written by hand to mirror Track.java;
-- if you change the entity, update this file too.
--
-- The two CHECK constraints below (duration_ms, size_bytes >= 0) exist only in
-- this hand-written SQL: the Track entity does not declare them, so a table that
-- Hibernate created on its own will not have them.
--
-- Audio files are NOT stored in the database. Only metadata and the path of the
-- file inside the server's file storage (storage_key) are kept here.

-- Ids 1..10 are reserved for the tracks built into the Android app
-- (the sync API only accepts those ids), so new rows start from 1000.
CREATE SEQUENCE IF NOT EXISTS tracks_seq START WITH 1000 INCREMENT BY 1;

CREATE TABLE IF NOT EXISTS tracks (
    id           BIGINT       NOT NULL PRIMARY KEY,
    -- NULL = shared catalog track, otherwise a file uploaded by that account.
    owner_id     BIGINT       REFERENCES users (id) ON DELETE CASCADE,
    title        VARCHAR(200) NOT NULL,
    artist       VARCHAR(200) NOT NULL,
    album        VARCHAR(200),
    genre        VARCHAR(80),
    release_year SMALLINT,
    duration_ms  INTEGER      NOT NULL CHECK (duration_ms >= 0),
    storage_key  VARCHAR(255) NOT NULL,
    mime_type    VARCHAR(100) NOT NULL,
    size_bytes   BIGINT       NOT NULL CHECK (size_bytes >= 0),
    sha256       CHAR(64)     NOT NULL,
    cover_key    VARCHAR(255),
    created_at   TIMESTAMPTZ  NOT NULL,
    -- Soft delete: row is hidden but kept until the file is removed from storage.
    deleted_at   TIMESTAMPTZ,
    CONSTRAINT uk_tracks_storage_key UNIQUE (storage_key),
    CONSTRAINT uk_tracks_owner_sha256 UNIQUE (owner_id, sha256)
);

CREATE INDEX IF NOT EXISTS idx_tracks_owner_id   ON tracks (owner_id);
CREATE INDEX IF NOT EXISTS idx_tracks_sha256     ON tracks (sha256);
CREATE INDEX IF NOT EXISTS idx_tracks_created_at ON tracks (created_at);
