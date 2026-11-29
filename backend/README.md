# MuzLove Backend

Spring Boot backend for MuzLove. It provides account registration, login, token refresh, profile lookup, logout, per-account synchronization, and authenticated audio uploads.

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
- `GET /api/tracks?page=0&size=20` (Bearer access token required; shared catalog plus the account's own uploads)
- `GET /api/tracks/{id}/audio` (Bearer access token required; streams an accessible audio file)
- `POST /api/tracks/uploads` (Bearer access token required, multipart form)

### Audio upload

Send a `multipart/form-data` request to `POST /api/tracks/uploads` with these fields:

- `file`: audio file (MP3, M4A, AAC, WAV, OGG or FLAC)
- `title`: track title (1–200 characters)
- `artist`: artist (1–200 characters)
- `album`: optional album (up to 200 characters)
- `durationMs`: duration in milliseconds (1 ms to 24 hours)

The default maximum audio file size is 50 MiB. It can be changed with `MUZLOVE_MAX_UPLOAD_BYTES`; the multipart request limits can be changed with `MUZLOVE_MAX_UPLOAD_SIZE` and `MUZLOVE_MAX_REQUEST_SIZE`.

The server detects the supported container signature instead of trusting the submitted filename or MIME type. It generates a random filename, calculates SHA-256, rejects duplicate uploads by the same account, and stores audio outside the public web root. The supplied title, artist, album and duration are metadata from the client; the server does not decode or independently verify the audio duration in this first upload iteration.

A successful upload returns HTTP 201 and the track metadata, including its new track ID. The storage path is never returned to the client.

### Track catalog and audio playback

`GET /api/tracks` returns a paginated list. Page numbering starts at `0`; the default page size is `20`, and the maximum is `100`. The response contains `items`, `page`, `size`, `totalElements`, `totalPages`, `first` and `last`. Each item includes its metadata and an `audioUrl`; private storage paths are never exposed. The list includes shared tracks and the authenticated account's own uploads, but never another account's uploads or soft-deleted tracks.

`GET /api/tracks/{id}/audio` streams the original audio bytes with the stored media type and content length. Shared tracks and the authenticated account's own uploads are accessible. Unknown tracks, another account's private tracks, and missing audio files return HTTP 404. HTTP Range requests are not implemented in this iteration.

## File and database persistence

PostgreSQL data is stored in the Docker named volume `muzlove_data`. Uploaded audio is stored separately in the Docker named volume `muzlove_uploads`, mounted privately at `/var/lib/muzlove/uploads` inside the backend container. Back up both volumes. The volume data is not part of this Git repository.

**Warning:** `docker compose down -v` removes both named volumes and permanently deletes the database and uploaded audio. Use `docker compose down` when you only need to stop the services.

## Secrets and user data

- Keep the real `.env` file out of Git.
- Never commit database dumps, passwords, access tokens, private keys, uploaded music, or user data.
- Use a separate secret password on each environment.
