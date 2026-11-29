package com.muzlove.backend;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.Locale;

/** Validates upload metadata and coordinates private file storage with the track row. */
@Service
public class TrackUploadService {

    private static final int MAX_TEXT_LENGTH = 200;
    private static final int MAX_DURATION_MS = 24 * 60 * 60 * 1000;

    private final TrackRepository trackRepository;
    private final AudioFileStorage audioFileStorage;

    public TrackUploadService(
            TrackRepository trackRepository,
            AudioFileStorage audioFileStorage
    ) {
        this.trackRepository = trackRepository;
        this.audioFileStorage = audioFileStorage;
    }

    public TrackUploadResponse upload(
            User owner,
            MultipartFile file,
            String title,
            String artist,
            String album,
            Integer durationMs
    ) {
        if (owner == null || owner.getId() == null) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "An authenticated account is required."
            );
        }

        String cleanTitle = requiredText(title, "Track title");
        String cleanArtist = requiredText(artist, "Artist");
        String cleanAlbum = optionalText(album, "Album");

        if (durationMs == null
                || durationMs < 1
                || durationMs > MAX_DURATION_MS) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Track duration must be between 1 ms and 24 hours."
            );
        }

        AudioFileStorage.StoredAudio stored =
                audioFileStorage.store(owner.getId(), file);

        try {
            if (trackRepository.existsByOwnerIdAndSha256(
                    owner.getId(),
                    stored.sha256()
            )) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "This audio file has already been uploaded to this account."
                );
            }

            Track track = new Track(
                    owner,
                    cleanTitle,
                    cleanArtist,
                    durationMs,
                    stored.storageKey(),
                    stored.mimeType(),
                    stored.sizeBytes(),
                    stored.sha256()
            );
            track.updateDetails(
                    cleanTitle,
                    cleanArtist,
                    cleanAlbum,
                    null,
                    null
            );

            Track saved = trackRepository.saveAndFlush(track);
            return TrackUploadResponse.from(saved);

        } catch (ResponseStatusException exception) {
            audioFileStorage.deleteQuietly(stored.storageKey());
            throw exception;
        } catch (DataIntegrityViolationException exception) {
            audioFileStorage.deleteQuietly(stored.storageKey());
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "This audio file has already been uploaded to this account.",
                    exception
            );
        } catch (RuntimeException exception) {
            audioFileStorage.deleteQuietly(stored.storageKey());
            throw exception;
        }
    }

    private static String requiredText(String value, String fieldName) {
        String clean = value == null ? "" : value.trim();
        if (clean.isEmpty() || clean.length() > MAX_TEXT_LENGTH) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    fieldName + " must contain between 1 and 200 characters."
            );
        }
        return clean;
    }

    private static String optionalText(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String clean = value.trim();
        if (clean.length() > MAX_TEXT_LENGTH) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    fieldName + " must not exceed 200 characters."
            );
        }
        return clean;
    }
}
