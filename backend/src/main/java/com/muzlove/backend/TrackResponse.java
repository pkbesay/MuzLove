package com.muzlove.backend;

import java.time.Instant;

/** Public track metadata; internal storage keys are never exposed. */
public record TrackResponse(
        Long id,
        String title,
        String artist,
        String album,
        String genre,
        Short releaseYear,
        int durationMs,
        String mimeType,
        long sizeBytes,
        Instant createdAt,
        String audioUrl
) {
    public static TrackResponse from(Track track) {
        return new TrackResponse(
                track.getId(),
                track.getTitle(),
                track.getArtist(),
                track.getAlbum(),
                track.getGenre(),
                track.getReleaseYear(),
                track.getDurationMs(),
                track.getMimeType(),
                track.getSizeBytes(),
                track.getCreatedAt(),
                "/api/tracks/" + track.getId() + "/audio"
        );
    }
}
