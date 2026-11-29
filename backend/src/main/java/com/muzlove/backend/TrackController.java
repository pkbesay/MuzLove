package com.muzlove.backend;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
import org.springframework.web.server.ResponseStatusException;

import java.io.InputStream;

/** Authenticated endpoints for listing, streaming and uploading audio tracks. */
@RestController
@RequestMapping("/api/tracks")
@RequireAuthentication
public class TrackController {

    private final TrackUploadService trackUploadService;
    private final TrackCatalogService trackCatalogService;

    public TrackController(
            TrackUploadService trackUploadService,
            TrackCatalogService trackCatalogService
    ) {
        this.trackUploadService = trackUploadService;
        this.trackCatalogService = trackCatalogService;
    }

    /**
     * Returns the shared catalog and this account's uploads.
     * Page numbering starts at zero; page size is limited to 100 tracks.
     */
    @GetMapping
    public TrackPageResponse list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            HttpServletRequest request
    ) {
        AuthSession session = authenticatedSession(request);
        return trackCatalogService.list(
                session.getUser().getId(),
                page,
                size
        );
    }

    /**
     * Streams the original audio bytes. The track must be visible to the
     * authenticated account. This first version does not implement HTTP Range.
     */
    @GetMapping("/{id}/audio")
    public ResponseEntity<StreamingResponseBody> streamAudio(
            @PathVariable Long id,
            HttpServletRequest request
    ) {
        AuthSession session = authenticatedSession(request);
        TrackCatalogService.TrackAudio audio =
                trackCatalogService.openAudio(session.getUser().getId(), id);

        MediaType contentType;
        try {
            contentType = MediaType.parseMediaType(audio.mimeType());
        } catch (IllegalArgumentException exception) {
            contentType = MediaType.APPLICATION_OCTET_STREAM;
        }

        InputStream input = audio.inputStream();
        StreamingResponseBody body = output -> {
            try (input) {
                input.transferTo(output);
            }
        };

        return ResponseEntity.ok()
                .contentType(contentType)
                .contentLength(audio.sizeBytes())
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .body(body);
    }

    /**
     * Accepts multipart/form-data:
     * file, title, artist, optional album, durationMs.
     */
    @PostMapping(
            value = "/uploads",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public ResponseEntity<TrackUploadResponse> upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam("title") String title,
            @RequestParam("artist") String artist,
            @RequestParam(value = "album", required = false) String album,
            @RequestParam("durationMs") Integer durationMs,
            HttpServletRequest request
    ) {
        AuthSession session = authenticatedSession(request);

        TrackUploadResponse response = trackUploadService.upload(
                session.getUser(),
                file,
                title,
                artist,
                album,
                durationMs
        );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    private static AuthSession authenticatedSession(HttpServletRequest request) {
        AuthSession session = (AuthSession) request.getAttribute(
                AuthenticationInterceptor.AUTH_SESSION_ATTRIBUTE
        );
        if (session == null || session.getUser() == null
                || session.getUser().getId() == null) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "An authenticated account is required."
            );
        }
        return session;
    }
}
