package com.muzlove.backend;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class TrackUploadServiceTest {

    private static final Path STORAGE_DIRECTORY = Path.of(
            System.getProperty("java.io.tmpdir"),
            "muzlove-track-upload-service-tests"
    ).toAbsolutePath().normalize();

    @DynamicPropertySource
    static void storageProperties(DynamicPropertyRegistry registry) {
        registry.add(
                "muzlove.storage.path",
                () -> STORAGE_DIRECTORY.toString()
        );
    }

    @Autowired
    private TrackUploadService uploadService;

    @Autowired
    private TrackRepository trackRepository;

    @Autowired
    private UserRepository userRepository;

    @BeforeEach
    void cleanStorageBeforeTest() throws IOException {
        cleanStorageDirectory();
    }

    @AfterEach
    void cleanStorageAfterTest() throws IOException {
        cleanStorageDirectory();
    }

    private void cleanStorageDirectory() throws IOException {
        if (!Files.exists(STORAGE_DIRECTORY)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(STORAGE_DIRECTORY)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        }
    }

    private User createUser(String username) {
        return userRepository.saveAndFlush(new User(
                "Upload " + username,
                username,
                username + "@example.test",
                "x".repeat(60)
        ));
    }

    private static MockMultipartFile audioFile() {
        byte[] bytes = new byte[2048];
        bytes[0] = (byte) 'I';
        bytes[1] = (byte) 'D';
        bytes[2] = (byte) '3';
        return new MockMultipartFile(
                "file",
                "client-controlled-name.mp3",
                "application/octet-stream",
                bytes
        );
    }

    @Test
    void uploadsAudioAndPersistsOnlyMetadataInTrackRow() throws IOException {
        User owner = createUser("upload_owner");
        TrackUploadResponse response = uploadService.upload(
                owner,
                audioFile(),
                "  My Song  ",
                "  My Artist  ",
                "  My Album  ",
                184_000
        );

        assertNotNull(response.id());
        assertEquals("My Song", response.title());
        assertEquals("My Artist", response.artist());
        assertEquals("My Album", response.album());
        assertEquals(184_000, response.durationMs());
        assertEquals("audio/mpeg", response.mimeType());
        assertEquals(2048, response.sizeBytes());

        Track saved = trackRepository.findVisibleById(
                response.id(),
                owner.getId()
        ).orElseThrow();

        assertEquals(owner.getId(), saved.getOwner().getId());
        assertTrue(saved.getStorageKey().startsWith(owner.getId() + "/"));
        assertTrue(Files.isRegularFile(
                STORAGE_DIRECTORY.resolve(saved.getStorageKey())
        ));
    }

    @Test
    void duplicateUploadForSameAccountIsRejectedAndTemporaryCopyIsRemoved() throws IOException {
        User owner = createUser("upload_duplicate");

        TrackUploadResponse first = uploadService.upload(
                owner, audioFile(), "First", "Artist", null, 100_000
        );

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> uploadService.upload(
                        owner, audioFile(), "Second", "Artist", null, 100_000
                )
        );

        assertEquals(409, exception.getStatusCode().value());
        assertEquals(
                1,
                trackRepository.findVisible(
                        owner.getId(),
                        org.springframework.data.domain.PageRequest.of(0, 20)
                ).getTotalElements()
        );

        try (Stream<Path> paths = Files.walk(STORAGE_DIRECTORY)) {
            assertEquals(
                    1,
                    paths.filter(Files::isRegularFile).count(),
                    "A duplicate upload must not leave an orphaned audio file."
            );
        }

        assertTrue(trackRepository.findVisibleById(
                first.id(),
                owner.getId()
        ).isPresent());
    }

    @Test
    void sameAudioCanBeUploadedByDifferentAccounts() {
        User firstOwner = createUser("upload_first");
        User secondOwner = createUser("upload_second");

        TrackUploadResponse first = uploadService.upload(
                firstOwner, audioFile(), "Song", "Artist", null, 100_000
        );
        TrackUploadResponse second = uploadService.upload(
                secondOwner, audioFile(), "Song", "Artist", null, 100_000
        );

        assertNotEquals(first.id(), second.id());
        assertTrue(trackRepository.findVisibleById(
                first.id(),
                firstOwner.getId()
        ).isPresent());
        assertTrue(trackRepository.findVisibleById(
                second.id(),
                secondOwner.getId()
        ).isPresent());
    }
}
