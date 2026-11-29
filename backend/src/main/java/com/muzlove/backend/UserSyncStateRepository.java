package com.muzlove.backend;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface UserSyncStateRepository
        extends JpaRepository<UserSyncState, Long> {

    Optional<UserSyncState> findByUserId(Long userId);
}
