package com.muzlove.backend;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(
    name = "user_sync_states",
    uniqueConstraints = @UniqueConstraint(
        name = "uk_user_sync_states_user_id",
        columnNames = "user_id"
    ),
    indexes = @Index(
        name = "idx_user_sync_states_user_id",
        columnList = "user_id"
    )
)
public class UserSyncState {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    @Column(name = "payload_json", nullable = false, columnDefinition = "TEXT")
    private String payloadJson;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected UserSyncState() {
    }

    public UserSyncState(User user, String payloadJson) {
        this.user = user;
        this.payloadJson = payloadJson;
        this.updatedAt = Instant.now();
    }

    public void updatePayload(String payloadJson) {
        this.payloadJson = payloadJson;
        this.updatedAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public String getPayloadJson() {
        return payloadJson;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
