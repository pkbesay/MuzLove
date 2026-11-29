package com.muzlove.backend;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Private filesystem storage for uploaded audio.
 *
 * Files are never placed under a public web directory and never use a
 * client-provided filename. The database stores only the generated relative
 * storage key.
 */
@Component
public class AudioFileStorage {

    private static final Logger log =
            LoggerFactory.getLogger(AudioFileStorage.class);

    private static final int MIN_FILE_BYTES = 1024;
    private static final int HEADER_BYTES = 16;
    private static final int BUFFER_BYTES = 64 * 1024;

    private final Path root;
    private final long maxFileBytes;

    public AudioFileStorage(
            @Value("${muzlove.storage.path:./data/uploads}") String rootPath,
            @Value("${muzlove.storage.max-file-bytes:52428800}") long maxFileBytes
    ) {
        this.root = Path.of(rootPath).toAbsolutePath().normalize();
        if (maxFileBytes < MIN_FILE_BYTES) {
            throw new IllegalArgumentException(
                    "muzlove.storage.max-file-bytes must be at least 1024."
            );
        }
        this.maxFileBytes = maxFileBytes;
    }

    public StoredAudio store(Long ownerId, MultipartFile upload) {
        if (ownerId == null || ownerId < 1) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "An authenticated account is required."
            );
        }
        if (upload == null || upload.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "An audio file is required."
            );
        }
        if (upload.getSize() > maxFileBytes) {
            throw tooLarge();
        }

        Path ownerDirectory = root.resolve(Long.toString(ownerId)).normalize();
        if (!ownerDirectory.startsWith(root)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid storage owner."
            );
        }

        Path temporaryFile = null;
        Path destinationFile = null;
        boolean moved = false;

        try {
            Files.createDirectories(ownerDirectory);
            temporaryFile = Files.createTempFile(
                    ownerDirectory,
                    ".upload-",
                    ".part"
            );

            MessageDigest digest = sha256Digest();
            byte[] header = new byte[HEADER_BYTES];
            int headerSize = 0;
            long totalBytes = 0;

            try (InputStream input = upload.getInputStream();
                 OutputStream output = Files.newOutputStream(
                         temporaryFile,
                         StandardOpenOption.WRITE,
                         StandardOpenOption.TRUNCATE_EXISTING
                 )) {

                byte[] buffer = new byte[BUFFER_BYTES];
                int count;

                while ((count = input.read(buffer)) != -1) {
                    if (count == 0) {
                        continue;
                    }

                    if (totalBytes > maxFileBytes - count) {
                        throw tooLarge();
                    }

                    int copyCount = Math.min(
                            count,
                            HEADER_BYTES - headerSize
                    );
                    if (copyCount > 0) {
                        System.arraycopy(
                                buffer,
                                0,
                                header,
                                headerSize,
                                copyCount
                        );
                        headerSize += copyCount;
                    }

                    digest.update(buffer, 0, count);
                    output.write(buffer, 0, count);
                    totalBytes += count;
                }
            }

            if (totalBytes < MIN_FILE_BYTES) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "The audio file is too small or empty."
                );
            }

            AudioFormat format = detectFormat(header, headerSize);
            if (format == null) {
                throw new ResponseStatusException(
                        HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                        "Unsupported audio format. Allowed formats: MP3, M4A, AAC, WAV, OGG and FLAC."
                );
            }

            String fileName = UUID.randomUUID() + format.extension();
            destinationFile = ownerDirectory.resolve(fileName).normalize();

            if (!destinationFile.startsWith(ownerDirectory)) {
                throw new ResponseStatusException(
                        HttpStatus.INTERNAL_SERVER_ERROR,
                        "Could not create a safe storage path."
                );
            }

            try {
                Files.move(
                        temporaryFile,
                        destinationFile,
                        StandardCopyOption.ATOMIC_MOVE
                );
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporaryFile, destinationFile);
            }

            moved = true;

            String storageKey = ownerId + "/" + fileName;
            return new StoredAudio(
                    storageKey,
                    format.mimeType(),
                    totalBytes,
                    HexFormat.of().formatHex(digest.digest())
            );

        } catch (ResponseStatusException exception) {
            throw exception;
        } catch (IOException exception) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Could not store the uploaded audio file.",
                    exception
            );
        } finally {
            if (temporaryFile != null) {
                try {
                    Files.deleteIfExists(temporaryFile);
                } catch (IOException exception) {
                    log.warn("Could not remove temporary upload file.", exception);
                }
            }
            if (!moved && destinationFile != null) {
                try {
                    Files.deleteIfExists(destinationFile);
                } catch (IOException exception) {
                    log.warn("Could not remove incomplete audio file.", exception);
                }
            }
        }
    }

    /**
     * Deletes only keys generated by this class. A caller cannot use this
     * method to traverse outside the configured storage directory.
     */
    public void deleteQuietly(String storageKey) {
        if (storageKey == null
                || !storageKey.matches("[1-9][0-9]*/[0-9a-fA-F-]{36}\\.(mp3|m4a|aac|wav|ogg|flac)")) {
            log.warn("Refusing to delete an invalid audio storage key.");
            return;
        }

        Path file = root.resolve(storageKey).normalize();
        if (!file.startsWith(root)) {
            log.warn("Refusing to delete an audio file outside the storage root.");
            return;
        }

        try {
            Files.deleteIfExists(file);
        } catch (IOException exception) {
            log.error("Could not remove uploaded audio file: {}", storageKey, exception);
        }
    }

    /**
     * Opens a stored audio file for streaming. Only a safe two-segment
     * relative storage key is accepted; symbolic links are not followed.
     */
    public InputStream openStream(String storageKey) {
        if (storageKey == null
                || !storageKey.matches(
                        "[A-Za-z0-9_-]+/[A-Za-z0-9][A-Za-z0-9._-]{0,200}\\.(mp3|m4a|aac|wav|ogg|flac)"
                )) {
            throw audioNotFound();
        }

        Path file = root.resolve(storageKey).normalize();
        Path parent = file.getParent();

        if (!file.startsWith(root)
                || parent == null
                || !parent.startsWith(root)
                || !Files.isDirectory(parent, java.nio.file.LinkOption.NOFOLLOW_LINKS)
                || !Files.isRegularFile(file, java.nio.file.LinkOption.NOFOLLOW_LINKS)
                || !Files.isReadable(file)) {
            throw audioNotFound();
        }

        try {
            return Files.newInputStream(file, StandardOpenOption.READ);
        } catch (java.nio.file.NoSuchFileException exception) {
            throw audioNotFound();
        } catch (IOException exception) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Could not read the audio file.",
                    exception
            );
        }
    }

    private ResponseStatusException audioNotFound() {
        return new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Audio file not found."
        );
    }

    private ResponseStatusException tooLarge() {
        return new ResponseStatusException(
                HttpStatus.PAYLOAD_TOO_LARGE,
                "The audio file exceeds the configured upload limit."
        );
    }

    private static MessageDigest sha256Digest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        }
    }

    private static AudioFormat detectFormat(byte[] bytes, int length) {
        if (length >= 3
                && bytes[0] == 'I'
                && bytes[1] == 'D'
                && bytes[2] == '3') {
            return AudioFormat.MP3;
        }

        if (length >= 2
                && (bytes[0] & 0xFF) == 0xFF
                && ((bytes[1] & 0xE0) == 0xE0)
                && ((bytes[1] & 0x06) != 0)) {
            return AudioFormat.MP3;
        }

        if (length >= 12
                && bytes[0] == 'R'
                && bytes[1] == 'I'
                && bytes[2] == 'F'
                && bytes[3] == 'F'
                && bytes[8] == 'W'
                && bytes[9] == 'A'
                && bytes[10] == 'V'
                && bytes[11] == 'E') {
            return AudioFormat.WAV;
        }

        if (length >= 4
                && bytes[0] == 'f'
                && bytes[1] == 'L'
                && bytes[2] == 'a'
                && bytes[3] == 'C') {
            return AudioFormat.FLAC;
        }

        if (length >= 4
                && bytes[0] == 'O'
                && bytes[1] == 'g'
                && bytes[2] == 'g'
                && bytes[3] == 'S') {
            return AudioFormat.OGG;
        }

        if (length >= 2
                && (bytes[0] & 0xFF) == 0xFF
                && ((bytes[1] & 0xF6) == 0xF0)) {
            return AudioFormat.AAC;
        }

        if (length >= 8
                && bytes[4] == 'f'
                && bytes[5] == 't'
                && bytes[6] == 'y'
                && bytes[7] == 'p') {
            return AudioFormat.M4A;
        }

        return null;
    }

    public record StoredAudio(
            String storageKey,
            String mimeType,
            long sizeBytes,
            String sha256
    ) {
    }

    private enum AudioFormat {
        MP3(".mp3", "audio/mpeg"),
        M4A(".m4a", "audio/mp4"),
        AAC(".aac", "audio/aac"),
        WAV(".wav", "audio/wav"),
        OGG(".ogg", "audio/ogg"),
        FLAC(".flac", "audio/flac");

        private final String extension;
        private final String mimeType;

        AudioFormat(String extension, String mimeType) {
            this.extension = extension;
            this.mimeType = mimeType;
        }

        String extension() {
            return extension;
        }

        String mimeType() {
            return mimeType;
        }
    }
}
