package com.muzlove.backend;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;

import java.time.Duration;
import java.time.Instant;

import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

@Service
public class AuthService {

    private static final int MIN_PASSWORD_LENGTH = 8;
    private static final int MAX_PASSWORD_BYTES = 72;

    private static final Duration ACCESS_TOKEN_LIFETIME =
            Duration.ofMinutes(15);

    private static final Duration REFRESH_TOKEN_IDLE_LIFETIME =
            Duration.ofDays(30);

    private static final SecureRandom SECURE_RANDOM =
            new SecureRandom();

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile(
                    "^[A-Z0-9.!#$%&'*+/=?^_`{|}~-]+@" +
                    "[A-Z0-9](?:[A-Z0-9-]{0,61}[A-Z0-9])?" +
                    "(?:\\.[A-Z0-9](?:[A-Z0-9-]{0,61}[A-Z0-9])?)+$",
                    Pattern.CASE_INSENSITIVE
            );

    private final UserRepository userRepository;
    private final AuthSessionRepository authSessionRepository;
    private final BCryptPasswordEncoder passwordEncoder;

    public AuthService(
            UserRepository userRepository,
            AuthSessionRepository authSessionRepository
    ) {
        this.userRepository = userRepository;
        this.authSessionRepository = authSessionRepository;
        this.passwordEncoder = new BCryptPasswordEncoder(12);
    }

    // =====================================================
    // REGISTRATION
    // =====================================================

    @Transactional
    public RegisterResponse register(RegisterRequest request) {

        if (request == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Registration data is required."
            );
        }

        String name = UsernamePolicy.cleanName(request.getName());

        if (name.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Name cannot be empty."
            );
        }

        String username = UsernamePolicy.parse(
                request.getUsername()
        );

        if (username == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid username."
            );
        }

        String email = request.getEmail() == null
                ? ""
                : request.getEmail().trim().toLowerCase(Locale.ROOT);

        if (email.length() > 254
                || !EMAIL_PATTERN.matcher(email).matches()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid email address."
            );
        }

        String password = request.getPassword();

        validatePasswordForRegistration(password);

        if (userRepository.existsByUsername(username)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "This username is already taken."
            );
        }

        if (userRepository.existsByEmail(email)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "This email is already registered."
            );
        }

        String passwordHash = passwordEncoder.encode(password);

        User user = new User(
                name,
                username,
                email,
                passwordHash
        );

        try {
            User savedUser = userRepository.saveAndFlush(user);
            return toUserResponse(savedUser);

        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Username or email is already registered."
            );
        }
    }

    // =====================================================
    // LOGIN
    // =====================================================

    @Transactional
    public LoginResponse login(LoginRequest request) {

        if (request == null) {
            throw invalidCredentials();
        }

        String identifier = request.getIdentifier();

        if (identifier == null || identifier.isBlank()) {
            throw invalidCredentials();
        }

        identifier = identifier.trim();

        Optional<User> userOptional;

        if (identifier.contains("@")) {

            String email = identifier.toLowerCase(Locale.ROOT);

            userOptional = userRepository.findByEmail(email);

        } else {

            String username = UsernamePolicy.parse(identifier);

            userOptional = username == null
                    ? Optional.empty()
                    : userRepository.findByUsername(username);
        }

        String password = request.getPassword();

        if (userOptional.isEmpty() || password == null) {
            throw invalidCredentials();
        }

        if (password.getBytes(StandardCharsets.UTF_8).length
                > MAX_PASSWORD_BYTES) {
            throw invalidCredentials();
        }

        User user = userOptional.get();

        if (!passwordEncoder.matches(
                password,
                user.getPasswordHash()
        )) {
            throw invalidCredentials();
        }

        Instant now = Instant.now();

        String accessToken = generateToken();
        String refreshToken = generateToken();

        Instant accessExpiresAt =
                now.plus(ACCESS_TOKEN_LIFETIME);

        Instant refreshExpiresAt =
                now.plus(REFRESH_TOKEN_IDLE_LIFETIME);

        AuthSession session = new AuthSession(
                user,
                hashToken(accessToken),
                now,
                accessExpiresAt,
                hashToken(refreshToken),
                refreshExpiresAt
        );

        authSessionRepository.saveAndFlush(session);

        return new LoginResponse(
                accessToken,
                refreshToken,
                "Bearer",
                accessExpiresAt,
                refreshExpiresAt,
                toUserResponse(user)
        );
    }

    // =====================================================
    // REFRESH TOKEN
    // =====================================================

    @Transactional
    public LoginResponse refresh(RefreshRequest request) {

        if (request == null
                || request.getRefreshToken() == null
                || request.getRefreshToken().isBlank()
                || request.getRefreshToken().length() > 100) {

            throw invalidRefreshToken();
        }

        String oldRefreshToken = request.getRefreshToken();

        String oldRefreshTokenHash = hashToken(oldRefreshToken);

        Instant now = Instant.now();

        Optional<AuthSession> sessionOptional =
                authSessionRepository
                        .findByRefreshTokenHashAndRevokedAtIsNullAndRefreshExpiresAtAfter(
                                oldRefreshTokenHash,
                                now
                        );

        if (sessionOptional.isEmpty()) {
            throw invalidRefreshToken();
        }

        AuthSession session = sessionOptional.get();

        User user = session.getUser();

        // Generate a completely new pair of tokens.

        String newAccessToken = generateToken();
        String newRefreshToken = generateToken();

        Instant newAccessExpiresAt =
                now.plus(ACCESS_TOKEN_LIFETIME);

        Instant newRefreshExpiresAt =
                now.plus(REFRESH_TOKEN_IDLE_LIFETIME);

        // Replace both token hashes.
        // The previous tokens become invalid.

        session.rotateTokens(
                hashToken(newAccessToken),
                newAccessExpiresAt,
                hashToken(newRefreshToken),
                newRefreshExpiresAt
        );

        authSessionRepository.saveAndFlush(session);

        return new LoginResponse(
                newAccessToken,
                newRefreshToken,
                "Bearer",
                newAccessExpiresAt,
                newRefreshExpiresAt,
                toUserResponse(user)
        );
    }

    // =====================================================
    // ACCESS TOKEN AUTHENTICATION
    // =====================================================

    @Transactional
    public AuthSession authenticate(String rawToken) {

        if (rawToken == null
                || rawToken.isBlank()
                || rawToken.length() > 100) {

            return null;
        }

        String tokenHash = hashToken(rawToken);
        Instant now = Instant.now();

        Optional<AuthSession> sessionOptional = authSessionRepository
                .findByTokenHashAndRevokedAtIsNullAndExpiresAtAfter(
                        tokenHash,
                        now
                );

        if (sessionOptional.isEmpty()) {
            return null;
        }

        AuthSession session = sessionOptional.get();

        // Any successful authenticated API request counts as activity.
        // Keep the 30-day idle window alive, but never revive an expired
        // refresh session. The update is persisted by the transaction.
        session.extendRefreshExpiry(
                now,
                now.plus(REFRESH_TOKEN_IDLE_LIFETIME)
        );

        return session;
    }

    // =====================================================
    // LOGOUT
    // =====================================================

    @Transactional
    public void logout(AuthSession authenticatedSession) {

        if (authenticatedSession == null
                || authenticatedSession.getId() == null) {
            return;
        }

        authSessionRepository
                .findById(authenticatedSession.getId())
                .ifPresent(session -> {

                    session.revoke(Instant.now());

                    authSessionRepository.save(session);
                });
    }

    // =====================================================
    // PASSWORD VALIDATION
    // =====================================================

    private void validatePasswordForRegistration(
            String password
    ) {

        if (password == null
                || password.codePointCount(0, password.length())
                < MIN_PASSWORD_LENGTH) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Password must contain at least 8 characters."
            );
        }

        int passwordBytes = password
                .getBytes(StandardCharsets.UTF_8)
                .length;

        if (passwordBytes > MAX_PASSWORD_BYTES) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Password is too long."
            );
        }
    }

    // =====================================================
    // TOKEN GENERATION
    // =====================================================

    private String generateToken() {

        byte[] bytes = new byte[32];

        SECURE_RANDOM.nextBytes(bytes);

        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(bytes);
    }

    private String hashToken(String token) {

        try {

            MessageDigest digest =
                    MessageDigest.getInstance("SHA-256");

            byte[] hash = digest.digest(
                    token.getBytes(StandardCharsets.UTF_8)
            );

            return HexFormat.of().formatHex(hash);

        } catch (NoSuchAlgorithmException exception) {

            throw new IllegalStateException(
                    "SHA-256 is unavailable.",
                    exception
            );
        }
    }

    // =====================================================
    // RESPONSES
    // =====================================================

    private RegisterResponse toUserResponse(User user) {

        return new RegisterResponse(
                user.getId(),
                user.getName(),
                user.getUsername(),
                user.getEmail(),
                user.getCreatedAt()
        );
    }

    private ResponseStatusException invalidCredentials() {

        return new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "Invalid username/email or password."
        );
    }

    private ResponseStatusException invalidRefreshToken() {

        return new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "Invalid or expired refresh token."
        );
    }
}
