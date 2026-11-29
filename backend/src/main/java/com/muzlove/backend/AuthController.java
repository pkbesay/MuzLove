package com.muzlove.backend;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    // REGISTER

    @PostMapping("/register")
    public ResponseEntity<RegisterResponse> register(
            @RequestBody RegisterRequest request
    ) {

        RegisterResponse response =
                authService.register(request);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    // LOGIN

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(
            @RequestBody LoginRequest request
    ) {

        LoginResponse response =
                authService.login(request);

        return ResponseEntity.ok(response);
    }

    // REFRESH

    @PostMapping("/refresh")
    public ResponseEntity<LoginResponse> refresh(
            @RequestBody RefreshRequest request
    ) {

        LoginResponse response =
                authService.refresh(request);

        return ResponseEntity.ok(response);
    }

    // CURRENT USER

    @GetMapping("/me")
    @RequireAuthentication
    public RegisterResponse me(
            HttpServletRequest request
    ) {

        AuthSession session =
                (AuthSession) request.getAttribute(
                        AuthenticationInterceptor.AUTH_SESSION_ATTRIBUTE
                );

        User user = session.getUser();

        return new RegisterResponse(
                user.getId(),
                user.getName(),
                user.getUsername(),
                user.getEmail(),
                user.getCreatedAt()
        );
    }

    // LOGOUT

    @PostMapping("/logout")
    @RequireAuthentication
    public ResponseEntity<Void> logout(
            HttpServletRequest request
    ) {

        AuthSession session =
                (AuthSession) request.getAttribute(
                        AuthenticationInterceptor.AUTH_SESSION_ATTRIBUTE
                );

        authService.logout(session);

        return ResponseEntity.noContent().build();
    }
}
