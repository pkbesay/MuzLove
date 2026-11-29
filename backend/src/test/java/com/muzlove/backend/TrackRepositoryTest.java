package com.muzlove.backend;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Needs a running PostgreSQL (same as BackendApplicationTests). Rolls back after each test. */
@SpringBootTest
@Transactional
class TrackRepositoryTest {

    @Autowired
    private TrackRepository tracks;

    @Autowired
    private UserRepository users;

    private User newUser(String username) {
        return users.saveAndFlush(new User(
                "Test " + username,
                username,
                username + "@example.test",
                "x".repeat(60)
        ));
    }

    private Track newTrack(User owner, String title, String sha) {
        return new Track(
                owner,
                title,
                "Artist",
                180_000,
                "k/" + sha + ".mp3",
                "audio/mpeg",
                1_234_567L,
                sha
        );
    }

    private static String sha(char c) {
        return String.valueOf(c).repeat(64);
    }

    @Test
    void idsStartAfterReservedBuiltInRange() {
        Track saved = tracks.saveAndFlush(newTrack(null, "Shared", sha('a')));

        assertNotNull(saved.getId());
        assertTrue(saved.getId() >= 1000, "ids 1..10 are reserved for built-in tracks");
        assertNotNull(saved.getCreatedAt());
    }

    @Test
    void userSeesSharedCatalogAndOwnTracksOnly() {
        User alice = newUser("alice_t");
        User bob = newUser("bob_t");

        Track shared = tracks.save(newTrack(null, "Shared", sha('1')));
        Track mine = tracks.save(newTrack(alice, "Mine", sha('2')));
        Track theirs = tracks.save(newTrack(bob, "Theirs", sha('3')));
        tracks.flush();

        List<Long> ids = tracks.findVisible(alice.getId(), PageRequest.of(0, 50))
                .map(Track::getId)
                .getContent();

        assertTrue(ids.contains(shared.getId()));
        assertTrue(ids.contains(mine.getId()));
        assertFalse(ids.contains(theirs.getId()));

        assertTrue(tracks.findVisibleById(mine.getId(), alice.getId()).isPresent());
        assertTrue(tracks.findVisibleById(shared.getId(), alice.getId()).isPresent());
        assertTrue(tracks.findVisibleById(theirs.getId(), alice.getId()).isEmpty());
    }

    @Test
    void softDeletedTrackIsHidden() {
        User alice = newUser("alice_d");
        Track mine = tracks.saveAndFlush(newTrack(alice, "Gone", sha('4')));

        mine.markDeleted(Instant.now());
        tracks.flush();

        assertTrue(tracks.findVisibleById(mine.getId(), alice.getId()).isEmpty());
        assertTrue(tracks.findVisible(alice.getId(), PageRequest.of(0, 50))
                .getContent().stream()
                .noneMatch(t -> t.getId().equals(mine.getId())));
    }

    @Test
    void sameFileCannotBeUploadedTwiceByOneAccount() {
        User alice = newUser("alice_u");
        tracks.saveAndFlush(newTrack(alice, "First", sha('5')));

        assertTrue(tracks.existsByOwnerIdAndSha256(alice.getId(), sha('5')));

        Track duplicate = new Track(
                alice, "Second", "Artist", 1000,
                "k/other.mp3", "audio/mpeg", 10L, sha('5')
        );
        assertThrows(
                DataIntegrityViolationException.class,
                () -> tracks.saveAndFlush(duplicate)
        );
    }
}
