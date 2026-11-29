
package com.muzlove.backend;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Integration tests for handling corrupted stored sync data.
 * Uses the same PostgreSQL test database as TrackRepositoryTest.
 */
@SpringBootTest
@Transactional
class UserSyncServiceTest {

    private static final String CORRUPTED_JSON = "{ definitely-not-valid-json";

    @Autowired
    private UserSyncService syncService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserSyncStateRepository syncStateRepository;

    private User createUser() {
        return userRepository.saveAndFlush(new User(
                "Sync Test",
                "sync_test",
                "sync_test@example.test",
                "x".repeat(60)
        ));
    }

    private UserSyncState createCorruptedState(User user) {
        return syncStateRepository.saveAndFlush(
                new UserSyncState(user, CORRUPTED_JSON)
        );
    }

    @Test
    void getReturnsInternalServerErrorForCorruptedStoredJson() {
        User user = createUser();
        UserSyncState state = createCorruptedState(user);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> syncService.get(user)
        );

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, exception.getStatusCode());
        assertNotNull(exception.getReason());
        assertEquals(
                "Stored sync data is corrupted; no changes were saved.",
                exception.getReason()
        );

        assertEquals(CORRUPTED_JSON, state.getPayloadJson());
        assertEquals(
                CORRUPTED_JSON,
                syncStateRepository.findByUserId(user.getId())
                        .orElseThrow()
                        .getPayloadJson()
        );
    }

    @Test
    void putDoesNotOverwriteCorruptedStoredJson() {
        User user = createUser();
        UserSyncState state = createCorruptedState(user);

        SyncRequest incoming = new SyncRequest();

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> syncService.sync(user, incoming)
        );

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, exception.getStatusCode());
        assertNotNull(exception.getReason());
        assertEquals(
                "Stored sync data is corrupted; no changes were saved.",
                exception.getReason()
        );

        assertEquals(CORRUPTED_JSON, state.getPayloadJson());
        assertEquals(
                CORRUPTED_JSON,
                syncStateRepository.findByUserId(user.getId())
                        .orElseThrow()
                        .getPayloadJson()
        );
    }
}
