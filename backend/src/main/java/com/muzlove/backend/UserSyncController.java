package com.muzlove.backend;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/sync")
public class UserSyncController {

    private final UserSyncService syncService;

    public UserSyncController(UserSyncService syncService) {
        this.syncService = syncService;
    }

    @GetMapping
    @RequireAuthentication
    public SyncResponse get(HttpServletRequest request) {
        return syncService.get(currentUser(request));
    }

    @PutMapping
    @RequireAuthentication
    public SyncResponse put(
            @RequestBody(required = false) SyncRequest body,
            HttpServletRequest request
    ) {
        return syncService.sync(currentUser(request), body);
    }

    private User currentUser(HttpServletRequest request) {
        AuthSession session = (AuthSession) request.getAttribute(
                AuthenticationInterceptor.AUTH_SESSION_ATTRIBUTE
        );
        if (session == null || session.getUser() == null) {
            throw new IllegalStateException("Authenticated user is missing.");
        }
        return session.getUser();
    }
}
