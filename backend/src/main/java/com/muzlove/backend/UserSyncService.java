
package com.muzlove.backend;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;

@Service
public class UserSyncService {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final int MAX_PLAYLISTS = 100;
    private static final int MAX_TRACKS_PER_PLAYLIST = 100;
    private static final long MAX_FUTURE_TIMESTAMP_MS = 5L * 60L * 1000L;

    private final UserRepository userRepository;
    private final UserSyncStateRepository syncStateRepository;

    public UserSyncService(
            UserRepository userRepository,
            UserSyncStateRepository syncStateRepository
    ) {
        this.userRepository = userRepository;
        this.syncStateRepository = syncStateRepository;
    }

    @Transactional
    public SyncResponse get(User sessionUser) {
        User user = lockUser(sessionUser);
        Optional<UserSyncState> saved = syncStateRepository.findByUserId(user.getId());

        SyncRequest payload = saved.isPresent()
                ? readPayload(saved.get().getPayloadJson())
                : new SyncRequest();

        return response(user, payload, saved.isPresent());
    }

    @Transactional
    public SyncResponse sync(User sessionUser, SyncRequest incoming) {
        if (incoming == null) {
            throw badRequest("Sync data is required.");
        }
        if (incoming.likes == null || incoming.playlists == null
                || incoming.likes.size() > 10
                || incoming.playlists.size() > MAX_PLAYLISTS) {
            throw badRequest("Sync data is too large or invalid.");
        }

        User user = lockUser(sessionUser);
        Optional<UserSyncState> saved = syncStateRepository.findByUserId(user.getId());
        SyncRequest merged = saved.isPresent()
                ? readPayload(saved.get().getPayloadJson())
                : new SyncRequest();

        mergeProfile(user, merged, incoming);
        mergeLikes(merged, incoming);
        mergePlaylists(merged, incoming);

        // The account table is the source of truth for the public profile values.
        merged.name = user.getName();
        merged.username = user.getUsername();

        String json = writePayload(merged);
        if (saved.isPresent()) {
            saved.get().updatePayload(json);
            syncStateRepository.save(saved.get());
        } else {
            syncStateRepository.saveAndFlush(new UserSyncState(user, json));
        }

        return response(user, merged, true);
    }

    private User lockUser(User sessionUser) {
        if (sessionUser == null || sessionUser.getId() == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Unauthenticated.");
        }
        return userRepository.findByIdForUpdate(sessionUser.getId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED, "Account no longer exists."
                ));
    }

    private void mergeProfile(User user, SyncRequest stored, SyncRequest incoming) {
        long incomingTime = safeTimestamp(incoming.profileUpdatedAt);
        if (incomingTime <= stored.profileUpdatedAt) {
            return;
        }

        String name = UsernamePolicy.cleanName(incoming.name);
        String username = UsernamePolicy.parse(incoming.username);

        if (name == null || name.isBlank() || name.length() > 30) {
            throw badRequest("Invalid profile name.");
        }
        if (username == null) {
            throw badRequest("Invalid username.");
        }
        if (userRepository.existsByUsernameAndIdNot(username, user.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "This username is already taken."
            );
        }

        user.updateProfile(name, username);
        stored.profileUpdatedAt = incomingTime;
    }

    private void mergeLikes(SyncRequest stored, SyncRequest incoming) {
        Map<Integer, SyncLike> merged = new TreeMap<>();
        for (SyncLike like : safeLikes(stored)) {
            SyncLike clean = cleanLike(like);
            if (clean != null) merged.put(clean.trackId, clean);
        }
        for (SyncLike like : incoming.likes) {
            SyncLike clean = cleanLike(like);
            if (clean == null) continue;
            SyncLike old = merged.get(clean.trackId);
            if (old == null || clean.updatedAt > old.updatedAt) {
                merged.put(clean.trackId, clean);
            }
        }
        stored.likes = new ArrayList<>(merged.values());
    }

    private SyncLike cleanLike(SyncLike source) {
        if (source == null || source.trackId < 1 || source.trackId > 10) return null;
        SyncLike clean = new SyncLike();
        clean.trackId = source.trackId;
        clean.liked = source.liked;
        clean.updatedAt = safeTimestamp(source.updatedAt);
        return clean;
    }

    private void mergePlaylists(SyncRequest stored, SyncRequest incoming) {
        Map<String, SyncPlaylist> merged = new LinkedHashMap<>();
        for (SyncPlaylist playlist : safePlaylists(stored)) {
            SyncPlaylist clean = cleanPlaylist(playlist);
            if (clean != null) merged.put(clean.id, clean);
        }
        for (SyncPlaylist playlist : incoming.playlists) {
            SyncPlaylist clean = cleanPlaylist(playlist);
            if (clean == null) continue;
            SyncPlaylist old = merged.get(clean.id);
            if (old == null || clean.updatedAt > old.updatedAt) {
                merged.put(clean.id, clean);
            }
        }
        stored.playlists = new ArrayList<>(merged.values());
        stored.playlists.sort(Comparator.comparing(p -> p.id));
    }

    private SyncPlaylist cleanPlaylist(SyncPlaylist source) {
        if (source == null || source.id == null || source.name == null) return null;
        if (source.id.length() > 36 || source.name.length() > 80) return null;
        try {
            source.id = UUID.fromString(source.id).toString();
        } catch (IllegalArgumentException exception) {
            return null;
        }

        SyncPlaylist clean = new SyncPlaylist();
        clean.id = source.id;
        clean.name = source.name.trim();
        if (clean.name.isEmpty()) return null;
        clean.c1 = source.c1;
        clean.c2 = source.c2;
        clean.deleted = source.deleted;
        clean.updatedAt = safeTimestamp(source.updatedAt);
        clean.trackIds = new ArrayList<>();
        if (!clean.deleted && source.trackIds != null) {
            if (source.trackIds.size() > MAX_TRACKS_PER_PLAYLIST) return null;
            for (Integer id : source.trackIds) {
                // Only built-in tracks have stable IDs on every device. Uploaded files stay local.
                if (id != null && id >= 1 && id <= 10 && !clean.trackIds.contains(id)) {
                    clean.trackIds.add(id);
                }
            }
        }
        return clean;
    }

    private long safeTimestamp(long value) {
        long now = System.currentTimeMillis();
        if (value <= 0) return 0;
        return Math.min(value, now + MAX_FUTURE_TIMESTAMP_MS);
    }

    private ArrayList<SyncLike> safeLikes(SyncRequest payload) {
        return payload.likes == null ? new ArrayList<>() : new ArrayList<>(payload.likes);
    }

    private ArrayList<SyncPlaylist> safePlaylists(SyncRequest payload) {
        return payload.playlists == null ? new ArrayList<>() : new ArrayList<>(payload.playlists);
    }

    private SyncResponse response(User user, SyncRequest payload, boolean initialized) {
        SyncResponse result = new SyncResponse();
        result.name = user.getName();
        result.username = user.getUsername();
        result.profileUpdatedAt = payload.profileUpdatedAt;
        result.likes = safeLikes(payload);
        result.playlists = safePlaylists(payload);
        result.initialized = initialized;
        return result;
    }

    private SyncRequest readPayload(String json) {
        try {
            SyncRequest payload = JSON.readValue(json, SyncRequest.class);
            if (payload.likes == null) payload.likes = new ArrayList<>();
            if (payload.playlists == null) payload.playlists = new ArrayList<>();
            return payload;
        } catch (JsonProcessingException | RuntimeException exception) {
            // Never replace damaged stored data with an empty sync document.
            // Returning HTTP 500 prevents GET from showing false empty data
            // and prevents PUT from overwriting the damaged document.
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Stored sync data is corrupted; no changes were saved.",
                    exception
            );
        }
    }

    private String writePayload(SyncRequest payload) {
        try {
            return JSON.writeValueAsString(payload);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not encode sync data.", exception);
        }
    }

    private ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
