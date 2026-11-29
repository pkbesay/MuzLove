package com.muzlove.backend;

import org.springframework.data.domain.Page;

import java.util.List;

/** Stable pagination response for the mobile and web clients. */
public record TrackPageResponse(
        List<TrackResponse> items,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last
) {
    public static TrackPageResponse from(Page<Track> tracks) {
        return new TrackPageResponse(
                tracks.getContent().stream()
                        .map(TrackResponse::from)
                        .toList(),
                tracks.getNumber(),
                tracks.getSize(),
                tracks.getTotalElements(),
                tracks.getTotalPages(),
                tracks.isFirst(),
                tracks.isLast()
        );
    }
}
