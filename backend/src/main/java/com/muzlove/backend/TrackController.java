package com.muzlove.backend;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Authenticated endpoints for uploading a user's own audio tracks. */
@RestController
@RequestMapping("/api/tracks")
@RequireAuthentication
public class TrackController {

    private final TrackUploadService trackUploadService;

    public TrackController(TrackUploadService trackUploadService) {
        this.trackUploadService = trackUploadService;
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
        AuthSession session = (AuthSession) request.getAttribute(
                AuthenticationInterceptor.AUTH_SESSION_ATTRIBUTE
        );

        TrackUploadResponse response = trackUploadService.upload(
                session == null ? null : session.getUser(),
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
}
