package com.muzlove.backend;

import java.time.Instant;

/** Public metadata returned after a successful private audio upload. */
public record TrackUploadResponse(
        Long id,
        String title,
        String artist,
        String album,
        int durationMs,
        String mimeType,
        long sizeBytes,
        String sha256,
        Instant createdAt
) {
    public static TrackUploadResponse from(Track track) {
        return new TrackUploadResponse(
                track.getId(),
                track.getTitle(),
                track.getArtist(),
                track.getAlbum(),
                track.getDurationMs(),
                track.getMimeType(),
                track.getSizeBytes(),
                track.getSha256(),
                track.getCreatedAt()
        );
    }
}
