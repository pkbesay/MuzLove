package com.muzlove.backend;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class AudioFileStorageTest {

    @TempDir
    Path temporaryDirectory;

    private AudioFileStorage storage(long maxBytes) {
        return new AudioFileStorage(
                temporaryDirectory.resolve("private-audio").toString(),
                maxBytes
        );
    }

    private static byte[] mp3Bytes(int size) {
        byte[] bytes = new byte[size];
        bytes[0] = (byte) 'I';
        bytes[1] = (byte) 'D';
        bytes[2] = (byte) '3';
        Arrays.fill(bytes, 3, size, (byte) 7);
        return bytes;
    }

    @Test
    void storesAudioUsingGeneratedPrivatePathAndCalculatesSha256() throws IOException {
        AudioFileStorage storage = storage(10_000);
        byte[] content = mp3Bytes(2048);
        MockMultipartFile upload = new MockMultipartFile(
                "file",
                "../../not-the-real-name.exe",
                "application/octet-stream",
                content
        );

        AudioFileStorage.StoredAudio saved = storage.store(42L, upload);

        assertEquals("audio/mpeg", saved.mimeType());
        assertEquals(content.length, saved.sizeBytes());
        assertEquals(64, saved.sha256().length());
        assertTrue(saved.storageKey().matches(
                "42/[0-9a-fA-F-]{36}\\.mp3"
        ));

        Path storageRoot = temporaryDirectory
                .resolve("private-audio")
                .toAbsolutePath()
                .normalize();
        Path storedFile = storageRoot.resolve(saved.storageKey()).normalize();

        assertTrue(storedFile.startsWith(storageRoot));
        assertArrayEquals(content, Files.readAllBytes(storedFile));

        storage.deleteQuietly(saved.storageKey());
        assertFalse(Files.exists(storedFile));
    }

    @Test
    void rejectsUnsupportedContentEvenWhenFilenameLooksLikeMp3() {
        AudioFileStorage storage = storage(10_000);
        byte[] notAudio = new byte[2048];
        Arrays.fill(notAudio, (byte) 'A');

        MockMultipartFile upload = new MockMultipartFile(
                "file",
                "song.mp3",
                "audio/mpeg",
                notAudio
        );

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> storage.store(42L, upload)
        );

        assertEquals(HttpStatus.UNSUPPORTED_MEDIA_TYPE, exception.getStatusCode());
    }

    @Test
    void rejectsFilesAboveConfiguredLimit() {
        AudioFileStorage storage = storage(1024);
        MockMultipartFile upload = new MockMultipartFile(
                "file",
                "song.mp3",
                "audio/mpeg",
                mp3Bytes(2048)
        );

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> storage.store(42L, upload)
        );

        assertEquals(HttpStatus.PAYLOAD_TOO_LARGE, exception.getStatusCode());
    }

    @Test
    void rejectsInvalidOwnerAndEmptyUpload() {
        AudioFileStorage storage = storage(10_000);
        MockMultipartFile empty = new MockMultipartFile(
                "file",
                "empty.mp3",
                "audio/mpeg",
                new byte[0]
        );

        ResponseStatusException ownerException = assertThrows(
                ResponseStatusException.class,
                () -> storage.store(null, empty)
        );
        assertEquals(HttpStatus.UNAUTHORIZED, ownerException.getStatusCode());

        ResponseStatusException fileException = assertThrows(
                ResponseStatusException.class,
                () -> storage.store(42L, empty)
        );
        assertEquals(HttpStatus.BAD_REQUEST, fileException.getStatusCode());
    }
}
