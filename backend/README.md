# MuzLove Backend

Spring Boot backend for MuzLove. It provides account registration, login, token refresh, profile lookup, logout, and per-account synchronization.

## Requirements

- Docker Engine
- Docker Compose v2

Java 21 and Maven are used inside the Docker build stage.

## Local setup

1. From the repository root, copy `.env.example` to `.env`.
2. Replace `POSTGRES_PASSWORD` in `.env` with a unique, long random password. Do not commit `.env`.
3. Start the services:

   ```bash
   docker compose up -d --build
   ```

4. Check the health endpoint:

   ```bash
   curl http://127.0.0.1:18080/api/health
   ```

The backend is intentionally published only on `127.0.0.1:18080`. On a VPS, put a reverse proxy with HTTPS in front of it. Do not expose PostgreSQL's port to the public internet.

## API

- `POST /api/auth/register`
- `POST /api/auth/login`
- `POST /api/auth/refresh`
- `GET /api/auth/me` (Bearer access token required)
- `POST /api/auth/logout` (Bearer access token required)
- `GET /api/sync` (Bearer access token required)
- `PUT /api/sync` (Bearer access token required)

## Database persistence

PostgreSQL data is stored in the Docker named volume `muzlove_data`. The volume is not part of this Git repository. Back it up separately before migrations or server changes.

**Warning:** `docker compose down -v` removes the named database volume and its data. Use `docker compose down` when you only need to stop the services.

## Secrets and user data

- Keep the real `.env` file out of Git.
- Never commit database dumps, passwords, access tokens, private keys, uploaded music, or user data.
- Use a separate secret password on each environment.

## Music database

Track metadata lives in the `tracks` table (entity `Track`, repository `TrackRepository`). The table is created automatically on the next start of the backend (`ddl-auto=update`); `backend/db/music_schema.sql` is a readable copy of the schema.

- Audio files are **not** stored in PostgreSQL, only their path (`storage_key`) in the server's file storage. The file storage itself (a Docker volume plus upload/download endpoints) is not part of this change yet.
- `owner_id` empty means a shared catalog track; otherwise the track belongs to that account and only it can see it.
- Ids 1–10 are reserved for the tracks built into the Android app, new rows start from 1000.
- Deleting is soft (`deleted_at`), the row stays until the file is removed from storage.
