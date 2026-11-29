package com.muzlove.backend;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Comparator;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class TrackCatalogServiceTest {

    private static final Path STORAGE_DIRECTORY = Path.of(
            System.getProperty("java.io.tmpdir"),
            "muzlove-track-catalog-tests"
    ).toAbsolutePath().normalize();

    @DynamicPropertySource
    static void storageProperties(DynamicPropertyRegistry registry) {
        registry.add(
                "muzlove.storage.path",
                () -> STORAGE_DIRECTORY.toString()
        );
    }

    @Autowired
    private TrackCatalogService catalogService;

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
                "Catalog " + username,
                username,
                username + "@example.test",
                "x".repeat(60)
        ));
    }

    private Track createTrack(
            User owner,
            String title,
            String storageKey,
            char hashCharacter
    ) {
        Track track = new Track(
                owner,
                title,
                "Catalog Artist",
                180_000,
                storageKey,
                "audio/mpeg",
                2048,
                String.valueOf(hashCharacter).repeat(64)
        );
        return trackRepository.saveAndFlush(track);
    }

    @Test
    void listsSharedAndOwnTracksButNeverAnotherAccountsTracks() {
        User alice = createUser("catalog_alice");
        User bob = createUser("catalog_bob");

        Track shared = createTrack(
                null, "Shared", "catalog/shared.mp3", 'a'
        );
        Track mine = createTrack(
                alice, "Mine", alice.getId() + "/mine.mp3", 'b'
        );
        Track theirs = createTrack(
                bob, "Theirs", bob.getId() + "/theirs.mp3", 'c'
        );

        Track deleted = createTrack(
                alice, "Deleted", alice.getId() + "/deleted.mp3", 'd'
        );
        deleted.markDeleted(Instant.now());
        trackRepository.flush();

        TrackPageResponse result = catalogService.list(
                alice.getId(), 0, 20
        );

        assertEquals(2, result.totalElements());
        assertEquals(1, result.totalPages());
        assertTrue(result.first());
        assertTrue(result.last());

        var visibleIds = result.items().stream()
                .map(TrackResponse::id)
                .toList();

        assertTrue(visibleIds.contains(shared.getId()));
        assertTrue(visibleIds.contains(mine.getId()));
        assertFalse(visibleIds.contains(theirs.getId()));
        assertFalse(visibleIds.contains(deleted.getId()));

        TrackPageResponse secondPage = catalogService.list(
                alice.getId(), 1, 1
        );
        assertEquals(2, secondPage.totalElements());
        assertEquals(1, secondPage.items().size());
        assertEquals(2, secondPage.totalPages());
    }

    @Test
    void streamsOwnAudioAndHidesPrivateAudioFromOtherAccounts() throws IOException {
        User alice = createUser("stream_alice");
        User bob = createUser("stream_bob");

        byte[] audioBytes = new byte[2048];
        audioBytes[0] = 'I';
        audioBytes[1] = 'D';
        audioBytes[2] = '3';

        String storageKey = alice.getId() + "/" + UUID.randomUUID() + ".mp3";
        Path audioFile = STORAGE_DIRECTORY.resolve(storageKey);
        Files.createDirectories(audioFile.getParent());
        Files.write(audioFile, audioBytes);

        Track privateTrack = createTrack(
                alice, "Private audio", storageKey, 'e'
        );

        try (InputStream input = catalogService
                .openAudio(alice.getId(), privateTrack.getId())
                .inputStream()) {
            assertArrayEquals(audioBytes, input.readAllBytes());
        }

        ResponseStatusException hidden = assertThrows(
                ResponseStatusException.class,
                () -> catalogService.openAudio(bob.getId(), privateTrack.getId())
        );
        assertEquals(404, hidden.getStatusCode().value());
    }

    @Test
    void sharedAudioCanBeStreamedByDifferentAccounts() throws IOException {
        User alice = createUser("stream_shared_alice");
        User bob = createUser("stream_shared_bob");

        byte[] audioBytes = new byte[2048];
        audioBytes[0] = 'I';
        audioBytes[1] = 'D';
        audioBytes[2] = '3';

        String storageKey = "catalog/" + UUID.randomUUID() + ".mp3";
        Path audioFile = STORAGE_DIRECTORY.resolve(storageKey);
        Files.createDirectories(audioFile.getParent());
        Files.write(audioFile, audioBytes);

        Track sharedTrack = createTrack(
                null, "Shared audio", storageKey, 'g'
        );

        try (InputStream input = catalogService
                .openAudio(alice.getId(), sharedTrack.getId())
                .inputStream()) {
            assertArrayEquals(audioBytes, input.readAllBytes());
        }

        try (InputStream input = catalogService
                .openAudio(bob.getId(), sharedTrack.getId())
                .inputStream()) {
            assertArrayEquals(audioBytes, input.readAllBytes());
        }
    }

    @Test
    void rejectsInvalidPagination() {
        User alice = createUser("catalog_paging");

        ResponseStatusException negativePage = assertThrows(
                ResponseStatusException.class,
                () -> catalogService.list(alice.getId(), -1, 20)
        );
        assertEquals(400, negativePage.getStatusCode().value());

        ResponseStatusException excessiveSize = assertThrows(
                ResponseStatusException.class,
                () -> catalogService.list(alice.getId(), 0, 101)
        );
        assertEquals(400, excessiveSize.getStatusCode().value());
    }

    @Test
    void missingAudioFileReturnsNotFound() {
        User alice = createUser("catalog_missing");
        Track track = createTrack(
                alice,
                "Missing file",
                alice.getId() + "/" + UUID.randomUUID() + ".mp3",
                'f'
        );

        ResponseStatusException missing = assertThrows(
                ResponseStatusException.class,
                () -> catalogService.openAudio(alice.getId(), track.getId())
        );
        assertEquals(404, missing.getStatusCode().value());
    }
}
