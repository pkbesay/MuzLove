package com.muzlove.backend;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * Metadata of one music track. The audio file itself is NOT stored in the
 * database: only its location (storageKey) inside the server's file storage.
 *
 * owner == null  -> shared catalog track, visible to every account.
 * owner != null  -> file uploaded by that account, visible only to it.
 *
 * IDs 1..10 are reserved for the built-in tracks that ship inside the Android
 * app (the sync API only accepts those ids), so new rows start from 1000.
 */
@Entity
@Table(
    name = "tracks",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uk_tracks_storage_key",
            columnNames = "storage_key"
        ),
        @UniqueConstraint(
            name = "uk_tracks_owner_sha256",
            columnNames = {"owner_id", "sha256"}
        )
    },
    indexes = {
        @Index(name = "idx_tracks_owner_id", columnList = "owner_id"),
        @Index(name = "idx_tracks_sha256", columnList = "sha256"),
        @Index(name = "idx_tracks_created_at", columnList = "created_at")
    }
)
public class Track {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "tracks_seq")
    @SequenceGenerator(
        name = "tracks_seq",
        sequenceName = "tracks_seq",
        initialValue = 1000,
        allocationSize = 1
    )
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
        name = "owner_id",
        foreignKey = @ForeignKey(name = "fk_tracks_owner")
    )
    private User owner;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, length = 200)
    private String artist;

    @Column(length = 200)
    private String album;

    @Column(length = 80)
    private String genre;

    @Column(name = "release_year")
    private Short releaseYear;

    @Column(name = "duration_ms", nullable = false)
    private int durationMs;

    /** Relative path of the audio file in server storage, e.g. "u12/3f9a....mp3". */
    @Column(name = "storage_key", nullable = false, length = 255)
    private String storageKey;

    @Column(name = "mime_type", nullable = false, length = 100)
    private String mimeType;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    /** SHA-256 of the file in hex; used to detect duplicate uploads. */
    @Column(nullable = false, length = 64, columnDefinition = "CHAR(64)")
    private String sha256;

    /** Optional cover image, same storage as the audio. */
    @Column(name = "cover_key", length = 255)
    private String coverKey;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** Soft delete: the row is kept until the file is removed from storage. */
    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected Track() {
    }

    public Track(
            User owner,
            String title,
            String artist,
            int durationMs,
            String storageKey,
            String mimeType,
            long sizeBytes,
            String sha256
    ) {
        this.owner = owner;
        this.title = title;
        this.artist = artist;
        this.durationMs = durationMs;
        this.storageKey = storageKey;
        this.mimeType = mimeType;
        this.sizeBytes = sizeBytes;
        this.sha256 = sha256;
    }

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public void updateDetails(
            String title,
            String artist,
            String album,
            String genre,
            Short releaseYear
    ) {
        this.title = title;
        this.artist = artist;
        this.album = album;
        this.genre = genre;
        this.releaseYear = releaseYear;
    }

    public void setCoverKey(String coverKey) {
        this.coverKey = coverKey;
    }

    public void markDeleted(Instant time) {
        if (deletedAt == null) {
            deletedAt = time;
        }
    }

    public Long getId() {
        return id;
    }

    public User getOwner() {
        return owner;
    }

    public String getTitle() {
        return title;
    }

    public String getArtist() {
        return artist;
    }

    public String getAlbum() {
        return album;
    }

    public String getGenre() {
        return genre;
    }

    public Short getReleaseYear() {
        return releaseYear;
    }

    public int getDurationMs() {
        return durationMs;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public String getMimeType() {
        return mimeType;
    }

    public long getSizeBytes() {
        return sizeBytes;
    }

    public String getSha256() {
        return sha256;
    }

    public String getCoverKey() {
        return coverKey;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }
}
