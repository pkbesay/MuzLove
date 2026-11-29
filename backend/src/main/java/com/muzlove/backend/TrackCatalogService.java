package com.muzlove.backend;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.io.InputStream;

/** Reads only tracks and audio files visible to the authenticated account. */
@Service
public class TrackCatalogService {

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;

    private final TrackRepository trackRepository;
    private final AudioFileStorage audioFileStorage;

    public TrackCatalogService(
            TrackRepository trackRepository,
            AudioFileStorage audioFileStorage
    ) {
        this.trackRepository = trackRepository;
        this.audioFileStorage = audioFileStorage;
    }

    public TrackPageResponse list(Long userId, int page, int size) {
        requireUser(userId);

        if (page < 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Page must be zero or greater."
            );
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Page size must be between 1 and " + MAX_PAGE_SIZE + "."
            );
        }

        Page<Track> tracks = trackRepository.findVisible(
                userId,
                PageRequest.of(page, size)
        );
        return TrackPageResponse.from(tracks);
    }

    public TrackAudio openAudio(Long userId, Long trackId) {
        requireUser(userId);
        if (trackId == null || trackId < 1) {
            throw trackNotFound();
        }

        Track track = trackRepository.findVisibleById(trackId, userId)
                .orElseThrow(this::trackNotFound);

        InputStream input = audioFileStorage.openStream(track.getStorageKey());

        return new TrackAudio(
                input,
                track.getMimeType(),
                track.getSizeBytes()
        );
    }

    private static void requireUser(Long userId) {
        if (userId == null || userId < 1) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "An authenticated account is required."
            );
        }
    }

    private ResponseStatusException trackNotFound() {
        return new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Track not found."
        );
    }

    public record TrackAudio(
            InputStream inputStream,
            String mimeType,
            long sizeBytes
    ) {
    }
}
